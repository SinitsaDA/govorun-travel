package ru.sinitsada.govorun.travel.asr

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.TravelLanguage

data class DualAsrState(
    val isLoading: Boolean = false,
    val ruReady: Boolean = false,
    val zhReady: Boolean = false,
    val error: String? = null
) {
    val bothReady: Boolean get() = ruReady && zhReady
}

/**
 * Keeps BOTH `en-ru-uk.tzf` (~46 MB RAM) and `zh.tzf` (~46 MB RAM) resident in memory
 * simultaneously for instant 0 ms language switching during live RU <-> ZH conversations.
 */
class DualAsrManager(private val modelManager: OfflineModelManager) {
    private val ruEngine = TinyAsrEngine("ru")
    private val zhEngine = TinyAsrEngine("zh")

    private var activeLang: TravelLanguage? = null

    private val _state = MutableStateFlow(DualAsrState())
    val state: StateFlow<DualAsrState> = _state.asStateFlow()

    val ruLiveTranscript: StateFlow<LiveTranscript> = ruEngine.liveTranscript
    val zhLiveTranscript: StateFlow<LiveTranscript> = zhEngine.liveTranscript

    suspend fun loadBothIfAvailable() {
        if (_state.value.isLoading) return
        _state.value = _state.value.copy(isLoading = true, error = null)
        try {
            val vad = modelManager.resolveVadFile()
                ?: throw IllegalStateException("Не найден файл silero_vad.onnx")
            val ruFile = modelManager.resolveRuAsrFile()
            val zhFile = modelManager.resolveZhAsrFile()

            if (ruFile != null && !ruEngine.isReady.value) {
                ruEngine.load(ruFile, vad)
            }
            if (zhFile != null && !zhEngine.isReady.value) {
                zhEngine.load(zhFile, vad)
            }
            _state.value = DualAsrState(
                isLoading = false,
                ruReady = ruEngine.isReady.value,
                zhReady = zhEngine.isReady.value,
                error = null
            )
        } catch (t: Throwable) {
            _state.value = DualAsrState(
                isLoading = false,
                ruReady = ruEngine.isReady.value,
                zhReady = zhEngine.isReady.value,
                error = t.message ?: "Ошибка загрузки распознавания речи"
            )
        }
    }

    suspend fun startListening(language: TravelLanguage) {
        activeLang = language
        when (language) {
            TravelLanguage.RU -> ruEngine.startLiveSession(languageCode = "ru", beamWidth = 4)
            TravelLanguage.ZH -> zhEngine.startLiveSession(languageCode = "zh", beamWidth = 4)
        }
    }

    fun pushChunk(chunk: FloatArray) {
        when (activeLang) {
            TravelLanguage.RU -> ruEngine.pushLiveChunk(chunk)
            TravelLanguage.ZH -> zhEngine.pushLiveChunk(chunk)
            null -> Unit
        }
    }

    suspend fun finishListening(): TranscriptionResult {
        val lang = activeLang ?: return TranscriptionResult("", "", 0L)
        activeLang = null
        return when (lang) {
            TravelLanguage.RU -> ruEngine.finishLiveSession()
            TravelLanguage.ZH -> zhEngine.finishLiveSession()
        }
    }

    suspend fun cancelListening() {
        val lang = activeLang
        activeLang = null
        when (lang) {
            TravelLanguage.RU -> ruEngine.cancelLiveSession()
            TravelLanguage.ZH -> zhEngine.cancelLiveSession()
            null -> Unit
        }
    }

    fun release() {
        ruEngine.release()
        zhEngine.release()
    }
}
