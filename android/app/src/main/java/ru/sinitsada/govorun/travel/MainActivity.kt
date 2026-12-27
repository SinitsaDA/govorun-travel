package ru.sinitsada.govorun.travel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.sinitsada.govorun.travel.asr.HandsFreePolicy
import ru.sinitsada.govorun.travel.audio.AudioRecorder
import ru.sinitsada.govorun.travel.data.OfflineModelManager
import ru.sinitsada.govorun.travel.model.DialogueMessage
import ru.sinitsada.govorun.travel.model.FoodPreference
import ru.sinitsada.govorun.travel.model.HandsFreePhase
import ru.sinitsada.govorun.travel.model.OcrBlockResult
import ru.sinitsada.govorun.travel.model.PhraseCard
import ru.sinitsada.govorun.travel.model.PhraseCategory
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.ocr.RecognizedPhotoText
import ru.sinitsada.govorun.travel.ui.components.FullscreenSignboardDialog
import ru.sinitsada.govorun.travel.ui.components.PriceCalculatorSheet
import ru.sinitsada.govorun.travel.ui.screens.DialogueScreen
import ru.sinitsada.govorun.travel.ui.screens.PhotoTranslateScreen
import ru.sinitsada.govorun.travel.ui.screens.PhrasebookScreen
import ru.sinitsada.govorun.travel.ui.screens.ReadinessScreen
import ru.sinitsada.govorun.travel.ui.theme.GovorunTravelTheme
import ru.sinitsada.govorun.travel.util.PinyinHelper
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

private data class SignboardPayload(
    val zh: String,
    val pinyin: String,
    val ru: String,
    val note: String = "",
    val attachFoodPrefs: Boolean = false
)

class MainActivity : ComponentActivity() {
    private val app: GovorunTravelApp
        get() = application as GovorunTravelApp

    private val recorder = AudioRecorder()
    private val hasMicPerm = MutableStateFlow(false)
    private val hasCamPerm = MutableStateFlow(false)

    // Manual recording state (with token to prevent fast press/release races)
    private val recordingLang = MutableStateFlow<TravelLanguage?>(null)
    private val manualSessionToken = AtomicLong(0L)
    private var manualStartJob: Job? = null

    // Hands-free real-time auto RU <-> ZH state
    private val handsFreeActive = MutableStateFlow(false)
    private val handsFreePhase = MutableStateFlow(HandsFreePhase.IDLE)
    private val handsFreeLiveLang = MutableStateFlow<TravelLanguage?>(null)
    private var handsFreeJob: Job? = null
    private var handsFreeChunkChannel: Channel<FloatArray>? = null
    @Volatile
    private var lastSpeakerLang: TravelLanguage? = null
    @Volatile
    private var handsFreeIgnoreMicUntilMs: Long = 0L

    private val isTranslatingDialogue = MutableStateFlow(false)
    private val dialogueStatus = MutableStateFlow<String?>(null)

    private val photoBitmap = MutableStateFlow<Bitmap?>(null)
    private val ocrBlocks = MutableStateFlow<List<OcrBlockResult>>(emptyList())
    private val isOcrBusy = MutableStateFlow(false)
    private val ocrStatus = MutableStateFlow<String?>(null)
    private val ocrError = MutableStateFlow<String?>(null)
    private var ocrJob: Job? = null

    private val selfTestLog = MutableStateFlow<String?>(null)
    private val micTestActive = MutableStateFlow(false)
    private val requestedTab = MutableStateFlow<Int?>(null)

