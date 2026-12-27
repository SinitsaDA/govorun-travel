package ru.sinitsada.govorun.travel.data

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import ru.sinitsada.govorun.travel.BuildConfig
import ru.sinitsada.govorun.travel.model.OfflineAssetSpec
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

@Serializable
data class AsrRemoteUpdate(
    val id: String,
    val fileName: String,
    val unpackedName: String,
    val sizeBytes: Long,
    val sha: String,
    val downloadUrl: String
)

@Serializable
private data class BundledAsrBuildInfo(
    val tinyasrCommit: String = ModelSecurity.PINNED_TINYASR_COMMIT,
    val bundledRuModelSha: String? = null,
    val bundledZhModelSha: String? = null,
    val bundledVadSha: String? = null,
    val bundledLidSha: String? = null
)

@Serializable
private data class InstalledAsrEntry(
    val sha: String? = null,
    val isBundled: Boolean = true
)

@Serializable
private data class AsrManifest(
    val installed: Map<String, InstalledAsrEntry> = emptyMap(),
    val remoteUpdates: List<AsrRemoteUpdate> = emptyList(),
    val lastCheckedAtMs: Long = 0L
)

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
    val legacyModelsPresent: Boolean = false,
    val ttsZhReady: Boolean = false,
    val ttsRuReady: Boolean = false,
    val blockedNativeKeys: Set<String> = emptySet(),
    val remoteAsrUpdates: List<AsrRemoteUpdate> = emptyList(),
    val isCheckingAsrUpdates: Boolean = false,
    val asrUpdateBanner: String? = null,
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
 *  - Bundled in APK (and safely updatable from pinned tinyasr commit): `en-ru-uk.tzf`, `zh.tzf`, `silero_vad.onnx`, `tinylid.bin`
 *  - Downloaded once before the trip (Wi-Fi), ALL SHA-256 verified:
 *      1. Tencent Hy-MT3-1.8B Q4_K_M GGUF (~1.35 GB)
 *      2. Sherpa-ONNX Piper int8 Chinese voice (`vits-piper-zh_CN-xiao_ya-medium-int8`, ~13 MB)
 *      3. Sherpa-ONNX Piper int8 Russian voice (`vits-piper-ru_RU-irina-medium-int8`, ~20 MB)
 */
class OfflineModelManager(private val context: Context) {

