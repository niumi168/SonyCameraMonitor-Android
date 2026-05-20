package com.sonymonitor.view

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonymonitor.vm.CameraState

// ===== Zebra Overlay =====
@Composable
fun ZebraOverlay(state: CameraState) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val bmp = state.liveViewBitmap ?: return@Canvas
        val threshold = state.zebraThreshold / 100f
        val blockSize = 16
        val step = maxOf(1, bmp.width / 80)

        for (by in 0 until bmp.height step blockSize) {
            for (bx in 0 until bmp.width step blockSize) {
                var overCount = 0
                var total = 0
                for (py in by until minOf(by + blockSize, bmp.height) step step) {
                    for (px in bx until minOf(bx + blockSize, bmp.width) step step) {
                        val pixel = bmp.getPixel(px, py)
                        val r = AndroidColor.red(pixel) / 255f
                        val g = AndroidColor.green(pixel) / 255f
                        val b = AndroidColor.blue(pixel) / 255f
                        val lum = 0.299f * r + 0.587f * g + 0.114f * b
                        if (lum >= threshold) overCount++
                        total++
                    }
                }
                if (total > 0 && overCount.toFloat() / total > 0.5f) {
                    val sx = bx.toFloat() / bmp.width * size.width
                    val sy = by.toFloat() / bmp.height * size.height
                    val sw = blockSize.toFloat() / bmp.width * size.width
                    val sh = blockSize.toFloat() / bmp.height * size.height

                    for (i in 0..5) {
                        drawLine(Color.White, Offset(sx + i * 3f, sy), Offset(sx + i * 3f, sy + sh), strokeWidth = 2f)
                        if (i % 2 == 0) drawLine(Color.Black, Offset(sx + i * 3f, sy), Offset(sx + i * 3f, sy + sh), strokeWidth = 2f)
                    }
                }
            }
        }
    }
}

// ===== Focus Peaking Overlay =====
@Composable
fun FocusPeakingOverlay(state: CameraState) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val bmp = state.liveViewBitmap ?: return@Canvas
        val w = bmp.width
        val h = bmp.height
        val step = maxOf(1, w / 200)

        for (y in 1 until h - 1 step step) {
            for (x in 1 until w - 1 step step) {
                val center = bmp.getPixel(x, y)
                val right = bmp.getPixel(x + step, y)
                val bottom = bmp.getPixel(x, y + step)
                val cr = AndroidColor.red(center).toFloat()
                val cg = AndroidColor.green(center).toFloat()
                val cb = AndroidColor.blue(center).toFloat()
                val rr = AndroidColor.red(right).toFloat()
                val rg = AndroidColor.green(right).toFloat()
                val rb = AndroidColor.blue(right).toFloat()
                val br = AndroidColor.red(bottom).toFloat()
                val bg = AndroidColor.green(bottom).toFloat()
                val bb = AndroidColor.blue(bottom).toFloat()

                val contrast = Math.sqrt(
                    ((cr - rr) * (cr - rr) + (cg - rg) * (cg - rg) + (cb - rb) * (cb - rb) +
                     (cr - br) * (cr - br) + (cg - bg) * (cg - bg) + (cb - bb) * (cb - bb)).toDouble()
                ).toFloat()

                if (contrast > 50f) {
                    val sx = x.toFloat() / w * size.width
                    val sy = y.toFloat() / h * size.height
                    drawCircle(Color.Red.copy(alpha = 0.8f), 2f, Offset(sx, sy))
                }
            }
        }
    }
}

