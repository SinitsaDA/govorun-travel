package ru.sinitsada.govorun.travel.ui.screens

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import ru.sinitsada.govorun.travel.model.OcrBlockResult
import ru.sinitsada.govorun.travel.ui.theme.TravelAmber
import java.io.File
import kotlin.math.roundToInt

@Composable
fun PhotoTranslateScreen(
    hasCameraPermission: Boolean,
    hyMtReady: Boolean,
    previewBitmap: Bitmap?,
    ocrResults: List<OcrBlockResult>,
    isBusy: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    showPinyin: Boolean,
    enableInteractiveOverlay: Boolean,
    enableAutoPriceConversion: Boolean,
    yuanToRubleRate: Float,
    onRequestCameraPermission: () -> Unit,
    onCapturedFile: (File) -> Unit,
    onPickFromGallery: () -> Unit,
    onClearPhoto: () -> Unit,
    onSpeakWantThisDish: (OcrBlockResult) -> Unit,
    onShowDishFullscreen: (OcrBlockResult) -> Unit,
    onOpenReadiness: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var flashOn by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var selectedBlockId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Фото меню и вывесок",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Офлайн OCR + перевод Hy-MT3",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (previewBitmap != null) {
                OutlinedButton(onClick = {
                    selectedBlockId = null
                    onClearPhoto()
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Новое фото")
                }
            }
        }

        if (!hyMtReady) {
            Card(
                onClick = onOpenReadiness,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Чтение иероглифов с фото (OCR) уже работает, но для перевода на русский скачайте Hy-MT3 на вкладке «Модели».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (previewBitmap == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
            ) {
                if (hasCameraPermission) {
                    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
                    DisposableEffect(Unit) {
                        onDispose {
                            runCatching { cameraProviderRef?.unbindAll() }
                        }
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }
                            val future = ProcessCameraProvider.getInstance(ctx)
                            future.addListener({
                                runCatching {
                                    val provider = future.get()
                                    cameraProviderRef = provider
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val capture = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .build()
                                    imageCapture = capture
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        capture
                                    )
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )

                    Surface(
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        IconButton(onClick = {
                            flashOn = !flashOn
                            imageCapture?.flashMode = if (flashOn) {
                                ImageCapture.FLASH_MODE_ON
                            } else {
                                ImageCapture.FLASH_MODE_OFF
                            }
                        }) {
                            Icon(
                                imageVector = if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = "Вспышка",
                                tint = Color.White
                            )
                        }
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = "Наведите на меню или табличку с иероглифами",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Разрешите доступ к камере, чтобы фотографировать китайское меню, или выберите готовое фото из галереи.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = onRequestCameraPermission) {
                                Text("Разрешить камеру")
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onPickFromGallery,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Из галереи")
                }

                Button(
                    onClick = {
                        val cap = imageCapture ?: return@Button
                        val outFile = File(context.cacheDir, "menu_${System.currentTimeMillis()}.jpg")
                        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                        cap.takePicture(
                            opts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                    onCapturedFile(outFile)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    outFile.delete()
                                }
                            }
                        )
                    },
                    enabled = hasCameraPermission && imageCapture != null && !isBusy,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(56.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Сфотографировать и перевести меню"
                        },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Снять и перевести", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // === INTERACTIVE ZOOMABLE PHOTO + BOUNDING BOXES ===
            val imgBitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() }
            val ratio = (previewBitmap.width.toFloat() / previewBitmap.height.toFloat()).coerceIn(0.45f, 2.2f)
            var scale by remember(previewBitmap) { mutableFloatStateOf(1f) }
            var offset by remember(previewBitmap) { mutableStateOf(Offset.Zero) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (enableInteractiveOverlay) 235.dp else 165.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E131B))
                    .pointerInput(enableInteractiveOverlay, previewBitmap) {
                        if (!enableInteractiveOverlay) return@pointerInput
                        detectTapGestures(onDoubleTap = {
                            scale = 1f
                            offset = Offset.Zero
                        })
                    }
                    .pointerInput(enableInteractiveOverlay, previewBitmap) {
                        if (!enableInteractiveOverlay) return@pointerInput
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                            scale = nextScale
                            offset = if (nextScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                    y = (offset.y + pan.y).coerceIn(-600f, 600f)
                                )
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .aspectRatio(ratio)
                ) {
                    val density = LocalDensity.current
                    val wPx = with(density) { maxWidth.toPx() }
                    val hPx = with(density) { maxHeight.toPx() }

                    Image(
                        bitmap = imgBitmap,
                        contentDescription = "Сфотографированное меню",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (enableInteractiveOverlay) {
                        ocrResults.forEachIndexed { idx, block ->
                            val b = block.bounds ?: return@forEachIndexed
                            val isSel = selectedBlockId == block.id
                            val boxW = ((b.right - b.left) * wPx).coerceAtLeast(18f)
                            val boxH = ((b.bottom - b.top) * hPx).coerceAtLeast(16f)
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (b.left * wPx).roundToInt(),
                                            (b.top * hPx).roundToInt()
                                        )
                                    }
                                    .size(
                                        width = with(density) { boxW.toDp() },
                                        height = with(density) { boxH.toDp() }
                                    )
                                    .background(
                                        if (isSel) TravelAmber.copy(alpha = 0.36f)
                                        else Color(0xFF0A5E96).copy(alpha = 0.16f)
                                    )
                                    .border(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) TravelAmber else Color.White.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(3.dp)
                                    )
                                    .clickable {
                                        selectedBlockId = block.id
                                        scope.launch {
                                            listState.animateScrollToItem(idx)
                                        }
                                    }
                            )
                        }
                    }
                }

                if (enableInteractiveOverlay) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (scale > 1.05f) "2× тап — сброс" else "Нажмите рамку / зум",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (statusMessage != null) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (ocrResults.isEmpty() && !isBusy) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Иероглифы на фото не найдены. Попробуйте снять ближе и при лучшем свете.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(
                        items = ocrResults,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "ocr_block" }
                    ) { _, block ->
                        OcrTranslationCard(
                            block = block,
                            selected = selectedBlockId == block.id,
                            showPinyin = showPinyin,
                            showPriceRub = enableAutoPriceConversion,
                            yuanToRubleRate = yuanToRubleRate,
                            onSelect = { selectedBlockId = block.id },
                            onSpeakWantThis = { onSpeakWantThisDish(block) },
                            onShowFullscreen = { onShowDishFullscreen(block) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrTranslationCard(
    block: OcrBlockResult,
    selected: Boolean,
    showPinyin: Boolean,
    showPriceRub: Boolean,
    yuanToRubleRate: Float,
    onSelect: () -> Unit,
    onSpeakWantThis: () -> Unit,
    onShowFullscreen: () -> Unit
) {
    Card(
        onClick = {
            onSelect()
            onShowFullscreen()
        },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.border(1.5.dp, TravelAmber, RoundedCornerShape(14.dp))
                else Modifier
            )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = block.originalZh,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                if (showPriceRub && block.detectedPriceYuan != null) {
                    val rub = (block.detectedPriceYuan * yuanToRubleRate).roundToInt()
                    val cnyText = if (block.detectedPriceYuan % 1f == 0f) {
                        block.detectedPriceYuan.toInt().toString()
                    } else {
                        String.format("%.1f", block.detectedPriceYuan)
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "¥$cnyText ≈ $rub ₽",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (showPinyin && block.pinyin.isNotBlank()) {
                Text(
                    text = block.pinyin,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            when {
                block.isTranslating -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Перевожу…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                block.error != null -> {
                    Text(
                        text = block.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                else -> {
                    Text(
                        text = block.translatedRu,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onSpeakWantThis) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("«Хочу это»")
                }
                TextButton(onClick = onShowFullscreen) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Показать")
                }
            }
        }
    }
}