    companion object {
        private const val LEGACY_HY_MT_15_FILE = "HY-MT1.5-1.8B-Q4_K_M.gguf"
        private const val CRASH_GUARD_THRESHOLD = 2

        private val TRACKED_ASR_FILES = listOf(
            "en-ru-uk" to "en-ru-uk.tzf",
            "zh" to "zh.tzf",
            "silero_vad" to "silero_vad.onnx",
            "tinylid" to "tinylid.bin"
        )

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

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val asrDir: File = File(context.filesDir, "asr_models").apply { mkdirs() }
    val translateDir: File = File(context.filesDir, "translate_models").apply { mkdirs() }
    val ttsDir: File = File(context.filesDir, "tts_models").apply { mkdirs() }
    private val asrManifestFile: File = File(asrDir, "manifest.json")

    private val manifestLock = Any()
    private val buildInfo: BundledAsrBuildInfo = loadBuildInfo()
    private var asrManifest: AsrManifest = loadAsrManifest()

    private val _state = MutableStateFlow(OfflineAssetsState())
    val state: StateFlow<OfflineAssetsState> = _state.asStateFlow()

    @Volatile
    private var cancelRequested = false

    init {
        pruneOldGuardFiles()
        _state.value = _state.value.copy(remoteAsrUpdates = asrManifest.remoteUpdates)
        refreshStatus()
    }

    private fun loadBuildInfo(): BundledAsrBuildInfo = runCatching {
        context.assets.open("TinyASRBuildInfo.json").bufferedReader(Charsets.UTF_8).use {
            json.decodeFromString<BundledAsrBuildInfo>(it.readText())
        }
    }.getOrDefault(BundledAsrBuildInfo())

    private fun bundledShaFor(id: String): String? = when (id) {
        "en-ru-uk" -> buildInfo.bundledRuModelSha
        "zh" -> buildInfo.bundledZhModelSha
        "silero_vad" -> buildInfo.bundledVadSha
        "tinylid" -> buildInfo.bundledLidSha
        else -> null
    }

    private fun loadAsrManifest(): AsrManifest {
        if (!asrManifestFile.exists()) return AsrManifest()
        return runCatching {
            json.decodeFromString<AsrManifest>(asrManifestFile.readText())
        }.getOrDefault(AsrManifest())
    }

    private fun saveAsrManifestLocked() {
        runCatching {
            val payload = json.encodeToString(asrManifest)
            val tmp = File(asrDir, "manifest.json.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(asrManifestFile)) {
                asrManifestFile.writeText(payload)
                tmp.delete()
            }
        }
    }

    suspend fun ensureBundledAsrExtracted() = withContext(Dispatchers.IO) {
        for ((id, name) in TRACKED_ASR_FILES) {
            val target = File(asrDir, name)
            val bundledSha = bundledShaFor(id)
            val entry = synchronized(manifestLock) { asrManifest.installed[id] }
            val needsOverwrite = bundledSha != null && entry != null &&
                entry.isBundled && !bundledSha.equals(entry.sha, ignoreCase = true)
            if (target.exists() && target.length() > 1024 && !needsOverwrite) {
                if (entry == null && bundledSha != null) {
                    synchronized(manifestLock) {
                        val next = asrManifest.installed.toMutableMap()
                        next[id] = InstalledAsrEntry(sha = bundledSha, isBundled = true)
                        asrManifest = asrManifest.copy(installed = next)
                        saveAsrManifestLocked()
                    }
                }
                continue
            }
            val tmp = File(asrDir, "$name.tmp-${UUID.randomUUID()}")
            try {
                context.assets.open("models/$name").use { input ->
                    FileOutputStream(tmp).use { out ->
                        input.copyTo(out, bufferSize = 65_536)
                    }
                }
                if (tmp.exists() && tmp.length() > 1024) {
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    synchronized(manifestLock) {
                        val next = asrManifest.installed.toMutableMap()
                        next[id] = InstalledAsrEntry(sha = bundledSha, isBundled = true)
                        asrManifest = asrManifest.copy(installed = next)
                        saveAsrManifestLocked()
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

    suspend fun checkAsrModelUpdates(offlineOnly: Boolean, silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (offlineOnly) return@withContext
        if (_state.value.isCheckingAsrUpdates) return@withContext

        _state.value = _state.value.copy(isCheckingAsrUpdates = true)
        try {
            val refCommit = buildInfo.tinyasrCommit.takeIf { it.length >= 7 } ?: ModelSecurity.PINNED_TINYASR_COMMIT
            val apiUrl = "https://api.github.com/repos/dkaraush/tinyasr/contents/models?ref=$refCommit"
            val body = fetchTextHttps(apiUrl)
            val items = json.parseToJsonElement(body).jsonArray
            val trackedByGz = TRACKED_ASR_FILES.associate { (id, unpacked) -> "$unpacked.gz" to (id to unpacked) }
            val updates = mutableListOf<AsrRemoteUpdate>()

            for (el in items) {
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                val mapping = trackedByGz[name] ?: continue
                val (id, unpacked) = mapping
                val sha = obj["sha"]?.jsonPrimitive?.content.orEmpty()
                val dl = obj["download_url"]?.jsonPrimitive?.content.orEmpty()
                val size = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                if (!ModelSecurity.isValidSha1Hex(sha) || !ModelSecurity.isAllowedDownloadUrl(dl)) continue

                val localSha = synchronized(manifestLock) {
                    asrManifest.installed[id]?.sha ?: bundledShaFor(id)
                }
                if (localSha.isNullOrBlank() || !localSha.equals(sha, ignoreCase = true)) {
                    updates.add(
                        AsrRemoteUpdate(
                            id = id,
                            fileName = name,
                            unpackedName = unpacked,
                            sizeBytes = size,
                            sha = sha,
                            downloadUrl = dl
                        )
                    )
                }
            }

            synchronized(manifestLock) {
                asrManifest = asrManifest.copy(
                    remoteUpdates = updates,
                    lastCheckedAtMs = System.currentTimeMillis()
                )
                saveAsrManifestLocked()
            }
            _state.value = _state.value.copy(
                remoteAsrUpdates = updates,
                asrUpdateBanner = when {
                    updates.isNotEmpty() -> "Доступны обновления моделей речи (${updates.size})."
                    !silent -> "Модели речи RU/ZH/VAD/LID актуальны (ABI v9)."
                    else -> null
                }
            )
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (!silent) {
                _state.value = _state.value.copy(
                    asrUpdateBanner = "Не удалось проверить обновления моделей речи."
                )
            }
        } finally {
            _state.value = _state.value.copy(isCheckingAsrUpdates = false)
        }
    }

    suspend fun downloadAndInstallAsrUpdate(
        update: AsrRemoteUpdate,
        offlineOnly: Boolean,
        validatePair: suspend (File, File) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        if (offlineOnly) {
            _state.value = _state.value.copy(lastError = "Режим «Полностью офлайн» активен.")
            return@withContext false
        }
        if (_state.value.activeDownloadId != null) return@withContext false
        if (!ModelSecurity.isValidSha1Hex(update.sha) || !ModelSecurity.isAllowedDownloadUrl(update.downloadUrl)) {
            _state.value = _state.value.copy(lastError = "Недоверенный адрес или хэш модели.")
            return@withContext false
        }
        val finalTarget = ModelSecurity.safeChildFile(asrDir, update.unpackedName) ?: return@withContext false

        cancelRequested = false
        _state.value = _state.value.copy(
            activeDownloadId = "asr_${update.id}",
            activeDownloadTitle = "Модель речи ${update.id}",
            downloadedBytes = 0L,
            totalBytes = update.sizeBytes.coerceAtLeast(1L),
            stageMessage = "Скачивание модели ${update.id}…",
            lastError = null
        )

        val tmpGz = File(context.cacheDir, "asr-${update.id}-${UUID.randomUUID()}.gz.part")
        val tmpUnpacked = File(asrDir, "${update.unpackedName}.stage-${UUID.randomUUID()}")
        try {
            downloadHttpsWithRedirects(
                initialUrl = update.downloadUrl,
                destFile = tmpGz,
                fallbackTotal = update.sizeBytes,
                maxBytes = ModelSecurity.MAX_MODEL_GZ_BYTES
            )
            if (cancelRequested) {
                _state.value = _state.value.copy(lastError = "Загрузка отменена")
                return@withContext false
            }

            _state.value = _state.value.copy(stageMessage = "Проверка целостности (Git SHA-1)…")
            val actualSha = ModelSecurity.computeGitBlobSha1(tmpGz)
            if (!actualSha.equals(update.sha, ignoreCase = true)) {
                throw ModelSecurityException("Контрольная сумма модели ${update.id} не совпала.")
            }

            _state.value = _state.value.copy(stageMessage = "Распаковка модели ${update.id}…")
            FileInputStream(tmpGz).use { input ->
                ModelSecurity.gunzipWithLimit(input, tmpUnpacked, ModelSecurity.MAX_MODEL_UNPACKED_BYTES)
            }

            _state.value = _state.value.copy(stageMessage = "Проверка совместимости (ABI v9)…")
            when (update.id) {
                "silero_vad" -> {
                    val asr = resolveRuAsrFile() ?: resolveZhAsrFile()
                    if (asr != null) validatePair(asr, tmpUnpacked)
                }
                "en-ru-uk", "zh" -> {
                    val vad = resolveVadFile()
                    if (vad != null) validatePair(tmpUnpacked, vad)
                }
            }

            if (!tmpUnpacked.renameTo(finalTarget)) {
                tmpUnpacked.copyTo(finalTarget, overwrite = true)
                tmpUnpacked.delete()
            }

            synchronized(manifestLock) {
                val nextInstalled = asrManifest.installed.toMutableMap()
                nextInstalled[update.id] = InstalledAsrEntry(sha = update.sha, isBundled = false)
                val nextUpdates = asrManifest.remoteUpdates.filterNot { it.id == update.id }
                asrManifest = asrManifest.copy(installed = nextInstalled, remoteUpdates = nextUpdates)
                saveAsrManifestLocked()
            }
            _state.value = _state.value.copy(
                remoteAsrUpdates = synchronized(manifestLock) { asrManifest.remoteUpdates },
                asrUpdateBanner = "Модель «${update.id}» проверена и обновлена."
            )
            refreshStatus()
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            _state.value = _state.value.copy(
                lastError = t.message ?: "Ошибка обновления модели ${update.id}"
            )
            false
        } finally {
            if (tmpGz.exists()) tmpGz.delete()
            if (tmpUnpacked.exists()) tmpUnpacked.delete()
            _state.value = _state.value.copy(
                activeDownloadId = null,
                activeDownloadTitle = null,
                stageMessage = null
            )
            refreshStatus()
        }
    }

    fun resolveRuAsrFile(): File? = File(asrDir, "en-ru-uk.tzf").takeIf { it.exists() && it.length() > 1024 }
    fun resolveZhAsrFile(): File? = File(asrDir, "zh.tzf").takeIf { it.exists() && it.length() > 1024 }
    fun resolveVadFile(): File? = File(asrDir, "silero_vad.onnx").takeIf { it.exists() && it.length() > 1024 }
    fun resolveLidFile(): File? = File(asrDir, "tinylid.bin").takeIf { it.exists() && it.length() > 1024 }

    fun resolveHyMtFile(): File? =
        File(translateDir, HY_MT_SPEC.fileName).takeIf { it.exists() && it.length() > 500_000_000L }

    fun resolveLegacyHyMt15File(): File? =
        File(translateDir, LEGACY_HY_MT_15_FILE).takeIf { it.exists() && it.length() > 1_000_000L }

    fun hasLegacyModels(): Boolean =
        resolveLegacyHyMt15File() != null ||
            File(ttsDir, "tts_zh").exists() ||
            File(ttsDir, "tts_ru").exists()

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

    // Native crash-loop guard: blocks only after CRASH_GUARD_THRESHOLD consecutive incomplete loads
    // so a single force-stop during a slow first warmup never permanently disables a voice.
    private fun guardFile(key: String): File =
        File(context.noBackupFilesDir, "native_guard_${key}_v${BuildConfig.VERSION_CODE}.flag")

    private fun pruneOldGuardFiles() {
        runCatching {
            val suffix = "_v${BuildConfig.VERSION_CODE}.flag"
            context.noBackupFilesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("native_guard_") && f.name.endsWith(".flag") && !f.name.endsWith(suffix)) {
                    f.delete()
                }
            }
        }
    }

    private fun guardCount(key: String): Int = runCatching {
        val f = guardFile(key)
        if (!f.exists()) 0 else f.readText().trim().toIntOrNull() ?: CRASH_GUARD_THRESHOLD
    }.getOrDefault(0)

    fun isNativeLoadBlockedByCrash(key: String): Boolean = guardCount(key) >= CRASH_GUARD_THRESHOLD

    fun markNativeLoadStarted(key: String) {
        runCatching {
            val next = guardCount(key) + 1
            guardFile(key).writeText(next.toString())
            refreshStatus()
        }
    }

    fun markNativeLoadSucceeded(key: String) {
        runCatching {
            guardFile(key).delete()
            refreshStatus()
        }
    }

    fun clearNativeLoadGuard(key: String) {
        runCatching {
            guardFile(key).delete()
            refreshStatus()
        }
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
        val blocked = mutableSetOf<String>()
        if (isNativeLoadBlockedByCrash("hymt")) blocked.add(HY_MT_SPEC.id)
        if (isNativeLoadBlockedByCrash(TTS_ZH_SPEC.id)) blocked.add(TTS_ZH_SPEC.id)
        if (isNativeLoadBlockedByCrash(TTS_RU_SPEC.id)) blocked.add(TTS_RU_SPEC.id)

        _state.value = _state.value.copy(
            asrRuReady = resolveRuAsrFile() != null,
            asrZhReady = resolveZhAsrFile() != null,
            vadReady = resolveVadFile() != null,
            lidReady = resolveLidFile() != null,
            hyMtReady = resolveHyMtFile() != null,
            legacyModelsPresent = hasLegacyModels(),
            ttsZhReady = resolveTtsPaths(TTS_ZH_SPEC) != null,
            ttsRuReady = resolveTtsPaths(TTS_RU_SPEC) != null,
            blockedNativeKeys = blocked,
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
        if (_state.value.activeDownloadId != null) return@withContext false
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
        val maxBytes = if (spec.isTarBz2) ModelSecurity.MAX_TTS_ARCHIVE_BYTES else ModelSecurity.MAX_GGUF_BYTES
        val stageParent = if (spec.isTarBz2) context.cacheDir else translateDir
        val tmpDownload = File(stageParent, "${spec.id}-${UUID.randomUUID()}.part")
        try {
            var lastErr: Throwable? = null
            var downloaded = false
            for (url in candidateUrls) {
                if (cancelRequested) break
                if (!ModelSecurity.isAllowedDownloadUrl(url)) continue
                try {
                    if (tmpDownload.exists()) tmpDownload.delete()
                    downloadHttpsWithRedirects(url, tmpDownload, spec.expectedBytes, maxBytes)
                    downloaded = true
                    break
                } catch (err: Throwable) {
                    if (err is CancellationException) throw err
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
                _state.value = _state.value.copy(stageMessage = "Распаковка голоса…")
                val destDir = File(ttsDir, spec.fileName)
                val stagingDir = File(ttsDir, "${spec.fileName}.staging-${UUID.randomUUID()}")
                val backupDir = File(ttsDir, "${spec.fileName}.old-${UUID.randomUUID()}")
                stagingDir.mkdirs()
                try {
                    extractTarBz2Safely(tmpDownload, stagingDir)
                    val hadOld = destDir.exists()
                    if (hadOld) destDir.renameTo(backupDir)
                    if (!stagingDir.renameTo(destDir)) {
                        stagingDir.copyRecursively(destDir, overwrite = true)
                        stagingDir.deleteRecursively()
                    }
                    if (backupDir.exists()) backupDir.deleteRecursively()
                } catch (t: Throwable) {
                    stagingDir.deleteRecursively()
                    if (!destDir.exists() && backupDir.exists()) {
                        backupDir.renameTo(destDir)
                    }
                    throw t
                }
                clearNativeLoadGuard(spec.id)
            } else {
                val dest = File(translateDir, spec.fileName)
                if (!tmpDownload.renameTo(dest)) {
                    if (dest.exists()) dest.delete()
                    tmpDownload.copyTo(dest, overwrite = true)
                    tmpDownload.delete()
                }
                clearNativeLoadGuard("hymt")
            }

            refreshStatus()
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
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
            clearNativeLoadGuard(spec.id)
        } else {
            File(translateDir, spec.fileName).delete()
            clearNativeLoadGuard("hymt")
        }
        refreshStatus()
    }

    private fun fetchTextHttps(initialUrl: String): String {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            if (!ModelSecurity.isAllowedDownloadUrl(currentUrl)) {
                throw ModelSecurityException("Неразрешённый адрес: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GovorunTravel-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Пустой редирект")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("HTTP $code")
                }
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                conn.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > ModelSecurity.MAX_TEXT_BYTES) {
                            throw ModelSecurityException("Ответ сервера превышает лимит безопасности.")
                        }
                        out.write(buf, 0, n)
                    }
                }
                return out.toString(Charsets.UTF_8.name())
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Слишком много редиректов")
    }

    private fun downloadHttpsWithRedirects(
        initialUrl: String,
        destFile: File,
        fallbackTotal: Long,
        maxBytes: Long
    ) {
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
                setRequestProperty("User-Agent", "GovorunTravel-Android/${BuildConfig.VERSION_NAME}")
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

                val rawLen = conn.contentLengthLong
                if (rawLen > maxBytes) {
                    throw ModelSecurityException("Размер скачиваемого файла превышает лимит безопасности.")
                }
                val contentLen = rawLen.takeIf { it > 0L } ?: fallbackTotal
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
                            if (copied > maxBytes) {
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
