package ru.sinitsada.govorun.travel.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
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
    val dataDir: String
)

data class OfflineAssetsState(
    val asrRuReady: Boolean = false,
    val asrZhReady: Boolean = false,
    val vadReady: Boolean = false,
    val hyMtReady: Boolean = false,
    val ttsZhReady: Boolean = false,
    val ttsRuReady: Boolean = false,
    val activeDownloadId: String? = null,
    val activeDownloadTitle: String? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val stageMessage: String? = null,
    val lastError: String? = null
) {
    val asrBothReady: Boolean get() = asrRuReady && asrZhReady && vadReady
    val ttsBothReady: Boolean get() = ttsZhReady && ttsRuReady
    val isFullyReadyForChina: Boolean get() = asrBothReady && hyMtReady && ttsBothReady

    val downloadFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Manages all 100% offline assets:
 *  - Bundled in APK: tinyasr RU (`en-ru-uk.tzf`), ZH (`zh.tzf`), `silero_vad.onnx`, ML Kit Chinese OCR
 *  - Downloaded once before the trip (Wi-Fi):
 *      1. Tencent HY-MT1.5-1.8B Q4_K_M GGUF (1.13 GB, SHA-256 verified)
 *      2. Sherpa-ONNX Piper Chinese voice (`vits-piper-zh_CN-huayan-medium`)
 *      3. Sherpa-ONNX Piper Russian voice (`vits-piper-ru_RU-irina-medium`)
 */
class OfflineModelManager(private val context: Context) {

    companion object {
        val HY_MT_SPEC = OfflineAssetSpec(
            id = "hymt_q4km",
            title = "Нейросеть-переводчик HY-MT1.5 (RU ↔ ZH)",
            subtitle = "Tencent HY-MT1.5-1.8B (Q4_K_M) — прямой перевод речи и меню без интернета",
            url = "https://huggingface.co/tencent/HY-MT1.5-1.8B-GGUF/resolve/main/HY-MT1.5-1.8B-Q4_K_M.gguf",
            fileName = "HY-MT1.5-1.8B-Q4_K_M.gguf",
            expectedBytes = 1_133_080_512L,
            expectedSha256 = "4383ac0c3c8e476de98ff979c2a3f069f8c4fb385e7860cf2d28da896cc477c7",
            isTarBz2 = false
        )

        val TTS_ZH_SPEC = OfflineAssetSpec(
            id = "tts_zh_huayan",
            title = "Китайский голос (озвучка Piper)",
            subtitle = "Женский голос Mandarin (huayan-medium) — для разговора с китайцами",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-zh_CN-huayan-medium.tar.bz2",
            fileName = "tts_zh",
            expectedBytes = 67_255_926L,
            expectedSha256 = null,
            isTarBz2 = true
        )

        val TTS_RU_SPEC = OfflineAssetSpec(
            id = "tts_ru_irina",
            title = "Русский голос (озвучка Piper)",
            subtitle = "Женский голос (irina-medium) — озвучивает ответы собеседника по-русски",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ru_RU-irina-medium.tar.bz2",
            fileName = "tts_ru",
            expectedBytes = 67_153_308L,
            expectedSha256 = null,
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
        val bundled = listOf("en-ru-uk.tzf", "zh.tzf", "silero_vad.onnx")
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

    fun resolveHyMtFile(): File? =
        File(translateDir, HY_MT_SPEC.fileName).takeIf { it.exists() && it.length() > 50_000_000L }

    fun resolveTtsPaths(spec: OfflineAssetSpec): TtsModelPaths? {
        val dir = File(ttsDir, spec.fileName)
        if (!dir.exists() || !dir.isDirectory) return null
        val onnx = dir.walkTopDown().firstOrNull { it.isFile && it.name.endsWith(".onnx") } ?: return null
        val tokens = dir.walkTopDown().firstOrNull { it.isFile && it.name == "tokens.txt" } ?: return null
        val espeak = dir.walkTopDown().firstOrNull { it.isDirectory && it.name == "espeak-ng-data" }
        return TtsModelPaths(
            modelOnnx = onnx.absolutePath,
            tokensTxt = tokens.absolutePath,
            dataDir = espeak?.absolutePath ?: ""
        )
    }

    fun refreshStatus() {
        _state.value = _state.value.copy(
            asrRuReady = resolveRuAsrFile() != null,
            asrZhReady = resolveZhAsrFile() != null,
            vadReady = resolveVadFile() != null,
            hyMtReady = resolveHyMtFile() != null,
            ttsZhReady = resolveTtsPaths(TTS_ZH_SPEC) != null,
            ttsRuReady = resolveTtsPaths(TTS_RU_SPEC) != null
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

        val tmpDownload = File(context.cacheDir, "${spec.id}-${UUID.randomUUID()}.part")
        try {
            downloadHttpsWithRedirects(spec.url, tmpDownload, spec.expectedBytes)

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
                setRequestProperty("User-Agent", "GovorunTravel-Android/1.0")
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
