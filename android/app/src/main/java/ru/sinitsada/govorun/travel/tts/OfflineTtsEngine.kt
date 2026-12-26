package ru.sinitsada.govorun.travel.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.TtsModelPaths
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TtsBackendMode
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 100% offline speech synthesis for Russian and Mandarin Chinese.
 * Primary engine: Sherpa-ONNX v1.13.8 (Piper neural voices, works identically on any Android phone).
 * Automatic fallback: Android built-in TextToSpeech (Samsung / Google offline voices).
 */
class OfflineTtsEngine(
    private val context: Context,
    private val modelManager: OfflineModelManager
) {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "govorun-tts").apply { priority = Thread.NORM_PRIORITY + 1 }
    }
    private val dispatcher = executor.asCoroutineDispatcher()

    private var sherpaZh: OfflineTts? = null
    private var sherpaRu: OfflineTts? = null
    private var currentTrack: AudioTrack? = null

    private var androidTts: TextToSpeech? = null
    @Volatile
    private var androidTtsReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        initAndroidFallback()
    }

    private fun initAndroidFallback() {
        runCatching {
            androidTts = TextToSpeech(context.applicationContext) { status ->
                androidTtsReady = (status == TextToSpeech.SUCCESS)
            }
        }
    }

    suspend fun warmUpSherpaIfAvailable() = withContext(dispatcher) {
        if (sherpaZh == null) {
            val guardKey = OfflineModelManager.TTS_ZH_SPEC.id
            if (!modelManager.isNativeLoadBlockedByCrash(guardKey)) {
                modelManager.resolveTtsPaths(OfflineModelManager.TTS_ZH_SPEC)?.let { paths ->
                    sherpaZh = createSherpaTts(paths, guardKey)
                }
            }
        }
        if (sherpaRu == null) {
            val guardKey = OfflineModelManager.TTS_RU_SPEC.id
            if (!modelManager.isNativeLoadBlockedByCrash(guardKey)) {
                modelManager.resolveTtsPaths(OfflineModelManager.TTS_RU_SPEC)?.let { paths ->
                    sherpaRu = createSherpaTts(paths, guardKey)
                }
            }
        }
    }

    suspend fun speak(
        text: String,
        language: TravelLanguage,
        speed: Float = 0.95f,
        mode: TtsBackendMode = TtsBackendMode.AUTO_PREFER_SHERPA
    ): Result<String> = withContext(dispatcher) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext Result.success("empty")

        stopInternal()
        _isSpeaking.value = true
        try {
            val useSherpa = when (mode) {
                TtsBackendMode.SHERPA_ONLY -> true
                TtsBackendMode.ANDROID_SYSTEM -> false
                TtsBackendMode.AUTO_PREFER_SHERPA -> hasSherpaFor(language)
            }

            if (useSherpa) {
                val tts = ensureSherpaFor(language)
                if (tts != null) {
                    val safeSpeed = speed.coerceIn(0.65f, 1.4f)
                    val audio = tts.generate(text = clean, sid = 0, speed = safeSpeed)
                    if (audio.samples.isNotEmpty() && audio.sampleRate > 0) {
                        playPcmFloatBlocking(audio.samples, audio.sampleRate)
                        return@withContext Result.success("sherpa-onnx")
                    }
                }
                if (mode == TtsBackendMode.SHERPA_ONLY) {
                    return@withContext Result.failure(
                        IllegalStateException("Встроенный голос для ${language.russianName} не скачан.")
                    )
                }
            }

            val spokeSystem = speakWithAndroidTts(clean, language, speed)
            if (spokeSystem) {
                Result.success("android-tts")
            } else {
                Result.failure(
                    IllegalStateException(
                        "Нет доступного офлайн-голоса для ${language.russianName}. Скачайте голос Piper int8 на вкладке «Модели»."
                    )
                )
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            _isSpeaking.value = false
        }
    }

    fun stop() {
        stopInternal()
        _isSpeaking.value = false
    }

    private fun stopInternal() {
        runCatching {
            currentTrack?.pause()
            currentTrack?.flush()
            currentTrack?.stop()
            currentTrack?.release()
        }
        currentTrack = null
        runCatching { androidTts?.stop() }
    }

    private fun hasSherpaFor(language: TravelLanguage): Boolean = when (language) {
        TravelLanguage.ZH -> sherpaZh != null || modelManager.resolveTtsPaths(OfflineModelManager.TTS_ZH_SPEC) != null
        TravelLanguage.RU -> sherpaRu != null || modelManager.resolveTtsPaths(OfflineModelManager.TTS_RU_SPEC) != null
    }

    private fun ensureSherpaFor(language: TravelLanguage): OfflineTts? = when (language) {
        TravelLanguage.ZH -> {
            if (sherpaZh == null) {
                val guardKey = OfflineModelManager.TTS_ZH_SPEC.id
                if (!modelManager.isNativeLoadBlockedByCrash(guardKey)) {
                    modelManager.resolveTtsPaths(OfflineModelManager.TTS_ZH_SPEC)?.let {
                        sherpaZh = createSherpaTts(it, guardKey)
                    }
                }
            }
            sherpaZh
        }
        TravelLanguage.RU -> {
            if (sherpaRu == null) {
                val guardKey = OfflineModelManager.TTS_RU_SPEC.id
                if (!modelManager.isNativeLoadBlockedByCrash(guardKey)) {
                    modelManager.resolveTtsPaths(OfflineModelManager.TTS_RU_SPEC)?.let {
                        sherpaRu = createSherpaTts(it, guardKey)
                    }
                }
            }
            sherpaRu
        }
    }

    private fun createSherpaTts(paths: TtsModelPaths, guardKey: String): OfflineTts? {
        if (paths.dataDir.isBlank() && paths.lexiconTxt.isBlank()) {
            return null
        }
        modelManager.markNativeLoadStarted(guardKey)
        val created = runCatching {
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = paths.modelOnnx,
                        lexicon = paths.lexiconTxt,
                        tokens = paths.tokensTxt,
                        dataDir = paths.dataDir
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                ),
                ruleFsts = paths.ruleFsts
            )
            OfflineTts(assetManager = null, config = config)
        }.getOrNull()
        if (created != null) {
            modelManager.markNativeLoadSucceeded(guardKey)
        }
        return created
    }

    private fun playPcmFloatBlocking(samples: FloatArray, sampleRate: Int) {
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(sampleRate / 4 * 4)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBufBytes, samples.size * 4))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        currentTrack = track
        try {
            track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            track.play()
            val durationMs = ((samples.size.toLong() * 1000L) / sampleRate.toLong()).coerceAtLeast(150L)
            val deadline = System.currentTimeMillis() + durationMs + 150L
            while (currentTrack === track && System.currentTimeMillis() < deadline) {
                Thread.sleep(50L)
            }
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (currentTrack === track) {
                currentTrack = null
            }
        }
    }

    private fun speakWithAndroidTts(text: String, language: TravelLanguage, speed: Float): Boolean {
        val tts = androidTts ?: return false
        if (!androidTtsReady) return false
        val locale = if (language == TravelLanguage.ZH) Locale.SIMPLIFIED_CHINESE else Locale("ru", "RU")
        val availability = tts.setLanguage(locale)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            return false
        }
        tts.setSpeechRate(speed.coerceIn(0.65f, 1.4f))
        val rc = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "govorun-travel-${System.currentTimeMillis()}")
        return rc == TextToSpeech.SUCCESS
    }

    fun release() {
        stopInternal()
        executor.execute {
            runCatching { sherpaZh?.release() }
            runCatching { sherpaRu?.release() }
            sherpaZh = null
            sherpaRu = null
            runCatching { androidTts?.shutdown() }
            androidTts = null
        }
        executor.shutdown()
    }
}
