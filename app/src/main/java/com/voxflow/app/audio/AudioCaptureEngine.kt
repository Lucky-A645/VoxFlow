package com.voxflow.app.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

data class CaptureResult(
    val pcmShorts: ShortArray,
    val hasSpeech: Boolean,
    val durationSec: Float
)

class AudioCaptureEngine {

    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private val buffer = ByteArrayOutputStream()
    private var peakRms: Float = 0f
    private var voicedFrameCount = 0
    private var totalFrameCount = 0
    private val SAMPLE_RATE = 16000
    private val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
    private val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    private val FRAME_SIZE = 320 // ~20ms at 16kHz
    private val MAX_BUFFER_BYTES = 180 * SAMPLE_RATE * 2 // 180 seconds safety cap

    val amplitudeFlow = MutableStateFlow(0f)
    private var isRecording = false

    fun startRecording() {
        if (isRecording) return
        isRecording = true
        buffer.reset()
        peakRms = 0f
        voicedFrameCount = 0
        totalFrameCount = 0

        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            minBufferSize.coerceAtLeast(FRAME_SIZE * 4)
        )

        audioRecord?.startRecording()

        captureJob = CoroutineScope(Dispatchers.IO).launch {
            val readBuffer = ShortArray(FRAME_SIZE)
            while (isRecording && !Thread.currentThread().isInterrupted) {
                val readResult = audioRecord?.read(readBuffer, 0, FRAME_SIZE)
                if (readResult == null || readResult <= 0) continue

                // Write to buffer
                if (buffer.size() < MAX_BUFFER_BYTES) {
                    for (i in 0 until readResult) {
                        val sample = readBuffer[i].toInt()
                        buffer.write(sample and 0xFF)
                        buffer.write((sample shr 8) and 0xFF)
                    }
                }

                // Compute RMS
                var sumSq = 0L
                for (i in 0 until readResult) {
                    val sample = readBuffer[i].toFloat()
                    sumSq += (sample * sample).toLong()
                }
                val rms = kotlin.math.sqrt(sumSq.toDouble() / readResult).toFloat()
                val normalizedRms = (rms / 32768f).coerceIn(0f, 1f)

                peakRms = kotlin.math.max(peakRms, normalizedRms)
                totalFrameCount++
                if (normalizedRms > 0.018f) voicedFrameCount++

                amplitudeFlow.value = normalizedRms
            }
        }
    }

    fun stopAndExtract(): CaptureResult {
        isRecording = false
        captureJob?.cancel()
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null

        val pcmBytes = buffer.toByteArray()
        val pcmShorts = ShortArray(pcmBytes.size / 2)
        for (i in 0 until pcmShorts.size) {
            pcmShorts[i] = ((pcmBytes[i * 2 + 1].toInt() shl 8) or (pcmBytes[i * 2].toInt() and 0xFF)).toShort()
        }

        val durationSec = pcmShorts.size.toFloat() / SAMPLE_RATE
        val voicedDurationSec = (voicedFrameCount * FRAME_SIZE).toFloat() / SAMPLE_RATE
        val hasSpeech = voicedDurationSec >= 0.18f // 180ms minimum voiced duration

        return CaptureResult(pcmShorts, hasSpeech, durationSec)
    }

    fun cancel() {
        isRecording = false
        captureJob?.cancel()
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        buffer.reset()
        amplitudeFlow.value = 0f
    }

    fun getPeakRms(): Float = peakRms
}