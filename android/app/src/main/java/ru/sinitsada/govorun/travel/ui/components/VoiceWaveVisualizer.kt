package ru.sinitsada.govorun.travel.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Compact DotScope-style animated dot matrix waveform (family style with Govorun).
 * Reads `levelProvider()` inside Canvas draw scope to avoid recomposition churn.
 */
@Composable
fun VoiceWaveVisualizer(
    active: Boolean,
    color: Color,
    levelProvider: () -> Float,
    modifier: Modifier = Modifier,
    columns: Int = 25,
    rows: Int = 5
) {
    val transition = rememberInfiniteTransition(label = "voice_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(modifier = modifier) {
        val lvl = if (active) levelProvider().coerceIn(0.08f, 1f) else 0f
        val stepX = size.width / (columns + 1).toFloat()
        val stepY = size.height / (rows + 1).toFloat()
        val baseRadius = minOf(stepX, stepY) * 0.30f
        val midRow = (rows - 1) / 2f

        for (c in 0 until columns) {
            val nx = c.toFloat() / (columns - 1).coerceAtLeast(1)
            val envelope = sin(nx * PI.toFloat())
            val wave1 = sin(phase + nx * 6.5f) * (0.25f + lvl * 0.9f) * envelope * midRow
            val wave2 = sin(-phase * 1.15f + nx * 5.0f + 1.4f) * (0.18f + lvl * 0.65f) * envelope * midRow

            for (r in 0 until rows) {
                val dist1 = abs(r - (midRow + wave1))
                val dist2 = abs(r - (midRow + wave2))
                val intensity = if (!active) {
                    if (r == midRow.toInt()) 0.28f else 0.08f
                } else {
                    maxOf(
                        (1f - dist1 * 0.72f).coerceIn(0.10f, 1f),
                        (1f - dist2 * 0.85f).coerceIn(0.08f, 0.78f)
                    )
                }
                val radius = baseRadius * (0.55f + 0.55f * intensity)
                drawCircle(
                    color = color.copy(alpha = (intensity * 0.95f).coerceIn(0.08f, 1f)),
                    radius = radius,
                    center = Offset(stepX * (c + 1), stepY * (r + 1))
                )
            }
        }
    }
}
