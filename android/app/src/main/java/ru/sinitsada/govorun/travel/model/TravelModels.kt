package ru.sinitsada.govorun.travel.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class UiLanguage(val code: String, val nativeName: String) {
    RU(code = "ru", nativeName = "Русский"),
    EN(code = "en", nativeName = "English"),
    ZH(code = "zh", nativeName = "中文")
}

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
        holdButtonHint = "Говорите по-русски"
    ),
    ZH(
        code = "zh",
        russianName = "Китайский",
        nativeLabel = "中文",
        holdButtonHint = "请说中文"
    );

    fun opposite(): TravelLanguage = if (this == RU) ZH else RU
}

@Serializable
enum class ThemeMode(val title: String) {
    SYSTEM("Как в телефоне"),
    LIGHT("Светлая (солнце)"),
    DARK("Тёмная (вечер)")
}

@Serializable
enum class MicInputMode(val title: String, val subtitle: String) {
    SMART(
        title = "Умная кнопка (тап / удержание)",
        subtitle = "Короткое нажатие — запись идёт сама до второго нажатия. Удержание — как рация."
    ),
    TOGGLE(
        title = "Только нажатие",
        subtitle = "Нажал и отпустил → говоришь → нажал снова для перевода."
    ),
    HOLD(
        title = "Только удержание",
        subtitle = "Зажал кнопку, говоришь, отпустил — сразу перевод."
    )
}

@Serializable
enum class TranslationStyle(val title: String, val shortTitle: String, val zhInstruction: String) {
    CONCISE(
        title = "Кратко (такси, рынок, кафе)",
        shortTitle = "Кратко",
        zhInstruction = "简洁自然，适合旅行口语对话"
    ),
    POLITE(
        title = "Вежливо (отель, аптека, помощь)",
        shortTitle = "Вежливо",
        zhInstruction = "礼貌正式，得体尊重，适合酒店、餐厅、药店或求助沟通"
    )
}

enum class HandsFreePhase(val ruLabel: String, val zhLabel: String) {
    IDLE("Выключено", "已关闭"),
    LISTENING("Слушаю… просто говорите", "正在聆听…请直接说话"),
    DETECTING_LANG("Определяю язык…", "正在识别语言…"),
    TRANSCRIBING_RU("Слушаю русский…", "正在听俄语…"),
    TRANSCRIBING_ZH("Слушаю китайский…", "正在听中文…"),
    TRANSLATING("Перевожу офлайн…", "正在离线翻译…"),
    SPEAKING("Озвучиваю перевод…", "正在播报译文…"),
    COOLDOWN("Готов слушать ответ…", "准备聆听回复…")
}

