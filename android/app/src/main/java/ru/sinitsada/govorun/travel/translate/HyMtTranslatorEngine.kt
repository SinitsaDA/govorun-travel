package ru.sinitsada.govorun.travel.translate

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.SanyaPhrasebook
import ru.sinitsada.govorun.travel.model.TravelLanguage
import java.util.concurrent.Executors

sealed class TranslatorState {
    data object NotDownloaded : TranslatorState()
    data object Idle : TranslatorState()
    data class Loading(val message: String = "Загружаю переводчик HY-MT1.5…") : TranslatorState()
    data object Ready : TranslatorState()
    data class Error(val message: String) : TranslatorState()
}

data class TranslationResult(
    val translatedText: String,
    val elapsedMs: Long,
    val usedPhrasebookCache: Boolean = false
)

class HyMtTranslatorEngine(
    private val context: Context,
    private val modelManager: OfflineModelManager
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "govorun-hymt").apply {
            priority = Thread.NORM_PRIORITY + 1
        }
    }
    private val dispatcher = executor.asCoroutineDispatcher()

    private val _state = MutableStateFlow<TranslatorState>(TranslatorState.Idle)
    val state: StateFlow<TranslatorState> = _state.asStateFlow()

    @Volatile
    private var backendInited = false

    suspend fun ensureLoaded(): Boolean = withContext(dispatcher) {
        val modelFile = modelManager.resolveHyMtFile()
        if (modelFile == null) {
            _state.value = TranslatorState.NotDownloaded
            return@withContext false
        }
        if (HyMtNative.nativeIsLoaded()) {
            _state.value = TranslatorState.Ready
            return@withContext true
        }
        _state.value = TranslatorState.Loading("Загружаю HY-MT1.5-1.8B в память…")
        try {
            if (!backendInited) {
                HyMtNative.nativeInit(context.applicationInfo.nativeLibraryDir)
                backendInited = true
            }
            // On Snapdragon 8 Elite / modern 8-core phones, 4–6 threads hit peak decode speed
            val rc = HyMtNative.nativeLoadModel(
                modelPath = modelFile.absolutePath,
                nCtx = 2048,
                nThreads = 4
            )
            if (rc != 0) {
                _state.value = TranslatorState.Error("Не удалось загрузить HY-MT1.5 (код $rc)")
                return@withContext false
            }
            _state.value = TranslatorState.Ready
            true
        } catch (t: Throwable) {
            _state.value = TranslatorState.Error(t.message ?: "Ошибка запуска переводчика")
            false
        }
    }

    suspend fun translate(
        text: String,
        sourceLang: TravelLanguage,
        targetLang: TravelLanguage,
        isMenuOcr: Boolean = false
    ): TranslationResult {
        val clean = text.trim()
        if (clean.isEmpty()) return TranslationResult("", 0L)

        // Instant 0 ms hit for exact phrasebook matches
        if (!isMenuOcr && sourceLang == TravelLanguage.RU && targetLang == TravelLanguage.ZH) {
            val cached = SanyaPhrasebook.quickExactMatchRuToZh(clean)
            if (cached != null) {
                return TranslationResult(
                    translatedText = cached.zh,
                    elapsedMs = 1L,
                    usedPhrasebookCache = true
                )
            }
        }

        val loaded = ensureLoaded()
        if (!loaded) {
            throw IllegalStateException("Сначала скачайте модель переводчика HY-MT1.5 на вкладке «Готовность».")
        }

        return withContext(dispatcher) {
            val startMs = SystemClock.elapsedRealtime()
            val prompt = if (isMenuOcr && targetLang == TravelLanguage.RU) {
                HyMtPromptBuilder.buildMenuOcrPrompt(clean)
            } else {
                HyMtPromptBuilder.buildTranslationPrompt(clean, sourceLang, targetLang)
            }
            val maxTokens = (clean.length * 3).coerceIn(64, 384)
            val rawBytes = HyMtNative.nativeTranslateUtf8(prompt.toByteArray(Charsets.UTF_8), maxTokens)
            val cleaned = HyMtPromptBuilder.cleanOutput(String(rawBytes, Charsets.UTF_8))
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            TranslationResult(
                translatedText = cleaned,
                elapsedMs = elapsed,
                usedPhrasebookCache = false
            )
        }
    }

    fun cancelCurrent() {
        runCatching { HyMtNative.nativeCancel() }
    }

    fun unload() {
        executor.execute {
            runCatching { HyMtNative.nativeUnload() }
            _state.value = if (modelManager.resolveHyMtFile() != null) {
                TranslatorState.Idle
            } else {
                TranslatorState.NotDownloaded
            }
        }
    }

    fun shutdown() {
        executor.execute {
            runCatching { HyMtNative.nativeShutdown() }
        }
        executor.shutdown()
    }
}
