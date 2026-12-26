package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CockpitDivider
import com.example.ui.theme.NeonCyan

data class ChartSeries(
    val id: String,
    val label: String,
    val unit: String,
    val color: Color,
    val values: List<Float>,
    val minValue: Float,
    val maxValue: Float
)

/**
 * High-FPS multi-series scrolling oscilloscope chart with pinch-to-zoom,
 * horizontal pan, and touch cursor inspection.
 */
@Composable
fun MultiSeriesChartCanvas(
    seriesList: List<ChartSeries>,
    zoomFactor: Float,
    panOffset: Float,
    cursorFraction: Float?,
    onZoomPan: (zoomDelta: Float, panDelta: Float) -> Unit,
    onCursorMove: (fraction: Float?) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(zoomFactor > 1.05f) {
                if (zoomFactor > 1.05f) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        onZoomPan(zoom, pan.x / size.width.coerceAtLeast(1))
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onCursorMove(frac)
                }
            }
    ) {
        val (w, h) = size
        val padTop = 14.dp.toPx()
        val padBottom = 14.dp.toPx()
        val plotH = (h - padTop - padBottom).coerceAtLeast(10f)

        // Horizontal subtle grid lines
        val gridRows = 4
        for (i in 0..gridRows) {
            val y = padTop + plotH * (i.toFloat() / gridRows)
            drawLine(
                color = CockpitDivider,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }
        // Vertical dashed grid lines
        val gridCols = 5
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
        for (i in 1 until gridCols) {
            val x = w * (i.toFloat() / gridCols)
            drawLine(
                color = CockpitDivider.copy(alpha = 0.7f),
                start = Offset(x, padTop),
                end = Offset(x, padTop + plotH),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        // Draw each enabled series
        for (series in seriesList) {
            val total = series.values.size
            if (total < 2) continue

            val minVisible = minOf(8, total)
            val visibleCount = (total / zoomFactor.coerceAtLeast(1f)).toInt().coerceIn(minVisible, total)
            val maxStart = (total - visibleCount).coerceAtLeast(0)
            val startIdx = (maxStart * panOffset).toInt().coerceIn(0, maxStart)
            val endIdx = (startIdx + visibleCount).coerceAtMost(total)
            if (startIdx >= endIdx) continue
            val slice = series.values.subList(startIdx, endIdx)
            if (slice.size < 2) continue

            val range = (series.maxValue - series.minValue).coerceAtLeast(0.001f)
            val path = Path()
            slice.forEachIndexed { idx, v ->
                val x = (idx.toFloat() / (slice.size - 1)) * w
                val norm = ((v - series.minValue) / range).coerceIn(0f, 1f)
                val y = padTop + plotH * (1f - norm)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }

            // Glow underlay
            drawPath(
                path = path,
                color = series.color.copy(alpha = 0.22f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Crisp waveform line
            drawPath(
                path = path,
                color = series.color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Cursor dot intersection
            if (cursorFraction != null) {
                val cIdx = (cursorFraction * (slice.size - 1)).toInt().coerceIn(0, slice.lastIndex)
                val cx = (cIdx.toFloat() / (slice.size - 1)) * w
                val norm = ((slice[cIdx] - series.minValue) / range).coerceIn(0f, 1f)
                val cy = padTop + plotH * (1f - norm)
                drawCircle(color = series.color.copy(alpha = 0.3f), radius = 9.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = series.color, radius = 4.dp.toPx(), center = Offset(cx, cy))
            }
        }

        // Vertical inspection cursor line
        if (cursorFraction != null) {
            val cx = cursorFraction * w
            drawLine(
                color = NeonCyan.copy(alpha = 0.75f),
                start = Offset(cx, padTop),
                end = Offset(cx, padTop + plotH),
                strokeWidth = 1.5.dp.toPx()
            )
        }
    }
}