@Serializable
enum class TtsBackendMode(val title: String, val subtitle: String) {
    AUTO_PREFER_SHERPA(
        title = "Авто (встроенные голоса, иначе системные)",
        subtitle = "Надёжнее всего в Китае: использует компактные офлайн-голоса Piper int8, если скачаны."
    ),
    SHERPA_ONLY(
        title = "Только встроенные (Piper int8 / Sherpa-ONNX)",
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
enum class FoodPreference(val id: String, val ruLabel: String, val zhLabel: String) {
    NO_SPICY("no_spicy", "Совсем не острое", "完全不要辣"),
    NO_CILANTRO("no_cilantro", "Без кинзы", "不要香菜"),
    LESS_OIL_SALT("less_oil", "Мало масла и соли", "少油少盐"),
    ALLERGY_NUTS("allergy_nuts", "Аллергия на орехи", "我对坚果过敏"),
    ALLERGY_SEAFOOD("allergy_seafood", "Аллергия на морепродукты", "我对海鲜过敏");

    companion object {
        fun fromId(id: String): FoodPreference? = entries.firstOrNull { it.id == id }
    }
}

data class QuickReplyOption(
    val zh: String,
    val pinyin: String,
    val ru: String
)

object QuickChineseReplies {
    val items = listOf(
        QuickReplyOption("可以", "Kěyǐ", "Да / Можно"),
        QuickReplyOption("不行", "Bùxíng", "Нет / Нельзя"),
        QuickReplyOption("请等一下", "Qǐng děng yíxià", "Подождите, пожалуйста"),
        QuickReplyOption("请写价格", "Qǐng xiě jiàgé", "Напишите цену, пожалуйста")
    )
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
    // UI language & first-launch picker
    val uiLanguage: UiLanguage = UiLanguage.RU,
    val uiLanguageSelected: Boolean = false,

    // Core offline & appearance
    val offlineOnlyMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,

    // Dialogue layout & voice
    val flipTopHalf: Boolean = true,
    val micInputMode: MicInputMode = MicInputMode.SMART,
    val enableHandsFreeButton: Boolean = true,
    val autoSilenceMs: Long = 1600L,
    val autoSpeakInHandsFree: Boolean = true,
    val enableQuickChips: Boolean = true,
    val enableHapticFeedback: Boolean = true,
    val enableWaveformAnimation: Boolean = true,
    val enableEditTranscript: Boolean = true,
    val enableSmartGlossary: Boolean = true,
    val translationStyle: TranslationStyle = TranslationStyle.CONCISE,
    val showStyleToggleInDialogue: Boolean = true,

    // Audio & translation display
    val speakChineseForRussian: Boolean = true,
    val speakRussianForChinese: Boolean = true,
    val showPinyin: Boolean = true,
    val speechRate: Float = 0.95f,
    val ttsMode: TtsBackendMode = TtsBackendMode.AUTO_PREFER_SHERPA,
    val yuanToRubleRate: Float = 12.5f,

    // Fullscreen signboard options
    val autoMaxBrightnessOnSignboard: Boolean = true,
    val keepScreenOnSignboard: Boolean = true,
    val autoSpeakOnSignboard: Boolean = false,
    val showQuickRepliesOnSignboard: Boolean = true,
    val showVolumeWarning: Boolean = true,
    val attachFoodPrefsToSignboard: Boolean = true,

    // Photo OCR options
    val enableInteractiveMenuOverlay: Boolean = true,
    val enableAutoPriceConversion: Boolean = true,

    // Battery saver
    val autoUnloadMinutes: Int = 15,

    // User trip data
    val activeFoodPrefIds: Set<String> = emptySet(),
    val customPlaces: List<PhraseCard> = emptyList()
) {
    fun applyFullPreset(): TravelSettings = copy(
        micInputMode = MicInputMode.SMART,
        enableHandsFreeButton = true,
        enableQuickChips = true,
        enableHapticFeedback = true,
        enableWaveformAnimation = true,
        enableEditTranscript = true,
        enableSmartGlossary = true,
        showStyleToggleInDialogue = true,
        autoMaxBrightnessOnSignboard = true,
        keepScreenOnSignboard = true,
        showQuickRepliesOnSignboard = true,
        showVolumeWarning = true,
        attachFoodPrefsToSignboard = true,
        enableInteractiveMenuOverlay = true,
        enableAutoPriceConversion = true,
        autoUnloadMinutes = 15
    )

    fun applyMinimalPreset(): TravelSettings = copy(
        enableQuickChips = false,
        enableEditTranscript = false,
        showStyleToggleInDialogue = false,
        showQuickRepliesOnSignboard = false,
        showVolumeWarning = false,
        enableInteractiveMenuOverlay = false,
        enableAutoPriceConversion = false
    )

    fun applyBatteryPreset(): TravelSettings = copy(
        enableWaveformAnimation = false,
        enableHapticFeedback = false,
        autoMaxBrightnessOnSignboard = false,
        keepScreenOnSignboard = false,
        autoUnloadMinutes = 5
    )
}

data class NormalizedBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class OcrBlockResult(
    val id: String,
    val originalZh: String,
    val translatedRu: String,
    val pinyin: String,
    val bounds: NormalizedBox? = null,
    val detectedPriceYuan: Float? = null,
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
    val isTarBz2: Boolean = false,
    val mirrorUrls: List<String> = emptyList()
) {
    val humanSize: String
        get() = if (expectedBytes >= 1_000_000_000L) {
            String.format("%.2f ГБ", expectedBytes.toDouble() / 1_000_000_000.0)
        } else {
            String.format("%.0f МБ", expectedBytes.toDouble() / (1024.0 * 1024.0))
        }
}
