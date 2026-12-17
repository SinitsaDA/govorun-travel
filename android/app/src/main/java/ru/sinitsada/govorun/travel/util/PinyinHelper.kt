package ru.sinitsada.govorun.travel.util

import android.icu.text.Transliterator

/**
 * 0 MB offline Chinese (Hanzi) -> Pinyin converter powered by Android's built-in ICU4J (API 24+).
 * Gracefully degrades to empty string if a vendor ROM stripped Han-Latin ICU rules.
 */
object PinyinHelper {
    private val transliterator: Transliterator? by lazy {
        runCatching {
            Transliterator.getInstance("Han-Latin")
        }.getOrNull()
    }

    fun containsChinese(text: String): Boolean {
        for (ch in text) {
            val block = Character.UnicodeBlock.of(ch)
            if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
            ) {
                return true
            }
        }
        return false
    }

    fun toPinyin(chineseText: String): String {
        val trimmed = chineseText.trim()
        if (trimmed.isEmpty() || !containsChinese(trimmed)) return ""
        val tr = transliterator ?: return ""
        return runCatching {
            tr.transliterate(trimmed)
                .replace(Regex("\\s+"), " ")
                .trim()
        }.getOrDefault("")
    }
}
