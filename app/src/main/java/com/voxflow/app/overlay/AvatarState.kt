package com.voxflow.app.overlay

enum class AvatarMode {
    HIDDEN,
    CALM_BUBBLE,
    RELAX,
    ANGRY,
    THINKING,
    DONE,
    ERROR_RETRY
}

data class AvatarState(
    val mode: AvatarMode = AvatarMode.HIDDEN,
    val isFallbackActive: Boolean = false,
    val undoAvailable: Boolean = false,
    val redoAvailable: Boolean = false,
    val expandDownward: Boolean = false,
    val statusChipText: String = "",
    val recordingElapsedSec: Float = 0f
) {
    fun copy(
        mode: AvatarMode? = null,
        isFallbackActive: Boolean? = null,
        undoAvailable: Boolean? = null,
        redoAvailable: Boolean? = null,
        expandDownward: Boolean? = null,
        statusChipText: String? = null,
        recordingElapsedSec: Float? = null
    ): AvatarState = AvatarState(
        mode = mode ?: this.mode,
        isFallbackActive = isFallbackActive ?: this.isFallbackActive,
        undoAvailable = undoAvailable ?: this.undoAvailable,
        redoAvailable = redoAvailable ?: this.redoAvailable,
        expandDownward = expandDownward ?: this.expandDownward,
        statusChipText = statusChipText ?: this.statusChipText,
        recordingElapsedSec = recordingElapsedSec ?: this.recordingElapsedSec
    )
}