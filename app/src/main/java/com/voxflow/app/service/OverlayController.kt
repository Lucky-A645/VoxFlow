package com.voxflow.app.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.voxflow.app.VoxFlowApp
import com.voxflow.app.audio.AudioCaptureEngine
import com.voxflow.app.audio.SilenceTrimmer
import com.voxflow.app.audio.WavWriter
import com.voxflow.app.core.*
import com.voxflow.app.network.GroqClient
import com.voxflow.app.network.TextCleanupService
import com.voxflow.app.overlay.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

class OverlayController(
    private val context: Context,
    private val prefsStore: PrefsStore,
    private val pendingAudioStore: PendingAudioStore
) {

    private val app = context as VoxFlowApp
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView: VoxFlowAvatarView
    private var windowLayoutParams: WindowManager.LayoutParams? = null
    private var isOverlayAttached = false
    private var currentField: FocusedField? = null
    private var audioCaptureEngine: AudioCaptureEngine? = null
    private var groqClient = GroqClient()
    private var textCleanupService = TextCleanupService(groqClient)
    private var historyDb = HistoryDb(context)
    private var hapticsHelper = HapticsHelper(context)
    private val silenceTrimmer = SilenceTrimmer()
    private val wavWriter = WavWriter()
    private var keystoreVault = KeystoreVault(context)
    private var appToneRouter = AppToneRouter(prefsStore)
    private var positioner: AvatarPositioner? = null
    private var voiceCaptureService: VoiceCaptureService? = null
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private var avatarState = AvatarState()
        set(value) {
            field = value
            overlayView.setState(value)
        }

    private var isRecording = false
    private var recordingStartTime = 0L
    private var lastTranscribedText: String? = null
    private var currentPendingAudio: PendingAudio? = null

    init {
        overlayView = VoxFlowAvatarView(context).apply {
            setWillNotDraw(false)
            visibility = View.GONE
        }
        setupPositioner()
    }

    private fun setupPositioner() {
        val metrics = windowManager.currentWindowMetrics
        val insets = metrics.windowInsets
        val statusBarHeight = insets.getInsets(WindowInsets.Type.statusBars()).top
        val navBarHeight = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        val screenWidth = metrics.bounds.width()
        val screenHeight = metrics.bounds.height()

        positioner = AvatarPositioner(app, screenWidth, screenHeight, statusBarHeight, navBarHeight)
        overlayView.initialize(
            positioner = positioner!!,
            prefsStore = prefsStore,
            onStateChange = { state -> handleStateChange(state) },
            onDragComplete = { x, y -> handleDrag(x, y) },
            onTapStartRecording = { startRecording() },
            onTickPressed = { stopRecordingAndProcess() },
            onCancelPressed = { cancelRecording() },
            onRetryPressed = { retryLastPending() }
        )
    }

    fun showOverlay(field: FocusedField) {
        currentField = field
        val expandDownward = shouldExpandDownward(field)
        val savedEdge = prefsStore.savedBubbleEdge
        val savedYRatio = prefsStore.savedBubbleYRatio

        val positionResult = positioner?.computePositions(
            fieldRect = field.bounds,
            savedEdge = savedEdge,
            savedYRatio = savedYRatio,
            expandDownward = expandDownward
        ) ?: return

        overlayView.updatePosition(positionResult)

        if (!isOverlayAttached) {
            attachOverlay(positionResult)
        }

        overlayView.visibility = View.VISIBLE
        avatarState = avatarState.copy(mode = AvatarMode.CALM_BUBBLE, expandDownward = expandDownward)
    }

    private fun shouldExpandDownward(field: FocusedField): Boolean {
        val positionResult = positioner?.computePositions(
            fieldRect = field.bounds,
            savedEdge = prefsStore.savedBubbleEdge,
            savedYRatio = prefsStore.savedBubbleYRatio,
            expandDownward = false
        ) ?: return false

        // If expanded position would go above safe zone, flip downward
        val expandedRect = positioner!!.getExpandedRect(positionResult)
        val safeTop = positioner!!.statusBarHeight
        return expandedRect.top < safeTop + 8
    }

    private fun attachOverlay(position: AvatarPositioner.PositionResult) {
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context is AccessibilityService &&
            Settings.canDrawOverlays(context)) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val idleSize = positioner!!.getIdleWindowSize()
        windowLayoutParams = WindowManager.LayoutParams(
            idleSize[0],
            idleSize[1],
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_BLUR_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = position.bubbleX - positioner!!.idleRadiusPx
            y = position.bubbleY - positioner!!.idleRadiusPx
            blurBehindRadius = 28
        }

        windowManager.addView(overlayView, windowLayoutParams)
        isOverlayAttached = true
    }

    private fun expandWindow() {
        val expandedSize = positioner!!.getExpandedWindowSize(avatarState.expandDownward)
        windowLayoutParams?.width = expandedSize[0]
        windowLayoutParams?.height = expandedSize[1]
        windowLayoutParams?.let { windowManager.updateViewLayout(overlayView, it) }
    }

    private fun shrinkWindow() {
        val idleSize = positioner!!.getIdleWindowSize()
        windowLayoutParams?.width = idleSize[0]
        windowLayoutParams?.height = idleSize[1]
        windowLayoutParams?.let { windowManager.updateViewLayout(overlayView, it) }
    }

    fun hideOverlay() {
        if (isOverlayAttached) {
            windowManager.removeView(overlayView)
            isOverlayAttached = false
        }
        currentField = null
        avatarState = avatarState.copy(mode = AvatarMode.HIDDEN)
    }

    fun onFieldFocused(field: FocusedField?) {
        if (field != null) {
            showOverlay(field)
        } else {
            hideOverlay()
        }
    }

    fun onFieldUnfocused() {
        if (!isRecording && avatarState.mode == AvatarMode.CALM_BUBBLE) {
            hideOverlay()
        }
    }

    private fun handleStateChange(state: AvatarState) {
        // Window size management
        if (state.mode == AvatarMode.CALM_BUBBLE) {
            shrinkWindow()
        } else {
            expandWindow()
        }
    }

    private fun handleDrag(x: Float, y: Float) {
        // Magnetic edge snap
        val screenWidth = positioner?.screenWidth ?: 1080
        val leftEdge = positioner?.edgeMarginPx ?: 12
        val rightEdge = screenWidth - (positioner?.idleRadiusPx ?: 24) - leftEdge
        val centerX = x.toInt()
        val distanceToLeft = abs(centerX - leftEdge)
        val distanceToRight = abs(centerX - rightEdge)

        val snapToLeft = distanceToLeft < distanceToRight
        val finalX = if (snapToLeft) leftEdge + (positioner?.idleRadiusPx ?: 24) else rightEdge - (positioner?.idleRadiusPx ?: 24)
        val finalY = y.toInt().coerceIn(positioner?.statusBarHeight ?: 0, positioner?.screenHeight ?: 1920 - (positioner?.navigationBarHeight ?: 0))

        prefsStore.savedBubbleEdge = if (snapToLeft) "LEFT" else "RIGHT"
        prefsStore.savedBubbleYRatio = (finalY - positioner?.statusBarHeight ?: 0).toFloat() / (positioner?.screenHeight ?: 1920 - (positioner?.statusBarHeight ?: 0) - (positioner?.navigationBarHeight ?: 0)).toFloat()

        windowLayoutParams?.x = finalX - (positioner?.idleRadiusPx ?: 24)
        windowLayoutParams?.y = finalY - (positioner?.idleRadiusPx ?: 24)
        windowLayoutParams?.let { windowManager.updateViewLayout(overlayView, it) }
    }

    private fun startRecording() {
        if (isRecording) return
        isRecording = true
        recordingStartTime = System.currentTimeMillis()

        // Pre-warm TLS connection
        groqClient.preWarm()

        // Start foreground service for microphone
        val intent = Intent(context, VoiceCaptureService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }

        // Update avatar state
        avatarState = avatarState.copy(
            mode = AvatarMode.RELAX,
            recordingElapsedSec = 0f
        )

        // Start amplitude updates
        audioCaptureEngine = AudioCaptureEngine().apply {
            startRecording()
            scope.launch {
                amplitudeFlow.collect { amplitude ->
                    overlayView.setAmplitude(amplitude)
                }
            }
        }

        // Start recording timer
        scope.launch {
            while (isRecording) {
                val elapsed = (System.currentTimeMillis() - recordingStartTime) / 1000f
                avatarState = avatarState.copy(recordingElapsedSec = elapsed)
                if (elapsed >= 20f && !avatarState.isFallbackActive) {
                    avatarState = avatarState.copy(mode = AvatarMode.ANGRY)
                    hapticsHelper.angerThresholdBuzz()
                }
                kotlinx.coroutines.delay(100)
            }
        }

        hapticsHelper.startRecording()
    }

    private fun stopRecordingAndProcess() {
        if (!isRecording) return
        isRecording = false

        val captureResult = audioCaptureEngine?.stopAndExtract() ?: return
        audioCaptureEngine = null

        if (!captureResult.hasSpeech) {
            // Hallucination Shield: reject silent recording
            avatarState = avatarState.copy(mode = AvatarMode.CALM_BUBBLE)
            return
        }

        // Trim silence
        val trimmedPcm = silenceTrimmer.trim(captureResult.pcmShorts)

        // Write WAV
        val wavBytes = wavWriter.writeWav(trimmedPcm)

        // Save to pending store (FIFO max 10)
        currentPendingAudio = pendingAudioStore.savePending(
            wavBytes,
            currentField?.packageName ?: "",
            prefsStore.languageMode
        )

        // Update state to THINKING
        avatarState = avatarState.copy(
            mode = AvatarMode.THINKING,
            statusChipText = "Processing..."
        )

        // Transcribe and cleanup
        scope.launch(Dispatchers.IO) {
            try {
                val apiKey = keystoreVault.getApiKey()
                if (apiKey == null) {
                    avatarState = avatarState.copy(mode = AvatarMode.ERROR_RETRY, statusChipText = "No API key")
                    return@launch
                }

                val tonePrompt = appToneRouter.getTonePrompt(currentField?.packageName ?: "")
                val wavFile = currentPendingAudio!!.file

                // Transcribe with fallback
                val rawText = groqClient.transcribeWithFallback(
                    wavFile = wavFile,
                    apiKey = apiKey,
                    languageMode = prefsStore.languageMode,
                    customVocab = prefsStore.customVocab,
                    primaryModel = prefsStore.primaryModel,
                    fallbackModel = prefsStore.fallbackModel,
                    onFallbackTriggered = {
                        avatarState = avatarState.copy(isFallbackActive = true)
                    }
                )

                if (rawText.isBlank()) {
                    avatarState = avatarState.copy(mode = AvatarMode.CALM_BUBBLE)
                    return@launch
                }

                // Cleanup with fail-safe
                val cleanText = textCleanupService.cleanup(
                    rawText = rawText,
                    apiKey = apiKey,
                    systemPrompt = tonePrompt.systemPrompt,
                    cleanupModel = prefsStore.cleanupModel,
                    cleanupEnabled = prefsStore.cleanupEnabled
                )

                // Paste into field
                val pasteSuccess = currentField?.let { field ->
                    val service = context as? VoxFlowAccessibilityService
                    service?.pasteText(cleanText) { success, status ->
                        if (success) {
                            lastTranscribedText = cleanText
                            historyDb.insert(rawText, cleanText, prefsStore.primaryModel, field.packageName) {}

                            // Instant auto-burn pending audio
                            currentPendingAudio?.let { pendingAudioStore.delete(it.id) }
                            currentPendingAudio = null

                            // Show done flash
                            avatarState = avatarState.copy(mode = AvatarMode.DONE)
                            hapticsHelper.pasteDoubleTick()

                            // Show undo pill
                            overlayView.showUndoRedo(false)
                            scope.launch {
                                kotlinx.coroutines.delay(4000)
                                overlayView.hideUndoRedo()
                            }
                        } else {
                            // Clipboard fallback
                            lastTranscribedText = cleanText
                            avatarState = avatarState.copy(mode = AvatarMode.ERROR_RETRY, statusChipText = "Copied to clipboard")
                        }
                    }
                } ?: false

                if (!pasteSuccess) {
                    avatarState = avatarState.copy(mode = AvatarMode.ERROR_RETRY)
                }

            } catch (e: Exception) {
                // Network/API failure: audio stays safe
                avatarState = avatarState.copy(mode = AvatarMode.ERROR_RETRY, statusChipText = "Network error")
                hapticsHelper.errorThud()
            }
        }
    }

    private fun cancelRecording() {
        if (!isRecording) return
        isRecording = false
        audioCaptureEngine?.cancel()
        audioCaptureEngine = null

        // Stop foreground service
        val intent = Intent(context, VoiceCaptureService::class.java)
        context.stopService(intent)

        avatarState = avatarState.copy(mode = AvatarMode.CALM_BUBBLE)
        currentPendingAudio = null
    }

    private fun retryLastPending() {
        currentPendingAudio?.let { pending ->
            avatarState = avatarState.copy(mode = AvatarMode.THINKING, statusChipText = "Retrying...")
            scope.launch(Dispatchers.IO) {
                try {
                    val apiKey = keystoreVault.getApiKey() ?: return@launch
                    val tonePrompt = appToneRouter.getTonePrompt(pending.targetPackage)
                    val wavFile = pending.file

                    val rawText = groqClient.transcribeWithFallback(
                        wavFile = wavFile,
                        apiKey = apiKey,
                        languageMode = prefsStore.languageMode,
                        customVocab = prefsStore.customVocab,
                        primaryModel = prefsStore.primaryModel,
                        fallbackModel = prefsStore.fallbackModel,
                        onFallbackTriggered = { avatarState = avatarState.copy(isFallbackActive = true) }
                    )

                    if (rawText.isBlank()) return@launch

                    val cleanText = textCleanupService.cleanup(
                        rawText, apiKey, tonePrompt.systemPrompt, prefsStore.cleanupModel, prefsStore.cleanupEnabled
                    )

                    val service = context as? VoxFlowAccessibilityService
                    service?.pasteText(cleanText) { success, _ ->
                        if (success) {
                            lastTranscribedText = cleanText
                            historyDb.insert(rawText, cleanText, prefsStore.primaryModel, pending.targetPackage) {}
                            pendingAudioStore.delete(pending.id)
                            avatarState = avatarState.copy(mode = AvatarMode.DONE)
                            hapticsHelper.pasteDoubleTick()
                        }
                    }
                } catch (e: Exception) {
                    avatarState = avatarState.copy(mode = AvatarMode.ERROR_RETRY)
                }
            }
        }
    }

    fun pasteLastTranscript(): Boolean {
        return lastTranscribedText?.let { text ->
            currentField?.let { field ->
                val service = context as? VoxFlowAccessibilityService
                service?.pasteText(text) { success, _ ->
                    if (success) {
                        hapticsHelper.pasteDoubleTick()
                        avatarState = avatarState.copy(mode = AvatarMode.DONE)
                    }
                }
                true
            } ?: false
        } ?: false
    }

    fun getLastTranscribedText(): String? = lastTranscribedText

    fun retryPendingAudio(pendingAudio: PendingAudio) {
        currentPendingAudio = pendingAudio
        avatarState = avatarState.copy(mode = AvatarMode.THINKING, statusChipText = "Retrying...")
        scope.launch(Dispatchers.IO) {
            try {
                val apiKey = keystoreVault.getApiKey() ?: return@launch
                val tonePrompt = appToneRouter.getTonePrompt(pendingAudio.targetPackage)
                val wavFile = pendingAudio.file

                val rawText = groqClient.transcribeWithFallback(
                    wavFile = wavFile,
                    apiKey = apiKey,
                    languageMode = prefsStore.languageMode,
                    customVocab = prefsStore.customVocab,
                    primaryModel = prefsStore.primaryModel,
                    fallbackModel = prefsStore.fallbackModel,
                    onFallbackTriggered = { avatarState = avatarState.copy(isFallbackActive = true) }
                )

                if (rawText.isBlank()) return@launch

                val cleanText = textCleanupService.cleanup(
                    rawText, apiKey, tonePrompt.systemPrompt, prefsStore.cleanupModel, prefsStore.cleanupEnabled
                )

                val service = context as? VoxFlowAccessibilityService
                service?.pasteText(cleanText) { success, _ ->
                    if (success) {
                        lastTranscribedText = cleanText
                        historyDb.insert(rawText, cleanText, prefsStore.primaryModel, pendingAudio.targetPackage) {}
                        pendingAudioStore.delete(pendingAudio.id)
                        currentPendingAudio = null
                        avatarState = avatarState.copy(mode = AvatarMode.DONE)
                        hapticsHelper.pasteDoubleTick()
                    }
                }
            } catch (e: Exception) {
                avatarState = avatarState.copy(mode = AvatarMode.ERROR_RETRY)
            }
        }
    }

    fun cleanup() {
        groqClient.shutdown()
        historyDb.shutdown()
        if (isOverlayAttached) {
            windowManager.removeView(overlayView)
        }
    }
}