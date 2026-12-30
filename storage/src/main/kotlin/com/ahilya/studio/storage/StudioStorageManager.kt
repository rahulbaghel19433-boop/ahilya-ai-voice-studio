package com.ahilya.studio.storage

import android.content.Context
import android.os.StatFs
import java.io.File
import java.security.MessageDigest

data class StorageSummary(
    val modelsBytes: Long,
    val projectsBytes: Long,
    val exportsBytes: Long,
    val cacheBytes: Long,
    val availableDeviceBytes: Long,
) {
    val totalStudioBytes: Long
        get() = modelsBytes + projectsBytes + exportsBytes + cacheBytes
}

class StudioStorageManager(private val context: Context) {
    private val appContext = context.applicationContext

    val modelsDir: File
        get() = File(appContext.filesDir, "models").apply { mkdirs() }

    val projectsDir: File
        get() = File(appContext.filesDir, "projects").apply { mkdirs() }

    val exportsDir: File
        get() = File(appContext.filesDir, "exports").apply { mkdirs() }

    val voiceSamplesDir: File
        get() = File(appContext.filesDir, "voice_samples").apply { mkdirs() }

    val realVoicesDir: File
        get() = File(appContext.filesDir, "real_voices").apply { mkdirs() }

    val pocketCloningDir: File
        get() = File(modelsDir, "pocket_hindi_v1").apply { mkdirs() }

    val pocketVoiceCacheDir: File
        get() = File(appContext.filesDir, "pocket_voice_cache").apply { mkdirs() }

    val modelCacheDir: File
        get() = File(appContext.cacheDir, "mediapipe_tts_cache").apply { mkdirs() }

    fun getProjectDir(projectId: Long): File =
        File(projectsDir, "project_$projectId").apply { mkdirs() }

    fun getJobSegmentsDir(jobId: String): File =
        File(projectsDir, "job_$jobId/segments").apply { mkdirs() }

    fun getModelFile(fileName: String): File = File(modelsDir, fileName)

    fun createTempWavFile(prefix: String = "ahilya_"): File =
        File.createTempFile(prefix, ".wav", appContext.cacheDir)

    fun getAvailableInternalBytes(): Long {
        val stat = StatFs(appContext.filesDir.absolutePath)
        return stat.availableBlocksLong * stat.blockSizeLong
    }

    fun inspectStorage(): StorageSummary {
        return StorageSummary(
            modelsBytes = directorySize(modelsDir),
            projectsBytes = directorySize(projectsDir) + directorySize(realVoicesDir) + directorySize(voiceSamplesDir),
            exportsBytes = directorySize(exportsDir),
            cacheBytes = directorySize(appContext.cacheDir),
            availableDeviceBytes = getAvailableInternalBytes(),
        )
    }

    fun clearTemporaryCache(): Long {
        val before = directorySize(appContext.cacheDir)
        appContext.cacheDir.listFiles()?.forEach { child ->
            if (child.name != "mediapipe_tts_cache") {
                child.deleteRecursively()
            }
        }
        val after = directorySize(appContext.cacheDir)
        return (before - after).coerceAtLeast(0L)
    }

    fun deleteFileQuietly(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching { File(path).delete() }.getOrDefault(false)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) total += file.length()
        }
        return total
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format("%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format("%.2f GB", gb)
        }
    }
}
