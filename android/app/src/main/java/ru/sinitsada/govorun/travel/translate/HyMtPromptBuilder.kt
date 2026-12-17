package ru.sinitsada.govorun.travel.translate

import ru.sinitsada.govorun.travel.model.TravelLanguage

/**
 * Exact prompt and chat-template builder for `tencent/HY-MT1.5-1.8B`
 * (verified against `chat_template.jinja` on Hugging Face).
 */
object HyMtPromptBuilder {
    private const val BOS = "<｜hy_begin▁of▁sentence｜>"
    private const val USER = "<｜hy_User｜>"
    private const val ASSISTANT = "<｜hy_Assistant｜>"
    private const val EOS = "<｜hy_place▁holder▁no▁2｜>"

    fun buildTranslationPrompt(
        text: String,
        sourceLang: TravelLanguage,
        targetLang: TravelLanguage
    ): String {
        val clean = text.trim()
        val instruction = when {
            targetLang == TravelLanguage.ZH ->
                "将以下文本翻译为中文，注意只需要输出翻译后的结果，不要额外解释：\n\n$clean"
            sourceLang == TravelLanguage.ZH && targetLang == TravelLanguage.RU ->
                "将以下文本翻译为俄语，注意只需要输出翻译后的结果，不要额外解释：\n\n$clean"
            else ->
                "Translate the following segment into Russian, without additional explanation.\n\n$clean"
        }
        return "$BOS$USER$instruction$ASSISTANT"
    }

    fun buildMenuOcrPrompt(chineseDishOrSign: String): String {
        val clean = chineseDishOrSign.trim()
        val instruction =
            "将以下中国餐厅菜单或招牌文字准确翻译为自然的俄语，保留价格数字，只需要输出翻译结果，不要额外解释：\n\n$clean"
        return "$BOS$USER$instruction$ASSISTANT"
    }

    fun cleanOutput(raw: String): String {
        var s = raw
            .replace(EOS, "")
            .replace(BOS, "")
            .replace(ASSISTANT, "")
            .replace(USER, "")
            .replace(Regex("<｜hy_place▁holder▁no▁\\d+｜>"), "")
            .trim()

        // Strip wrapping quotes if model occasionally wraps single phrases
        if (s.length >= 2 && ((s.startsWith("«") && s.endsWith("»")) || (s.startsWith("\"") && s.endsWith("\"")))) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s
    }
}
