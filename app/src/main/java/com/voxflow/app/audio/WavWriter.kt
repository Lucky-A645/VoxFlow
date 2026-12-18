package com.voxflow.app.audio

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class WavWriter {

    private val SAMPLE_RATE = 16000
    private val CHANNELS = 1
    private val BITS_PER_SAMPLE = 16

    fun writeWav(pcmShorts: ShortArray): ByteArray {
        val byteArrayOutputStream = ByteArrayOutputStream()
        val dataOutputStream = DataOutputStream(byteArrayOutputStream)

        val dataSize = pcmShorts.size * 2 // 2 bytes per sample
        val fileSize = 36 + dataSize

        // RIFF header
        dataOutputStream.writeBytes("RIFF")
        dataOutputStream.writeInt(fileSize)
        dataOutputStream.writeBytes("WAVE")

        // fmt chunk
        dataOutputStream.writeBytes("fmt ")
        dataOutputStream.writeInt(16) // Subchunk1Size for PCM
        dataOutputStream.writeShort(1) // AudioFormat (1 = PCM)
        dataOutputStream.writeShort(CHANNELS)
        dataOutputStream.writeInt(SAMPLE_RATE)
        dataOutputStream.writeInt(SAMPLE_RATE * CHANNELS * BITS_PER_SAMPLE / 8) // ByteRate
        dataOutputStream.writeShort(CHANNELS * BITS_PER_SAMPLE / 8) // BlockAlign
        dataOutputStream.writeShort(BITS_PER_SAMPLE)

        // data chunk
        dataOutputStream.writeBytes("data")
        dataOutputStream.writeInt(dataSize)

        // Write PCM data
        for (sample in pcmShorts) {
            dataOutputStream.writeShort(sample)
        }

        dataOutputStream.flush()
        return byteArrayOutputStream.toByteArray()
    }

    fun writeWavToFile(pcmShorts: ShortArray, file: java.io.File) {
        val wavBytes = writeWav(pcmShorts)
        java.io.FileOutputStream(file).use { it.write(wavBytes) }
    }
}