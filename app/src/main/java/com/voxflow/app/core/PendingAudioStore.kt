package com.voxflow.app.core

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

data class PendingAudio(
    val id: String,
    val file: File,
    val targetPackage: String,
    val languageMode: String,
    val timestamp: Long,
    val sizeBytes: Long
)

class PendingAudioStore(private val context: Context) {

    private val pendingDir: File = File(context.filesDir, "pending_audio").apply { mkdirs() }
    private val idCounter = AtomicInteger(0)

    fun savePending(wavBytes: ByteArray, targetPackage: String, languageMode: String): PendingAudio {
        enforceMaxFiles(9)

        val id = "pending_${System.currentTimeMillis()}_${idCounter.incrementAndGet()}"
        val file = File(pendingDir, "$id.wav")
        FileOutputStream(file).use { it.write(wavBytes) }

        return PendingAudio(
            id = id,
            file = file,
            targetPackage = targetPackage,
            languageMode = languageMode,
            timestamp = System.currentTimeMillis(),
            sizeBytes = wavBytes.size.toLong()
        )
    }

    fun listPending(): List<PendingAudio> {
        return pendingDir.listFiles()?.filter { it.extension == "wav" }
            ?.map { file ->
                val name = file.nameWithoutExtension
                val parts = name.split("_")
                val timestamp = if (parts.size >= 2) parts[1].toLongOrNull() ?: file.lastModified() else file.lastModified()
                PendingAudio(
                    id = name,
                    file = file,
                    targetPackage = "",
                    languageMode = "",
                    timestamp = timestamp,
                    sizeBytes = file.length()
                )
            }
            ?.sortedByDescending { it.timestamp }
            ?: emptyList()
    }

    fun delete(id: String): Boolean {
        val file = File(pendingDir, "$id.wav")
        return file.delete()
    }

    fun clearAll() {
        pendingDir.listFiles()?.filter { it.extension == "wav" }?.forEach { it.delete() }
    }

    fun getTotalSizeBytes(): Long {
        return pendingDir.listFiles()?.filter { it.extension == "wav" }?.sumOf { it.length() } ?: 0L
    }

    fun getFile(id: String): File? {
        val file = File(pendingDir, "$id.wav")
        return if (file.exists()) file else null
    }

    private fun enforceMaxFiles(maxAllowed: Int) {
        val files = pendingDir.listFiles()?.filter { it.extension == "wav" }?.sortedBy { it.lastModified() } ?: return
        var deleteCount = files.size - maxAllowed
        for (file in files) {
            if (deleteCount <= 0) break
            file.delete()
            deleteCount--
        }
    }
}