package ru.sinitsada.govorun.travel.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sqrt

data class RecordingResult(
    val samples: FloatArray,
    val durationSec: Double
)

class AudioRecorder {
    companion object {
        const val SAMPLE_RATE = 16_000
        private const val MAX_DURATION_SEC = 90
        private const val MAX_SAMPLES = SAMPLE_RATE * MAX_DURATION_SEC
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val bufferLock = Any()
    private val chunks = ArrayList<FloatArray>()
    private var totalSamples = 0

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    @SuppressLint("MissingPermission")
    fun start(
        context: Context? = null,
        continuousMode: Boolean = false,
        onChunk: ((FloatArray) -> Unit)? = null,
        onAutoStop: (() -> Unit)? = null
    ) {
        if (_isRecording.value) return

        if (context != null) {
            runCatching {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (am != null) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .build()
                    am.requestAudioFocus(req)
                    audioManager = am
                    audioFocusRequest = req
                }
            }
        }

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(SAMPLE_RATE / 4 * 4)

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val recorder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf * 2)
            .build()

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("Не удалось запустить микрофон (AudioRecord)")
        }

        synchronized(bufferLock) {
            chunks.clear()
            totalSamples = 0
        }
        _level.value = 0f
        audioRecord = recorder
        recorder.startRecording()
        _isRecording.value = true

        recordJob = scope.launch {
            val readBuf = FloatArray(2048) // ~128 ms streaming frames
            var smoothed = 0f
            while (isActive && _isRecording.value) {
                val read = recorder.read(readBuf, 0, readBuf.size, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = readBuf[i]
                        sumSq += (s * s).toDouble()
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val norm = min(1f, rms * 6.5f)
                    smoothed = smoothed * 0.55f + norm * 0.45f
                    _level.value = smoothed

                    val copy = readBuf.copyOf(read)
                    onChunk?.invoke(copy)

                    if (!continuousMode) {
                        val hitCap: Boolean
                        synchronized(bufferLock) {
                            val rem = MAX_SAMPLES - totalSamples
                            val take = min(read, rem)
                            if (take > 0) {
                                chunks.add(if (take == read) copy else copy.copyOf(take))
                                totalSamples += take
                            }
                            hitCap = totalSamples >= MAX_SAMPLES
                        }
                        if (hitCap) {
                            _isRecording.value = false
                            onAutoStop?.invoke()
                            break
                        }
                    }
                } else if (read < 0) {
                    break
                }
            }
        }
    }

    suspend fun stop(): RecordingResult {
        _isRecording.value = false
        val rec = audioRecord
        audioRecord = null
        runCatching { rec?.stop() }
        recordJob?.cancelAndJoin()
        recordJob = null
        runCatching { rec?.release() }
        releaseFocus()
        _level.value = 0f

        val merged: FloatArray
        synchronized(bufferLock) {
            merged = FloatArray(totalSamples)
            var offset = 0
            for (c in chunks) {
                System.arraycopy(c, 0, merged, offset, c.size)
                offset += c.size
            }
            chunks.clear()
            totalSamples = 0
        }
        return RecordingResult(
            samples = merged,
            durationSec = merged.size.toDouble() / SAMPLE_RATE.toDouble()
        )
    }

    fun cancel() {
        _isRecording.value = false
        val rec = audioRecord
        audioRecord = null
        runCatching { rec?.stop() }
        recordJob?.cancel()
        recordJob = null
        runCatching { rec?.release() }
        releaseFocus()
        _level.value = 0f
        synchronized(bufferLock) {
            chunks.clear()
            totalSamples = 0
        }
    }

    private fun releaseFocus() {
        val am = audioManager
        val req = audioFocusRequest
        if (am != null && req != null) {
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        audioManager = null
        audioFocusRequest = null
    }
}
