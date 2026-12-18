package com.voxflow.app.overlay

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.voxflow.app.VoxFlowApp
import com.voxflow.app.core.PrefsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.exp

class VoxFlowAvatarView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    // Core state
    private var avatarState = AvatarState()
    private var positioner: AvatarPositioner? = null
    private var currentPosition: AvatarPositioner.PositionResult? = null

    // Animation
    private val spring = DampedSpring()
    private var lastFrameTimeNanos = 0L
    private val choreographerCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFrameTimeNanos > 0) {
                val dt = min((frameTimeNanos - lastFrameTimeNanos) * 1e-9f, 0.032f)
                updateAnimation(dt)
            }
            lastFrameTimeNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    // Touch handling
    private var isDragging = false
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var lastTapTime = 0L
    private val tapTimeout = ViewConfiguration.getTapTimeout().toLong()
    private var touchStartX = 0f
    private var touchStartY = 0f

    // Pre-allocated drawing objects (ZERO allocations in onDraw)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val orbStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
    private val capsulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val capsuleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; textAlign = Paint.Align.CENTER }
    private val faceEyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val faceMouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
    private val eyelidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thinkingOrbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
    private val checkmarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }

    // Pre-allocated for sheen gradient (avoids allocation in drawCalmBubble/drawGlassRim)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val orbRect = RectF()
    private val capsuleRect = RectF()
    private val barRect = RectF()
    private val eyeRect = RectF()
    private val mouthPath = Path()
    private val eyelidPath = Path()
    private val thinkingOrbitPath = Path()
    private val checkmarkPath = Path()

    // V-Logo bar positions (normalized 0..1)
    private val vBarData = arrayOf(
        VBarData(0.1405f, 0.19f, 0.115f, 0.42f),   // Bar 0 - highest
        VBarData(0.3075f, 0.295f, 0.115f, 0.42f),  // Bar 1 - middle-high
        VBarData(0.4745f, 0.40f, 0.115f, 0.42f),   // Bar 2 - lowest (center)
        VBarData(0.6415f, 0.295f, 0.115f, 0.42f),  // Bar 3 - middle-high
        VBarData(0.8085f, 0.19f, 0.115f, 0.42f)    // Bar 4 - highest
    )

    // Voice bar positions in capsule (normalized)
    private val voiceBarCenters = floatArrayOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)

    // Animation state
    private var morphProgress: Float = 0f // 0 = bubble, 1 = expanded
    private var smoothedAmplitude: Float = 0f
    private var animationTime: Float = 0f
    private var blinkTimer: Float = 0f
    private var nextBlinkAt: Float = 3.5f
    private var blinkProgress: Float = 0f
    private var blinkState = 0 // 0=open, 1=closing, 2=opening
    private var angryTriggered = false
    private var doneFlashProgress: Float = 0f
    private var doneFlashStartTime: Long = 0
    private var checkmarkDrawProgress: Float = 0f

    // Undo/Redo pill
    private var undoRedoVisible = false
    private var undoRedoStartTime = 0L
    private var isRedoMode = false

    // Dependencies
    private var prefsStore: PrefsStore? = null
    private var onStateChange: ((AvatarState) -> Unit)? = null
    private var onDragComplete: ((Float, Float) -> Unit)? = null
    private var onTapStartRecording: (() -> Unit)? = null
    private var onTickPressed: (() -> Unit)? = null
    private var onCancelPressed: (() -> Unit)? = null
    private var onRetryPressed: (() -> Unit)? = null

    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val handler = Handler(Looper.getMainLooper())

    init {
        setWillNotDraw(false)
        // Start choreographer
        Choreographer.getInstance().postFrameCallback(choreographerCallback)
    }

    fun initialize(
        positioner: AvatarPositioner,
        prefsStore: PrefsStore,
        onStateChange: (AvatarState) -> Unit,
        onDragComplete: (Float, Float) -> Unit,
        onTapStartRecording: () -> Unit,
        onTickPressed: () -> Unit,
        onCancelPressed: () -> Unit,
        onRetryPressed: () -> Unit
    ) {
        this.positioner = positioner
        this.prefsStore = prefsStore
        this.onStateChange = onStateChange
        this.onDragComplete = onDragComplete
        this.onTapStartRecording = onTapStartRecording
        this.onTickPressed = onTickPressed
        this.onCancelPressed = onCancelPressed
        this.onRetryPressed = onRetryPressed
    }

    fun setAmplitude(amplitude: Float) {
        smoothedAmplitude = ema(amplitude, smoothedAmplitude)
    }

    fun setState(newState: AvatarState) {
        val oldMode = avatarState.mode
        avatarState = newState
        updateSpringTarget()
        onStateChange?.invoke(newState)

        // Handle transitions
        when (newState.mode) {
            AvatarMode.DONE -> {
                doneFlashStartTime = System.currentTimeMillis()
                doneFlashProgress = 1f
                checkmarkDrawProgress = 0f
            }
            AvatarMode.RELAX -> {
                angryTriggered = false
                resetBlink()
            }
            AvatarMode.CALM_BUBBLE -> {
                morphProgress = 0f
                spring.reset(0f)
            }
            AvatarMode.ANGRY, AvatarMode.THINKING, AvatarMode.ERROR_RETRY -> {
                // No special transition handling needed
            }
            AvatarMode.HIDDEN -> Unit
        }
    }

    fun showUndoRedo(isRedo: Boolean) {
        undoRedoVisible = true
        isRedoMode = isRedo
        undoRedoStartTime = System.currentTimeMillis()
    }

    fun hideUndoRedo() {
        undoRedoVisible = false
    }

    private fun updateSpringTarget() {
        val target = when (avatarState.mode) {
            AvatarMode.CALM_BUBBLE -> 0f
            else -> 1f
        }
        spring.setTarget(target)
    }

    private fun updateAnimation(dt: Float) {
        animationTime += dt
        morphProgress = spring.step(dt)

        // Update blink timer
        if (avatarState.mode == AvatarMode.RELAX) {
            blinkTimer += dt
            if (blinkTimer >= nextBlinkAt) {
                startBlink()
            }
            updateBlink(dt)
        }

        // Done flash animation (250ms)
        if (avatarState.mode == AvatarMode.DONE) {
            val elapsed = System.currentTimeMillis() - doneFlashStartTime
            if (elapsed < 250) {
                doneFlashProgress = 1f - elapsed / 250f
                checkmarkDrawProgress = min(elapsed / 150f, 1f)
            } else {
                doneFlashProgress = 0f
                // Auto-transition back to CALM_BUBBLE after flash
                setState(avatarState.copy(mode = AvatarMode.CALM_BUBBLE))
            }
        }

        // Undo/Redo pill fade out after 4s
        if (undoRedoVisible && System.currentTimeMillis() - undoRedoStartTime > 4000) {
            undoRedoVisible = false
        }

        invalidate()
    }

    private fun resetBlink() {
        blinkTimer = 0f
        nextBlinkAt = (3f + Math.random() * 2f).toFloat() // 3-5s
        blinkState = 0
        blinkProgress = 0f
    }

    private fun startBlink() {
        blinkState = 1
        blinkProgress = 0f
    }

    private fun updateBlink(dt: Float) {
        when (blinkState) {
            1 -> { // closing
                blinkProgress += dt / 0.08f
                if (blinkProgress >= 1f) {
                    blinkProgress = 1f
                    blinkState = 2
                }
            }
            2 -> { // opening
                blinkProgress -= dt / 0.08f
                if (blinkProgress <= 0f) {
                    blinkProgress = 0f
                    blinkState = 0
                    resetBlink()
                }
            }
        }
    }

    private fun getBlinkScale(): Float {
        return when (blinkState) {
            1 -> 1f - 0.92f * blinkProgress
            2 -> 0.08f + 0.92f * blinkProgress
            else -> 1f
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        when (avatarState.mode) {
            AvatarMode.HIDDEN -> return
            AvatarMode.CALM_BUBBLE -> drawCalmBubble(canvas)
            AvatarMode.RELAX, AvatarMode.ANGRY -> drawRecordingAvatar(canvas)
            AvatarMode.THINKING -> drawThinkingAvatar(canvas)
            AvatarMode.DONE -> drawDoneFlash(canvas)
            AvatarMode.ERROR_RETRY -> drawErrorRetry(canvas)
        }

        // Draw Undo/Redo pill if visible
        if (undoRedoVisible && avatarState.mode == AvatarMode.CALM_BUBBLE) {
            drawUndoRedoPill(canvas)
        }
    }

    private fun drawCalmBubble(canvas: Canvas) {
        currentPosition?.let { pos ->
            val bubbleRect = positioner!!.getIdleRect(pos)
            val cx = bubbleRect.centerX()
            val cy = bubbleRect.centerY()
            val r = bubbleRect.width() / 2f

            // Breathing scale
            val breathScale = 1f + 0.03f * sin(2 * PI * animationTime / 3.2f)

            // Orb background (frosted obsidian)
            orbPaint.color = 0xEE080808.toInt()
            canvas.drawCircle(cx, cy, r * breathScale, orbPaint)

            // Glass rim - outer specular hairline
            val rimAlpha = (0.36f + 0.08f * sin(2 * PI * animationTime / 4f)).toInt()
            orbStrokePaint.color = (0xFF000000 | (rimAlpha shl 24) | 0xFFFFFF).toInt()
            orbStrokePaint.strokeWidth = 1f
            canvas.drawCircle(cx, cy, r * breathScale, orbStrokePaint)

            // Inner top sheen (reusing pre-allocated sheenPaint)
            sheenPaint.shader = LinearGradient(
                cx, cy - r * breathScale,
                cx, cy - r * breathScale * 0.65f,
                intArrayOf(0x1AFFFFFF, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy - r * breathScale * 0.35f, r * breathScale * 0.35f, sheenPaint)

            // Draw V-Logo bars (breathing)
            drawVLogoBars(canvas, cx, cy, r * breathScale, 1f)
        }
    }

    private fun drawRecordingAvatar(canvas: Canvas) {
        currentPosition?.let { pos ->
            val expandedRect = positioner!!.getExpandedRect(pos)
            val capsuleRect = positioner!!.getCapsuleRect(pos)
            val orbCx = expandedRect.centerX()
            val orbCy = expandedRect.top + positioner!!.expandedOrbDiameterPx / 2f
            val orbR = positioner!!.expandedRadiusPx.toFloat()

            // Interpolate bar positions from V-logo to voice bars
            drawMorphingBars(canvas, orbCx, orbCy, orbR, capsuleRect)

            // Orb background (frosted obsidian with blur)
            orbPaint.color = 0xD9080808.toInt()
            canvas.drawCircle(orbCx, orbCy, orbR, orbPaint)

            // Glass rim with specular gradient
            drawGlassRim(canvas, orbCx, orbCy, orbR)

            // Face
            drawFace(canvas, orbCx, orbCy, orbR)

            // Capsule with buttons and voice bars
            drawCapsule(canvas, capsuleRect)
        }
    }

    private fun drawThinkingAvatar(canvas: Canvas) {
        currentPosition?.let { pos ->
            val expandedRect = positioner!!.getExpandedRect(pos)
            val capsuleRect = positioner!!.getCapsuleRect(pos)
            val orbCx = expandedRect.centerX()
            val orbCy = expandedRect.top + positioner!!.expandedOrbDiameterPx / 2f
            val orbR = positioner!!.expandedRadiusPx.toFloat()

            // Bars morph to thinking state (subtle pulse)
            drawMorphingBars(canvas, orbCx, orbCy, orbR, capsuleRect)

            // Orb
            orbPaint.color = 0xD9080808.toInt()
            canvas.drawCircle(orbCx, orbCy, orbR, orbPaint)

            // Glass rim
            drawGlassRim(canvas, orbCx, orbCy, orbR)

            // Thinking orbit arc
            drawThinkingOrbit(canvas, orbCx, orbCy, orbR)

            // Face (thinking)
            drawFace(canvas, orbCx, orbCy, orbR)

            // Capsule
            drawCapsule(canvas, capsuleRect)
        }
    }

    private fun drawDoneFlash(canvas: Canvas) {
        currentPosition?.let { pos ->
            val expandedRect = positioner!!.getExpandedRect(pos)
            val orbCx = expandedRect.centerX()
            val orbCy = expandedRect.top + positioner!!.expandedOrbDiameterPx / 2f
            val orbR = positioner!!.expandedRadiusPx.toFloat()

            // Scale pop: 1.0 -> 1.09 -> 1.0
            val scale = 1f + 0.09f * (1f - abs(1f - 2f * doneFlashProgress))
            val scaledR = orbR * scale

            // Orb
            orbPaint.color = 0xD9080808.toInt()
            canvas.drawCircle(orbCx, orbCy, scaledR, orbPaint)

            // Glass rim
            drawGlassRim(canvas, orbCx, orbCy, scaledR)

            // Checkmark draw-in
            if (checkmarkDrawProgress > 0) {
                drawCheckmark(canvas, orbCx, orbCy, scaledR, checkmarkDrawProgress)
            }

            // Face (happy)
            drawFace(canvas, orbCx, orbCy, scaledR)
        }
    }

    private fun drawErrorRetry(canvas: Canvas) {
        currentPosition?.let { pos ->
            val expandedRect = positioner!!.getExpandedRect(pos)
            val capsuleRect = positioner!!.getCapsuleRect(pos)
            val orbCx = expandedRect.centerX()
            val orbCy = expandedRect.top + positioner!!.expandedOrbDiameterPx / 2f
            val orbR = positioner!!.expandedRadiusPx.toFloat()

            // Orb
            orbPaint.color = 0xD9080808.toInt()
            canvas.drawCircle(orbCx, orbCy, orbR, orbPaint)

            // Glass rim (pulsing)
            drawGlassRim(canvas, orbCx, orbCy, orbR)

            // Face (neutral)
            drawFace(canvas, orbCx, orbCy, orbR)

            // Capsule with Retry button
            drawErrorCapsule(canvas, capsuleRect)
        }
    }

    private fun drawVLogoBars(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        barPaint.color = (0xFF000000 | ((255 * alpha).toInt() shl 24) | 0xFFFFFF).toInt()
        val barWidth = r * 2 * 0.115f
        val barHeight = r * 2 * 0.42f
        val cornerRadius = barWidth / 2f

        for (data in vBarData) {
            val barCx = cx + (data.x - 0.5f) * r * 2
            val barCy = cy + (data.y - 0.5f) * r * 2
            barRect.set(
                barCx - barWidth / 2f,
                barCy - barHeight / 2f,
                barCx + barWidth / 2f,
                barCy + barHeight / 2f
            )
            canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, barPaint)
        }
    }

    private fun drawMorphingBars(canvas: Canvas, orbCx: Float, orbCy: Float, orbR: Float, capsuleRect: RectF) {
        // Interpolate each bar from V-logo position to voice bar position
        val p = morphProgress.coerceIn(0f, 1f)

        barPaint.color = 0xFFFFFFFF.toInt()

        for (i in 0..4) {
            val vData = vBarData[i]
            val voiceCx = capsuleRect.centerX() + (voiceBarCenters[i] - 0.5f) * capsuleRect.width()
            val voiceCy = capsuleRect.centerY()
            val voiceWidth = capsuleRect.width() * 0.08f
            val voiceHeight = capsuleRect.height() * 0.6f
            val voiceCorner = voiceWidth / 2f

            // V-logo position (relative to orb)
            val vBarCx = orbCx + (vData.x - 0.5f) * orbR * 2
            val vBarCy = orbCy + (vData.y - 0.5f) * orbR * 2
            val vBarWidth = orbR * 2 * vData.w
            val vBarHeight = orbR * 2 * vData.h
            val vBarCorner = vBarWidth / 2f

            // Interpolate
            val cx = lerp(vBarCx, voiceCx, p)
            val cy = lerp(vBarCy, voiceCy, p)
            val w = lerp(vBarWidth, voiceWidth, p)
            val h = lerp(vBarHeight, voiceHeight, p)
            val corner = lerp(vBarCorner, voiceCorner, p)

            // Apply voice amplitude modulation for recording modes
            var finalH = h
            if (avatarState.mode == AvatarMode.RELAX || avatarState.mode == AvatarMode.ANGRY) {
                val weight = gaussianWeight(i)
                finalH = h * (0.2f + 0.8f * clamp(smoothedAmplitude * weight * (0.85f + 0.15f * sin(6.5f * animationTime + 1.15f * i)), 0f, 1f))
            }

            barRect.set(cx - w / 2f, cy - finalH / 2f, cx + w / 2f, cy + finalH / 2f)
            canvas.drawRoundRect(barRect, corner, corner, barPaint)
        }
    }

    private fun drawGlassRim(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        // Outer specular hairline: vertical gradient #66FFFFFF top -> #14FFFFFF middle -> #33FFFFFF bottom
        val rimRect = RectF(cx - r, cy - r, cx + r, cy + r)
        val sweepGradient = SweepGradient(cx, cy, intArrayOf(
            0x66FFFFFF.toInt(), // top
            0x14FFFFFF.toInt(), // right
            0x33FFFFFF.toInt(), // bottom
            0x14FFFFFF.toInt(), // left
            0x66FFFFFF.toInt()  // top
        ), floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f))
        orbStrokePaint.shader = sweepGradient
        orbStrokePaint.strokeWidth = 1f
        canvas.drawCircle(cx, cy, r, orbStrokePaint)

        // Inner top sheen (reusing pre-allocated sheenPaint)
        sheenPaint.shader = LinearGradient(
            cx, cy - r,
            cx, cy - r * 0.65f,
            intArrayOf(0x1AFFFFFF, 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        sheenPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy - r * 0.35f, r * 0.35f, sheenPaint)
    }

    private fun drawFace(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val eyeW = r * 0.19f
        val eyeH = r * 0.34f
        val eyeCorner = eyeW / 2f
        val blinkScale = getBlinkScale()
        val finalEyeH = eyeH * blinkScale

        // Eye positions
        val leftEyeCx = cx - r * 0.30f
        val rightEyeCx = cx + r * 0.30f
        val eyeCy = cy - r * 0.06f

        // Angry mode: micro-shake
        val shakeX = if (avatarState.mode == AvatarMode.ANGRY) {
            val m = avatarState.recordingElapsedSec.coerceIn(20f, 45f)
            val s = smoothstep((m - 20f) / 25f)
            1.2f * s * sin(2 * PI * 12f * animationTime)
        } else 0f

        // Thinking mode: eye orbit
        val (eyeOffsetX, eyeOffsetY) = if (avatarState.mode == AvatarMode.THINKING) {
            r * 0.10f * cos(3.2f * animationTime) to (-r * 0.10f + r * 0.05f * sin(3.2f * animationTime))
        } else 0f to 0f

        // Voice-reactive bounce (RELAX mode)
        val voiceLift = if (avatarState.mode == AvatarMode.RELAX) -smoothedAmplitude * 2.2f * (resources.displayMetrics.density) else 0f
        val voiceRadiusPulse = if (avatarState.mode == AvatarMode.RELAX) smoothedAmplitude * 2.0f * (resources.displayMetrics.density) else 0f

        faceEyePaint.color = 0xFFFFFFFF.toInt()

        // Left eye
        eyeRect.set(
            leftEyeCx - eyeW / 2f + shakeX + eyeOffsetX,
            eyeCy - finalEyeH / 2f + voiceLift + eyeOffsetY,
            leftEyeCx + eyeW / 2f + shakeX + eyeOffsetX,
            eyeCy + finalEyeH / 2f + voiceLift + eyeOffsetY
        )
        canvas.drawRoundRect(eyeRect, eyeCorner, eyeCorner, faceEyePaint)

        // Right eye
        eyeRect.set(
            rightEyeCx - eyeW / 2f - shakeX + eyeOffsetX,
            eyeCy - finalEyeH / 2f + voiceLift + eyeOffsetY,
            rightEyeCx + eyeW / 2f - shakeX + eyeOffsetX,
            eyeCy + finalEyeH / 2f + voiceLift + eyeOffsetY
        )
        canvas.drawRoundRect(eyeRect, eyeCorner, eyeCorner, faceEyePaint)

        // Angry eyelids
        if (avatarState.mode == AvatarMode.ANGRY) {
            val m = avatarState.recordingElapsedSec.coerceIn(20f, 45f)
            val s = smoothstep((m - 20f) / 25f)
            val lidDescent = r * 0.19f * s
            val lidAngle = 18f * s * (PI / 180f)

            eyelidPaint.color = 0xD9080808.toInt()

            // Left eyelid (slopes down-right, so angle is -18°)
            eyelidPath.reset()
            eyelidPath.moveTo(leftEyeCx - eyeW / 2f, eyeCy - eyeH / 2f)
            eyelidPath.lineTo(leftEyeCx + eyeW / 2f, eyeCy - eyeH / 2f)
            eyelidPath.lineTo(leftEyeCx + eyeW / 2f, eyeCy - eyeH / 2f + lidDescent)
            eyelidPath.lineTo(leftEyeCx - eyeW / 2f, eyeCy - eyeH / 2f + lidDescent * 0.5f)
            eyelidPath.close()
            canvas.drawPath(eyelidPath, eyelidPaint)

            // Right eyelid (slopes down-left, so angle is +18°)
            eyelidPath.reset()
            eyelidPath.moveTo(rightEyeCx - eyeW / 2f, eyeCy - eyeH / 2f + lidDescent * 0.5f)
            eyelidPath.lineTo(rightEyeCx + eyeW / 2f, eyeCy - eyeH / 2f + lidDescent)
            eyelidPath.lineTo(rightEyeCx + eyeW / 2f, eyeCy - eyeH / 2f)
            eyelidPath.lineTo(rightEyeCx - eyeW / 2f, eyeCy - eyeH / 2f)
            eyelidPath.close()
            canvas.drawPath(eyelidPath, eyelidPaint)
        }

        // Mouth
        faceMouthPaint.color = 0xFFFFFFFF.toInt()
        mouthPath.reset()

        val mouthControlY = when (avatarState.mode) {
            AvatarMode.RELAX -> cy + r * 0.34f
            AvatarMode.ANGRY -> {
                val m = avatarState.recordingElapsedSec.coerceIn(20f, 45f)
                val s = smoothstep((m - 20f) / 25f)
                cy + r * (0.34f - 0.17f * s)
            }
            AvatarMode.THINKING -> cy + r * 0.28f
            AvatarMode.DONE -> cy + r * 0.38f
            else -> cy + r * 0.24f
        }

        val mouthStartX = cx - r * 0.14f
        val mouthEndX = cx + r * 0.14f

        if (avatarState.mode == AvatarMode.THINKING) {
            // Tiny neutral pill/dash
            val dashW = r * 0.07f
            mouthPath.addRoundRect(
                RectF(cx - dashW / 2f, mouthControlY - 1.5f, cx + dashW / 2f, mouthControlY + 1.5f),
                1.5f, 1.5f, Path.Direction.CW
            )
        } else {
            mouthPath.moveTo(mouthStartX, mouthControlY)
            mouthPath.quadTo(cx, mouthControlY + r * 0.12f, mouthEndX, mouthControlY)
        }

        canvas.drawPath(mouthPath, faceMouthPaint)
    }

    private fun drawThinkingOrbit(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val orbitR = r + 6f
        val sweepAngle = 75f + 35f * sin(3f * animationTime)
        val rotation = (animationTime * 240f) % 360f // 240 deg/s
        val speedBoost = if (avatarState.isFallbackActive || animationTime > 3f) 1.6f else 1f

        thinkingOrbitPaint.color = 0xFFFFFFFF.toInt()
        thinkingOrbitPaint.strokeWidth = 2.5f
        thinkingOrbitPath.reset()
        thinkingOrbitPath.addArc(
            RectF(cx - orbitR, cy - orbitR, cx + orbitR, cy + orbitR),
            rotation,
            sweepAngle * speedBoost
        )
        canvas.drawPath(thinkingOrbitPath, thinkingOrbitPaint)
    }

    private fun drawCapsule(canvas: Canvas, capsuleRect: RectF) {
        // Frosted capsule background
        capsulePaint.color = 0xEE080808.toInt()
        val capsuleRadius = capsuleRect.height() / 2f
        canvas.drawRoundRect(capsuleRect, capsuleRadius, capsuleRadius, capsulePaint)

        // Capsule border
        capsuleStrokePaint.color = 0x33FFFFFF.toInt()
        capsuleStrokePaint.strokeWidth = 1f
        canvas.drawRoundRect(capsuleRect, capsuleRadius, capsuleRadius, capsuleStrokePaint)

        // Cancel button (left)
        val cancelRect = RectF(
            capsuleRect.left,
            capsuleRect.top,
            capsuleRect.left + capsuleRect.height(),
            capsuleRect.bottom
        )
        drawIconButton(canvas, cancelRect, IconType.CANCEL)

        // Voice bars (center) - already drawn in drawMorphingBars

        // Done button (right)
        val doneRect = RectF(
            capsuleRect.right - capsuleRect.height(),
            capsuleRect.top,
            capsuleRect.right,
            capsuleRect.bottom
        )
        drawIconButton(canvas, doneRect, IconType.DONE)
    }

    private fun drawErrorCapsule(canvas: Canvas, capsuleRect: RectF) {
        capsulePaint.color = 0xEE080808.toInt()
        val capsuleRadius = capsuleRect.height() / 2f
        canvas.drawRoundRect(capsuleRect, capsuleRadius, capsuleRadius, capsulePaint)

        capsuleStrokePaint.color = 0x33FFFFFF.toInt()
        canvas.drawRoundRect(capsuleRect, capsuleRadius, capsuleRadius, capsuleStrokePaint)

        // Retry button (centered)
        val retrySize = capsuleRect.height() * 0.8f
        val retryRect = RectF(
            capsuleRect.centerX() - retrySize / 2f,
            capsuleRect.centerY() - retrySize / 2f,
            capsuleRect.centerX() + retrySize / 2f,
            capsuleRect.centerY() + retrySize / 2f
        )
        drawIconButton(canvas, retryRect, IconType.RETRY)
    }

    private enum class IconType { CANCEL, DONE, RETRY }

    private fun drawIconButton(canvas: Canvas, rect: RectF, type: IconType) {
        iconPaint.color = 0xFFFFFFFF.toInt()
        val cx = rect.centerX()
        val cy = rect.centerY()
        val size = min(rect.width(), rect.height()) * 0.45f

        when (type) {
            IconType.CANCEL -> {
                // ✕
                val half = size / 2f
                canvas.drawLine(cx - half, cy - half, cx + half, cy + half, iconPaint)
                canvas.drawLine(cx + half, cy - half, cx - half, cy + half, iconPaint)
            }
            IconType.DONE -> {
                // ✓
                checkmarkPath.reset()
                checkmarkPath.moveTo(cx - size * 0.3f, cy)
                checkmarkPath.lineTo(cx - size * 0.05f, cy + size * 0.3f)
                checkmarkPath.lineTo(cx + size * 0.35f, cy - size * 0.25f)
                canvas.drawPath(checkmarkPath, iconPaint)
            }
            IconType.RETRY -> {
                // ↻
                val arcRect = RectF(cx - size, cy - size, cx + size, cy + size)
                canvas.drawArc(arcRect, -90f, 270f, false, iconPaint)
                // Arrow head
                val arrowX = cx + size * cos(180f * PI / 180f)
                val arrowY = cy + size * sin(180f * PI / 180f)
                val arrowSize = size * 0.3f
                canvas.drawLine(arrowX, arrowY, arrowX + arrowSize * cos(135f * PI / 180f), arrowY + arrowSize * sin(135f * PI / 180f), iconPaint)
                canvas.drawLine(arrowX, arrowY, arrowX + arrowSize * cos(225f * PI / 180f), arrowY + arrowSize * sin(225f * PI / 180f), iconPaint)
            }
        }
    }

    private fun drawCheckmark(canvas: Canvas, cx: Float, cy: Float, r: Float, progress: Float) {
        checkmarkPaint.color = 0xFFFFFFFF.toInt()
        checkmarkPaint.strokeWidth = max(3f, r * 0.08f)
        checkmarkPath.reset()
        val size = r * 0.5f
        val startX = cx - size * 0.3f
        val midX = cx - size * 0.05f
        val endX = cx + size * 0.35f
        val startY = cy
        val midY = cy + size * 0.3f
        val endY = cy - size * 0.25f

        if (progress < 0.5f) {
            // First segment
            val p = progress * 2f
            checkmarkPath.moveTo(startX, startY)
            checkmarkPath.lineTo(lerp(startX, midX, p), lerp(startY, midY, p))
        } else {
            // Full first segment + second segment
            checkmarkPath.moveTo(startX, startY)
            checkmarkPath.lineTo(midX, midY)
            val p = (progress - 0.5f) * 2f
            checkmarkPath.lineTo(lerp(midX, endX, p), lerp(midY, endY, p))
        }
        canvas.drawPath(checkmarkPath, checkmarkPaint)
    }

    private fun drawUndoRedoPill(canvas: Canvas) {
        currentPosition?.let { pos ->
            val bubbleRect = positioner!!.getIdleRect(pos)
            val pillWidth = 64f * resources.displayMetrics.density
            val pillHeight = 28f * resources.displayMetrics.density
            val pillX = bubbleRect.right + 8f * resources.displayMetrics.density
            val pillY = bubbleRect.centerY() - pillHeight / 2f

            val alpha = max(0f, 1f - (System.currentTimeMillis() - undoRedoStartTime) / 4000f)
            val fadeAlpha = (255 * alpha * alpha).toInt()

            // Pill background
            capsulePaint.color = (0xEE080808.toInt() & 0x00FFFFFF) | (fadeAlpha shl 24)
            val pillRadius = pillHeight / 2f
            capsuleRect.set(pillX, pillY, pillX + pillWidth, pillY + pillHeight)
            canvas.drawRoundRect(capsuleRect, pillRadius, pillRadius, capsulePaint)

            // Border
            capsuleStrokePaint.color = (0x33FFFFFF.toInt() & 0x00FFFFFF) | (fadeAlpha shl 24)
            canvas.drawRoundRect(capsuleRect, pillRadius, pillRadius, capsuleStrokePaint)

            // Icon
            iconPaint.color = (0xFFFFFFFF.toInt() & 0x00FFFFFF) | (fadeAlpha shl 24)
            val cx = capsuleRect.centerX()
            val cy = capsuleRect.centerY()
            val size = pillHeight * 0.4f

            if (isRedoMode) {
                // ↪ (Redo)
                canvas.drawLine(cx - size * 0.2f, cy - size * 0.3f, cx + size * 0.2f, cy, iconPaint)
                canvas.drawLine(cx + size * 0.2f, cy, cx - size * 0.2f, cy + size * 0.3f, iconPaint)
                // Arrow head
                canvas.drawLine(cx + size * 0.2f, cy, cx + size * 0.05f, cy - size * 0.15f, iconPaint)
                canvas.drawLine(cx + size * 0.2f, cy, cx + size * 0.05f, cy + size * 0.15f, iconPaint)
            } else {
                // ↩ (Undo)
                canvas.drawLine(cx + size * 0.2f, cy - size * 0.3f, cx - size * 0.2f, cy, iconPaint)
                canvas.drawLine(cx - size * 0.2f, cy, cx + size * 0.2f, cy + size * 0.3f, iconPaint)
                // Arrow head
                canvas.drawLine(cx - size * 0.2f, cy, cx - size * 0.05f, cy - size * 0.15f, iconPaint)
                canvas.drawLine(cx - size * 0.2f, cy, cx - size * 0.05f, cy + size * 0.15f, iconPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.rawX
                touchStartY = event.rawY
                dragStartX = event.rawX
                dragStartY = event.rawY
                lastTapTime = System.currentTimeMillis()
                isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - dragStartX
                val dy = event.rawY - dragStartY
                val distance = sqrt(dx * dx + dy * dy).toFloat()

                if (!isDragging && distance > ViewConfiguration.getScaledTouchSlop()) {
                    isDragging = true
                }

                if (isDragging && avatarState.mode == AvatarMode.CALM_BUBBLE) {
                    // Update position in real-time
                    onDragComplete?.invoke(event.rawX, event.rawY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.rawX - touchStartX
                val dy = event.rawY - touchStartY
                val distance = sqrt(dx * dx + dy * dy).toFloat()
                val now = System.currentTimeMillis()

                if (isDragging) {
                    // Magnetic edge snap
                    onDragComplete?.invoke(event.rawX, event.rawY)
                    isDragging = false
                } else if (distance < ViewConfiguration.getScaledTouchSlop() && now - lastTapTime < 300) {
                    // Double tap
                    if (now - lastTapTime < 260) {
                        // Double tap - restore last transcript
                        // Handled by controller
                    } else {
                        // Single tap - start recording
                        onTapStartRecording?.invoke()
                    }
                } else if (distance < ViewConfiguration.getScaledTouchSlop()) {
                    // Single tap (first tap)
                    lastTapTime = now
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun onCapsuleTouch(event: MotionEvent): Boolean {
        currentPosition?.let { pos ->
            val capsuleRect = positioner!!.getCapsuleRect(pos)
            val x = event.x
            val y = event.y

            if (!capsuleRect.contains(x, y)) return false

            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> {
                    val capsuleHeight = capsuleRect.height()
                    val cancelRect = RectF(capsuleRect.left, capsuleRect.top, capsuleRect.left + capsuleHeight, capsuleRect.bottom)
                    val doneRect = RectF(capsuleRect.right - capsuleHeight, capsuleRect.top, capsuleRect.right, capsuleRect.bottom)

                    if (cancelRect.contains(x, y)) {
                        onCancelPressed?.invoke()
                    } else if (doneRect.contains(x, y)) {
                        onTickPressed?.invoke()
                    } else if (avatarState.mode == AvatarMode.ERROR_RETRY) {
                        val retrySize = capsuleHeight * 0.8f
                        val retryRect = RectF(
                            capsuleRect.centerX() - retrySize / 2f,
                            capsuleRect.centerY() - retrySize / 2f,
                            capsuleRect.centerX() + retrySize / 2f,
                            capsuleRect.centerY() + retrySize / 2f
                        )
                        if (retryRect.contains(x, y)) {
                            onRetryPressed?.invoke()
                        }
                    }
                }
            }
        }
        return true
    }

    fun updatePosition(result: AvatarPositioner.PositionResult) {
        currentPosition = result
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(choreographerCallback)
        scope.cancel()
        super.onDetachedFromWindow()
    }

    private data class VBarData(val x: Float, val y: Float, val w: Float, val h: Float)
}