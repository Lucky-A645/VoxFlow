package com.voxflow.app.overlay

import android.graphics.Rect
import android.view.WindowInsets
import android.view.WindowMetrics
import android.window.WindowManager
import com.voxflow.app.VoxFlowApp

class AvatarPositioner(
    private val app: VoxFlowApp,
    val screenWidth: Int,
    val screenHeight: Int,
    val statusBarHeight: Int,
    val navigationBarHeight: Int
) {

    private val IDLE_RADIUS_DP = 24f
    private val IDLE_HEIGHT_DP = 48f // 2 * radius
    private val EXPANDED_RADIUS_DP = 30f
    private val EXPANDED_ORB_DIAMETER_DP = 60f
    private val CAPSULE_HEIGHT_DP = 38f
    private val CAPSULE_WIDTH_DP = 164f
    private val GAP_DP = 10f
    private val EDGE_MARGIN_DP = 12f

    val idleRadiusPx: Int
    val idleHeightPx: Int
    val expandedRadiusPx: Int
    val expandedOrbDiameterPx: Int
    val capsuleHeightPx: Int
    val capsuleWidthPx: Int
    val gapPx: Int
    val edgeMarginPx: Int

    init {
        val density = app.resources.displayMetrics.density
        idleRadiusPx = (IDLE_RADIUS_DP * density).toInt()
        idleHeightPx = (IDLE_HEIGHT_DP * density).toInt()
        expandedRadiusPx = (EXPANDED_RADIUS_DP * density).toInt()
        expandedOrbDiameterPx = (EXPANDED_ORB_DIAMETER_DP * density).toInt()
        capsuleHeightPx = (CAPSULE_HEIGHT_DP * density).toInt()
        capsuleWidthPx = (CAPSULE_WIDTH_DP * density).toInt()
        gapPx = (GAP_DP * density).toInt()
        edgeMarginPx = (EDGE_MARGIN_DP * density).toInt()
    }

    data class PositionResult(
        val bubbleX: Int,
        val bubbleY: Int,
        val expandedX: Int,
        val expandedY: Int,
        val expandDownward: Boolean
    )

    fun computePositions(
        fieldRect: Rect?,
        savedEdge: String,
        savedYRatio: Float,
        expandDownward: Boolean
    ): PositionResult {
        val safeTop = statusBarHeight
        val safeBottom = screenHeight - navigationBarHeight
        val safeRight = screenWidth - edgeMarginPx
        val safeLeft = edgeMarginPx

        val isLeftEdge = savedEdge == "LEFT"

        // Default idle position: right-aligned, vertically centered in safe area
        val idleX = if (isLeftEdge) {
            idleRadiusPx + edgeMarginPx
        } else {
            screenWidth - idleRadiusPx - edgeMarginPx
        }

        val idleY = if (savedYRatio > 0) {
            (safeTop + (safeBottom - safeTop) * savedYRatio).toInt().coerceIn(safeTop + idleRadiusPx, safeBottom - idleRadiusPx)
        } else {
            (safeTop + safeBottom) / 2
        }

        // If no field, use default idle position for both
        if (fieldRect == null) {
            return PositionResult(
                bubbleX = idleX,
                bubbleY = idleY,
                expandedX = idleX,
                expandedY = idleY,
                expandDownward = false
            )
        }

        // Compute idle position relative to field (above field, right-aligned by default)
        val fieldTop = fieldRect.top
        val fieldBottom = fieldRect.bottom
        val fieldLeft = fieldRect.left
        val fieldRight = fieldRect.right

        // Idle bubble: above field, right-aligned to field or screen edge
        val idleTop = (fieldTop - idleHeightPx - gapPx).coerceAtLeast(safeTop + idleRadiusPx)
        val idleXFromField = if (isLeftEdge) {
            (fieldLeft - edgeMarginPx).coerceAtLeast(safeLeft + idleRadiusPx)
        } else {
            (fieldRight + edgeMarginPx).coerceAtMost(safeRight - idleRadiusPx)
        }

        // Expanded position
        val expandedHeight = expandedOrbDiameterPx + gapPx + capsuleHeightPx

        var expandDown = expandDownward
        var expandedTop: Int
        var expandedBottom: Int
        val expandedX = idleXFromField // Same horizontal position

        if (!expandDownward) {
            // Normal: expand UPWARD from idle position (keep bottom at idle bottom)
            val idleBottom = idleTop + idleHeightPx
            expandedBottom = idleBottom
            expandedTop = expandedBottom - expandedHeight

            // Check if we hit top safe zone (search bar flip rule)
            val minTop = safeTop + gapPx + capsuleHeightPx + expandedOrbDiameterPx
            if (expandedTop < minTop) {
                // Flip BELOW field
                expandDown = true
                expandedTop = (fieldBottom + gapPx).coerceAtMost(safeBottom - expandedHeight - gapPx)
                expandedBottom = expandedTop + expandedHeight
            }
        } else {
            // Expand downward: keep top at field bottom + gap
            expandedTop = (fieldBottom + gapPx).coerceAtMost(safeBottom - expandedHeight - gapPx)
            expandedBottom = expandedTop + expandedHeight
        }

        return PositionResult(
            bubbleX = idleXFromField,
            bubbleY = idleTop + idleRadiusPx, // Center Y of bubble
            expandedX = expandedX,
            expandedY = expandedTop + expandedOrbDiameterPx / 2, // Center Y of orb
            expandDownward = expandDown
        )
    }

    fun getIdleRect(result: PositionResult): Rect {
        val left = result.bubbleX - idleRadiusPx
        val top = result.bubbleY - idleRadiusPx
        return Rect(left, top, left + idleHeightPx, top + idleHeightPx)
    }

    fun getExpandedRect(result: PositionResult): Rect {
        val left = result.expandedX - expandedRadiusPx
        val top = result.expandedY - expandedRadiusPx - gapPx - capsuleHeightPx
        val width = expandedOrbDiameterPx
        val height = expandedOrbDiameterPx + gapPx + capsuleHeightPx
        return Rect(left, top, left + width, top + height)
    }

    fun getCapsuleRect(result: PositionResult): Rect {
        val left = result.expandedX - capsuleWidthPx / 2
        val top = if (result.expandDownward) {
            result.expandedY + expandedRadiusPx + gapPx
        } else {
            result.expandedY - expandedRadiusPx - gapPx - capsuleHeightPx
        }
        return Rect(left, top, left + capsuleWidthPx, top + capsuleHeightPx)
    }

    fun getIdleWindowSize(): IntArray = intArrayOf(idleHeightPx, idleHeightPx)

    fun getExpandedWindowSize(expandDownward: Boolean): IntArray {
        return intArrayOf(expandedOrbDiameterPx, expandedOrbDiameterPx + gapPx + capsuleHeightPx)
    }
}