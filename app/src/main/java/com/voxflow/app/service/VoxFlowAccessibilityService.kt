package com.voxflow.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.voxflow.app.overlay.AvatarState
import com.voxflow.app.overlay.OverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class FocusedField(
    val bounds: Rect,
    val packageName: String,
    val nodeRef: AccessibilityNodeInfo
)

class VoxFlowAccessibilityService : AccessibilityService() {

    private var overlayController: OverlayController? = null
    private var currentFocusedField: FocusedField? = null
    private val handler = Handler(Looper.getMainLooper())
    private var undoSnapshot: Pair<String, Int>? = null
    private var redoSnapshot: Pair<String, Int>? = null
    private var lastPastedText: String? = null
    private val cleanupJob = Job()
    private val scope = CoroutineScope(Dispatchers.Main + cleanupJob)

    override fun onCreate() {
        super.onCreate()
        overlayController = (application as VoxFlowApp).getOverlayController()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.let { e ->
            when (e.eventType) {
                AccessibilityEvent.TYPE_VIEW_FOCUSED,
                AccessibilityEvent.TYPE_VIEW_CLICKED,
                AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                    val node = e.source
                    if (isEditableField(node)) {
                        val bounds = Rect()
                        node?.getBoundsInScreen(bounds)
                        node?.let { currentFocusedField = FocusedField(bounds, e.packageName?.toString() ?: "", it) }
                        overlayController?.onFieldFocused(currentFocusedField)
                    } else {
                        currentFocusedField = null
                        overlayController?.onFieldUnfocused()
                    }
                }
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                    // Check if current field is still valid
                    currentFocusedField?.let { field ->
                        if (!isNodeStillValid(field.nodeRef)) {
                            currentFocusedField = null
                            overlayController?.onFieldUnfocused()
                        }
                    }
                }
            }
        }
    }

    private fun isEditableField(node: AccessibilityNodeInfo?): Boolean {
        return node?.isEditable == true && (node.inputType != 0)
    }

    private fun isNodeStillValid(node: AccessibilityNodeInfo): Boolean {
        return try {
            node.isEditable && node.inputType != 0 && node.windowId != -1
        } catch (e: Exception) {
            false
        }
    }

    override fun onInterrupt() {
        currentFocusedField = null
        overlayController?.hideOverlay()
    }

    fun pasteText(text: String, onResult: (Boolean, String) -> Unit) {
        currentFocusedField?.let { field ->
            scope.launch {
                val node = field.nodeRef
                val originalText = node.text.toString()
                val textLen = originalText.length
                // Clamp selection indices to valid range to prevent StringIndexOutOfBoundsException
                val start = node.textSelectionStart.coerceIn(0, textLen)
                val end = node.textSelectionEnd.coerceIn(start, textLen)

                // Save undo snapshot (before paste)
                undoSnapshot = originalText to start
                // Schedule undo snapshot expiry (4 seconds)
                handler.postDelayed({ undoSnapshot = null }, 4000)

                val newText = mergeTextSmartly(originalText, start, end, text)

                val success = try {
                    // Try ACTION_SET_TEXT first
                    val setTextSuccess = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT) {
                        arguments?.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
                    }
                    if (setTextSuccess) {
                        val newCursorPos = start + newText.length
                        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION) {
                            arguments?.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursorPos)
                            arguments?.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursorPos)
                        }
                        true
                    } else {
                        false
                    }
                } catch (e: Exception) {
                    false
                }

                if (success) {
                    // Save redo snapshot (after paste)
                    redoSnapshot = newText to (start + newText.length)
                    handler.postDelayed({ redoSnapshot = null }, 4000)
                    lastPastedText = text
                    onResult(true, "PASTED")
                } else {
                    // Fallback to clipboard + ACTION_PASTE
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.primaryClip = ClipData.newPlainText("VoxFlow", text)
                    val pasteSuccess = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                    if (pasteSuccess) {
                        lastPastedText = text
                        onResult(true, "PASTED_CLIPBOARD")
                    } else {
                        // Final fallback: keep in clipboard, user can paste manually
                        onResult(false, "COPIED_FALLBACK")
                    }
                }
            }
        } ?: run {
            onResult(false, "NO_FIELD")
        }
    }

    private fun mergeTextSmartly(original: String, start: Int, end: Int, newText: String): String {
        val prefix = if (start >= 0 && start <= original.length) original.substring(0, start) else ""
        val suffix = if (end >= 0 && end <= original.length) original.substring(end) else ""
        val smartSpace = if (prefix.isNotEmpty() && !prefix.endsWith(" ") && !newText.startsWith(" ")) " " else ""
        return "$prefix$smartSpace$newText$suffix"
    }

    fun undoLastPaste(): Boolean {
        undoSnapshot?.let { (text, cursor) ->
            currentFocusedField?.nodeRef?.let { node ->
                node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT) {
                    arguments?.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION) {
                    arguments?.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                    arguments?.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
                }
                // Swap undo/redo
                val currentText = node.text.toString()
                val currentCursor = node.textSelectionStart
                redoSnapshot = currentText to currentCursor
                undoSnapshot = null
                return true
            }
        }
        return false
    }

    fun redoLastPaste(): Boolean {
        redoSnapshot?.let { (text, cursor) ->
            currentFocusedField?.nodeRef?.let { node ->
                node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT) {
                    arguments?.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION) {
                    arguments?.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                    arguments?.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
                }
                undoSnapshot = node.text.toString() to node.textSelectionStart
                redoSnapshot = null
                return true
            }
        }
        return false
    }

    fun pasteLastTranscript(): Boolean {
        lastPastedText?.let { text ->
            currentFocusedField?.let { pasteText(text) { _, _ -> } }
            return true
        }
        return false
    }

    override fun onDestroy() {
        cleanupJob.cancel()
        super.onDestroy()
    }
}