    private val micPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPerm.value = granted
        if (!granted) {
            Toast.makeText(this, "Разрешите микрофон для голосового перевода", Toast.LENGTH_LONG).show()
        }
    }

    private val camPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCamPerm.value = granted
    }

    private val galleryPicker = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            processPhotoUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPermissions()
        handleIncomingImageIntent(intent)

        setContent {
            val settings by app.settingsRepository.settings.collectAsState()
            val messages by app.settingsRepository.dialogue.collectAsState()
            val assetsState by app.modelManager.state.collectAsState()
            val updateState by app.appUpdater.state.collectAsState()
            val asrState by app.dualAsr.state.collectAsState()
            val translatorState by app.translator.state.collectAsState()
            val recLang by recordingLang.collectAsState()
            val hfActive by handsFreeActive.collectAsState()
            val hfPhase by handsFreePhase.collectAsState()
            val hfLang by handsFreeLiveLang.collectAsState()
            val recLevel by recorder.level.collectAsState()
            val ruLive by app.dualAsr.ruLiveTranscript.collectAsState()
            val zhLive by app.dualAsr.zhLiveTranscript.collectAsState()
            val translating by isTranslatingDialogue.collectAsState()
            val dStatus by dialogueStatus.collectAsState()
            val camOk by hasCamPerm.collectAsState()
            val pBitmap by photoBitmap.collectAsState()
            val pBlocks by ocrBlocks.collectAsState()
            val pBusy by isOcrBusy.collectAsState()
            val pStatus by ocrStatus.collectAsState()
            val pErr by ocrError.collectAsState()
            val testLog by selfTestLog.collectAsState()
            val mTestActive by micTestActive.collectAsState()
            val pendingTab by requestedTab.collectAsState()

            // Battery saver: unload Hy-MT3 if idle beyond configured timeout
            LaunchedEffect(settings.autoUnloadMinutes) {
                while (true) {
                    delay(60_000L)
                    if (!isTranslatingDialogue.value && !handsFreeActive.value && !isOcrBusy.value) {
                        app.translator.unloadIfIdle(settings.autoUnloadMinutes)
                    }
                }
            }

            GovorunTravelTheme(themeMode = settings.themeMode) {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                var signboard by remember { mutableStateOf<SignboardPayload?>(null) }
                var showCalculator by remember { mutableStateOf(false) }

                if (pendingTab != null) {
                    selectedTab = pendingTab!!
                    requestedTab.value = null
                }

                // Pause hands-free cleanly if user switches away from Dialogue tab
                LaunchedEffect(selectedTab) {
                    if (selectedTab != 0 && handsFreeActive.value) {
                        stopHandsFree()
                    }
                }

                val liveText = when (recLang ?: hfLang) {
                    TravelLanguage.RU -> ruLive.fullText
                    TravelLanguage.ZH -> zhLive.fullText
                    null -> ""
                }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
                                label = { Text("Диалог") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Rounded.Book, contentDescription = null) },
                                label = { Text("Карточки") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = null) },
                                label = { Text("Фото") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (updateState.availableRelease != null || assetsState.remoteAsrUpdates.isNotEmpty()) {
                                                Badge()
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null)
                                    }
                                },
                                label = {
                                    Text(if (assetsState.isFullyReadyForChina) "Готово" else "Модели")
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            0 -> DialogueScreen(
                                settings = settings,
                                messages = messages,
                                recordingLang = recLang,
                                handsFreePhase = hfPhase,
                                handsFreeActive = hfActive,
                                handsFreeReady = asrState.handsFreeReady,
                                levelProvider = { recLevel },
                                liveTranscriptText = liveText,
                                isTranslating = translating,
                                statusBanner = dStatus,
                                hyMtReady = assetsState.hyMtReady,
                                translatorState = translatorState,
                                onStartRecording = { lang -> startManualVoice(lang) },
                                onStopRecording = { finishManualVoice() },
                                onCancelRecording = { cancelManualVoice() },
                                onToggleHandsFree = {
                                    if (handsFreeActive.value) stopHandsFree() else startHandsFree()
                                },
                                onTranslateTypedText = { text, lang -> translateAndAppend(text, lang) },
                                onRetranslateEditedMessage = { msg, edited -> retranslateMessage(msg, edited) },
                                onSpeak = { text, lang -> speakText(text, lang) },
                                onShowFullscreen = { msg ->
                                    signboard = SignboardPayload(
                                        zh = msg.chineseText,
                                        pinyin = msg.chinesePinyin,
                                        ru = msg.russianText
                                    )
                                },
                                onShowQuickCard = { card ->
                                    signboard = SignboardPayload(
                                        zh = card.zh,
                                        pinyin = card.pinyin.ifBlank { PinyinHelper.toPinyin(card.zh) },
                                        ru = card.ru,
                                        note = card.note,
                                        attachFoodPrefs = card.category == PhraseCategory.FOOD_MENU
                                    )
                                },
                                onToggleFlipTop = {
                                    app.settingsRepository.updateSettings { it.copy(flipTopHalf = !it.flipTopHalf) }
                                },
                                onToggleStyle = {
                                    app.settingsRepository.updateSettings {
                                        val next = if (it.translationStyle == TranslationStyle.CONCISE) {
                                            TranslationStyle.POLITE
                                        } else {
                                            TranslationStyle.CONCISE
                                        }
                                        it.copy(translationStyle = next)
                                    }
                                },
                                onClearDialogue = { app.settingsRepository.clearDialogue() },
                                onOpenReadiness = { selectedTab = 3 },
                                onOpenPhrasebook = { selectedTab = 1 }
                            )

                            1 -> PhrasebookScreen(
                                settings = settings,
                                onSpeakChinese = { zh -> speakText(zh, TravelLanguage.ZH) },
                                onShowFullscreen = { card ->
                                    signboard = SignboardPayload(
                                        zh = card.zh,
                                        pinyin = card.pinyin.ifBlank { PinyinHelper.toPinyin(card.zh) },
                                        ru = card.ru,
                                        note = card.note,
                                        attachFoodPrefs = card.category == PhraseCategory.FOOD_MENU
                                    )
                                },
                                onAddCustomPlace = { ru, zh, note ->
                                    app.settingsRepository.addCustomPlace(ru, zh, note)
                                },
                                onDeleteCustomPlace = { id ->
                                    app.settingsRepository.deleteCustomPlace(id)
                                },
                                onToggleFoodPref = { prefId ->
                                    app.settingsRepository.toggleFoodPreference(prefId)
                                },
                                onOpenCalculator = { showCalculator = true }
                            )

                            2 -> PhotoTranslateScreen(
                                hasCameraPermission = camOk,
                                hyMtReady = assetsState.hyMtReady,
                                previewBitmap = pBitmap,
                                ocrResults = pBlocks,
                                isBusy = pBusy,
                                statusMessage = pStatus,
                                errorMessage = pErr,
                                showPinyin = settings.showPinyin,
                                enableInteractiveOverlay = settings.enableInteractiveMenuOverlay,
                                enableAutoPriceConversion = settings.enableAutoPriceConversion,
                                yuanToRubleRate = settings.yuanToRubleRate,
                                onRequestCameraPermission = {
                                    camPermLauncher.launch(Manifest.permission.CAMERA)
                                },
                                onCapturedFile = { file -> processPhotoFile(file) },
                                onPickFromGallery = {
                                    galleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClearPhoto = { clearPhotoState() },
                                onSpeakWantThisDish = { block ->
                                    val prefsSuffix = if (settings.attachFoodPrefsToSignboard && settings.activeFoodPrefIds.isNotEmpty()) {
                                        val prefZh = settings.activeFoodPrefIds
                                            .mapNotNull { FoodPreference.fromId(it)?.zhLabel }
                                            .joinToString("，")
                                        if (prefZh.isNotEmpty()) "，$prefZh" else ""
                                    } else ""
                                    speakText("我们要这个：${block.originalZh}$prefsSuffix", TravelLanguage.ZH)
                                },
                                onShowDishFullscreen = { block ->
                                    signboard = SignboardPayload(
                                        zh = block.originalZh,
                                        pinyin = block.pinyin,
                                        ru = block.translatedRu.ifBlank { "Блюдо с меню" },
                                        note = "Покажите эту карточку официанту",
                                        attachFoodPrefs = true
                                    )
                                },
                                onOpenReadiness = { selectedTab = 3 }
                            )

                            3 -> ReadinessScreen(
                                assetsState = assetsState,
                                updateState = updateState,
                                asrState = asrState,
                                translatorState = translatorState,
                                settings = settings,
                                selfTestLog = testLog,
                                micTestActive = mTestActive,
                                onCheckUpdates = {
                                    app.appScope.launch {
                                        app.appUpdater.checkForUpdates(
                                            offlineOnly = settings.offlineOnlyMode,
                                            silent = false
                                        )
                                        app.modelManager.checkAsrModelUpdates(
                                            offlineOnly = settings.offlineOnlyMode,
                                            silent = false
                                        )
                                    }
                                },
                                onInstallUpdate = { rel ->
                                    app.appScope.launch {
                                        app.appUpdater.downloadAndInstall(rel, settings.offlineOnlyMode)
                                    }
                                },
                                onUpdateAsrModel = { update ->
                                    app.appScope.launch {
                                        val ok = app.modelManager.downloadAndInstallAsrUpdate(
                                            update = update,
                                            offlineOnly = settings.offlineOnlyMode,
                                            validatePair = { asr, vad -> app.dualAsr.validatePair(asr, vad) }
                                        )
                                        if (ok) {
                                            app.dualAsr.loadBothIfAvailable(forceReload = true)
                                        }
                                    }
                                },
                                onRetryBlockedAsset = { spec ->
                                    app.appScope.launch {
                                        when (spec.id) {
                                            OfflineModelManager.HY_MT_SPEC.id -> {
                                                app.modelManager.clearNativeLoadGuard("hymt")
                                                app.translator.ensureLoaded(forceReload = true)
                                            }
                                            OfflineModelManager.TTS_ZH_SPEC.id -> {
                                                app.modelManager.clearNativeLoadGuard(spec.id)
                                                app.tts.reloadLanguage(TravelLanguage.ZH)
                                            }
                                            OfflineModelManager.TTS_RU_SPEC.id -> {
                                                app.modelManager.clearNativeLoadGuard(spec.id)
                                                app.tts.reloadLanguage(TravelLanguage.RU)
                                            }
                                        }
                                    }
                                },
                                onDownloadAll = {
                                    app.appScope.launch {
                                        val ok = app.modelManager.downloadAllMissing(settings.offlineOnlyMode)
                                        if (ok) {
                                            app.tts.reloadLanguage(TravelLanguage.ZH)
                                            app.tts.reloadLanguage(TravelLanguage.RU)
                                            app.translator.ensureLoaded(forceReload = true)
                                        }
                                    }
                                },
                                onDownloadOne = { spec ->
                                    app.appScope.launch {
                                        val ok = app.modelManager.downloadAsset(spec, settings.offlineOnlyMode)
                                        if (ok) {
                                            when (spec.id) {
                                                OfflineModelManager.HY_MT_SPEC.id -> app.translator.ensureLoaded(forceReload = true)
                                                OfflineModelManager.TTS_ZH_SPEC.id -> app.tts.reloadLanguage(TravelLanguage.ZH)
                                                OfflineModelManager.TTS_RU_SPEC.id -> app.tts.reloadLanguage(TravelLanguage.RU)
                                            }
                                        }
                                    }
                                },
                                onCancelDownload = { app.modelManager.cancelActiveDownload() },
                                onDeleteAsset = { spec ->
                                    app.appScope.launch {
                                        when (spec.id) {
                                            OfflineModelManager.HY_MT_SPEC.id -> app.translator.unloadAndAwait()
                                            OfflineModelManager.TTS_ZH_SPEC.id -> app.tts.unloadLanguage(TravelLanguage.ZH)
                                            OfflineModelManager.TTS_RU_SPEC.id -> app.tts.unloadLanguage(TravelLanguage.RU)
                                        }
                                        app.modelManager.deleteAsset(spec)
                                    }
                                },
                                onDeleteLegacyModels = {
                                    val freedBytes = app.modelManager.deleteLegacyModels()
                                    val freedMb = freedBytes / (1024 * 1024)
                                    Toast.makeText(this@MainActivity, "Освобождено $freedMb МБ", Toast.LENGTH_SHORT).show()
                                },
                                onUnloadTranslatorNow = {
                                    app.translator.unload()
                                    Toast.makeText(this@MainActivity, "Модель Hy-MT3 выгружена из памяти", Toast.LENGTH_SHORT).show()
                                },
                                onRunSelfTest = { runOfflineSelfTest() },
                                onRunMicTest = { runMicTest3Sec() },
                                onTestVoice = { lang ->
                                    val sample = if (lang == TravelLanguage.ZH) {
                                        "你好！我们去三亚旅游，完全不要辣，谢谢！"
                                    } else {
                                        "Привет! Офлайн переводчик Говорун Тревел готов к поездке в Санью."
                                    }
                                    speakText(sample, lang)
                                },
                                onUpdateSettings = { transform ->
                                    app.settingsRepository.updateSettings(transform)
                                }
                            )
                        }
                    }
                }

                signboard?.let { sb ->
                    val prefs = if (sb.attachFoodPrefs && settings.attachFoodPrefsToSignboard) {
                        settings.activeFoodPrefIds.mapNotNull { FoodPreference.fromId(it) }
                    } else {
                        emptyList()
                    }
                    FullscreenSignboardDialog(
                        chineseText = sb.zh,
                        pinyin = sb.pinyin,
                        russianText = sb.ru,
                        note = sb.note,
                        foodPrefs = prefs,
                        autoMaxBrightness = settings.autoMaxBrightnessOnSignboard,
                        keepScreenOn = settings.keepScreenOnSignboard,
                        autoSpeakOnOpen = settings.autoSpeakOnSignboard,
                        showQuickReplies = settings.showQuickRepliesOnSignboard,
                        showVolumeWarning = settings.showVolumeWarning,
                        onSpeakChinese = { textZh -> speakText(textZh, TravelLanguage.ZH) },
                        onQuickReplySelected = { option -> speakText(option.ru, TravelLanguage.RU) },
                        onDismiss = { signboard = null }
                    )
                }

                if (showCalculator) {
                    PriceCalculatorSheet(
                        yuanToRubleRate = settings.yuanToRubleRate,
                        onSpeakOfferChinese = { amount ->
                            speakText("${amount}块可以吗？", TravelLanguage.ZH)
                        },
                        onDismiss = { showCalculator = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingImageIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        app.modelManager.refreshStatus()
        app.appUpdater.retryPendingInstallIfPermitted()
    }

    override fun onStop() {
        super.onStop()
        if (handsFreeActive.value) {
            stopHandsFree()
        }
    }

    private fun refreshPermissions() {
        hasMicPerm.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasCamPerm.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun handleIncomingImageIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (uri != null) {
            requestedTab.value = 2
            processPhotoUri(uri)
        }
    }

    private fun buildContextPhrases(): List<String> {
        val s = app.settingsRepository.settings.value
        if (!s.enableSmartGlossary) return emptyList()
        val list = mutableListOf(
            "Санья", "Ялунвань", "Дадунхай", "Саньавань", "Наньшань", "Учжичжоу",
            "三亚", "亚龙湾", "大东海", "南山", "蜈支洲岛", "不要辣", "香菜", "买单", "打表"
        )
        s.customPlaces.forEach { place ->
            list.add(place.ru)
            list.add(place.zh)
        }
        return list
    }

    private fun buildTranslationGlossary(): List<Pair<String, String>> {
        val s = app.settingsRepository.settings.value
        if (!s.enableSmartGlossary) return emptyList()
        val glossary = mutableListOf(
            "цзинь" to "斤（500克）",
            "Ялунвань" to "亚龙湾",
            "Дадунхай" to "大东海",
            "Санья" to "三亚",
            "Наньшань" to "南山"
        )
        s.customPlaces.forEach { place ->
            if (place.ru.isNotBlank() && place.zh.isNotBlank()) {
                glossary.add(place.ru to place.zh)
            }
        }
        return glossary
    }

    private fun vibrateTick() {
        if (!app.settingsRepository.settings.value.enableHapticFeedback) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(22L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    // === MANUAL SMART / TOGGLE / HOLD RECORDING ===

    private fun startManualVoice(lang: TravelLanguage) {
        if (handsFreeActive.value) stopHandsFree()
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (recordingLang.value != null) return

        val token = manualSessionToken.incrementAndGet()
        app.tts.stop()
        dialogueStatus.value = null
        recordingLang.value = lang
        vibrateTick()

        manualStartJob?.cancel()
        manualStartJob = lifecycleScope.launch {
            try {
                if (!app.dualAsr.state.value.bothReady) {
                    app.dualAsr.loadBothIfAvailable()
                }
                if (manualSessionToken.get() != token || recordingLang.value == null) return@launch
                app.dualAsr.startListening(lang, contextPhrases = buildContextPhrases())
                if (manualSessionToken.get() != token || recordingLang.value == null) {
                    app.dualAsr.cancelListening()
                    return@launch
                }
                recorder.start(
                    context = this@MainActivity,
                    continuousMode = false,
                    onChunk = { chunk -> app.dualAsr.pushChunk(chunk) },
                    onAutoStop = { finishManualVoice() }
                )
            } catch (t: Throwable) {
                if (manualSessionToken.get() == token) {
                    recordingLang.value = null
                    dialogueStatus.value = t.message ?: "Ошибка запуска микрофона"
                }
            }
        }
    }

    private fun finishManualVoice() {
        val lang = recordingLang.value ?: return
        val token = manualSessionToken.incrementAndGet()
        recordingLang.value = null
        vibrateTick()

        lifecycleScope.launch {
            try {
                manualStartJob?.join()
                val rec = recorder.stop()
                if (rec.durationSec < 0.25) {
                    app.dualAsr.cancelListening()
                    dialogueStatus.value = "Слишком коротко — скажите фразу чётче"
                    return@launch
                }
                val asrResult = app.dualAsr.finishListening()
                val text = asrResult.text.trim()
                if (text.isEmpty()) {
                    dialogueStatus.value = "Речь не распознана — попробуйте ещё раз"
                    return@launch
                }
                if (manualSessionToken.get() == token) {
                    translateAndAppend(text, lang)
                }
            } catch (t: Throwable) {
                dialogueStatus.value = t.message ?: "Ошибка распознавания речи"
            }
        }
    }

    private fun cancelManualVoice() {
        manualSessionToken.incrementAndGet()
        recordingLang.value = null
        vibrateTick()
        lifecycleScope.launch {
            manualStartJob?.cancel()
            recorder.cancel()
            app.dualAsr.cancelListening()
            dialogueStatus.value = "Запись отменена"
        }
    }

    // === HANDS-FREE AUTO RU <-> ZH MODE (NO BUTTONS) ===

    private fun startHandsFree() {
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (handsFreeActive.value) return
        if (recordingLang.value != null) cancelManualVoice()

        app.tts.stop()
        dialogueStatus.value = null
        handsFreeActive.value = true
        handsFreePhase.value = HandsFreePhase.LISTENING
        handsFreeLiveLang.value = null
        handsFreeIgnoreMicUntilMs = 0L
        vibrateTick()

        val channel = Channel<FloatArray>(capacity = Channel.UNLIMITED)
        handsFreeChunkChannel = channel

        handsFreeJob = lifecycleScope.launch {
            try {
                if (!app.dualAsr.state.value.handsFreeReady) {
                    app.dualAsr.loadBothIfAvailable()
                }
                if (!app.dualAsr.state.value.handsFreeReady) {
                    dialogueStatus.value = "Авто-режим пока недоступен — проверьте вкладку «Модели»"
                    stopHandsFree()
                    return@launch
                }
                app.dualAsr.resetVad()

                recorder.start(
                    context = this@MainActivity,
                    continuousMode = true,
                    onChunk = { chunk -> channel.trySend(chunk) }
                )

                val preRoll = ArrayDeque<FloatArray>()
                var preRollSamples = 0
                val utteranceChunks = ArrayList<FloatArray>()
                var utteranceSamples = 0
                var silenceSamples = 0
                var speechSamples = 0
                var inSpeech = false
                var streamingLang: TravelLanguage? = null
                var lidAttempted = false

                for (chunk in channel) {
                    if (!isActive || !handsFreeActive.value) break

                    val now = SystemClock.elapsedRealtime()
                    if (app.tts.isSpeaking.value || now < handsFreeIgnoreMicUntilMs) {
                        // Echo gate: ignore speaker output + short cooldown after TTS finishes
                        if (inSpeech) {
                            inSpeech = false
                            utteranceChunks.clear()
                            utteranceSamples = 0
                            silenceSamples = 0
                            speechSamples = 0
                            lidAttempted = false
                            if (streamingLang != null) {
                                app.dualAsr.cancelListening()
                                streamingLang = null
                                handsFreeLiveLang.value = null
                            }
                        }
                        preRoll.clear()
                        preRollSamples = 0
                        continue
                    }

                    val vadProb = app.dualAsr.processVad(chunk)
                    val threshold = if (inSpeech) {
                        HandsFreePolicy.VAD_CONTINUE_THRESHOLD
                    } else {
                        HandsFreePolicy.VAD_START_THRESHOLD
                    }

                    if (!inSpeech) {
                        // Maintain 0.5 s pre-roll buffer so first syllable is never cut off
                        preRoll.addLast(chunk)
                        preRollSamples += chunk.size
                        while (preRollSamples > HandsFreePolicy.PRE_ROLL_SAMPLES && preRoll.size > 1) {
                            preRollSamples -= preRoll.removeFirst().size
                        }

                        if (vadProb >= threshold) {
                            inSpeech = true
                            silenceSamples = 0
                            speechSamples = chunk.size
                            utteranceChunks.clear()
                            utteranceSamples = 0
                            for (p in preRoll) {
                                utteranceChunks.add(p)
                                utteranceSamples += p.size
                            }
                            preRoll.clear()
                            preRollSamples = 0
                            lidAttempted = false
                            streamingLang = null
                            handsFreeLiveLang.value = null
                            handsFreePhase.value = HandsFreePhase.DETECTING_LANG
                        } else if (handsFreePhase.value != HandsFreePhase.LISTENING) {
                            handsFreePhase.value = HandsFreePhase.LISTENING
                        }
                    } else {
                        utteranceChunks.add(chunk)
                        utteranceSamples += chunk.size

                        if (vadProb >= threshold) {
                            silenceSamples = 0
                            speechSamples += chunk.size
                        } else {
                            silenceSamples += chunk.size
                        }

                        if (streamingLang != null) {
                            app.dualAsr.pushChunk(chunk)
                        } else if (!lidAttempted && utteranceSamples >= HandsFreePolicy.EARLY_LID_SAMPLES) {
                            lidAttempted = true
                            val snapshot = mergeChunks(utteranceChunks, utteranceSamples)
                            val lidRes = app.dualAsr.detectLanguageRuZh(snapshot)
                            val picked = HandsFreePolicy.resolveLanguage(
                                lid = lidRes,
                                lastSpeakerLang = lastSpeakerLang,
                                isFinal = false
                            )
                            if (picked != null) {
                                streamingLang = picked
                                handsFreeLiveLang.value = picked
                                handsFreePhase.value = if (picked == TravelLanguage.RU) {
                                    HandsFreePhase.TRANSCRIBING_RU
                                } else {
                                    HandsFreePhase.TRANSCRIBING_ZH
                                }
                                app.dualAsr.startListening(picked, contextPhrases = buildContextPhrases())
                                app.dualAsr.pushChunk(snapshot)
                            }
                        }

                        val silenceMs = (silenceSamples * 1000L) / AudioRecorder.SAMPLE_RATE
                        val durationMs = (utteranceSamples * 1000L) / AudioRecorder.SAMPLE_RATE
                        val speechApproxMs = (speechSamples * 1000L) / AudioRecorder.SAMPLE_RATE
                        val silenceLimit = app.settingsRepository.settings.value.autoSilenceMs

                        if (silenceMs >= silenceLimit || durationMs >= HandsFreePolicy.MAX_UTTERANCE_MS) {
                            val totalAudio = mergeChunks(utteranceChunks, utteranceSamples)
                            val prevStreamLang = streamingLang

                            inSpeech = false
                            utteranceChunks.clear()
                            utteranceSamples = 0
                            silenceSamples = 0
                            speechSamples = 0
                            lidAttempted = false
                            streamingLang = null
                            handsFreeLiveLang.value = null

                            if (speechApproxMs < HandsFreePolicy.MIN_SPEECH_MS) {
                                if (prevStreamLang != null) app.dualAsr.cancelListening()
                                handsFreePhase.value = HandsFreePhase.LISTENING
                                continue
                            }

                            handsFreePhase.value = HandsFreePhase.TRANSLATING
                            val finalLid = app.dualAsr.detectLanguageRuZh(totalAudio)
                            val resolvedLang = if (prevStreamLang != null) {
                                val switchTo = HandsFreePolicy.shouldSwitchTranscriptEngine(prevStreamLang, finalLid)
                                switchTo ?: prevStreamLang
                            } else {
                                HandsFreePolicy.resolveLanguage(finalLid, lastSpeakerLang, isFinal = true)
                                    ?: TravelLanguage.RU
                            }

                            val transcript = when {
                                prevStreamLang == null -> {
                                    app.dualAsr.transcribeFull(totalAudio, resolvedLang)
                                }
                                prevStreamLang != resolvedLang -> {
                                    app.dualAsr.cancelListening()
                                    app.dualAsr.transcribeFull(totalAudio, resolvedLang)
                                }
                                else -> {
                                    app.dualAsr.finishListening()
                                }
                            }

                            val cleanText = transcript.text.trim()
                            if (cleanText.length < 2) {
                                handsFreePhase.value = HandsFreePhase.LISTENING
                                continue
                            }

                            lastSpeakerLang = resolvedLang
                            val speakBothWays = app.settingsRepository.settings.value.autoSpeakInHandsFree
                            translateAndAppendBlocking(
                                sourceText = cleanText,
                                sourceLang = resolvedLang,
                                forceSpeak = speakBothWays
                            )

                            handsFreePhase.value = HandsFreePhase.COOLDOWN
                            handsFreeIgnoreMicUntilMs = SystemClock.elapsedRealtime() + HandsFreePolicy.ECHO_COOLDOWN_MS
                            delay(HandsFreePolicy.ECHO_COOLDOWN_MS)
                            // Drain stale audio recorded during TTS playback so the app never hears itself
                            while (channel.tryReceive().isSuccess) {
                                // discard echo frame
                            }
                            preRoll.clear()
                            preRollSamples = 0
                            app.dualAsr.resetVad()
                            if (handsFreeActive.value) {
                                handsFreePhase.value = HandsFreePhase.LISTENING
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                dialogueStatus.value = t.message ?: "Ошибка авто-режима"
                stopHandsFree()
            }
        }
    }

    private fun stopHandsFree() {
        if (!handsFreeActive.value && handsFreeJob == null) return
        handsFreeActive.value = false
        handsFreePhase.value = HandsFreePhase.IDLE
        handsFreeLiveLang.value = null
        handsFreeChunkChannel?.close()
        handsFreeChunkChannel = null
        val job = handsFreeJob
        handsFreeJob = null
        lifecycleScope.launch {
            job?.cancel()
            recorder.cancel()
            app.dualAsr.cancelListening()
        }
    }

    private fun mergeChunks(chunks: List<FloatArray>, total: Int): FloatArray {
        val out = FloatArray(total)
        var pos = 0
        for (c in chunks) {
            System.arraycopy(c, 0, out, pos, c.size)
            pos += c.size
        }
        return out
    }

    // === TRANSLATION & EDIT ===

    private fun translateAndAppend(sourceText: String, sourceLang: TravelLanguage) {
        lifecycleScope.launch {
            translateAndAppendBlocking(sourceText, sourceLang, forceSpeak = null)
        }
    }

    private suspend fun translateAndAppendBlocking(
        sourceText: String,
        sourceLang: TravelLanguage,
        forceSpeak: Boolean?
    ) {
        val targetLang = sourceLang.opposite()
        val s = app.settingsRepository.settings.value
        isTranslatingDialogue.value = true
        dialogueStatus.value = "Перевожу офлайн…"
        try {
            val res = app.translator.translate(
                text = sourceText,
                sourceLang = sourceLang,
                targetLang = targetLang,
                isMenuOcr = false,
                style = s.translationStyle,
                glossary = buildTranslationGlossary()
            )
            val zhText = if (sourceLang == TravelLanguage.ZH) sourceText else res.translatedText
            val msg = DialogueMessage(
                speakerLang = sourceLang,
                sourceText = sourceText,
                translatedText = res.translatedText,
                chinesePinyin = PinyinHelper.toPinyin(zhText),
                elapsedMs = res.elapsedMs
            )
            app.settingsRepository.addDialogueMessage(msg)
            lastSpeakerLang = sourceLang
            dialogueStatus.value = null

            val shouldSpeak = forceSpeak ?: ((targetLang == TravelLanguage.ZH && s.speakChineseForRussian) ||
                (targetLang == TravelLanguage.RU && s.speakRussianForChinese))
            if (shouldSpeak && res.translatedText.isNotBlank()) {
                if (handsFreeActive.value) handsFreePhase.value = HandsFreePhase.SPEAKING
                speakTextBlocking(res.translatedText, targetLang)
            }
        } catch (t: Throwable) {
            dialogueStatus.value = t.message ?: "Ошибка перевода"
        } finally {
            isTranslatingDialogue.value = false
        }
    }

    private fun retranslateMessage(original: DialogueMessage, fixedSourceText: String) {
        lifecycleScope.launch {
            val targetLang = original.speakerLang.opposite()
            val s = app.settingsRepository.settings.value
            isTranslatingDialogue.value = true
            dialogueStatus.value = "Перевожу исправленную фразу…"
            try {
                val res = app.translator.translate(
                    text = fixedSourceText,
                    sourceLang = original.speakerLang,
                    targetLang = targetLang,
                    style = s.translationStyle,
                    glossary = buildTranslationGlossary()
                )
                val zhText = if (original.speakerLang == TravelLanguage.ZH) fixedSourceText else res.translatedText
                val updated = original.copy(
                    sourceText = fixedSourceText,
                    translatedText = res.translatedText,
                    chinesePinyin = PinyinHelper.toPinyin(zhText),
                    elapsedMs = res.elapsedMs
                )
                app.settingsRepository.replaceDialogueMessage(updated)
                dialogueStatus.value = null
            } catch (t: Throwable) {
                dialogueStatus.value = t.message ?: "Ошибка переперевода"
            } finally {
                isTranslatingDialogue.value = false
            }
        }
    }

    private fun speakText(text: String, lang: TravelLanguage) {
        lifecycleScope.launch {
            speakTextBlocking(text, lang)
        }
    }

    private suspend fun speakTextBlocking(text: String, lang: TravelLanguage) {
        val s = app.settingsRepository.settings.value
        val res = app.tts.speak(
            text = text,
            language = lang,
            speed = s.speechRate,
            mode = s.ttsMode
        )
        res.onFailure { err ->
            Toast.makeText(
                this@MainActivity,
                err.message ?: "Не удалось озвучить фразу",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // === PHOTO OCR PIPELINE ===

    private fun processPhotoUri(uri: Uri) {
        startPhotoPipeline { app.photoOcr.recognizeFromUri(uri) }
    }

    private fun processPhotoFile(file: File) {
        startPhotoPipeline {
            try {
                app.photoOcr.recognizeFromFile(file)
            } finally {
                file.delete()
            }
        }
    }

    private fun startPhotoPipeline(recognize: suspend () -> RecognizedPhotoText) {
        ocrJob?.cancel()
        ocrJob = lifecycleScope.launch {
            isOcrBusy.value = true
            ocrError.value = null
            ocrStatus.value = "Распознаю иероглифы с фото (офлайн OCR)…"
            try {
                val rec = recognize()
                photoBitmap.value = rec.previewBitmap
                if (rec.blocks.isEmpty()) {
                    ocrBlocks.value = emptyList()
                    ocrStatus.value = null
                    isOcrBusy.value = false
                    return@launch
                }

                val initial = rec.blocks.map { item ->
                    OcrBlockResult(
                        id = UUID.randomUUID().toString(),
                        originalZh = item.text,
                        translatedRu = "",
                        pinyin = PinyinHelper.toPinyin(item.text),
                        bounds = item.bounds,
                        detectedPriceYuan = item.detectedPriceYuan,
                        isTranslating = true
                    )
                }
                ocrBlocks.value = initial

                if (!app.modelManager.state.value.hyMtReady) {
                    ocrBlocks.value = initial.map {
                        it.copy(
                            isTranslating = false,
                            error = "Скачайте Hy-MT3 на вкладке «Модели» для перевода"
                        )
                    }
                    ocrStatus.value = "Распознано строк: ${initial.size} (без перевода)"
                    isOcrBusy.value = false
                    return@launch
                }

                val total = initial.size
                for (index in initial.indices) {
                    val item = initial[index]
                    ocrStatus.value = "Перевожу строку ${index + 1} из $total…"
                    val updated = runCatching {
                        val tr = app.translator.translate(
                            text = item.originalZh,
                            sourceLang = TravelLanguage.ZH,
                            targetLang = TravelLanguage.RU,
                            isMenuOcr = true
                        )
                        item.copy(translatedRu = tr.translatedText, isTranslating = false)
                    }.getOrElse { err ->
                        item.copy(
                            isTranslating = false,
                            error = err.message ?: "Ошибка перевода строки"
                        )
                    }
                    val currentList = ocrBlocks.value.toMutableList()
                    if (index < currentList.size) {
                        currentList[index] = updated
                        ocrBlocks.value = currentList
                    }
                }
                ocrStatus.value = "Готово! Переведено позиций: $total"
            } catch (t: Throwable) {
                ocrError.value = t.message ?: "Не удалось обработать фотографию"
            } finally {
                isOcrBusy.value = false
            }
        }
    }

    private fun clearPhotoState() {
        ocrJob?.cancel()
        app.translator.cancelCurrent()
        photoBitmap.value = null
        ocrBlocks.value = emptyList()
        ocrStatus.value = null
        ocrError.value = null
        isOcrBusy.value = false
    }

    // === FLIGHT CHECKLIST TESTS ===

    private fun runMicTest3Sec() {
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (handsFreeActive.value) stopHandsFree()
        lifecycleScope.launch {
            micTestActive.value = true
            selfTestLog.value = "Говорите в микрофон 3 секунды…"
            try {
                var peak = 0f
                recorder.start(
                    context = this@MainActivity,
                    continuousMode = false,
                    onChunk = { chunk ->
                        for (s in chunk) {
                            val a = kotlin.math.abs(s)
                            if (a > peak) peak = a
                        }
                    }
                )
                delay(3000L)
                val res = recorder.stop()
                val ok = peak > 0.03f && res.durationSec > 1.5
                selfTestLog.value = if (ok) {
                    "• Микрофон: ✓ сигнал отличный (пик ${String.format("%.2f", peak)}, ${String.format("%.1f с", res.durationSec)})"
                } else {
                    "• Микрофон: ⚠ слишком тихий сигнал (пик ${String.format("%.2f", peak)}) — скажите громче или проверьте разрешения"
                }
            } catch (t: Throwable) {
                selfTestLog.value = "• Микрофон: ✗ ${t.message}"
            } finally {
                micTestActive.value = false
            }
        }
    }

    private fun runOfflineSelfTest() {
        lifecycleScope.launch {
            selfTestLog.value = "Проверяю все офлайн-движки и целостность…"
            val sb = StringBuilder()
            val asr = app.dualAsr.state.value
            sb.appendLine("• ASR RU+ZH: ${if (asr.bothReady) "✓ обе модели в памяти" else "⚠ не все загружены"}")
            sb.appendLine("• Автоязык (tinylid + VAD): ${if (asr.handsFreeReady) "✓ готов (режим без кнопок работает)" else "⚠ не готов"}")
            sb.appendLine("• OCR китайский: ✓ встроен (ML Kit Bundled)")
            if (app.modelManager.resolveHyMtFile() != null) {
                val shaOk = withContext(Dispatchers.IO) { app.modelManager.verifyInstalledHyMtIntegrity() }
                sb.appendLine("• SHA-256 Hy-MT3: ${if (shaOk) "✓ файл не повреждён" else "✗ контрольная сумма не совпала!"}")
            }
            try {
                val t1 = app.translator.translate(
                    text = "Пожалуйста, сделайте это блюдо совсем не острым и без кинзы.",
                    sourceLang = TravelLanguage.RU,
                    targetLang = TravelLanguage.ZH,
                    style = app.settingsRepository.settings.value.translationStyle,
                    glossary = buildTranslationGlossary()
                )
                sb.appendLine("• Перевод RU→ZH (${t1.elapsedMs} мс): ${t1.translatedText}")
                val t2 = app.translator.translate(
                    text = "请问到亚龙湾打车大概多少钱？",
                    sourceLang = TravelLanguage.ZH,
                    targetLang = TravelLanguage.RU
                )
                sb.appendLine("• Перевод ZH→RU (${t2.elapsedMs} мс): ${t2.translatedText}")
            } catch (t: Throwable) {
                sb.appendLine("• Перевод Hy-MT3: ✗ ${t.message}")
            }
            selfTestLog.value = sb.toString().trim()
        }
    }
}
