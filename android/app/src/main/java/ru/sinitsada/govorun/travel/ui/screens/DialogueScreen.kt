package ru.sinitsada.govorun.travel.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.sinitsada.govorun.travel.data.SanyaPhrasebook
import ru.sinitsada.govorun.travel.model.DialogueMessage
import ru.sinitsada.govorun.travel.model.HandsFreePhase
import ru.sinitsada.govorun.travel.model.MicInputMode
import ru.sinitsada.govorun.travel.model.PhraseCard
import ru.sinitsada.govorun.travel.model.TranslationStyle
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TravelSettings
import ru.sinitsada.govorun.travel.translate.TranslatorState
import ru.sinitsada.govorun.travel.ui.components.VoiceWaveVisualizer
import ru.sinitsada.govorun.travel.ui.i18n.LocalAppStrings
import ru.sinitsada.govorun.travel.ui.theme.TravelAmber
import ru.sinitsada.govorun.travel.ui.theme.TravelChinaCrimson
import ru.sinitsada.govorun.travel.ui.theme.TravelJadeGreen
import ru.sinitsada.govorun.travel.ui.theme.TravelOceanBlue

@Composable
fun DialogueScreen(
    settings: TravelSettings,
    messages: List<DialogueMessage>,
    recordingLang: TravelLanguage?,
    handsFreePhase: HandsFreePhase,
    handsFreeActive: Boolean,
    handsFreeReady: Boolean,
    asrError: String?,
    levelProvider: () -> Float,
    liveTranscriptText: String,
    isTranslating: Boolean,
    statusBanner: String?,
    hyMtReady: Boolean,
    translatorState: TranslatorState,
    onStartRecording: (TravelLanguage) -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onTranslateTypedText: (String, TravelLanguage) -> Unit,
    onRetranslateEditedMessage: (DialogueMessage, String) -> Unit,
    onSpeak: (String, TravelLanguage) -> Unit,
    onShowFullscreen: (DialogueMessage) -> Unit,
    onShowQuickCard: (PhraseCard) -> Unit,
    onToggleFlipTop: () -> Unit,
    onToggleStyle: () -> Unit,
    onClearDialogue: () -> Unit,
    onOpenReadiness: () -> Unit,
    onOpenPhrasebook: () -> Unit
) {
    val s = LocalAppStrings.current
    val latestMessage = messages.lastOrNull()
    var showTypeDialog by remember { mutableStateOf(false) }
    var typedInput by remember { mutableStateOf("") }
    var typedLang by remember { mutableStateOf(TravelLanguage.RU) }
    var editingMessage by remember { mutableStateOf<DialogueMessage?>(null) }
    var editedText by remember { mutableStateOf("") }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(recordingLang) {
        if (recordingLang != null) {
            elapsedSec = 0L
            while (true) {
                delay(1000L)
                elapsedSec += 1L
            }
        } else {
            elapsedSec = 0L
        }
    }

    val quickChips = remember(settings.customPlaces) {
        val list = mutableListOf<PhraseCard>()
        settings.customPlaces.firstOrNull()?.let { list.add(it) }
        val ids = listOf("food-no-spicy", "food-no-cilantro", "food-bill", "taxi-meter")
        ids.forEach { id ->
            SanyaPhrasebook.defaultCards.firstOrNull { it.id == id }?.let { list.add(it) }
        }
        list
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // === OPTIONAL TOP HALF: FLIPPED 180° INTERLOCUTOR VIEW ===
        if (settings.flipTopHalf) {
            Surface(
                modifier = Modifier
                    .weight(0.37f)
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = 180f },
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            handsFreeActive && handsFreePhase == HandsFreePhase.TRANSCRIBING_ZH -> {
                                Text(
                                    text = liveTranscriptText.ifBlank { handsFreePhase.zhLabel },
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            recordingLang == TravelLanguage.ZH -> {
                                Text(
                                    text = liveTranscriptText.ifBlank { "正在听您说话…" },
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            isTranslating || handsFreePhase == HandsFreePhase.TRANSLATING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                    Text("正在翻译…", fontSize = 18.sp)
                                }
                            }
                            latestMessage != null -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.clickable { onShowFullscreen(latestMessage) }
                                ) {
                                    Text(
                                        text = latestMessage.chineseText,
                                        fontSize = if (latestMessage.chineseText.length <= 22) 30.sp else 22.sp,
                                        lineHeight = if (latestMessage.chineseText.length <= 22) 38.sp else 29.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (settings.showPinyin && latestMessage.chinesePinyin.isNotBlank()) {
                                        Text(
                                            text = latestMessage.chinesePinyin,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = { onSpeak(latestMessage.chineseText, TravelLanguage.ZH) }) {
                                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = s.speak)
                                        }
                                        IconButton(onClick = { onShowFullscreen(latestMessage) }) {
                                            Icon(Icons.Rounded.Fullscreen, contentDescription = s.showLarge)
                                        }
                                    }
                                }
                            }
                            else -> {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (handsFreeActive) handsFreePhase.zhLabel else "您好！请直接说中文",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = s.interlocutorScreenCaption,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (handsFreeActive) {
                        Surface(
                            color = TravelJadeGreen.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "● ${handsFreePhase.zhLabel}",
                                color = TravelJadeGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // === COMPACT CONTROL BAR ===
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = when {
                        !hyMtReady -> MaterialTheme.colorScheme.error
                        translatorState is TranslatorState.Ready -> TravelJadeGreen
                        translatorState is TranslatorState.Loading -> TravelAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        onClick = onOpenReadiness,
                        shape = RoundedCornerShape(999.dp),
                        color = dotColor.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = when {
                                    !hyMtReady -> s.statusModels
                                    translatorState is TranslatorState.Ready -> s.statusOffline
                                    translatorState is TranslatorState.Loading -> s.statusLoading
                                    else -> s.statusSleep
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = dotColor
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleFlipTop,
                        shape = RoundedCornerShape(999.dp),
                        color = if (settings.flipTopHalf) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ScreenRotation,
                                contentDescription = s.flip180,
                                modifier = Modifier.size(14.dp),
                                tint = if (settings.flipTopHalf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "180°",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (settings.showStyleToggleInDialogue) {
                        Surface(
                            onClick = onToggleStyle,
                            shape = RoundedCornerShape(999.dp),
                            color = if (settings.translationStyle == TranslationStyle.POLITE) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = s.translationStyleShort(settings.translationStyle),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            typedLang = TravelLanguage.RU
                            typedInput = ""
                            showTypeDialog = true
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Keyboard, contentDescription = s.typeTextDesc, modifier = Modifier.size(20.dp))
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearDialogue,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = s.clearDialogueDesc, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

        // === MAIN AREA: FEED + QUICK CHIPS + THUMB DOCK ===
        Column(
            modifier = Modifier
                .weight(if (settings.flipTopHalf) 0.63f else 1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!hyMtReady) {
                Card(
                    onClick = onOpenReadiness,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = s.hyMtMissingBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (statusBanner != null) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Live feed / live transcript
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val showLiveTranscript = (recordingLang != null) ||
                    (handsFreeActive && (handsFreePhase == HandsFreePhase.TRANSCRIBING_RU ||
                        handsFreePhase == HandsFreePhase.TRANSCRIBING_ZH ||
                        handsFreePhase == HandsFreePhase.DETECTING_LANG))

                when {
                    showLiveTranscript -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = when {
                                    handsFreeActive -> s.handsFreePhaseLabel(handsFreePhase)
                                    recordingLang == TravelLanguage.ZH -> s.listeningChinese
                                    else -> s.listeningRussian
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = liveTranscriptText.ifBlank { s.speakFreely },
                                fontSize = 23.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (settings.enableWaveformAnimation) {
                                Spacer(Modifier.height(16.dp))
                                VoiceWaveVisualizer(
                                    active = true,
                                    color = when {
                                        handsFreeActive -> TravelJadeGreen
                                        recordingLang == TravelLanguage.ZH -> TravelChinaCrimson
                                        else -> TravelOceanBlue
                                    },
                                    levelProvider = levelProvider,
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .height(38.dp)
                                )
                            }
                        }
                    }
                    messages.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (settings.enableHandsFreeButton) {
                                    s.dialogueEmptyWithHandsFree
                                } else {
                                    s.dialogueEmptyManualOnly
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(
                                items = messages,
                                key = { it.id },
                                contentType = { it.speakerLang }
                            ) { msg ->
                                DialogueBubbleCard(
                                    message = msg,
                                    showPinyin = settings.showPinyin,
                                    showEditButton = settings.enableEditTranscript,
                                    onSpeakChinese = { onSpeak(msg.chineseText, TravelLanguage.ZH) },
                                    onSpeakRussian = { onSpeak(msg.russianText, TravelLanguage.RU) },
                                    onEdit = {
                                        editingMessage = msg
                                        editedText = msg.sourceText
                                    },
                                    onShowFullscreen = { onShowFullscreen(msg) }
                                )
                            }
                        }
                    }
                }
            }

            // Quick phrase chips above thumb dock
            if (settings.enableQuickChips) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (settings.customPlaces.isEmpty()) {
                        item(key = "add_hotel_chip") {
                            Surface(
                                onClick = onOpenPhrasebook,
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Hotel, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(s.addHotelChip, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    items(items = quickChips, key = { it.id }) { card ->
                        Surface(
                            onClick = { onShowQuickCard(card) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (card.isCustom) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = when {
                                    card.isCustom -> "🏠 ${card.ru}"
                                    s.uiLanguage == ru.sinitsada.govorun.travel.model.UiLanguage.ZH -> card.zh.take(10)
                                    else -> card.ru.removeSuffix(", пожалуйста!").removeSuffix(", пожалуйста")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // === HANDS-FREE AUTO CONVERSATION BAR ===
            if (settings.enableHandsFreeButton && recordingLang == null) {
                val hasError = !handsFreeActive && !handsFreeReady && !asrError.isNullOrBlank()
                val accent = if (hasError) MaterialTheme.colorScheme.error else TravelJadeGreen
                Surface(
                    onClick = onToggleHandsFree,
                    shape = RoundedCornerShape(16.dp),
                    color = if (handsFreeActive) accent else accent.copy(alpha = 0.13f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .border(
                            width = if (handsFreeActive) 0.dp else 1.dp,
                            color = accent.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (handsFreeActive) Icons.Rounded.Stop else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (handsFreeActive) Color.White else accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = when {
                                    handsFreeActive -> s.handsFreePhaseLabel(handsFreePhase)
                                    handsFreeReady -> s.handsFreeIdleReady
                                    hasError -> s.handsFreeRetry
                                    else -> s.handsFreeLoading
                                },
                                color = if (handsFreeActive) Color.White else accent,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        if (handsFreeActive && settings.enableWaveformAnimation) {
                            VoiceWaveVisualizer(
                                active = handsFreePhase == HandsFreePhase.LISTENING ||
                                    handsFreePhase == HandsFreePhase.TRANSCRIBING_RU ||
                                    handsFreePhase == HandsFreePhase.TRANSCRIBING_ZH,
                                color = Color.White,
                                levelProvider = levelProvider,
                                columns = 12,
                                rows = 3,
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(22.dp)
                            )
                        }
                    }
                }
            }

            // === BOTTOM THUMB DOCK (SMART / TOGGLE / HOLD) ===
            if (recordingLang != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onCancelRecording,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .height(62.dp)
                            .width(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = s.cancelRecordingDesc,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val activeColor = if (recordingLang == TravelLanguage.RU) TravelOceanBlue else TravelChinaCrimson
                    Surface(
                        onClick = onStopRecording,
                        shape = RoundedCornerShape(18.dp),
                        color = activeColor,
                        modifier = Modifier
                            .weight(1f)
                            .height(62.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = String.format(s.stopAndTranslateFmt, elapsedSec / 60, elapsedSec % 60),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                val hintSuffix = when (settings.micInputMode) {
                    MicInputMode.SMART -> s.micTapHold
                    MicInputMode.TOGGLE -> s.micTap
                    MicInputMode.HOLD -> s.micHold
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmartSpeakButton(
                        title = s.micRuTitle,
                        subtitle = hintSuffix,
                        accentColor = TravelOceanBlue,
                        enabled = !handsFreeActive,
                        inputMode = settings.micInputMode,
                        onStart = { onStartRecording(TravelLanguage.RU) },
                        onStop = onStopRecording,
                        modifier = Modifier.weight(1f)
                    )
                    SmartSpeakButton(
                        title = "中文",
                        subtitle = when (settings.micInputMode) {
                            MicInputMode.SMART -> "点击 / 按住"
                            MicInputMode.TOGGLE -> "点击说话"
                            MicInputMode.HOLD -> "按住说话"
                        },
                        accentColor = TravelChinaCrimson,
                        enabled = !handsFreeActive,
                        inputMode = settings.micInputMode,
                        onStart = { onStartRecording(TravelLanguage.ZH) },
                        onStop = onStopRecording,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showTypeDialog) {
        AlertDialog(
            onDismissRequest = { showTypeDialog = false },
            title = { Text(s.typeDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { typedLang = TravelLanguage.RU }) {
                            Text(
                                text = "RU → ZH",
                                fontWeight = if (typedLang == TravelLanguage.RU) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        TextButton(onClick = { typedLang = TravelLanguage.ZH }) {
                            Text(
                                text = "ZH → RU",
                                fontWeight = if (typedLang == TravelLanguage.ZH) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                    OutlinedTextField(
                        value = typedInput,
                        onValueChange = { typedInput = it },
                        label = {
                            Text(if (typedLang == TravelLanguage.RU) s.typeLabelRu else s.typeLabelZh)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val txt = typedInput.trim()
                        if (txt.isNotEmpty()) onTranslateTypedText(txt, typedLang)
                        showTypeDialog = false
                    }
                ) {
                    Text(s.translate)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTypeDialog = false }) { Text(s.cancel) }
            }
        )
    }

    editingMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(s.editDialogTitle) },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = {
                        Text(if (msg.speakerLang == TravelLanguage.RU) s.editSourceRu else s.editSourceZh)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val fixed = editedText.trim()
                        if (fixed.isNotEmpty()) {
                            onRetranslateEditedMessage(msg, fixed)
                        }
                        editingMessage = null
                    }
                ) {
                    Text(s.retranslate)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun DialogueBubbleCard(
    message: DialogueMessage,
    showPinyin: Boolean,
    showEditButton: Boolean,
    onSpeakChinese: () -> Unit,
    onSpeakRussian: () -> Unit,
    onEdit: () -> Unit,
    onShowFullscreen: () -> Unit
) {
    val s = LocalAppStrings.current
    val isFromRussian = message.speakerLang == TravelLanguage.RU
    Card(
        onClick = onShowFullscreen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFromRussian) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFromRussian) 0.dp else 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = message.russianText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (!isFromRussian) FontWeight.Bold else FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = message.chineseText,
                fontSize = 19.sp,
                fontWeight = if (isFromRussian) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.secondary
            )
            if (showPinyin && message.chinesePinyin.isNotBlank()) {
                Text(
                    text = message.chinesePinyin,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (message.elapsedMs > 0) {
                    Text(
                        text = "${String.format("%.1f", message.elapsedMs / 1000.0)} ${s.secondsShort}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (showEditButton) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = s.edit, modifier = Modifier.size(18.dp))
                    }
                }
                TextButton(onClick = onSpeakChinese, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("ZH", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onSpeakRussian, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("RU", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onShowFullscreen, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = s.showLarge, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun SmartSpeakButton(
    title: String,
    subtitle: String,
    accentColor: Color,
    enabled: Boolean,
    inputMode: MicInputMode,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentStart by rememberUpdatedState(onStart)
    val currentStop by rememberUpdatedState(onStop)
    val bgColor = if (enabled) accentColor else accentColor.copy(alpha = 0.35f)

    Box(
        modifier = modifier
            .height(62.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .semantics(mergeDescendants = true) {
                contentDescription = "$title ($subtitle)"
            }
            .pointerInput(enabled, inputMode) {
                if (!enabled) return@pointerInput
                when (inputMode) {
                    MicInputMode.TOGGLE -> {
                        detectTapGestures(onTap = { currentStart() })
                    }
                    MicInputMode.HOLD -> {
                        detectTapGestures(
                            onPress = {
                                currentStart()
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    currentStop()
                                }
                            }
                        )
                    }
                    MicInputMode.SMART -> {
                        detectTapGestures(
                            onPress = {
                                val downAt = SystemClock.elapsedRealtime()
                                currentStart()
                                val released = tryAwaitRelease()
                                val heldMs = SystemClock.elapsedRealtime() - downAt
                                if (!released || heldMs >= 420L) {
                                    currentStop()
                                }
                            }
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp
                )
            }
        }
    }
}