// ===== False Color Overlay =====
@Composable
fun FalseColorOverlay(state: CameraState) {
    val falseColorMap = listOf(
        0.00f to 0.04f to Color.Magenta,
        0.04f to 0.10f to Color.Blue,
        0.10f to 0.20f to Color.Cyan,
        0.20f to 0.35f to Color.Green,
        0.35f to 0.45f to Color.Gray,
        0.45f to 0.55f to Color(0xFFFFC0CB),  // Pink
        0.55f to 0.65f to Color.Yellow,
        0.65f to 0.75f to Color(0xFFFFA500),  // Orange
        0.75f to 0.85f to Color(0xFF8B4513),  // Brown
        0.85f to 0.96f to Color.Red,
        0.96f to 1.00f to Color.White,
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val bmp = state.liveViewBitmap ?: return@Canvas
        val step = maxOf(1, bmp.width / 80)

        for (y in 0 until bmp.height step step) {
            for (x in 0 until bmp.width step step) {
                val pixel = bmp.getPixel(x, y)
                val r = AndroidColor.red(pixel) / 255f
                val g = AndroidColor.green(pixel) / 255f
                val b = AndroidColor.blue(pixel) / 255f
                val lum = 0.299f * r + 0.587f * g + 0.114f * b

                val color = falseColorMap.firstOrNull { (range, _) ->
                    lum >= range.first && lum < range.second
                }?.second ?: Color.White

                val sx = x.toFloat() / bmp.width * size.width
                val sy = y.toFloat() / bmp.height * size.height
                val sw = step.toFloat() / bmp.width * size.width

                drawRect(color.copy(alpha = 0.4f), Offset(sx, sy), Size(sw, sw))
            }
        }
    }
}

// ===== Grid Overlay =====
@Composable
fun GridOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val color = Color.White.copy(alpha = 0.3f)
        // 三分线
        val w = size.width / 3
        val h = size.height / 3
        repeat(2) { i ->
            drawLine(color, Offset(w * (i + 1), 0f), Offset(w * (i + 1), size.height), strokeWidth = 1f)
            drawLine(color, Offset(0f, h * (i + 1)), Offset(size.width, h * (i + 1)), strokeWidth = 1f)
        }
        // 中心十字
        drawLine(color.copy(alpha = 0.5f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height))
        drawLine(color.copy(alpha = 0.5f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
    }
}

// ===== Level Indicator =====
@Composable
fun LevelIndicator(state: CameraState) {
    Canvas(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        val cx = size.width / 2
        val cy = size.height / 2
        val r = minOf(size.width, size.height) / 4

        // 水平标尺
        drawCircle(Color.White.copy(alpha = 0.3f), r, Offset(cx, cy), style = Stroke(2f))
        drawLine(Color.Green.copy(alpha = 0.6f), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1f)
        drawLine(Color.Green.copy(alpha = 0.6f), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1f)

        // 中心十字
        drawLine(Color.Red, Offset(cx - 20f, cy), Offset(cx + 20f, cy), strokeWidth = 2f)
        drawLine(Color.Red, Offset(cx, cy - 20f), Offset(cx, cy + 20f), strokeWidth = 2f)
        drawCircle(Color.Red, 4f, Offset(cx, cy))
    }
}

// ===== Histogram View =====
@Composable
fun HistogramView(state: CameraState, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(160.dp, 80.dp)
            .background(Color.Black.copy(alpha = 0.6f))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawHistogram(state.histogramLuma, Color.White)
            drawHistogram(state.histogramRed, Color.Red.copy(alpha = 0.5f))
            drawHistogram(state.histogramGreen, Color.Green.copy(alpha = 0.5f))
            drawHistogram(state.histogramBlue, Color.Blue.copy(alpha = 0.5f))
        }
    }
}

private fun DrawScope.drawHistogram(data: IntArray, color: Color) {
    val maxVal = data.maxOrNull()?.toFloat()?.coerceAtLeast(1f) ?: 1f
    val barWidth = size.width / 256f

    for (i in data.indices) {
        val h = (data[i] / maxVal) * size.height
        drawLine(
            color,
            Offset(i * barWidth, size.height),
            Offset(i * barWidth, size.height - h),
            strokeWidth = barWidth
        )
    }
}

// ===== Waveform View =====
@Composable
fun WaveformView(state: CameraState, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(160.dp, 80.dp)
            .background(Color.Black.copy(alpha = 0.6f))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val barWidth = size.width / 256f
            for (i in state.waveformData.indices) {
                val lum = state.waveformData[i] / 255f
                val barColor = Color(red = lum, green = lum, blue = lum)
                val h = (state.waveformData[i] / 255f) * size.height
                drawLine(
                    barColor,
                    Offset(i * barWidth, size.height),
                    Offset(i * barWidth, size.height - h),
                    strokeWidth = maxOf(barWidth, 1f)
                )
            }
        }
    }
}