package com.ahilya.studio.aiengine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.ahilya.studio.core.model.KokoroModelVariant
import com.ahilya.studio.database.dao.InstalledModelDao
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.storage.ModelDownloadManager
import com.ahilya.studio.storage.ModelDownloadState
import com.ahilya.studio.storage.StudioStorageManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

data class DeviceHardwareCapability(
    val supportedAbis: List<String>,
    val isArm64: Boolean,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val isLowRamDevice: Boolean,
    val hasOpenClLibrary: Boolean,
    val gpuRecommended: Boolean,
)

object KokoroModelCatalog {
    val GPU_FP16 = KokoroModelVariant(
        id = "kokoro_82m_int8_gpu_fp16",
        fileName = "kokoro_int8_gpu_fp16.litertlm",
        displayName = "Kokoro-82M GPU + CPU (v1.0 • 295 MB)",
        description = "Recommended for Android phones with OpenCL/Adreno/Mali GPU (~350-500 MB RAM). Acoustic on CPU + ISTFTNet Vocoder on GPU.",
        downloadUrl = "https://huggingface.co/litert-community/Kokoro-82M/resolve/main/kokoro_int8_gpu_fp16.litertlm",
        expectedSizeBytes = 295L * 1024L * 1024L,
        version = "1.0.0-litertlm",
        recommendedForGpu = true,
    )

    val CPU_FP16 = KokoroModelVariant(
        id = "kokoro_82m_int8_cpu_fp16",
        fileName = "kokoro_int8_fp16.litertlm",
        displayName = "Kokoro-82M CPU / XNNPACK (v1.0 • 295 MB)",
        description = "Universal CPU/GPU bundle with explicit dequantize ops for devices without OpenCL GPU delegate (~700-950 MB RAM).",
        downloadUrl = "https://huggingface.co/litert-community/Kokoro-82M/resolve/main/kokoro_int8_fp16.litertlm",
        expectedSizeBytes = 295L * 1024L * 1024L,
        version = "1.0.0-litertlm",
        recommendedForGpu = false,
    )

    val allVariants: List<KokoroModelVariant> = listOf(GPU_FP16, CPU_FP16)

    fun findById(id: String): KokoroModelVariant? = allVariants.firstOrNull { it.id == id }
}

object PocketHindiCloningCatalog {
    const val BUNDLE_ID = "pocket_tts_hindi_cloning_int4"
    const val DISPLAY_NAME = "Pocket TTS Hindi Cloning (100% Free Offline • 106 MB)"
    const val VERSION = "1.0.0-onnx-int4"
    const val EXPECTED_TOTAL_BYTES = 107_000_000L
    private const val HF_BASE = "https://huggingface.co/prasadvittaldev/pocket-tts-hindi-onnx-int4/resolve/main"

    val bundleFiles: List<ModelDownloadManager.BundleFileSpec> = listOf(
        ModelDownloadManager.BundleFileSpec("bundle.json", "$HF_BASE/bundle.json", 10_000L, 24_361L),
        ModelDownloadManager.BundleFileSpec("tokenizer.model", "$HF_BASE/tokenizer.model", 200_000L, 329_000L),
        ModelDownloadManager.BundleFileSpec("bos_before_voice.npy", "$HF_BASE/bos_before_voice.npy", 1_000L, 4_224L),
        ModelDownloadManager.BundleFileSpec("text_conditioner.onnx", "$HF_BASE/text_conditioner.onnx", 10_000_000L, 16_300_000L),
        ModelDownloadManager.BundleFileSpec("mimi_encoder_int8.onnx", "$HF_BASE/mimi_encoder_int8.onnx", 15_000_000L, 20_700_000L),
        ModelDownloadManager.BundleFileSpec("flow_lm_main_int4.onnx", "$HF_BASE/flow_lm_main_int4.onnx", 30_000_000L, 40_800_000L),
        ModelDownloadManager.BundleFileSpec("flow_lm_flow_int8.onnx", "$HF_BASE/flow_lm_flow_int8.onnx", 7_000_000L, 10_000_000L),
        ModelDownloadManager.BundleFileSpec("mimi_decoder_int8.onnx", "$HF_BASE/mimi_decoder_int8.onnx", 16_000_000L, 22_600_000L),
    )

    val asModelVariant = KokoroModelVariant(
        id = BUNDLE_ID,
        fileName = "pocket_hindi_v1",
        displayName = DISPLAY_NAME,
        description = "100% Free & Offline Zero-Shot Hindi Voice Cloning (Apache/MIT/IndicVoices-CC-BY-4.0). Record 5-12s of any consenting voice to generate realistic Hindi speech offline.",
        downloadUrl = HF_BASE,
        expectedSizeBytes = EXPECTED_TOTAL_BYTES,
        version = VERSION,
        recommendedForGpu = false,
    )
}

