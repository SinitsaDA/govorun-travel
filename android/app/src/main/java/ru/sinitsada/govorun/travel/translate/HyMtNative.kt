package ru.sinitsada.govorun.travel.translate

object HyMtNative {
    init {
        System.loadLibrary("hymt_jni")
    }

    @JvmStatic external fun nativeInit(nativeLibDir: String)
    @JvmStatic external fun nativeLoadModel(modelPath: String, nCtx: Int, nThreads: Int): Int
    @JvmStatic external fun nativeTranslateUtf8(promptUtf8: ByteArray, maxTokens: Int): ByteArray
    @JvmStatic external fun nativeCancel()
    @JvmStatic external fun nativeIsLoaded(): Boolean
    @JvmStatic external fun nativeUnload()
    @JvmStatic external fun nativeShutdown()
}
