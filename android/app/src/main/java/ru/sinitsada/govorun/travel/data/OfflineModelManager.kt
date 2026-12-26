package ru.sinitsada.govorun.travel.data

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import ru.sinitsada.govorun.travel.BuildConfig
import ru.sinitsada.govorun.travel.model.OfflineAssetSpec
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class TtsModelPaths(
    val modelOnnx: String,
    val tokensTxt: String,
    val dataDir: String = "",
    val lexiconTxt: String = "",
    val ruleFsts: String = ""
)

data class OfflineAssetsState(
    val asrRuReady: Boolean = false,
    val asrZhReady: Boolean = false,
    val vadReady: Boolean = false,
    val lidReady: Boolean = false,
    val hyMtReady: Boolean = false,
    val legacyHyMt15Present: Boolean = false,
    val ttsZhReady: Boolean = false,
    val ttsRuReady: Boolean = false,
    val freeStorageBytes: Long = 0L,
    val activeDownloadId: String? = null,
    val activeDownloadTitle: String? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val stageMessage: String? = null,
    val lastError: String? = null
) {
    val asrBothReady: Boolean get() = asrRuReady && asrZhReady && vadReady
    val handsFreeModelsReady: Boolean get() = asrBothReady && lidReady
    val ttsBothReady: Boolean get() = ttsZhReady && ttsRuReady
    val isFullyReadyForChina: Boolean get() = asrBothReady && hyMtReady && ttsBothReady

    val downloadFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Manages all 100% offline assets:
 *  - Bundled in APK: tinyasr RU (`en-ru-uk.tzf`), ZH (`zh.tzf`), `silero_vad.onnx`, `tinylid.bin`, ML Kit Chinese OCR
 *  - Downloaded once before the trip (Wi-Fi), ALL SHA-256 verified:
 *      1. Tencent Hy-MT3-1.8B Q4_K_M GGUF (~1.35 GB, better OCR & terminology than HY-MT1.5)
 *      2. Sherpa-ONNX Piper int8 Chinese voice (`vits-piper-zh_CN-xiao_ya-medium-int8`, ~13 MB vs 64 MB)
 *      3. Sherpa-ONNX Piper int8 Russian voice (`vits-piper-ru_RU-irina-medium-int8`, ~20 MB vs 64 MB)
 */
class OfflineModelManager(private val context: Context) {

    companion object {
        private const val LEGACY_HY_MT_15_FILE = "HY-MT1.5-1.8B-Q4_K_M.gguf"

        val HY_MT_SPEC = OfflineAssetSpec(
            id = "hymt3_q4km",
            title = "Нейросеть-переводчик Hy-MT3 (RU ↔ ZH)",
            subtitle = "Tencent Hy-MT3-1.8B (Q4_K_M, 102 языка) — точнее, лучше читает меню и поддерживает словарь терминов",
            url = "https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF/resolve/main/Hy-MT3-1.8B-Q4_K_M.gguf",
            fileName = "Hy-MT3-1.8B-Q4_K_M.gguf",
            expectedBytes = 1_348_432_160L,
            expectedSha256 = "bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942",
            isTarBz2 = false,
            mirrorUrls = listOf(
                "https://www.modelscope.cn/models/Tencent-Hunyuan/Hy-MT3-1.8B-GGUF/resolve/master/Hy-MT3-1.8B-Q4_K_M.gguf",
                "https://hf-mirror.com/tencent/Hy-MT3-1.8B-GGUF/resolve/main/Hy-MT3-1.8B-Q4_K_M.gguf"
            )
        )

        val TTS_ZH_SPEC = OfflineAssetSpec(
            id = "tts_zh_xiaoya_int8",
            title = "Китайский голос (компактный Piper int8)",
            subtitle = "xiao_ya-medium-int8 (~13 МБ вместо 64 МБ) — быстрая офлайн-озвучка для собеседника",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-zh_CN-xiao_ya-medium-int8.tar.bz2",
            fileName = "tts_zh_int8",
            expectedBytes = 14_016_124L,
            expectedSha256 = "eab027e194e70289233cf12308373611fa4e2e96ef2d97354ef433ab663d831f",
            isTarBz2 = true
        )

        val TTS_RU_SPEC = OfflineAssetSpec(
            id = "tts_ru_irina_int8",
            title = "Русский голос (компактный Piper int8)",
            subtitle = "irina-medium-int8 (~20 МБ вместо 64 МБ) — озвучивает ответы по-русски",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ru_RU-irina-medium-int8.tar.bz2",
            fileName = "tts_ru_int8",
            expectedBytes = 21_149_417L,
            expectedSha256 = "b0000a509f7551a80742eed5c43b8eb03f469cb9f0a42f6feee96ce0da0ebab8",
            isTarBz2 = true
        )

        val ALL_DOWNLOADABLE = listOf(HY_MT_SPEC, TTS_ZH_SPEC, TTS_RU_SPEC)
    }

    val asrDir: File = File(context.filesDir, "asr_models").apply { mkdirs() }
    val translateDir: File = File(context.filesDir, "translate_models").apply { mkdirs() }
    val ttsDir: File = File(context.filesDir, "tts_models").apply { mkdirs() }

    private val _state = MutableStateFlow(OfflineAssetsState())
    val state: StateFlow<OfflineAssetsState> = _state.asStateFlow()

    @Volatile
    private var cancelRequested = false

    init {
        refreshStatus()
    }

    suspend fun ensureBundledAsrExtracted() = withContext(Dispatchers.IO) {
        val bundled = listOf("en-ru-uk.tzf", "zh.tzf", "silero_vad.onnx", "tinylid.bin")
        for (name in bundled) {
            val target = File(asrDir, name)
            if (target.exists() && target.length() > 1024) continue
            val tmp = File(asrDir, "$name.tmp-${UUID.randomUUID()}")
            try {
                context.assets.open("models/$name").use { input ->
                    FileOutputStream(tmp).use { out ->
                        input.copyTo(out, bufferSize = 65_536)
                    }
                }
                if (tmp.exists() && tmp.length() > 1024) {
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                }
            } catch (_: Throwable) {
                // Bundled asset may be absent in local unit test / dev builds without prepare-assets.sh
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }
        refreshStatus()
    }

    fun resolveRuAsrFile(): File? = File(asrDir, "en-ru-uk.tzf").takeIf { it.exists() && it.length() > 1024 }
    fun resolveZhAsrFile(): File? = File(asrDir, "zh.tzf").takeIf { it.exists() && it.length() > 1024 }
    fun resolveVadFile(): File? = File(asrDir, "silero_vad.onnx").takeIf { it.exists() && it.length() > 1024 }
    fun resolveLidFile(): File? = File(asrDir, "tinylid.bin").takeIf { it.exists() && it.length() > 1024 }

    fun resolveHyMtFile(): File? =
        File(translateDir, HY_MT_SPEC.fileName).takeIf { it.exists() && it.length() > 50_000_000L }

    fun resolveLegacyHyMt15File(): File? =
        File(translateDir, LEGACY_HY_MT_15_FILE).takeIf { it.exists() && it.length() > 1_000_000L }

    fun deleteLegacyModels(): Long {
        var freed = 0L
        resolveLegacyHyMt15File()?.let { f ->
            freed += f.length()
            f.delete()
        }
        listOf("tts_zh", "tts_ru").forEach { oldDirName ->
            val d = File(ttsDir, oldDirName)
            if (d.exists()) {
                freed += d.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                d.deleteRecursively()
            }
        }
        refreshStatus()
        return freed
    }

    fun resolveTtsPaths(spec: OfflineAssetSpec): TtsModelPaths? {
        val dir = File(ttsDir, spec.fileName)
        if (!dir.exists() || !dir.isDirectory) return null
        val onnx = dir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".onnx") } ?: return null
        val tokens = dir.walkTopDown().firstOrNull { it.isFile && it.name == "tokens.txt" } ?: return null
        val espeak = dir.walkTopDown().firstOrNull { it.isDirectory && it.name == "espeak-ng-data" }
            ?.takeIf { d ->
                File(d, "phontab").exists() &&
                    File(d, "phonindex").exists() &&
                    File(d, "phondata").exists() &&
                    File(d, "intonations").exists()
            }
        val lexicon = dir.walkTopDown().firstOrNull { it.isFile && it.name == "lexicon.txt" }
        // Guard against sherpa-onnx C++ exit(-1) when both dataDir and lexicon are empty
        if (espeak == null && lexicon == null) return null

        val fsts = listOf("phone.fst", "date.fst", "number.fst")
            .mapNotNull { fstName ->
                dir.walkTopDown().firstOrNull { it.isFile && it.name == fstName }?.absolutePath
            }
            .joinToString(",")

        return TtsModelPaths(
            modelOnnx = onnx.absolutePath,
            tokensTxt = tokens.absolutePath,
            dataDir = espeak?.absolutePath ?: "",
            lexiconTxt = if (espeak == null) (lexicon?.absolutePath ?: "") else "",
            ruleFsts = fsts
        )
    }

    // Native crash-loop guard: prevents repeated C++ abort/exit(-1) crashes on startup
    private fun guardFile(key: String): File =
        File(context.noBackupFilesDir, "native_guard_${key}_v${BuildConfig.VERSION_CODE}.flag")

    fun isNativeLoadBlockedByCrash(key: String): Boolean = guardFile(key).exists()

    fun markNativeLoadStarted(key: String) {
        runCatching { guardFile(key).writeText(System.currentTimeMillis().toString()) }
    }

    fun markNativeLoadSucceeded(key: String) {
        runCatching { guardFile(key).delete() }
    }

    fun clearNativeLoadGuard(key: String) {
        runCatching { guardFile(key).delete() }
    }

    fun computeFreeStorageBytes(): Long = runCatching {
        StatFs(context.filesDir.absolutePath).availableBytes
    }.getOrDefault(0L)

    suspend fun verifyInstalledHyMtIntegrity(): Boolean = withContext(Dispatchers.IO) {
        val file = resolveHyMtFile() ?: return@withContext false
        val expected = HY_MT_SPEC.expectedSha256 ?: return@withContext true
        runCatching {
            ModelSecurity.sha256Hex(file).equals(expected, ignoreCase = true)
        }.getOrDefault(false)
    }

    fun refreshStatus() {
        _state.value = _state.value.copy(
            asrRuReady = resolveRuAsrFile() != null,
            asrZhReady = resolveZhAsrFile() != null,
            vadReady = resolveVadFile() != null,
            lidReady = resolveLidFile() != null,
            hyMtReady = resolveHyMtFile() != null,
            legacyHyMt15Present = resolveLegacyHyMt15File() != null,
            ttsZhReady = resolveTtsPaths(TTS_ZH_SPEC) != null,
            ttsRuReady = resolveTtsPaths(TTS_RU_SPEC) != null,
            freeStorageBytes = computeFreeStorageBytes()
        )
    }

    fun cancelActiveDownload() {
        cancelRequested = true
    }

    suspend fun downloadAllMissing(offlineOnly: Boolean): Boolean {
        if (offlineOnly) {
            _state.value = _state.value.copy(
                lastError = "Включён режим «Полностью офлайн». Отключите его, чтобы скачать модели перед вылетом."
            )
            return false
        }
        var allOk = true
        for (spec in ALL_DOWNLOADABLE) {
            val alreadyPresent = when (spec.id) {
                HY_MT_SPEC.id -> resolveHyMtFile() != null
                TTS_ZH_SPEC.id -> resolveTtsPaths(TTS_ZH_SPEC) != null
                TTS_RU_SPEC.id -> resolveTtsPaths(TTS_RU_SPEC) != null
                else -> false
            }
            if (!alreadyPresent) {
                val ok = downloadAsset(spec, offlineOnly = false)
                if (!ok) {
                    allOk = false
                    break
                }
            }
        }
        refreshStatus()
        return allOk
    }

    suspend fun downloadAsset(spec: OfflineAssetSpec, offlineOnly: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (offlineOnly) {
            _state.value = _state.value.copy(
                lastError = "Режим «Полностью офлайн» активен — загрузка из сети заблокирована."
            )
            return@withContext false
        }
        if (!ModelSecurity.isAllowedDownloadUrl(spec.url)) {
            _state.value = _state.value.copy(lastError = "Недоверенный адрес загрузки: ${spec.url}")
            return@withContext false
        }

        cancelRequested = false
        _state.value = _state.value.copy(
            activeDownloadId = spec.id,
            activeDownloadTitle = spec.title,
            downloadedBytes = 0L,
            totalBytes = spec.expectedBytes,
            stageMessage = "Скачивание: ${spec.title}…",
            lastError = null
        )

        val candidateUrls = listOf(spec.url) + spec.mirrorUrls
        val tmpDownload = File(context.cacheDir, "${spec.id}-${UUID.randomUUID()}.part")
        try {
            var lastErr: Throwable? = null
            var downloaded = false
            for (url in candidateUrls) {
                if (cancelRequested) break
                if (!ModelSecurity.isAllowedDownloadUrl(url)) continue
                try {
                    if (tmpDownload.exists()) tmpDownload.delete()
                    downloadHttpsWithRedirects(url, tmpDownload, spec.expectedBytes)
                    downloaded = true
                    break
                } catch (err: Throwable) {
                    lastErr = err
                }
            }
            if (!downloaded && !cancelRequested) {
                throw lastErr ?: IllegalStateException("Не удалось скачать ${spec.title} ни с одного зеркала")
            }

            if (cancelRequested) {
                _state.value = _state.value.copy(lastError = "Загрузка отменена")
                return@withContext false
            }

            if (spec.expectedSha256 != null) {
                _state.value = _state.value.copy(stageMessage = "Проверка целостности (SHA-256)…")
                val actualHash = ModelSecurity.sha256Hex(tmpDownload)
                if (!actualHash.equals(spec.expectedSha256, ignoreCase = true)) {
                    throw ModelSecurityException("Контрольная сумма файла не совпала. Попробуйте скачать ещё раз.")
                }
            }

            if (spec.isTarBz2) {
                clearNativeLoadGuard(spec.id)
                _state.value = _state.value.copy(stageMessage = "Распаковка голоса…")
                val destDir = File(ttsDir, spec.fileName)
                val stagingDir = File(ttsDir, "${spec.fileName}.staging-${UUID.randomUUID()}")
                stagingDir.mkdirs()
                try {
                    extractTarBz2Safely(tmpDownload, stagingDir)
                    if (destDir.exists()) destDir.deleteRecursively()
                    if (!stagingDir.renameTo(destDir)) {
                        stagingDir.copyRecursively(destDir, overwrite = true)
                        stagingDir.deleteRecursively()
                    }
                } catch (t: Throwable) {
                    stagingDir.deleteRecursively()
                    throw t
                }
            } else {
                clearNativeLoadGuard("hymt")
                val dest = File(translateDir, spec.fileName)
                if (dest.exists()) dest.delete()
                if (!tmpDownload.renameTo(dest)) {
                    tmpDownload.copyTo(dest, overwrite = true)
                    tmpDownload.delete()
                }
            }

            refreshStatus()
            true
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                lastError = t.message ?: "Ошибка загрузки ${spec.title}"
            )
            false
        } finally {
            if (tmpDownload.exists()) tmpDownload.delete()
            _state.value = _state.value.copy(
                activeDownloadId = null,
                activeDownloadTitle = null,
                stageMessage = null
            )
            refreshStatus()
        }
    }

    fun deleteAsset(spec: OfflineAssetSpec) {
        if (spec.isTarBz2) {
            File(ttsDir, spec.fileName).deleteRecursively()
        } else {
            File(translateDir, spec.fileName).delete()
        }
        refreshStatus()
    }

    private fun downloadHttpsWithRedirects(initialUrl: String, destFile: File, fallbackTotal: Long) {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            if (!ModelSecurity.isAllowedDownloadUrl(currentUrl)) {
                throw ModelSecurityException("Редирект на неразрешённый хост: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "GovorunTravel-Android/2.0")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Пустой редирект ($code)")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("Сервер вернул код HTTP $code")
                }

                val contentLen = conn.contentLengthLong.takeIf { it > 0L } ?: fallbackTotal
                _state.value = _state.value.copy(totalBytes = contentLen, downloadedBytes = 0L)

                conn.inputStream.use { input ->
                    FileOutputStream(destFile).use { out ->
                        val buf = ByteArray(131_072)
                        var copied = 0L
                        var lastEmit = 0L
                        while (true) {
                            if (cancelRequested) return
                            val n = input.read(buf)
                            if (n <= 0) break
                            copied += n
                            if (copied > ModelSecurity.MAX_GGUF_BYTES) {
                                throw ModelSecurityException("Размер скачиваемого файла превышает лимит безопасности.")
                            }
                            out.write(buf, 0, n)
                            if (copied - lastEmit >= 512_000L || copied == contentLen) {
                                lastEmit = copied
                                _state.value = _state.value.copy(downloadedBytes = copied)
                            }
                        }
                        _state.value = _state.value.copy(downloadedBytes = copied)
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Слишком много перенаправлений при загрузке")
    }

    private fun extractTarBz2Safely(archive: File, destDir: File) {
        var totalWritten = 0L
        FileInputStream(archive).use { fis ->
            BufferedInputStream(fis, 65_536).use { bis ->
                BZip2CompressorInputStream(bis).use { bzIn ->
                    TarArchiveInputStream(bzIn).use { tarIn ->
                        val buf = ByteArray(65_536)
                        while (true) {
                            val entry = tarIn.nextEntry ?: break
                            val safeTarget = ModelSecurity.safeChildFile(destDir, entry.name)
                                ?: throw ModelSecurityException("Опасный путь в архиве: ${entry.name}")
                            if (entry.isDirectory) {
                                safeTarget.mkdirs()
                            } else if (entry.isFile) {
                                safeTarget.parentFile?.mkdirs()
                                FileOutputStream(safeTarget).use { out ->
                                    while (true) {
                                        val n = tarIn.read(buf)
                                        if (n <= 0) break
                                        totalWritten += n
                                        if (totalWritten > ModelSecurity.MAX_TAR_UNPACKED_BYTES) {
                                            throw ModelSecurityException("Распакованный архив превышает допустимый размер.")
                                        }
                                        out.write(buf, 0, n)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