class AiModelRepository(
    private val context: Context,
    private val modelDao: InstalledModelDao,
    private val storageManager: StudioStorageManager,
    private val downloadManager: ModelDownloadManager,
) {
    fun observeInstalledModels(): Flow<List<InstalledModelEntity>> = modelDao.observeAll()

    fun observeActiveModel(): Flow<InstalledModelEntity?> = modelDao.observeActive().map { model ->
        if (model != null && File(model.localFilePath).exists()) model else null
    }

    suspend fun getActiveReadyModel(): InstalledModelEntity? {
        val active = modelDao.getActive()
        if (active != null && File(active.localFilePath).exists()) return active
        // Fallback: check if either file exists in modelsDir
        for (variant in KokoroModelCatalog.allVariants) {
            val file = storageManager.getModelFile(variant.fileName)
            if (file.exists() && file.length() > 50_000_000L) {
                val entity = InstalledModelEntity(
                    variantId = variant.id,
                    fileName = variant.fileName,
                    version = variant.version,
                    localFilePath = file.absolutePath,
                    fileSizeBytes = file.length(),
                    sha256Hex = null,
                    isActive = true,
                    downloadedAtEpochMs = file.lastModified(),
                )
                modelDao.upsert(entity)
                modelDao.setActive(variant.id)
                return entity
            }
        }
        return null
    }

    fun downloadAndRegisterModel(variant: KokoroModelVariant): Flow<ModelDownloadState> =
        downloadManager.downloadModel(variant).map { state ->
            if (state is ModelDownloadState.Completed) {
                val entity = InstalledModelEntity(
                    variantId = variant.id,
                    fileName = variant.fileName,
                    version = variant.version,
                    localFilePath = state.filePath,
                    fileSizeBytes = state.fileSizeBytes,
                    sha256Hex = state.sha256Hex,
                    isActive = true,
                    downloadedAtEpochMs = System.currentTimeMillis(),
                )
                modelDao.upsert(entity)
                modelDao.setActive(variant.id)
            }
            state
        }

    suspend fun activateModel(variantId: String): Boolean {
        val entity = modelDao.getById(variantId) ?: return false
        if (!File(entity.localFilePath).exists()) {
            modelDao.deleteById(variantId)
            return false
        }
        modelDao.setActive(variantId)
        return true
    }

    suspend fun deleteModel(variantId: String) {
        val entity = modelDao.getById(variantId)
        if (entity != null) {
            storageManager.deleteFileQuietly(entity.localFilePath)
            modelDao.deleteById(variantId)
        }
        val remaining = modelDao.getActive()
        if (remaining == null) {
            // Activate another installed model if present
            for (v in KokoroModelCatalog.allVariants) {
                val f = storageManager.getModelFile(v.fileName)
                if (f.exists() && f.length() > 50_000_000L) {
                    modelDao.setActive(v.id)
                    break
                }
            }
        }
    }

    fun isPocketCloningReady(): Boolean {
        val dir = storageManager.pocketCloningDir
        return PocketHindiCloningCatalog.bundleFiles.all { spec ->
            val f = File(dir, spec.fileName)
            f.exists() && f.length() >= spec.minSizeBytes
        }
    }

    fun getPocketCloningDir(): File? =
        if (isPocketCloningReady()) storageManager.pocketCloningDir else null

    fun downloadAndRegisterPocketCloning(): Flow<ModelDownloadState> =
        downloadManager.downloadMultiFileBundle(
            bundleId = PocketHindiCloningCatalog.BUNDLE_ID,
            targetDir = storageManager.pocketCloningDir,
            files = PocketHindiCloningCatalog.bundleFiles,
            expectedTotalBytes = PocketHindiCloningCatalog.EXPECTED_TOTAL_BYTES,
        )

    fun deletePocketCloning() {
        storageManager.pocketCloningDir.deleteRecursively()
        storageManager.pocketVoiceCacheDir.deleteRecursively()
    }

    fun probeDeviceHardware(): DeviceHardwareCapability {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val abis = Build.SUPPORTED_ABIS.toList()
        val isArm64 = abis.any { it.contains("arm64") }

        val openClExists = listOf(
            "/vendor/lib64/libOpenCL.so",
            "/system/vendor/lib64/libOpenCL.so",
            "/vendor/lib64/egl/libGLES_mali.so",
        ).any { File(it).exists() }

        return DeviceHardwareCapability(
            supportedAbis = abis,
            isArm64 = isArm64,
            totalRamMb = totalMb,
            availableRamMb = availMb,
            isLowRamDevice = activityManager.isLowRamDevice || totalMb <= 4096L,
            hasOpenClLibrary = openClExists,
            gpuRecommended = isArm64 && openClExists && totalMb >= 5200L,
        )
    }
}
