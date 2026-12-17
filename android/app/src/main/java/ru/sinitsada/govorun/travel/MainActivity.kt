package ru.sinitsada.govorun.travel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import ru.sinitsada.govorun.travel.audio.AudioRecorder
import ru.sinitsada.govorun.travel.model.DialogueMessage
import ru.sinitsada.govorun.travel.model.OcrBlockResult
import ru.sinitsada.govorun.travel.model.TravelLanguage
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

private data class SignboardPayload(
    val zh: String,
    val pinyin: String,
    val ru: String,
    val note: String = ""
)

class MainActivity : ComponentActivity() {
    private val app: GovorunTravelApp
        get() = application as GovorunTravelApp

    private val recorder = AudioRecorder()
    private val hasMicPerm = MutableStateFlow(false)
    private val hasCamPerm = MutableStateFlow(false)

    private val recordingLang = MutableStateFlow<TravelLanguage?>(null)
    private val isTranslatingDialogue = MutableStateFlow(false)
    private val dialogueStatus = MutableStateFlow<String?>(null)

    private val photoBitmap = MutableStateFlow<Bitmap?>(null)
    private val ocrBlocks = MutableStateFlow<List<OcrBlockResult>>(emptyList())
    private val isOcrBusy = MutableStateFlow(false)
    private val ocrStatus = MutableStateFlow<String?>(null)
    private val ocrError = MutableStateFlow<String?>(null)
    private var ocrJob: Job? = null

