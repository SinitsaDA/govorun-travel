package ru.sinitsada.govorun.travel.translate

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.SanyaPhrasebook
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage
import java.util.concurrent.Executors

sealed class TranslatorState {
    data object NotDownloaded : TranslatorState()
    data object Idle : TranslatorState()
    data class Loading(val message: String = "Loading Hy-MT3…") : TranslatorState()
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
    companion object {
        private const val TRANSLATE_TIMEOUT_MS = 35_000L
    }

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

    @Volatile
    private var lastUsedElapsedMs: Long = 0L

    suspend fun ensureLoaded(forceReload: Boolean = false): Boolean = withContext(dispatcher) {
        val modelFile = modelManager.resolveHyMtFile()
        if (modelFile == null) {
            runCatching { HyMtNative.nativeUnload() }
            _state.value = TranslatorState.NotDownloaded
            return@withContext false
        }
        if (HyMtNative.nativeIsLoaded()) {
            if (!forceReload) {
                _state.value = TranslatorState.Ready
                lastUsedElapsedMs = SystemClock.elapsedRealtime()
                return@withContext true
            }
            runCatching { HyMtNative.nativeUnload() }
        }
        if (modelManager.isNativeLoadBlockedByCrash("hymt")) {
            _state.value = TranslatorState.Error("Hy-MT3 load failed twice")
            return@withContext false
        }
        _state.value = TranslatorState.Loading("Loading Hy-MT3-1.8B…")
        try {
            modelManager.markNativeLoadStarted("hymt")
            if (!backendInited) {
                HyMtNative.nativeInit(context.applicationInfo.nativeLibraryDir)
                backendInited = true
            }
            val rc = HyMtNative.nativeLoadModel(
                modelPath = modelFile.absolutePath,
                nCtx = 2048,
                nThreads = 4
            )
            if (rc != 0) {
                modelManager.clearNativeLoadGuard("hymt")
                _state.value = TranslatorState.Error("Hy-MT3 load error ($rc)")
                return@withContext false
            }
            modelManager.markNativeLoadSucceeded("hymt")
            lastUsedElapsedMs = SystemClock.elapsedRealtime()
            _state.value = TranslatorState.Ready
            true
        } catch (ce: CancellationException) {
            modelManager.clearNativeLoadGuard("hymt")
            throw ce
        } catch (t: Throwable) {
            modelManager.clearNativeLoadGuard("hymt")
            _state.value = TranslatorState.Error(t.message ?: "Translator init error")
            false
        }
    }

    suspend fun translate(
        text: String,
        sourceLang: TravelLanguage,
        targetLang: TravelLanguage,
        isMenuOcr: Boolean = false,
        style: TranslationStyle = TranslationStyle.CONCISE,
        glossary: List<Pair<String, String>> = emptyList()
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
            throw IllegalStateException("Hy-MT3 model is not downloaded yet")
        }

        return coroutineScope {
            var timedOut = false
            val watchdog = launch {
                delay(TRANSLATE_TIMEOUT_MS)
                timedOut = true
                cancelCurrent()
            }
            try {
                withContext(dispatcher) {
                    val startMs = SystemClock.elapsedRealtime()
                    val relevantGlossary = if (glossary.isEmpty()) {
                        emptyList()
                    } else {
                        val lower = clean.lowercase()
                        glossary.filter { (src, _) ->
                            src.length >= 2 && lower.contains(src.lowercase())
                        }
                    }
                    val prompt = if (isMenuOcr && targetLang == TravelLanguage.RU) {
                        HyMtPromptBuilder.buildMenuOcrPrompt(clean)
                    } else {
                        HyMtPromptBuilder.buildTranslationPrompt(
                            text = clean,
                            sourceLang = sourceLang,
                            targetLang = targetLang,
                            style = style,
                            glossary = relevantGlossary
                        )
                    }
                    val maxTokens = (clean.length * 3).coerceIn(64, 384)
                    val rawBytes = HyMtNative.nativeTranslateUtf8(prompt.toByteArray(Charsets.UTF_8), maxTokens)
                    if (timedOut) {
                        throw IllegalStateException("Hy-MT3 translation timed out")
                    }
                    val cleaned = HyMtPromptBuilder.cleanOutput(String(rawBytes, Charsets.UTF_8))
                    val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                    lastUsedElapsedMs = SystemClock.elapsedRealtime()
                    TranslationResult(
                        translatedText = cleaned,
                        elapsedMs = elapsed,
                        usedPhrasebookCache = false
                    )
                }
            } catch (ce: CancellationException) {
                cancelCurrent()
                throw ce
            } finally {
                watchdog.cancel()
            }
        }
    }

    fun unloadIfIdle(maxIdleMinutes: Int) {
        if (maxIdleMinutes <= 0) return
        val last = lastUsedElapsedMs
        if (last <= 0L) return
        val idleMs = SystemClock.elapsedRealtime() - last
        if (idleMs >= maxIdleMinutes * 60_000L && _state.value is TranslatorState.Ready) {
            unload()
        }
    }

    fun cancelCurrent() {
        runCatching { HyMtNative.nativeCancel() }
    }

    fun unload() {
        cancelCurrent()
        executor.execute {
            runCatching { HyMtNative.nativeUnload() }
            _state.value = if (modelManager.resolveHyMtFile() != null) {
                TranslatorState.Idle
            } else {
                TranslatorState.NotDownloaded
            }
        }
    }

    suspend fun unloadAndAwait() {
        cancelCurrent()
        withContext(dispatcher) {
            runCatching { HyMtNative.nativeUnload() }
            _state.value = if (modelManager.resolveHyMtFile() != null) {
                TranslatorState.Idle
            } else {
                TranslatorState.NotDownloaded
            }
        }
    }

    fun shutdown() {
        cancelCurrent()
        executor.execute {
            runCatching { HyMtNative.nativeShutdown() }
        }
        executor.shutdown()
    }
}
