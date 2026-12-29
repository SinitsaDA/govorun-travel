package ru.sinitsada.govorun.travel.asr

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.TravelLanguage
import java.io.File
import java.util.concurrent.Executors

data class DualAsrState(
    val isLoading: Boolean = false,
    val ruReady: Boolean = false,
    val zhReady: Boolean = false,
    val vadReady: Boolean = false,
    val lidReady: Boolean = false,
    val error: String? = null
) {
    val bothReady: Boolean get() = ruReady && zhReady
    val handsFreeReady: Boolean get() = ruReady && zhReady && vadReady && lidReady
}

data class LidDetectionResult(
    val bestLang: TravelLanguage?,
    val probRu: Float,
    val probZh: Float,
    val probOther: Float,
    val speechSeconds: Float
)

/**
 * Keeps BOTH `en-ru-uk.tzf` and `zh.tzf` plus lightweight Silero VAD + tinylid (~3.7 MB)
 * resident in memory for 0 ms language switching AND hands-free auto RU <-> ZH conversation.
 */
class DualAsrManager(private val modelManager: OfflineModelManager) {
    companion object {
        private const val MAX_LID_SAMPLES = 16_000 * 8 // cap LID analysis to last 8 s
    }

    private val ruEngine = TinyAsrEngine("ru")
    private val zhEngine = TinyAsrEngine("zh")