    private val selfTestLog = MutableStateFlow<String?>(null)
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
            GovorunTravelTheme {
                val settings by app.settingsRepository.settings.collectAsState()
                val messages by app.settingsRepository.dialogue.collectAsState()
                val assetsState by app.modelManager.state.collectAsState()
                val asrState by app.dualAsr.state.collectAsState()
                val translatorState by app.translator.state.collectAsState()
                val recLang by recordingLang.collectAsState()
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
                val pendingTab by requestedTab.collectAsState()

                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                var signboard by remember { mutableStateOf<SignboardPayload?>(null) }
                var showCalculator by remember { mutableStateOf(false) }

                if (pendingTab != null) {
                    selectedTab = pendingTab!!
                    requestedTab.value = null
                }

                val liveText = when (recLang) {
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
                                icon = { Icon(Icons.Rounded.AirplanemodeActive, contentDescription = null) },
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
                                levelProvider = { recLevel },
                                liveTranscriptText = liveText,
                                isTranslating = translating,
                                statusBanner = dStatus,
                                hyMtReady = assetsState.hyMtReady,
                                onStartHold = { lang -> startVoiceHold(lang) },
                                onReleaseHold = { finishVoiceHold() },
                                onTranslateTypedText = { text, lang -> translateAndAppend(text, lang) },
                                onSpeak = { text, lang -> speakText(text, lang) },
                                onShowFullscreen = { msg ->
                                    signboard = SignboardPayload(
                                        zh = msg.chineseText,
                                        pinyin = msg.chinesePinyin,
                                        ru = msg.russianText
                                    )
                                },
                                onToggleFlipTop = {
                                    app.settingsRepository.updateSettings { it.copy(flipTopHalf = !it.flipTopHalf) }
                                },
                                onClearDialogue = { app.settingsRepository.clearDialogue() },
                                onOpenReadiness = { selectedTab = 3 }
                            )

                            1 -> PhrasebookScreen(
                                settings = settings,
                                onSpeakChinese = { zh -> speakText(zh, TravelLanguage.ZH) },
                                onShowFullscreen = { card ->
                                    signboard = SignboardPayload(
                                        zh = card.zh,
                                        pinyin = card.pinyin.ifBlank { PinyinHelper.toPinyin(card.zh) },
                                        ru = card.ru,
                                        note = card.note
                                    )
                                },
                                onAddCustomPlace = { ru, zh, note ->
                                    app.settingsRepository.addCustomPlace(ru, zh, note)
                                },
                                onDeleteCustomPlace = { id ->
                                    app.settingsRepository.deleteCustomPlace(id)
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
                                    speakText("我们要这个：${block.originalZh}", TravelLanguage.ZH)
                                },
                                onShowDishFullscreen = { block ->
                                    signboard = SignboardPayload(
                                        zh = block.originalZh,
                                        pinyin = block.pinyin,
                                        ru = block.translatedRu.ifBlank { "Блюдо с меню" },
                                        note = "Покажите эту карточку официанту"
                                    )
                                },
                                onOpenReadiness = { selectedTab = 3 }
                            )

                            3 -> ReadinessScreen(
                                assetsState = assetsState,
                                asrState = asrState,
                                translatorState = translatorState,
                                settings = settings,
                                selfTestLog = testLog,
                                onDownloadAll = {
                                    lifecycleScope.launch {
                                        val ok = app.modelManager.downloadAllMissing(settings.offlineOnlyMode)
                                        if (ok) {
                                            app.tts.warmUpSherpaIfAvailable()
                                            app.translator.ensureLoaded()
                                        }
                                    }
                                },
                                onDownloadOne = { spec ->
                                    lifecycleScope.launch {
                                        val ok = app.modelManager.downloadAsset(spec, settings.offlineOnlyMode)
                                        if (ok) {
                                            app.tts.warmUpSherpaIfAvailable()
                                            if (spec.id == ru.sinitsada.govorun.travel.data.OfflineModelManager.HY_MT_SPEC.id) {
                                                app.translator.ensureLoaded()
                                            }
                                        }
                                    }
                                },
                                onCancelDownload = { app.modelManager.cancelActiveDownload() },
                                onDeleteAsset = { spec ->
                                    if (spec.id == ru.sinitsada.govorun.travel.data.OfflineModelManager.HY_MT_SPEC.id) {
                                        app.translator.unload()
                                    }
                                    app.modelManager.deleteAsset(spec)
                                },
                                onRunSelfTest = { runOfflineSelfTest() },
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
                    FullscreenSignboardDialog(
                        chineseText = sb.zh,
                        pinyin = sb.pinyin,
                        russianText = sb.ru,
                        note = sb.note,
                        onSpeakChinese = { speakText(sb.zh, TravelLanguage.ZH) },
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

    private fun startVoiceHold(lang: TravelLanguage) {
        if (!hasMicPerm.value) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (recordingLang.value != null) return

        app.tts.stop()
        dialogueStatus.value = null
        recordingLang.value = lang

        lifecycleScope.launch {
            try {
                if (!app.dualAsr.state.value.bothReady) {
                    app.dualAsr.loadBothIfAvailable()
                }
                app.dualAsr.startListening(lang)
                recorder.start(
                    context = this@MainActivity,
                    onChunk = { chunk -> app.dualAsr.pushChunk(chunk) },
                    onAutoStop = { finishVoiceHold() }
                )
            } catch (t: Throwable) {
                recordingLang.value = null
                dialogueStatus.value = t.message ?: "Ошибка запуска микрофона"
            }
        }
    }

    private fun finishVoiceHold() {
        val lang = recordingLang.value ?: return
        recordingLang.value = null
        lifecycleScope.launch {
            try {
                val rec = recorder.stop()
                if (rec.durationSec < 0.25) {
                    app.dualAsr.cancelListening()
                    dialogueStatus.value = "Удерживайте кнопку чуть дольше, пока говорите"
                    return@launch
                }
                val asrResult = app.dualAsr.finishListening()
                val text = asrResult.text.trim()
                if (text.isEmpty()) {
                    dialogueStatus.value = "Речь не распознана — попробуйте сказать чётче"
                    return@launch
                }
                translateAndAppend(text, lang)
            } catch (t: Throwable) {
                dialogueStatus.value = t.message ?: "Ошибка распознавания речи"
            }
        }
    }

    private fun translateAndAppend(sourceText: String, sourceLang: TravelLanguage) {
        val targetLang = sourceLang.opposite()
        lifecycleScope.launch {
            isTranslatingDialogue.value = true
            dialogueStatus.value = "Перевожу офлайн…"
            try {
                val res = app.translator.translate(
                    text = sourceText,
                    sourceLang = sourceLang,
                    targetLang = targetLang,
                    isMenuOcr = false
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
                dialogueStatus.value = null

                val s = app.settingsRepository.settings.value
                val shouldSpeak = (targetLang == TravelLanguage.ZH && s.speakChineseForRussian) ||
                    (targetLang == TravelLanguage.RU && s.speakRussianForChinese)
                if (shouldSpeak && res.translatedText.isNotBlank()) {
                    speakText(res.translatedText, targetLang)
                }
            } catch (t: Throwable) {
                dialogueStatus.value = t.message ?: "Ошибка перевода"
            } finally {
                isTranslatingDialogue.value = false
            }
        }
    }

    private fun speakText(text: String, lang: TravelLanguage) {
        val s = app.settingsRepository.settings.value
        lifecycleScope.launch {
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
    }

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

    private fun startPhotoPipeline(recognize: suspend () -> ru.sinitsada.govorun.travel.ocr.RecognizedPhotoText) {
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

                val initial = rec.blocks.map { blockText ->
                    OcrBlockResult(
                        id = UUID.randomUUID().toString(),
                        originalZh = blockText,
                        translatedRu = "",
                        pinyin = PinyinHelper.toPinyin(blockText),
                        isTranslating = true
                    )
                }
                ocrBlocks.value = initial

                if (!app.modelManager.state.value.hyMtReady) {
                    ocrBlocks.value = initial.map {
                        it.copy(
                            isTranslating = false,
                            error = "Скачайте HY-MT1.5 на вкладке «Модели» для перевода"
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

    private fun runOfflineSelfTest() {
        lifecycleScope.launch {
            selfTestLog.value = "Проверяю офлайн-движки…"
            val sb = StringBuilder()
            val asr = app.dualAsr.state.value
            sb.appendLine("• ASR RU+ZH: ${if (asr.bothReady) "✓ обе модели в памяти" else "⚠ не все загружены"}")
            sb.appendLine("• OCR китайский: ✓ встроен (ML Kit Bundled)")
            try {
                val t1 = app.translator.translate(
                    text = "Пожалуйста, сделайте это блюдо совсем не острым и без кинзы.",
                    sourceLang = TravelLanguage.RU,
                    targetLang = TravelLanguage.ZH
                )
                sb.appendLine("• Перевод RU→ZH (${t1.elapsedMs} мс): ${t1.translatedText}")
                val t2 = app.translator.translate(
                    text = "请问到亚龙湾打车大概多少钱？",
                    sourceLang = TravelLanguage.ZH,
                    targetLang = TravelLanguage.RU
                )
                sb.appendLine("• Перевод ZH→RU (${t2.elapsedMs} мс): ${t2.translatedText}")
            } catch (t: Throwable) {
                sb.appendLine("• Перевод HY-MT1.5: ✗ ${t.message}")
            }
            selfTestLog.value = sb.toString().trim()
        }
    }
}
