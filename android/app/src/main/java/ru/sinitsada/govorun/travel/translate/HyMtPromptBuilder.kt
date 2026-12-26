package ru.sinitsada.govorun.travel.translate

import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage

/**
 * Exact prompt and chat-template builder for `tencent/Hy-MT3-1.8B` (and compatible with HY-MT1.5/2).
 * Verified against `chat_template.jinja` and official Hy-MT3 README (terminology & style prompts).
 */
object HyMtPromptBuilder {
    private const val BOS = "<｜hy_begin▁of▁sentence｜>"
    private const val USER = "<｜hy_User｜>"
    private const val ASSISTANT = "<｜hy_Assistant｜>"
    private const val EOS = "<｜hy_place▁holder▁no▁2｜>"

    fun buildTranslationPrompt(
        text: String,
        sourceLang: TravelLanguage,
        targetLang: TravelLanguage,
        style: TranslationStyle = TranslationStyle.CONCISE,
        glossary: List<Pair<String, String>> = emptyList()
    ): String {
        val clean = text.trim()
        val glossaryPrefix = buildGlossaryPrefix(glossary)
        val targetZhName = if (targetLang == TravelLanguage.ZH) "中文" else "俄语"

        val instruction = if (style == TranslationStyle.POLITE) {
            "${glossaryPrefix}请将以下文本翻译为$targetZhName。\n" +
                "注意翻译的风格要严格符合【${style.zhInstruction}】，只需要输出翻译后的结果，不要额外解释：\n\n$clean"
        } else if (glossaryPrefix.isNotEmpty()) {
            "${glossaryPrefix}将以下文本翻译为$targetZhName，注意只需要输出翻译后的结果，不要额外解释：\n\n$clean"
        } else {
            when {
                targetLang == TravelLanguage.ZH ->
                    "将以下文本翻译为中文，注意只需要输出翻译后的结果，不要额外解释：\n\n$clean"
                sourceLang == TravelLanguage.ZH && targetLang == TravelLanguage.RU ->
                    "将以下文本翻译为俄语，注意只需要输出翻译后的结果，不要额外解释：\n\n$clean"
                else ->
                    "Translate the following text into Russian. Note that you should only output the translated result without any additional explanation:\n\n$clean"
            }
        }
        return "$BOS$USER$instruction$ASSISTANT"
    }

    fun buildMenuOcrPrompt(chineseDishOrSign: String): String {
        val clean = chineseDishOrSign.trim()
        val instruction =
            "将以下中国餐厅菜单或招牌文字准确翻译为自然的俄语，保留价格数字，注意修正可能的OCR错字，只需要输出翻译结果，不要额外解释：\n\n$clean"
        return "$BOS$USER$instruction$ASSISTANT"
    }

    private fun buildGlossaryPrefix(glossary: List<Pair<String, String>>): String {
        val valid = glossary
            .map { (src, dst) -> src.trim() to dst.trim() }
            .filter { (src, dst) -> src.isNotEmpty() && dst.isNotEmpty() }
            .take(8)
        if (valid.isEmpty()) return ""
        return buildString {
            append("参考下面的翻译：\n")
            for ((src, dst) in valid) {
                append(src)
                append(" 翻译成 ")
                append(dst)
                append('\n')
            }
            append('\n')
        }
    }

    fun cleanOutput(raw: String): String {
        var s = raw
            .replace(EOS, "")
            .replace(BOS, "")
            .replace(ASSISTANT, "")
            .replace(USER, "")
            .replace(Regex("<｜hy_place▁holder▁no▁\\d+｜>"), "")
            .trim()

        if (s.length >= 2 && ((s.startsWith("«") && s.endsWith("»")) || (s.startsWith("\"") && s.endsWith("\"")))) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s
    }
}
