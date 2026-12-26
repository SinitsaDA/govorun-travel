package ru.sinitsada.govorun.travel.asr

object TinyAsrNative {
    init {
        System.loadLibrary("tinyasr")
    }

    @JvmStatic external fun nativeVersion(): Int
    @JvmStatic external fun nativeLoad(asrPath: String, vadPath: String): Long
    @JvmStatic external fun nativeValidatePair(asrPath: String, vadPath: String): String?
    @JvmStatic external fun nativeFree(handle: Long)
    @JvmStatic external fun nativeBigCores(handle: Long): Int
    @JvmStatic external fun nativeLanguages(handle: Long): Array<String>?
    @JvmStatic external fun nativeTranscribe(
        handle: Long,
        samples: FloatArray,
        languages: String,
        beamWidth: Int
    ): Array<String>?

    @JvmStatic external fun nativeSessionStart(
        engineHandle: Long,
        languages: String,
        beamWidth: Int,
        lowCpu: Boolean
    ): Long

    @JvmStatic external fun nativeSessionSetContext(
        sessionHandle: Long,
        phrasesCsv: String,
        score: Float
    )

    @JvmStatic external fun nativeSessionPush(
        sessionHandle: Long,
        samples: FloatArray
    ): Array<String>?

    @JvmStatic external fun nativeSessionFinish(
        sessionHandle: Long
    ): Array<String>?

    @JvmStatic external fun nativeSessionCancel(
        sessionHandle: Long
    )

    // Silero VAD streaming API (hands-free mode)
    @JvmStatic external fun nativeVadLoad(vadPath: String): Long
    @JvmStatic external fun nativeVadReset(vadHandle: Long)
    @JvmStatic external fun nativeVadProcess(vadHandle: Long, samples: FloatArray): Float
    @JvmStatic external fun nativeVadFree(vadHandle: Long)

    // tinylid RU <-> ZH spoken language ID API
    @JvmStatic external fun nativeLidLoad(lidPath: String, vadPath: String): Long
    @JvmStatic external fun nativeLidDetectRuZh(lidHandle: Long, samples: FloatArray): Array<String>?
    @JvmStatic external fun nativeLidFree(lidHandle: Long)
}
