package com.ahilya.studio.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.ahilya.studio.core.model.AppResult
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.storage.StudioStorageManager
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

data class ExportedAudioResult(
    val localFilePath: String,
    val mediaStoreUri: Uri?,
    val format: AudioOutputFormat,
    val fileSizeBytes: Long,
)

class AudioExporter(
    private val context: Context,
    private val storageManager: StudioStorageManager,
) {
    suspend fun exportAudio(
        sourceWavPath: String,
        projectTitle: String,
        format: AudioOutputFormat,
        saveToDeviceMusic: Boolean = true,
    ): AppResult<ExportedAudioResult> = withContext(Dispatchers.IO) {
        val sourceFile = File(sourceWavPath)
        if (!sourceFile.exists() || sourceFile.length() < 44L) {
            return@withContext AppResult.Error("Source WAV file not found or empty.")
        }

        val safeTitle = sanitizeTitle(projectTitle)
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.${format.extension}"
        val outFile = File(storageManager.exportsDir, fileName)

        try {
            when (format) {
                AudioOutputFormat.WAV -> {
                    sourceFile.copyTo(outFile, overwrite = true)
                }
                AudioOutputFormat.MP3 -> {
                    val cmd = "-y -i \"${sourceFile.absolutePath}\" -vn -codec:a libmp3lame -b:a 192k \"${outFile.absolutePath}\""
                    val session = FFmpegKit.execute(cmd)
                    if (!ReturnCode.isSuccess(session.returnCode) || !outFile.exists() || outFile.length() == 0L) {
                        val logs = session.allLogsAsString?.takeLast(300).orEmpty()
                        return@withContext AppResult.Error(
                            message = "MP3 encoding failed (code=${session.returnCode}): $logs",
                            isRecoverable = true,
                        )
                    }
                }
                AudioOutputFormat.M4A -> {
                    M4aHardwareEncoder.encodeWavToM4a(sourceFile, outFile)
                }
            }

            val mediaUri = if (saveToDeviceMusic) {
                publishAudioToMediaStore(outFile, fileName, format)
            } else null

            AppResult.Success(
                ExportedAudioResult(
                    localFilePath = outFile.absolutePath,
                    mediaStoreUri = mediaUri,
                    format = format,
                    fileSizeBytes = outFile.length(),
                )
            )
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Audio export failed.", t)
        }
    }

    suspend fun exportSubtitleText(
        subtitleContent: String,
        projectTitle: String,
        extension: String = "srt",
    ): AppResult<File> = withContext(Dispatchers.IO) {
        if (subtitleContent.isBlank()) {
            return@withContext AppResult.Error("No word-level alignment timestamps available yet.")
        }
        val safeTitle = sanitizeTitle(projectTitle)
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.$extension"
        val outFile = File(storageManager.exportsDir, fileName)
        return@withContext try {
            outFile.writeText(subtitleContent, Charsets.UTF_8)
            publishDownloadToMediaStore(outFile, fileName, if (extension == "vtt") "text/vtt" else "application/x-subrip")
            AppResult.Success(outFile)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Subtitle export failed.", t)
        }
    }

    private fun sanitizeTitle(raw: String): String =
        raw.replace(Regex("""[^\p{L}\p{N}_-]+"""), "_")
            .trim('_')
            .ifBlank { "ahilya_voiceover" }
            .take(48)

    private fun publishAudioToMediaStore(
        file: File,
        displayName: String,
        format: AudioOutputFormat,
    ): Uri? {
        val resolver = context.applicationContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, format.mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AhilyaVoiceStudio")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private fun publishDownloadToMediaStore(
        file: File,
        displayName: String,
        mimeType: String,
    ): Uri? {
        val resolver = context.applicationContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AhilyaVoiceStudio")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }
}
