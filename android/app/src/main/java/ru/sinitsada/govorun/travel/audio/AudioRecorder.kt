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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
        private const val MAX_CONSECUTIVE_ZERO_READS = 50 // ~500 ms stalled mic
        private const val READ_CHUNK_SIZE = 2048 // ~128 ms at 16 kHz
        private const val STOP_JOIN_TIMEOUT_MS = 1_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()

    @Volatile
    private var recordJob: Job? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var audioManager: AudioManager? = null

    @Volatile
    private var audioFocusRequest: AudioFocusRequest? = null

    @Volatile
    private var intentionalStop = false

    private val bufferLock = Any()
    private val chunks = ArrayList<FloatArray>()
    private var totalSamples = 0

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    @SuppressLint("MissingPermission")
    suspend fun start(
        context: Context? = null,
        continuousMode: Boolean = false,
        onChunk: ((FloatArray) -> Unit)? = null,
        onAutoStop: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            if (_isRecording.value || audioRecord != null || recordJob?.isActive == true) {
                stopAndReleaseLocked(clearBuffers = true)
            }

            intentionalStop = false
            requestFocus(context, onError)

            var useFloat = true
            var recorder = tryCreateRecorder(useFloat = true)
            if (recorder == null) {
                useFloat = false
                recorder = tryCreateRecorder(useFloat = false)
            }
            if (recorder == null) {
                releaseFocus()
                throw IllegalStateException("AudioRecord init failed")
            }

            synchronized(bufferLock) {
                chunks.clear()
                totalSamples = 0
            }
            _level.value = 0f

            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("AudioRecord failed to enter recording state")
                }
            } catch (t: Throwable) {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                releaseFocus()
                throw t
            }

            audioRecord = recorder
            _isRecording.value = true

            recordJob = scope.launch {
                val floatBuf = FloatArray(READ_CHUNK_SIZE)
                val shortBuf = if (useFloat) null else ShortArray(READ_CHUNK_SIZE)
                var smoothed = 0f
                var zeroReads = 0
                var errorMessage: String? = null

                try {
                    while (isActive && _isRecording.value && audioRecord === recorder) {
                        val read = if (useFloat) {
                            recorder.read(floatBuf, 0, floatBuf.size, AudioRecord.READ_BLOCKING)
                        } else {
                            val sb = shortBuf!!
                            val n = recorder.read(sb, 0, sb.size, AudioRecord.READ_BLOCKING)
                            if (n > 0) {
                                for (i in 0 until n) {
                                    floatBuf[i] = sb[i] / 32768f
                                }
                            }
                            n
                        }

                        if (read > 0) {
                            zeroReads = 0
                            var sumSq = 0.0
                            for (i in 0 until read) {
                                val s = floatBuf[i]
                                sumSq += (s * s).toDouble()
                            }
                            val rms = sqrt(sumSq / read).toFloat()
                            val norm = min(1f, rms * 6.5f)
                            smoothed = smoothed * 0.55f + norm * 0.45f
                            _level.value = smoothed

                            val copy = floatBuf.copyOf(read)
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
                                    intentionalStop = true
                                    _isRecording.value = false
                                    onAutoStop?.invoke()
                                    break
                                }
                            }
                        } else if (read == 0) {
                            zeroReads += 1
                            if (zeroReads >= MAX_CONSECUTIVE_ZERO_READS) {
                                errorMessage = "AudioRecord read timeout (0 bytes)"
                                break
                            }
                            delay(10L)
                        } else {
                            if (!intentionalStop) {
                                errorMessage = "AudioRecord read error ($read)"
                            }
                            break
                        }
                    }
                } catch (t: Throwable) {
                    if (!intentionalStop && isActive) {
                        errorMessage = t.message ?: "AudioRecord loop error"
                    }
                } finally {
                    val isOwner = (audioRecord === recorder)
                    if (isOwner) {
                        _isRecording.value = false
                        _level.value = 0f
                    }
                    if (errorMessage != null && !intentionalStop && isOwner) {
                        runCatching { recorder.stop() }
                        runCatching { recorder.release() }
                        audioRecord = null
                        releaseFocus()
                        onError?.invoke(errorMessage!!)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryCreateRecorder(useFloat: Boolean): AudioRecord? {
        val encoding = if (useFloat) AudioFormat.ENCODING_PCM_FLOAT else AudioFormat.ENCODING_PCM_16BIT
        val bytesPerSample = if (useFloat) 4 else 2
        val minBufRaw = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            encoding
        )
        if (minBufRaw <= 0) return null
        val minBuf = minBufRaw.coerceAtLeast(SAMPLE_RATE / 4 * bytesPerSample)

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(encoding)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf * 2)
                .build()
        }.getOrNull() ?: return null

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return null
        }
        return recorder
    }

    suspend fun stop(): RecordingResult = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopAndReleaseLocked(clearBuffers = false)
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
            RecordingResult(
                samples = merged,
                durationSec = merged.size.toDouble() / SAMPLE_RATE.toDouble()
            )
        }
    }

    suspend fun cancel() = lifecycleMutex.withLock {
        withContext(Dispatchers.IO) {
            stopAndReleaseLocked(clearBuffers = true)
        }
    }

    private suspend fun stopAndReleaseLocked(clearBuffers: Boolean) {
        intentionalStop = true
        _isRecording.value = false
        val rec = audioRecord
        val job = recordJob
        recordJob = null
        // Stop native AudioRecord first so READ_BLOCKING unblocks cleanly on all HALs
        runCatching { rec?.stop() }
        if (job != null) {
            withTimeoutOrNull(STOP_JOIN_TIMEOUT_MS) {
                job.cancelAndJoin()
            }
        }
        audioRecord = null
        runCatching { rec?.release() }
        releaseFocus()
        _level.value = 0f
        if (clearBuffers) {
            synchronized(bufferLock) {
                chunks.clear()
                totalSamples = 0
            }
        }
    }

    private fun requestFocus(context: Context?, onError: ((String) -> Unit)?) {
        if (context == null) return
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    if (_isRecording.value && !intentionalStop) {
                        onError?.invoke("Audio focus lost")
                    }
                }
            }
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            am.requestAudioFocus(req)
            audioManager = am
            audioFocusRequest = req
        }
    }

    private fun releaseFocus() {
        val am = audioManager
        val req = audioFocusRequest
        audioManager = null
        audioFocusRequest = null
        if (am != null && req != null) {
            runCatching { am.abandonAudioFocusRequest(req) }
        }
    }
}