    private val auxExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "govorun-vad-lid").apply { priority = Thread.NORM_PRIORITY + 1 }
    }
    private val auxDispatcher = auxExecutor.asCoroutineDispatcher()

    @Volatile
    private var vadHandle: Long = 0L

    @Volatile
    private var lidHandle: Long = 0L

    @Volatile
    private var activeLang: TravelLanguage? = null

    private val loadMutex = Mutex()
    private val sessionMutex = Mutex()
    private val _state = MutableStateFlow(DualAsrState())
    val state: StateFlow<DualAsrState> = _state.asStateFlow()

    val ruLiveTranscript: StateFlow<LiveTranscript> = ruEngine.liveTranscript
    val zhLiveTranscript: StateFlow<LiveTranscript> = zhEngine.liveTranscript

    suspend fun loadBothIfAvailable(forceReload: Boolean = false) = loadMutex.withLock {
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val vadFile = modelManager.resolveVadFile()
                ?: throw IllegalStateException("silero_vad.onnx not found")
            val ruFile = modelManager.resolveRuAsrFile()
            val zhFile = modelManager.resolveZhAsrFile()
            val lidFile = modelManager.resolveLidFile()

            if (ruFile != null && (forceReload || !ruEngine.isReady.value)) {
                ruEngine.load(ruFile, vadFile)
            }
            if (zhFile != null && (forceReload || !zhEngine.isReady.value)) {
                zhEngine.load(zhFile, vadFile)
            }
            withContext(auxDispatcher) {
                if (forceReload && vadHandle != 0L) {
                    TinyAsrNative.nativeVadFree(vadHandle)
                    vadHandle = 0L
                }
                if (vadHandle == 0L) {
                    vadHandle = runCatching {
                        TinyAsrNative.nativeVadLoad(vadFile.absolutePath)
                    }.getOrDefault(0L)
                }
                if (forceReload && lidHandle != 0L) {
                    TinyAsrNative.nativeLidFree(lidHandle)
                    lidHandle = 0L
                }
                if (lidFile != null && lidHandle == 0L) {
                    lidHandle = runCatching {
                        TinyAsrNative.nativeLidLoad(lidFile.absolutePath, vadFile.absolutePath)
                    }.getOrDefault(0L)
                }
            }
            _state.value = DualAsrState(
                isLoading = false,
                ruReady = ruEngine.isReady.value,
                zhReady = zhEngine.isReady.value,
                vadReady = vadHandle != 0L,
                lidReady = lidHandle != 0L,
                error = null
            )
        } catch (ce: CancellationException) {
            _state.value = _state.value.copy(
                isLoading = false,
                ruReady = ruEngine.isReady.value,
                zhReady = zhEngine.isReady.value,
                vadReady = vadHandle != 0L,
                lidReady = lidHandle != 0L
            )
            throw ce
        } catch (t: Throwable) {
            _state.value = DualAsrState(
                isLoading = false,
                ruReady = ruEngine.isReady.value,
                zhReady = zhEngine.isReady.value,
                vadReady = vadHandle != 0L,
                lidReady = lidHandle != 0L,
                error = t.message ?: "ASR load failed"
            )
        }
    }

    suspend fun validatePair(asrFile: File, vadFile: File) {
        ruEngine.validatePair(asrFile, vadFile)
    }

    suspend fun startListening(language: TravelLanguage, contextPhrases: List<String> = emptyList()) =
        sessionMutex.withLock {
            val prev = activeLang
            if (prev != null && prev != language) {
                when (prev) {
                    TravelLanguage.RU -> ruEngine.cancelLiveSession()
                    TravelLanguage.ZH -> zhEngine.cancelLiveSession()
                }
            }
            activeLang = language
            try {
                when (language) {
                    TravelLanguage.RU -> ruEngine.startLiveSession(
                        languageCode = "ru",
                        beamWidth = 4,
                        contextPhrases = contextPhrases
                    )
                    TravelLanguage.ZH -> zhEngine.startLiveSession(
                        languageCode = "zh",
                        beamWidth = 4,
                        contextPhrases = contextPhrases
                    )
                }
            } catch (t: Throwable) {
                if (activeLang == language) activeLang = null
                throw t
            }
        }

    fun pushChunk(chunk: FloatArray) {
        when (activeLang) {
            TravelLanguage.RU -> ruEngine.pushLiveChunk(chunk)
            TravelLanguage.ZH -> zhEngine.pushLiveChunk(chunk)
            null -> Unit
        }
    }

    suspend fun finishListening(): TranscriptionResult = sessionMutex.withLock {
        val lang = activeLang ?: return@withLock TranscriptionResult("", "", 0L)
        try {
            when (lang) {
                TravelLanguage.RU -> ruEngine.finishLiveSession()
                TravelLanguage.ZH -> zhEngine.finishLiveSession()
            }
        } finally {
            if (activeLang == lang) activeLang = null
        }
    }

    suspend fun cancelListening() = sessionMutex.withLock {
        val lang = activeLang
        activeLang = null
        when (lang) {
            TravelLanguage.RU -> ruEngine.cancelLiveSession()
            TravelLanguage.ZH -> zhEngine.cancelLiveSession()
            null -> {
                ruEngine.cancelLiveSession()
                zhEngine.cancelLiveSession()
            }
        }
    }

    suspend fun transcribeFull(samples: FloatArray, language: TravelLanguage): TranscriptionResult {
        return when (language) {
            TravelLanguage.RU -> ruEngine.transcribeSamples(samples, "ru", beamWidth = 4)
            TravelLanguage.ZH -> zhEngine.transcribeSamples(samples, "zh", beamWidth = 4)
        }
    }

    suspend fun resetVad() = withContext(auxDispatcher) {
        val h = vadHandle
        if (h != 0L) TinyAsrNative.nativeVadReset(h)
    }

    suspend fun processVad(samples: FloatArray): Float = withContext(auxDispatcher) {
        val h = vadHandle
        if (h == 0L || samples.isEmpty()) 0f else TinyAsrNative.nativeVadProcess(h, samples)
    }

    suspend fun detectLanguageRuZh(samples: FloatArray): LidDetectionResult = withContext(auxDispatcher) {
        val h = lidHandle
        if (h == 0L || samples.isEmpty()) {
            return@withContext LidDetectionResult(null, 0f, 0f, 1f, 0f)
        }
        val slice = if (samples.size > MAX_LID_SAMPLES) {
            samples.copyOfRange(samples.size - MAX_LID_SAMPLES, samples.size)
        } else {
            samples
        }
        val arr = TinyAsrNative.nativeLidDetectRuZh(h, slice)
            ?: return@withContext LidDetectionResult(null, 0f, 0f, 1f, 0f)
        val bestStr = arr.getOrNull(0).orEmpty()
        val pRu = arr.getOrNull(1)?.toFloatOrNull() ?: 0f
        val pZh = arr.getOrNull(2)?.toFloatOrNull() ?: 0f
        val pOther = arr.getOrNull(3)?.toFloatOrNull() ?: 0f
        val sec = arr.getOrNull(4)?.toFloatOrNull() ?: 0f
        val best = when (bestStr) {
            "ru" -> TravelLanguage.RU
            "zh" -> TravelLanguage.ZH
            else -> null
        }
        LidDetectionResult(best, pRu, pZh, pOther, sec)
    }

    fun release() {
        ruEngine.release()
        zhEngine.release()
        auxExecutor.execute {
            val vh = vadHandle
            vadHandle = 0L
            if (vh != 0L) TinyAsrNative.nativeVadFree(vh)
            val lh = lidHandle
            lidHandle = 0L
            if (lh != 0L) TinyAsrNative.nativeLidFree(lh)
        }
        auxExecutor.shutdown()
    }
}
