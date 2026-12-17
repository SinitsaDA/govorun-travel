package ru.sinitsada.govorun.travel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ScreenRotation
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.sinitsada.govorun.travel.model.DialogueMessage
import ru.sinitsada.govorun.travel.model.TravelLanguage
import ru.sinitsada.govorun.travel.model.TravelSettings
import ru.sinitsada.govorun.travel.ui.theme.TravelChinaCrimson
import ru.sinitsada.govorun.travel.ui.theme.TravelOceanBlue

@Composable
fun DialogueScreen(
    settings: TravelSettings,
    messages: List<DialogueMessage>,
    recordingLang: TravelLanguage?,
    levelProvider: () -> Float,
    liveTranscriptText: String,
    isTranslating: Boolean,
    statusBanner: String?,
    hyMtReady: Boolean,
    onStartHold: (TravelLanguage) -> Unit,
    onReleaseHold: () -> Unit,
    onTranslateTypedText: (String, TravelLanguage) -> Unit,
    onSpeak: (String, TravelLanguage) -> Unit,
    onShowFullscreen: (DialogueMessage) -> Unit,
    onToggleFlipTop: () -> Unit,
    onClearDialogue: () -> Unit,
    onOpenReadiness: () -> Unit
) {
    val latestMessage = messages.lastOrNull()
    var showTypeDialog by remember { mutableStateOf(false) }
    var typedInput by remember { mutableStateOf("") }
    var typedLang by remember { mutableStateOf(TravelLanguage.RU) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // === TOP HALF: CHINESE INTERLOCUTOR (rotated 180° in Face-to-Face mode) ===
        Surface(
            modifier = Modifier
                .weight(0.44f)
                .fillMaxWidth()
                .graphicsLayer {
                    rotationZ = if (settings.flipTopHalf) 180f else 0f
                },
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        recordingLang == TravelLanguage.ZH -> {
                            Text(
                                text = liveTranscriptText.ifBlank { "正在听您说话… (Слушаю китайский)" },
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        isTranslating -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Text("正在翻译…", fontSize = 18.sp)
                            }
                        }
                        latestMessage != null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = latestMessage.chineseText,
                                    fontSize = if (latestMessage.chineseText.length <= 24) 30.sp else 22.sp,
                                    lineHeight = if (latestMessage.chineseText.length <= 24) 38.sp else 29.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (settings.showPinyin && latestMessage.chinesePinyin.isNotBlank()) {
                                    Text(
                                        text = latestMessage.chinesePinyin,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(onClick = { onSpeak(latestMessage.chineseText, TravelLanguage.ZH) }) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Озвучить")
                                    }
                                    IconButton(onClick = { onShowFullscreen(latestMessage) }) {
                                        Icon(Icons.Rounded.Fullscreen, contentDescription = "На весь экран")
                                    }
                                }
                            }
                        }
                        else -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "您好！请按住下方按钮说中文",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Сторона собеседника (中文)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HoldToSpeakBar(
                    label = "中文 · 按住说话",
                    activeLabel = "正在聆听… 松开翻译",
                    accentColor = TravelChinaCrimson,
                    isRecordingThis = recordingLang == TravelLanguage.ZH,
                    enabled = recordingLang == null || recordingLang == TravelLanguage.ZH,
                    levelProvider = levelProvider,
                    onPress = { onStartHold(TravelLanguage.ZH) },
                    onRelease = onReleaseHold
                )
            }
        }

        // === MIDDLE CONTROL DIVIDER ===
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleFlipTop) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = "Перевернуть верхнюю половину на 180°",
                            tint = if (settings.flipTopHalf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (settings.flipTopHalf) "Режим вдвоём (180°)" else "Обычный экран",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        typedLang = TravelLanguage.RU
                        typedInput = ""
                        showTypeDialog = true
                    }) {
                        Icon(Icons.Rounded.Keyboard, contentDescription = "Ввести текст вручную")
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(onClick = onClearDialogue) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Очистить диалог")
                        }
                    }
                }
            }
        }
        HorizontalDivider()

        // === BOTTOM HALF: YOUR SIDE (RUSSIAN) + DIALOGUE FEED ===
        Column(
            modifier = Modifier
                .weight(0.56f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (!hyMtReady) {
                Card(
                    onClick = onOpenReadiness,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "Модель переводчика HY-MT1.5 ещё не скачана. Нажмите сюда → вкладка «Готовность», чтобы скачать её до вылета по Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (statusBanner != null) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            if (recordingLang == TravelLanguage.RU) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = liveTranscriptText.ifBlank { "Слушаю по-русски… Говорите" },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            } else if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Удерживайте синюю кнопку внизу и скажите фразу по-русски — телефон переведёт и озвучит её по-китайски.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = messages,
                        key = { it.id },
                        contentType = { it.speakerLang }
                    ) { msg ->
                        DialogueBubbleCard(
                            message = msg,
                            showPinyin = settings.showPinyin,
                            onSpeakChinese = { onSpeak(msg.chineseText, TravelLanguage.ZH) },
                            onSpeakRussian = { onSpeak(msg.russianText, TravelLanguage.RU) },
                            onShowFullscreen = { onShowFullscreen(msg) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            HoldToSpeakBar(
                label = "Русский · Удерживайте и говорите",
                activeLabel = "Слушаю… Отпустите для перевода",
                accentColor = TravelOceanBlue,
                isRecordingThis = recordingLang == TravelLanguage.RU,
                enabled = recordingLang == null || recordingLang == TravelLanguage.RU,
                levelProvider = levelProvider,
                onPress = { onStartHold(TravelLanguage.RU) },
                onRelease = onReleaseHold
            )
        }
    }

    if (showTypeDialog) {
        AlertDialog(
            onDismissRequest = { showTypeDialog = false },
            title = { Text("Перевести текстом") },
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
                            Text(if (typedLang == TravelLanguage.RU) "Фраза на русском" else "Фраза на китайском")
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
                        if (txt.isNotEmpty()) {
                            onTranslateTypedText(txt, typedLang)
                        }
                        showTypeDialog = false
                    }
                ) {
                    Text("Перевести")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTypeDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun DialogueBubbleCard(
    message: DialogueMessage,
    showPinyin: Boolean,
    onSpeakChinese: () -> Unit,
    onSpeakRussian: () -> Unit,
    onShowFullscreen: () -> Unit
) {
    val isFromRussian = message.speakerLang == TravelLanguage.RU
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isFromRussian) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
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
                fontSize = 18.sp,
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
                        text = "${String.format("%.1f", message.elapsedMs / 1000.0)} с",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(onClick = onSpeakChinese) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ZH")
                }
                TextButton(onClick = onSpeakRussian) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("RU")
                }
                IconButton(onClick = onShowFullscreen) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = "Крупно на экран")
                }
            }
        }
    }
}

@Composable
private fun HoldToSpeakBar(
    label: String,
    activeLabel: String,
    accentColor: Color,
    isRecordingThis: Boolean,
    enabled: Boolean,
    levelProvider: () -> Float,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    val bgColor = if (enabled) accentColor else accentColor.copy(alpha = 0.4f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .drawBehind {
                if (isRecordingThis) {
                    val lvl = levelProvider().coerceIn(0f, 1f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f + lvl * 0.24f),
                        cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                    )
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = if (isRecordingThis) activeLabel else label
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        onPress()
                        try {
                            tryAwaitRelease()
                        } finally {
                            onRelease()
                        }
                    }
                )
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
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (isRecordingThis) activeLabel else label,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
