package ru.sinitsada.govorun.travel.asr

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

data class LiveTranscript(
    val committed: String = "",
    val partial: String = ""
) {
    val fullText: String
        get() = when {
            committed.isBlank() -> partial.trim()
            partial.isBlank() -> committed.trim()
            else -> "${committed.trim()} ${partial.trim()}"
        }
}

data class TranscriptionResult(
    val text: String,
    val detectedLanguage: String,
    val elapsedMs: Long
)

class TinyAsrEngine(name: String) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "govorun-asr-$name").apply {
            priority = Thread.NORM_PRIORITY + 1
        }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    @Volatile
    private var handle: Long = 0L

    @Volatile
    private var activeSessionHandle: Long = 0L

    @Volatile
    private var chunkChannel: Channel<FloatArray>? = null

    @Volatile
    private var pumpJob: Job? = null

    @Volatile
    private var liveStartMs: Long = 0L

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _liveTranscript = MutableStateFlow(LiveTranscript())
    val liveTranscript: StateFlow<LiveTranscript> = _liveTranscript.asStateFlow()

    suspend fun load(asrFile: File, vadFile: File) {
        withContext(dispatcher) {
            // Cancel and free any active session on the SAME thread before freeing old engine handle (prevents UAF)
            cancelLiveSessionOnDispatcher()
            val newHandle = TinyAsrNative.nativeLoad(asrFile.absolutePath, vadFile.absolutePath)
            if (newHandle == 0L) {
                throw IllegalStateException("Failed to load model ${asrFile.name}")
            }
            val old = handle
            handle = newHandle
            if (old != 0L) {
                TinyAsrNative.nativeFree(old)
            }
            _isReady.value = true
        }
    }

    suspend fun startLiveSession(
        languageCode: String,
        beamWidth: Int = 4,
        contextPhrases: List<String> = emptyList()
    ) {
        withContext(dispatcher) {
            cancelLiveSessionOnDispatcher()
            val h = handle
            if (h == 0L) throw IllegalStateException("ASR model not loaded")
            val session = TinyAsrNative.nativeSessionStart(h, languageCode, beamWidth, false)
            if (session == 0L) throw IllegalStateException("Failed to start live ASR session")

            if (contextPhrases.isNotEmpty()) {
                val joined = contextPhrases
                    .map { it.replace("|", " ").trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(40)
                    .joinToString("|")
                if (joined.isNotEmpty()) {
                    TinyAsrNative.nativeSessionSetContext(session, joined, 1.5f)
                }
            }

            activeSessionHandle = session
            liveStartMs = SystemClock.elapsedRealtime()
            _liveTranscript.value = LiveTranscript()

            val ch = Channel<FloatArray>(
                capacity = 64,
                onBufferOverflow = BufferOverflow.DROP_OLDEST
            )
            chunkChannel = ch
            pumpJob = scope.launch {
                for (chunk in ch) {
                    val s = activeSessionHandle
                    if (s == 0L) break
                    val triple = TinyAsrNative.nativeSessionPush(s, chunk)
                    if (triple != null && triple.size >= 2) {
                        _liveTranscript.value = LiveTranscript(
                            committed = triple[0].orEmpty(),
                            partial = triple[1].orEmpty()
                        )
                    }
                }
            }
        }
    }

    fun pushLiveChunk(chunk: FloatArray) {
        if (chunk.isEmpty()) return
        chunkChannel?.trySend(chunk)
    }

    suspend fun transcribeSamples(
        samples: FloatArray,
        languageCode: String,
        beamWidth: Int = 4
    ): TranscriptionResult = withContext(dispatcher) {
        val h = handle
        if (h == 0L || samples.isEmpty()) {
            return@withContext TranscriptionResult("", languageCode, 0L)
        }
        val start = SystemClock.elapsedRealtime()
        val pair = TinyAsrNative.nativeTranscribe(h, samples, languageCode, beamWidth)
        val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        TranscriptionResult(
            text = pair?.getOrNull(0).orEmpty().trim(),
            detectedLanguage = pair?.getOrNull(1).orEmpty().ifBlank { languageCode },
            elapsedMs = elapsed
        )
    }

    suspend fun finishLiveSession(): TranscriptionResult {
        val ch = chunkChannel
        val job = pumpJob
        chunkChannel = null
        pumpJob = null
        ch?.close()
        try {
            job?.join()
        } catch (t: Throwable) {
            withContext(NonCancellable + dispatcher) {
                cancelLiveSessionOnDispatcher()
            }
            throw t
        }

        return withContext(dispatcher) {
            val s = activeSessionHandle
            activeSessionHandle = 0L
            if (s == 0L) return@withContext TranscriptionResult("", "", 0L)
            val pair = TinyAsrNative.nativeSessionFinish(s)
            val elapsed = (SystemClock.elapsedRealtime() - liveStartMs).coerceAtLeast(1L)
            _liveTranscript.value = LiveTranscript()
            TranscriptionResult(
                text = pair?.getOrNull(0).orEmpty().trim(),
                detectedLanguage = pair?.getOrNull(1).orEmpty(),
                elapsedMs = elapsed
            )
        }
    }

    suspend fun cancelLiveSession() {
        val ch = chunkChannel
        val job = pumpJob
        chunkChannel = null
        pumpJob = null
        ch?.cancel()
        job?.cancel()
        withContext(NonCancellable + dispatcher) {
            cancelLiveSessionOnDispatcher()
        }
    }

    private fun cancelLiveSessionOnDispatcher() {
        val ch = chunkChannel
        val job = pumpJob
        chunkChannel = null
        pumpJob = null
        ch?.cancel()
        job?.cancel()
        val s = activeSessionHandle
        activeSessionHandle = 0L
        if (s != 0L) {
            TinyAsrNative.nativeSessionCancel(s)
        }
        _liveTranscript.value = LiveTranscript()
    }

    suspend fun validatePair(asrFile: File, vadFile: File) {
        withContext(dispatcher) {
            val error = TinyAsrNative.nativeValidatePair(asrFile.absolutePath, vadFile.absolutePath)
            if (error != null) {
                throw IllegalStateException(error)
            }
        }
    }

    fun release() {
        val ch = chunkChannel
        val job = pumpJob
        chunkChannel = null
        pumpJob = null
        ch?.cancel()
        job?.cancel()
        executor.execute {
            val s = activeSessionHandle
            activeSessionHandle = 0L
            if (s != 0L) TinyAsrNative.nativeSessionCancel(s)
            val h = handle
            handle = 0L
            if (h != 0L) TinyAsrNative.nativeFree(h)
            _isReady.value = false
        }
        executor.shutdown()
    }
}
