package ru.sinitsada.govorun.travel.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class TravelLanguage(
    val code: String,
    val russianName: String,
    val nativeLabel: String,
    val holdButtonHint: String
) {
    RU(
        code = "ru",
        russianName = "Русский",
        nativeLabel = "Русский",
        holdButtonHint = "Удерживайте и говорите"
    ),
    ZH(
        code = "zh",
        russianName = "Китайский",
        nativeLabel = "中文",
        holdButtonHint = "按住说话"
    );

    fun opposite(): TravelLanguage = if (this == RU) ZH else RU
}

@Serializable
enum class TtsBackendMode(val title: String, val subtitle: String) {
    AUTO_PREFER_SHERPA(
        title = "Авто (встроенные голоса, иначе системные)",
        subtitle = "Надёжнее всего в Китае: использует офлайн-голоса Piper, если скачаны."
    ),
    SHERPA_ONLY(
        title = "Только встроенные (Piper / Sherpa-ONNX)",
        subtitle = "Одинаковое качество на любом смартфоне, 100% без Google-сервисов."
    ),
    ANDROID_SYSTEM(
        title = "Системный голос Android (Samsung / Google)",
        subtitle = "Не занимает место в приложении, но требует скачанных пакетов в системе."
    )
}

@Serializable
enum class PhraseCategory(val title: String, val shortTitle: String) {
    MY_PLACES("Мои места", "Места"),
    TAXI("Такси", "Такси"),
    FOOD_MENU("Меню и еда", "Меню"),
    HOTEL("Отель", "Отель"),
    SHOPPING("Магазин и торг", "Магазин"),
    HEALTH("Аптека и помощь", "Помощь")
}

@Serializable
data class PhraseCard(
    val id: String = UUID.randomUUID().toString(),
    val category: PhraseCategory,
    val ru: String,
    val zh: String,
    val pinyin: String = "",
    val note: String = "",
    val isCustom: Boolean = false
)

@Serializable
data class DialogueMessage(
    val id: String = UUID.randomUUID().toString(),
    val speakerLang: TravelLanguage,
    val sourceText: String,
    val translatedText: String,
    val chinesePinyin: String = "",
    val elapsedMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val fromPhoto: Boolean = false
) {
    val chineseText: String
        get() = if (speakerLang == TravelLanguage.ZH) sourceText else translatedText

    val russianText: String
        get() = if (speakerLang == TravelLanguage.RU) sourceText else translatedText
}

@Serializable
data class TravelSettings(
    val offlineOnlyMode: Boolean = false,
    val flipTopHalf: Boolean = true,
    val autoSpeakTranslation: Boolean = true,
    val speakChineseForRussian: Boolean = true,
    val speakRussianForChinese: Boolean = false,
    val showPinyin: Boolean = true,
    val speechRate: Float = 0.95f,
    val ttsMode: TtsBackendMode = TtsBackendMode.AUTO_PREFER_SHERPA,
    val yuanToRubleRate: Float = 12.5f,
    val customPlaces: List<PhraseCard> = emptyList()
)

data class OcrBlockResult(
    val id: String,
    val originalZh: String,
    val translatedRu: String,
    val pinyin: String,
    val isTranslating: Boolean = false,
    val error: String? = null
)

data class OfflineAssetSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val fileName: String,
    val expectedBytes: Long,
    val expectedSha256: String? = null,
    val isTarBz2: Boolean = false
) {
    val humanSize: String
        get() = if (expectedBytes >= 1_000_000_000L) {
            String.format("%.2f ГБ", expectedBytes.toDouble() / 1_000_000_000.0)
        } else {
            String.format("%.0f МБ", expectedBytes.toDouble() / (1024.0 * 1024.0))
        }
}
