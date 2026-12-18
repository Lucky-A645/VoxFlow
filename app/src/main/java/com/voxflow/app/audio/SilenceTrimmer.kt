package com.voxflow.app.audio

class SilenceTrimmer {

    private val SAMPLE_RATE = 16000
    private val FRAME_SIZE = 320 // 20ms
    private val PADDING_FRAMES = 7 // 140ms padding (7 frames * 20ms)

    fun trim(pcmShorts: ShortArray): ShortArray {
        if (pcmShorts.size < FRAME_SIZE * 2) return pcmShorts

        val frameCount = pcmShorts.size / FRAME_SIZE
        val frameRms = FloatArray(frameCount)

        // Compute RMS for each frame
        for (i in 0 until frameCount) {
            var sumSq = 0L
            val start = i * FRAME_SIZE
            for (j in 0 until FRAME_SIZE) {
                val sample = pcmShorts[start + j].toFloat()
                sumSq += (sample * sample).toLong()
            }
            frameRms[i] = kotlin.math.sqrt(sumSq.toDouble() / FRAME_SIZE).toFloat()
        }

        // Adaptive noise threshold: median of first 20 frames (or all if fewer)
        val sampleFrames = kotlin.math.min(20, frameCount)
        val sortedRms = frameRms.take(sampleFrames).sortedArray()
        val noiseFloor = sortedRms[sortedRms.size / 2]
        val threshold = (noiseFloor * 2.5f).coerceAtLeast(500f) // Min threshold ~500

        // Find first voiced frame
        var firstVoiced = 0
        for (i in 0 until frameCount) {
            if (frameRms[i] > threshold) {
                firstVoiced = i
                break
            }
        }

        // Find last voiced frame
        var lastVoiced = frameCount - 1
        for (i in frameCount - 1 downTo 0) {
            if (frameRms[i] > threshold) {
                lastVoiced = i
                break
            }
        }

        // Apply padding
        val startFrame = (firstVoiced - PADDING_FRAMES).coerceAtLeast(0)
        val endFrame = (lastVoiced + PADDING_FRAMES).coerceAtMost(frameCount - 1)

        val startSample = startFrame * FRAME_SIZE
        val endSample = (endFrame + 1) * FRAME_SIZE
        val trimmedSize = endSample - startSample

        if (trimmedSize <= 0 || trimmedSize >= pcmShorts.size) return pcmShorts

        val result = ShortArray(trimmedSize)
        System.arraycopy(pcmShorts, startSample, result, 0, trimmedSize)
        return result
    }
}