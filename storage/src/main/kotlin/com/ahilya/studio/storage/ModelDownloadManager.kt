package com.ahilya.studio.storage

import com.ahilya.studio.core.model.KokoroModelVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class Downloading(
        val variantId: String,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progress: Float,
        val speedBytesPerSec: Long,
    ) : ModelDownloadState

    data class Verifying(val variantId: String) : ModelDownloadState
    data class Completed(
        val variantId: String,
        val filePath: String,
        val fileSizeBytes: Long,
        val sha256Hex: String,
    ) : ModelDownloadState

    data class Failed(
        val variantId: String,
        val errorMessage: String,
    ) : ModelDownloadState
}

/**
 * Resumable HTTP downloader for Hugging Face `.litertlm` model bundles.
 * Uses HTTP Range headers when partial `.part` files exist on disk.
 */
class ModelDownloadManager(
    private val storageManager: StudioStorageManager,
) {
    fun downloadModel(variant: KokoroModelVariant): Flow<ModelDownloadState> = flow {
        val targetFile = storageManager.getModelFile(variant.fileName)
        val tempFile = File(storageManager.modelsDir, "${variant.fileName}.part")

        if (targetFile.exists() && targetFile.length() > 10_000_000L) {
            emit(ModelDownloadState.Verifying(variant.id))
            val hash = storageManager.computeSha256(targetFile)
            emit(
                ModelDownloadState.Completed(
                    variantId = variant.id,
                    filePath = targetFile.absolutePath,
                    fileSizeBytes = targetFile.length(),
                    sha256Hex = hash,
                )
            )
            return@flow
        }

        val freeBytes = storageManager.getAvailableInternalBytes()
        val requiredMargin = variant.expectedSizeBytes + (100L * 1024L * 1024L)
        if (freeBytes < requiredMargin) {
            emit(
                ModelDownloadState.Failed(
                    variantId = variant.id,
                    errorMessage = "Insufficient device storage. Need at least ${StudioStorageManager.formatBytes(requiredMargin)}, available ${StudioStorageManager.formatBytes(freeBytes)}.",
                )
            )
            return@flow
        }

        var connection: HttpURLConnection? = null
        try {
            var existingBytes = if (tempFile.exists()) tempFile.length() else 0L
            connection = openFollowingRedirects(variant.downloadUrl, existingBytes)
            val responseCode = connection.responseCode

            val appendMode = responseCode == HttpURLConnection.HTTP_PARTIAL
            if (!appendMode) {
                existingBytes = 0L
            }

            if (responseCode !in 200..299) {
                throw IOException("HTTP $responseCode while downloading ${variant.fileName}")
            }

            val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            val totalBytes = when {
                appendMode && contentLength > 0L -> existingBytes + contentLength
                contentLength > 0L -> contentLength
                else -> variant.expectedSizeBytes
            }

            var downloaded = existingBytes
            var windowBytes = 0L
            var windowStartNs = System.nanoTime()
            var lastSpeedBps = 0L
            var lastEmitMs = 0L

            val buffer = ByteArray(64 * 1024)
            connection.inputStream.use { input ->
                FileOutputStream(tempFile, appendMode).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        windowBytes += read

                        val nowNs = System.nanoTime()
                        val elapsedNs = nowNs - windowStartNs
                        if (elapsedNs >= 500_000_000L) {
                            lastSpeedBps = (windowBytes * 1_000_000_000L) / elapsedNs
                            windowBytes = 0L
                            windowStartNs = nowNs
                        }

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= 250L) {
                            lastEmitMs = nowMs
                            val progress = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            emit(
                                ModelDownloadState.Downloading(
                                    variantId = variant.id,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes,
                                    progress = progress,
                                    speedBytesPerSec = lastSpeedBps,
                                )
                            )
                        }
                    }
                    output.fd.sync()
                }
            }

            if (downloaded < 50_000_000L) {
                throw IOException("Downloaded file is unexpectedly small ($downloaded bytes). Please retry.")
            }

            emit(ModelDownloadState.Verifying(variant.id))
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val sha256 = storageManager.computeSha256(targetFile)
            emit(
                ModelDownloadState.Completed(
                    variantId = variant.id,
                    filePath = targetFile.absolutePath,
                    fileSizeBytes = targetFile.length(),
                    sha256Hex = sha256,
                )
            )
        } catch (t: Throwable) {
            emit(
                ModelDownloadState.Failed(
                    variantId = variant.id,
                    errorMessage = t.message ?: "Download failed unexpectedly.",
                )
            )
        } finally {
            connection?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun openFollowingRedirects(urlString: String, rangeOffset: Long): HttpURLConnection {
        var currentUrl = urlString
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "AhilyaAiVoiceStudio/1.0 Android")
                if (rangeOffset > 0L) {
                    setRequestProperty("Range", "bytes=$rangeOffset-")
                }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                    ?: throw IOException("Redirect without Location header from $currentUrl")
                conn.disconnect()
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while downloading $urlString")
    }

    data class BundleFileSpec(
        val fileName: String,
        val downloadUrl: String,
        val minSizeBytes: Long,
        val expectedBytes: Long,
    )

    fun downloadMultiFileBundle(
        bundleId: String,
        targetDir: File,
        files: List<BundleFileSpec>,
        expectedTotalBytes: Long,
    ): Flow<ModelDownloadState> = flow {
        targetDir.mkdirs()
        val alreadyComplete = files.all { spec ->
            val f = File(targetDir, spec.fileName)
            f.exists() && f.length() >= spec.minSizeBytes
        }
        if (alreadyComplete) {
            emit(ModelDownloadState.Verifying(bundleId))
            val totalActual = files.sumOf { File(targetDir, it.fileName).length() }
            emit(
                ModelDownloadState.Completed(
                    variantId = bundleId,
                    filePath = targetDir.absolutePath,
                    fileSizeBytes = totalActual,
                    sha256Hex = "multi-file-verified",
                )
            )
            return@flow
        }

        val freeBytes = storageManager.getAvailableInternalBytes()
        val requiredMargin = expectedTotalBytes + (80L * 1024L * 1024L)
        if (freeBytes < requiredMargin) {
            emit(
                ModelDownloadState.Failed(
                    variantId = bundleId,
                    errorMessage = "Insufficient device storage. Need at least ${StudioStorageManager.formatBytes(requiredMargin)}, available ${StudioStorageManager.formatBytes(freeBytes)}.",
                )
            )
            return@flow
        }

        try {
            var completedFilesBytes = 0L
            var lastEmitMs = 0L
            val buffer = ByteArray(64 * 1024)

            for (spec in files) {
                currentCoroutineContext().ensureActive()
                val targetFile = File(targetDir, spec.fileName)
                if (targetFile.exists() && targetFile.length() >= spec.minSizeBytes) {
                    completedFilesBytes += targetFile.length()
                    continue
                }

                val partFile = File(targetDir, "${spec.fileName}.part")
                var connection: HttpURLConnection? = null
                try {
                    var existingBytes = if (partFile.exists()) partFile.length() else 0L
                    connection = openFollowingRedirects(spec.downloadUrl, existingBytes)
                    val code = connection.responseCode
                    val appendMode = code == HttpURLConnection.HTTP_PARTIAL
                    if (!appendMode) existingBytes = 0L
                    if (code !in 200..299) {
                        throw IOException("HTTP $code while downloading ${spec.fileName}")
                    }

                    var fileDownloaded = existingBytes
                    var windowBytes = 0L
                    var windowStartNs = System.nanoTime()
                    var lastSpeedBps = 0L

                    connection.inputStream.use { input ->
                        FileOutputStream(partFile, appendMode).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                fileDownloaded += read
                                windowBytes += read

                                val nowNs = System.nanoTime()
                                val elapsedNs = nowNs - windowStartNs
                                if (elapsedNs >= 500_000_000L) {
                                    lastSpeedBps = (windowBytes * 1_000_000_000L) / elapsedNs
                                    windowBytes = 0L
                                    windowStartNs = nowNs
                                }

                                val nowMs = System.currentTimeMillis()
                                if (nowMs - lastEmitMs >= 250L) {
                                    lastEmitMs = nowMs
                                    val aggregate = completedFilesBytes + fileDownloaded
                                    val progress = (aggregate.toFloat() / expectedTotalBytes.toFloat()).coerceIn(0f, 1f)
                                    emit(
                                        ModelDownloadState.Downloading(
                                            variantId = bundleId,
                                            bytesDownloaded = aggregate,
                                            totalBytes = expectedTotalBytes,
                                            progress = progress,
                                            speedBytesPerSec = lastSpeedBps,
                                        )
                                    )
                                }
                            }
                            output.fd.sync()
                        }
                    }

                    if (partFile.length() < spec.minSizeBytes) {
                        throw IOException("Downloaded ${spec.fileName} is too small (${partFile.length()} bytes). Please retry.")
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                    completedFilesBytes += targetFile.length()
                } finally {
                    connection?.disconnect()
                }
            }

            emit(ModelDownloadState.Verifying(bundleId))
            val actualTotal = files.sumOf { File(targetDir, it.fileName).length() }
            emit(
                ModelDownloadState.Completed(
                    variantId = bundleId,
                    filePath = targetDir.absolutePath,
                    fileSizeBytes = actualTotal,
                    sha256Hex = "multi-file-verified",
                )
            )
        } catch (t: Throwable) {
            emit(
                ModelDownloadState.Failed(
                    variantId = bundleId,
                    errorMessage = t.message ?: "Bundle download failed unexpectedly.",
                )
            )
        }
    }.flowOn(Dispatchers.IO)
}
