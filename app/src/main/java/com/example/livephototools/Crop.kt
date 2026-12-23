package com.example.livephototools

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MIN_SIDE = 0.1f

/** Vùng crop theo tỉ lệ 0..1 của ảnh / khung hình. */
data class CropRect(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val isFull get() = l <= 0.001f && t <= 0.001f && r >= 0.999f && b >= 0.999f
}

fun Bitmap.cropped(c: CropRect): Bitmap {
    if (c.isFull) return this
    val x = (c.l * width).roundToInt().coerceIn(0, width - 1)
    val y = (c.t * height).roundToInt().coerceIn(0, height - 1)
    val w = ((c.r - c.l) * width).roundToInt().coerceIn(1, width - x)
    val h = ((c.b - c.t) * height).roundToInt().coerceIn(1, height - y)
    return Bitmap.createBitmap(this, x, y, w, h)
}

@Composable
fun CroppedPreview(bmp: Bitmap?, crop: CropRect, modifier: Modifier) {
    val out = remember(bmp, crop) { bmp?.cropped(crop) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (out == null) CircularProgressIndicator()
        else Image(out.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

/** k = (rộng / cao) trong hệ toạ độ 0..1. Trả về khung lớn nhất nằm giữa. */
private fun centered(k: Float): CropRect {
    val w = minOf(1f, k)
    val h = w / k
    return CropRect((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2)
}

/** corner: 0..3 = trái-trên, phải-trên, trái-dưới, phải-dưới; -1 = di chuyển cả khung. */
private fun drag(c: CropRect, corner: Int, dx: Float, dy: Float, k: Float?): CropRect {
    if (corner < 0) {
        val x = dx.coerceIn(-c.l, 1 - c.r)
        val y = dy.coerceIn(-c.t, 1 - c.b)
        return CropRect(c.l + x, c.t + y, c.r + x, c.b + y)
    }
    val left = corner % 2 == 0
    val top = corner < 2
    val ax = if (left) c.r else c.l   // góc đối diện đứng yên
    val ay = if (top) c.b else c.t
    val maxW = if (left) ax else 1 - ax
    val maxH = if (top) ay else 1 - ay
    var w = (c.r - c.l + if (left) -dx else dx).coerceIn(minOf(MIN_SIDE, maxW), maxW)
    var h = (c.b - c.t + if (top) -dy else dy).coerceIn(minOf(MIN_SIDE, maxH), maxH)
    if (k != null) {
        w = minOf(w, maxH * k)
        h = w / k
    }
    return CropRect(
        if (left) ax - w else ax, if (top) ay - h else ay,
        if (left) ax else ax + w, if (top) ay else ay + h
    )
}

@Composable
fun CropDialog(bmp: Bitmap, initial: CropRect, onDismiss: () -> Unit, onDone: (CropRect) -> Unit) {
    var rect by remember { mutableStateOf(initial) }
    var ratio by remember { mutableStateOf<Float?>(null) }
    val aspect = bmp.width.toFloat() / bmp.height
    val accent = MaterialTheme.colorScheme.primary

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.aspectRatio(aspect)) {
                        Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                            var corner = -1
                            detectDragGestures(onDragStart = { p ->
                                val reach = 40.dp.toPx()
                                val points = listOf(
                                    Offset(rect.l, rect.t), Offset(rect.r, rect.t),
                                    Offset(rect.l, rect.b), Offset(rect.r, rect.b)
                                )
                                corner = points.indexOfFirst {
                                    abs(it.x * size.width - p.x) < reach && abs(it.y * size.height - p.y) < reach
                                }
                            }) { change, d ->
                                change.consume()
                                rect = drag(rect, corner, d.x / size.width, d.y / size.height, ratio?.let { it / aspect })
                            }
                        }) {
                            val l = rect.l * size.width
                            val t = rect.t * size.height
                            val r = rect.r * size.width
                            val b = rect.b * size.height
                            val scrim = Color.Black.copy(alpha = 0.6f)
                            drawRect(scrim, Offset.Zero, Size(size.width, t))
                            drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                            drawRect(scrim, Offset(0f, t), Size(l, b - t))
                            drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))
                            drawRect(accent, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                            listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
                                drawCircle(accent, 9.dp.toPx(), it)
                            }
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tự do" to null, "1:1" to 1f, "4:5" to 0.8f, "9:16" to 9f / 16f, "16:9" to 16f / 9f)
                        .forEach { (label, value) ->
                            FilterChip(ratio == value, {
                                ratio = value
                                if (value != null) rect = centered(value / aspect)
                            }, { Text(label) })
                        }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onDismiss) { Text("Huỷ") }
                    TextButton({ rect = CropRect(); ratio = null }) { Text("Đặt lại") }
                    Spacer(Modifier.weight(1f))
                    Button({ onDone(rect) }) { Text("Áp dụng") }
                }
            }
        }
    }
}
