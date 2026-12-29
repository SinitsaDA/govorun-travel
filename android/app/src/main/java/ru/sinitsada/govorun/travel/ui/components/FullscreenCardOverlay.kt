package ru.sinitsada.govorun.travel.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.sinitsada.govorun.travel.model.FoodPreference
import ru.sinitsada.govorun.travel.model.QuickChineseReplies
import ru.sinitsada.govorun.travel.model.QuickReplyOption
import ru.sinitsada.govorun.travel.ui.i18n.LocalAppStrings

/**
 * Giant high-contrast signboard overlay to show a taxi driver, waiter, or receptionist
 * from arm's length — even in bright Sanya sunlight or noisy streets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FullscreenSignboardDialog(
    chineseText: String,
    pinyin: String,
    russianText: String,
    note: String = "",
    foodPrefs: List<FoodPreference> = emptyList(),
    autoMaxBrightness: Boolean = true,
    keepScreenOn: Boolean = true,
    autoSpeakOnOpen: Boolean = false,
    showQuickReplies: Boolean = true,
    showVolumeWarning: Boolean = true,
    onSpeakChinese: (String) -> Unit,
    onQuickReplySelected: (QuickReplyOption) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    var flipped by remember { mutableStateOf(false) }
    var selectedReply by remember { mutableStateOf<QuickReplyOption?>(null) }
    var mediaVolume by remember {
        mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 10)
    }
    val maxVolume = remember { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15 }

    // Apply max brightness & keep-screen-on while open, restore cleanly on close
    DisposableEffect(autoMaxBrightness, keepScreenOn) {
        val window = activity?.window
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            if (keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (autoMaxBrightness) {
                val lp = window.attributes
                lp.screenBrightness = 1.0f
                window.attributes = lp
            }
        }
        onDispose {
            if (window != null) {
                if (keepScreenOn) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                if (autoMaxBrightness) {
                    val lp = window.attributes
                    lp.screenBrightness = prevBrightness
                    window.attributes = lp
                }
            }
        }
    }

    LaunchedEffect(chineseText, autoSpeakOnOpen) {
        if (autoSpeakOnOpen && chineseText.isNotBlank()) {
            onSpeakChinese(chineseText)
        }
    }

    val displayedZh = if (foodPrefs.isNotEmpty()) {
        "$chineseText\n\n${foodPrefs.joinToString(" · ") { it.zhLabel }}"
    } else {
        chineseText
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A0D12)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (autoMaxBrightness) {
                            Icon(
                                imageVector = Icons.Rounded.BrightnessHigh,
                                contentDescription = null,
                                tint = Color(0xFFFACC15),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = s.signboardTitle,
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { flipped = !flipped }) {
                            Icon(
                                imageVector = Icons.Rounded.ScreenRotation,
                                contentDescription = s.flip180,
                                tint = if (flipped) Color(0xFFFACC15) else Color.White
                            )
                        }
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Govorun ZH", displayedZh))
                            Toast.makeText(context, s.signboardCopied, Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = s.copy,
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = s.close,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                if (showVolumeWarning && mediaVolume == 0 && maxVolume > 0) {
                    Surface(
                        color = Color(0xFF7C2D12),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFED7AA),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = s.signboardVolumeMuted,
                                    color = Color(0xFFFFEDD5),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            FilledTonalButton(onClick = {
                                val target = (maxVolume * 0.8f).toInt().coerceAtLeast(1)
                                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                                mediaVolume = target
                            }) {
                                Text("80%")
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer { rotationZ = if (flipped) 180f else 0f }
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = chineseText,
                        color = Color.White,
                        fontSize = if (chineseText.length <= 16) 46.sp else 32.sp,
                        lineHeight = if (chineseText.length <= 16) 56.sp else 42.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    if (foodPrefs.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            color = Color(0xFF7F1D1D),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = foodPrefs.joinToString("  ·  ") { it.zhLabel },
                                color = Color(0xFFFFE4E6),
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }

                    if (pinyin.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = pinyin,
                            color = Color(0xFFFACC15),
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = russianText,
                        color = Color(0xFFCBD5E1),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(Color(0xFF1B2330), RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )

                    if (note.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = note,
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    selectedReply?.let { reply ->
                        Spacer(Modifier.height(18.dp))
                        Surface(
                            color = Color(0xFF14532D),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "${s.signboardReplyPrefix}${s.quickReplyLabel(reply)} (${reply.zh})",
                                color = Color(0xFFDCFCE7),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (showQuickReplies) {
                        Text(
                            text = s.signboardQuickRepliesPrompt,
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.labelSmall
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (option in QuickChineseReplies.items) {
                                val isSel = selectedReply?.zh == option.zh
                                Surface(
                                    onClick = {
                                        selectedReply = option
                                        onQuickReplySelected(option)
                                    },
                                    color = if (isSel) Color(0xFF15803D) else Color(0xFF1F2937),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = option.zh,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            text = s.quickReplyLabel(option),
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onSpeakChinese(displayedZh) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB91C1C),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = s.signboardSpeakChinese,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
