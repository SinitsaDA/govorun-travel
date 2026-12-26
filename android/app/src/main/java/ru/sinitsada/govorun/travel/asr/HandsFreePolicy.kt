package ru.sinitsada.govorun.travel.asr

import ru.sinitsada.govorun.travel.model.TravelLanguage

/**
 * Pure decision helper for hands-free Russian <-> Chinese turn detection.
 * Extracted for fast, deterministic JUnit testing.
 */
object HandsFreePolicy {
    const val VAD_START_THRESHOLD = 0.50f
    const val VAD_CONTINUE_THRESHOLD = 0.34f
    const val MIN_SPEECH_MS = 380L
    const val MAX_UTTERANCE_MS = 25_000L
    const val EARLY_LID_SAMPLES = 14_400 // ~0.9 s at 16 kHz
    const val PRE_ROLL_SAMPLES = 8_000   // 0.5 s pre-roll buffer
    const val ECHO_COOLDOWN_MS = 450L

    /**
     * Resolves whether an utterance is Russian or Chinese using tinylid probabilities.
     * When confidence is very close (e.g. a very short clipped word), falls back to the
     * natural opposite of the last speaker in a back-and-forth conversation.
     */
    fun resolveLanguage(
        lid: LidDetectionResult,
        lastSpeakerLang: TravelLanguage?,
        isFinal: Boolean
    ): TravelLanguage? {
        val ru = lid.probRu
        val zh = lid.probZh
        val total = ru + zh
        if (total < 0.08f) {
            return if (isFinal) lastSpeakerLang?.opposite() ?: TravelLanguage.RU else null
        }
        val best = if (ru >= zh) TravelLanguage.RU else TravelLanguage.ZH
        val bestShare = maxOf(ru, zh) / total
        val minConfidence = if (isFinal) 0.58f else 0.72f
        return when {
            bestShare >= minConfidence -> best
            !isFinal -> null
            else -> lastSpeakerLang?.opposite() ?: best
        }
    }

    fun shouldSwitchTranscriptEngine(
        provisionalLang: TravelLanguage,
        finalLid: LidDetectionResult
    ): TravelLanguage? {
        val total = finalLid.probRu + finalLid.probZh
        if (total < 0.15f) return null
        val best = if (finalLid.probRu >= finalLid.probZh) TravelLanguage.RU else TravelLanguage.ZH
        if (best == provisionalLang) return null
        val share = maxOf(finalLid.probRu, finalLid.probZh) / total
        return if (share >= 0.70f) best else null
    }
}
