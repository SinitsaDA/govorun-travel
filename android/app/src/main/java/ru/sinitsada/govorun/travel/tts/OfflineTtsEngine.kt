package ru.sinitsada.govorun.travel.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.data.TtsModelPaths
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TtsBackendMode
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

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
    private val stopExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "govorun-tts-stop").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val trackLock = Any()
    private val playGeneration = AtomicLong(0L)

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

    suspend fun reloadLanguage(language: TravelLanguage) = withContext(dispatcher) {
        unloadInternal(language)
        val spec = if (language == TravelLanguage.ZH) {
            OfflineModelManager.TTS_ZH_SPEC
        } else {
            OfflineModelManager.TTS_RU_SPEC
        }
        if (modelManager.isNativeLoadBlockedByCrash(spec.id)) return@withContext
        val paths = modelManager.resolveTtsPaths(spec) ?: return@withContext
        val created = createSherpaTts(paths, spec.id)
        if (language == TravelLanguage.ZH) sherpaZh = created else sherpaRu = created
    }

    suspend fun unloadLanguage(language: TravelLanguage) {
        stop()
        withContext(dispatcher) {
            stopCurrentTrackAndSystemTts()
            unloadInternal(language)
        }
    }

    private fun unloadInternal(language: TravelLanguage) {
        if (language == TravelLanguage.ZH) {
            runCatching { sherpaZh?.release() }
            sherpaZh = null
        } else {
            runCatching { sherpaRu?.release() }
            sherpaRu = null
        }
    }

    suspend fun speak(
        text: String,
        language: TravelLanguage,
        speed: Float = 0.95f,
        mode: TtsBackendMode = TtsBackendMode.AUTO_PREFER_SHERPA
    ): Result<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return Result.success("empty")

        // Capture generation BEFORE queuing onto dispatcher so any intervening stop() cancels this request
        val myGen = playGeneration.incrementAndGet()
        stopAsync()

        return withContext(dispatcher) {
            if (playGeneration.get() != myGen || !currentCoroutineContext().isActive) {
                return@withContext Result.success("stopped")
            }

            _isSpeaking.value = true
            try {
                val spec = if (language == TravelLanguage.ZH) {
                    OfflineModelManager.TTS_ZH_SPEC
                } else {
                    OfflineModelManager.TTS_RU_SPEC
                }
                val blocked = modelManager.isNativeLoadBlockedByCrash(spec.id)
                val useSherpa = when (mode) {
                    TtsBackendMode.SHERPA_ONLY -> true
                    TtsBackendMode.ANDROID_SYSTEM -> false
                    TtsBackendMode.AUTO_PREFER_SHERPA -> hasSherpaFor(language) && !blocked
                }

                if (useSherpa) {
                    if (blocked) {
                        return@withContext Result.failure(
                            IllegalStateException("Voice ${language.code.uppercase()} load failed twice")
                        )
                    }
                    val tts = ensureSherpaFor(language)
                    if (playGeneration.get() != myGen || !currentCoroutineContext().isActive) {
                        return@withContext Result.success("stopped")
                    }
                    if (tts != null) {
                        val safeSpeed = speed.coerceIn(0.65f, 1.4f)
                        val audio = tts.generate(text = clean, sid = 0, speed = safeSpeed)
                        if (playGeneration.get() != myGen || !currentCoroutineContext().isActive) {
                            return@withContext Result.success("stopped")
                        }
                        if (audio.samples.isNotEmpty() && audio.sampleRate > 0) {
                            playPcmFloatBlocking(audio.samples, audio.sampleRate, myGen)
                            return@withContext Result.success("sherpa-onnx")
                        }
                    }
                    if (mode == TtsBackendMode.SHERPA_ONLY) {
                        return@withContext Result.failure(
                            IllegalStateException("Piper voice ${language.code.uppercase()} is not available")
                        )
                    }
                }

                val spokeSystem = speakWithAndroidTtsBlocking(clean, language, speed, myGen)
                if (spokeSystem) {
                    Result.success("android-tts")
                } else {
                    Result.failure(
                        IllegalStateException("Offline TTS voice unavailable for ${language.code.uppercase()}")
                    )
                }
            } catch (ce: CancellationException) {
                stopCurrentTrackAndSystemTts()
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                if (playGeneration.get() == myGen) {
                    _isSpeaking.value = false
                }
            }
        }
    }

    /**
     * Non-blocking stop safe to call from Main thread (never runs Binder IPC or AudioTrack.stop on Main).
     */
    fun stop() {
        playGeneration.incrementAndGet()
        _isSpeaking.value = false
        stopAsync()
    }

    private fun stopAsync() {
        runCatching {
            stopExecutor.execute {
                stopCurrentTrackAndSystemTts()
            }
        }
    }

    private fun stopCurrentTrackAndSystemTts() {
        val trackToStop: AudioTrack?
        val sysTts: TextToSpeech?
        synchronized(trackLock) {
            trackToStop = currentTrack
            currentTrack = null
            sysTts = androidTts
        }
        if (trackToStop != null) {
            runCatching { trackToStop.pause() }
            runCatching { trackToStop.flush() }
            runCatching { trackToStop.stop() }
        }
        if (sysTts != null) {
            runCatching { sysTts.stop() }
        }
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
        return try {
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
            val created = OfflineTts(assetManager = null, config = config)
            modelManager.markNativeLoadSucceeded(guardKey)
            created
        } catch (_: Throwable) {
            modelManager.clearNativeLoadGuard(guardKey)
            null
        }
    }

    private suspend fun playPcmFloatBlocking(samples: FloatArray, sampleRate: Int, myGen: Long) {
        if (playGeneration.get() != myGen) return
        val minBufRaw = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minBufRaw <= 0) return
        val streamBufBytes = maxOf(minBufRaw * 2, 16_384)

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
            .setBufferSizeInBytes(streamBufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return
        }

        synchronized(trackLock) {
            if (playGeneration.get() != myGen) {
                runCatching { track.release() }
                return
            }
            currentTrack = track
        }
        try {
            track.play()
            var offset = 0
            val chunkFloats = 2048
            while (offset < samples.size && playGeneration.get() == myGen && currentCoroutineContext().isActive) {
                val count = min(chunkFloats, samples.size - offset)
                val written = track.write(samples, offset, count, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
            // Wait briefly for tail audio to drain if not cancelled
            if (playGeneration.get() == myGen && currentCoroutineContext().isActive) {
                val tailWaitMs = ((streamBufBytes.toLong() / 4L) * 1000L / sampleRate.toLong()).coerceIn(60L, 450L)
                val deadline = System.currentTimeMillis() + tailWaitMs
                while (playGeneration.get() == myGen && currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                    Thread.sleep(30L)
                }
            }
        } finally {
            synchronized(trackLock) {
                if (currentTrack === track) {
                    currentTrack = null
                }
            }
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private suspend fun speakWithAndroidTtsBlocking(
        text: String,
        language: TravelLanguage,
        speed: Float,
        myGen: Long
    ): Boolean {
        val tts = synchronized(trackLock) { androidTts } ?: return false
        if (!androidTtsReady || playGeneration.get() != myGen) return false
        val locale = if (language == TravelLanguage.ZH) Locale.SIMPLIFIED_CHINESE else Locale("ru", "RU")
        val availability = tts.setLanguage(locale)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            return false
        }
        tts.setSpeechRate(speed.coerceIn(0.65f, 1.4f))
        val utteranceId = "govorun-travel-$myGen-${System.currentTimeMillis()}"
        val done = CountDownLatch(1)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId) done.countDown()
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId) done.countDown()
            }
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId) done.countDown()
            }
            override fun onStop(id: String?, interrupted: Boolean) {
                if (id == utteranceId) done.countDown()
            }
        })
        val rc = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (rc != TextToSpeech.SUCCESS) return false
        val maxWaitMs = (text.length * 160L).coerceIn(3_000L, 25_000L)
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (playGeneration.get() == myGen && currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
            if (done.await(50L, TimeUnit.MILLISECONDS)) break
        }
        if (playGeneration.get() != myGen || !currentCoroutineContext().isActive) {
            runCatching { tts.stop() }
        }
        return true
    }

    fun release() {
        stop()
        executor.execute {
            unloadInternal(TravelLanguage.ZH)
            unloadInternal(TravelLanguage.RU)
            val sys = synchronized(trackLock) {
                val t = androidTts
                androidTts = null
                t
            }
            runCatching { sys?.shutdown() }
        }
        executor.shutdown()
        stopExecutor.shutdown()
    }
}
