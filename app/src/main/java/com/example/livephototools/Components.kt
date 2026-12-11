package com.example.livephototools

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ───────────── Khối giao diện ─────────────

/** Thẻ đầu trang: gradient + mô tả + nhãn. */
@Composable
fun HeroCard(title: String, text: String, tags: List<String>) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)))
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = cs.onPrimary)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = cs.onPrimary.copy(alpha = 0.92f))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tags.forEach { t ->
                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.22f)) {
                        Text(
                            t, Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium, color = cs.onPrimary
                        )
                    }
                }
            }
        }
    }
}

/** Thẻ nhóm bước, có số thứ tự. */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    step: Int? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step != null) {
                    Box(
                        Modifier.size(28.dp).background(cs.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$step", color = cs.onPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            content()
        }
    }
}

/** Một dòng "nhãn — giá trị". */
@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer8()
        Text(
            value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun Spacer8() = Box(Modifier.size(8.dp))

enum class BannerKind { Info, Success, Error }

@Composable
fun StatusBanner(kind: BannerKind, text: String) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg, icon) = when (kind) {
        BannerKind.Info -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.Info)
        BannerKind.Success -> Triple(cs.primaryContainer, cs.onPrimaryContainer, Icons.Rounded.CheckCircle)
        BannerKind.Error -> Triple(cs.errorContainer, cs.onErrorContainer, Icons.Rounded.Warning)
    }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(bg).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        Text(text, color = fg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

/** Ô trống "chạm để chọn". */
@Composable
fun PickPlaceholder(text: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(cs.surfaceContainerHigh)
            .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Add, null, tint = cs.primary, modifier = Modifier.size(32.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
    }
}

/** Nút chính, rộng hết hàng, có biểu tượng và trạng thái đang chạy. */
@Composable
fun BigButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else if (icon != null) {
            Icon(icon, null, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.size(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

// ───────────── Xem trước ảnh / video ─────────────

@Composable
fun ImagePreview(uri: Uri, maxHeight: Int = 300) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { MediaUtil.loadBitmap(ctx, uri, 1080) }
    }
    bmp?.let {
        Image(
            it.asImageBitmap(), null,
            Modifier.fillMaxWidth().heightIn(max = maxHeight.dp).clip(MaterialTheme.shapes.medium),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
fun BitmapPreview(bmp: Bitmap, maxHeight: Int = 260) {
    Image(
        bmp.asImageBitmap(), null,
        Modifier.fillMaxWidth().heightIn(max = maxHeight.dp).clip(MaterialTheme.shapes.medium),
        contentScale = ContentScale.Fit
    )
}

/** Video lặp, chạm để tạm dừng / phát tiếp. */
@Composable
fun VideoPreview(uri: Uri, height: Int = 300) {
    androidx.compose.runtime.key(uri) {
        Box(
            Modifier.fillMaxWidth().height(height.dp).clip(MaterialTheme.shapes.medium).background(Color.Black)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    VideoView(c).apply {
                        setVideoURI(uri)
                        setOnPreparedListener { mp -> mp.isLooping = true; start() }
                        setOnClickListener { if (isPlaying) pause() else start() }
                    }
                }
            )
        }
    }
}

/** Dải khung hình + vùng đang chọn (làm tối phần ngoài vùng chọn). */
@Composable
fun FrameStrip(frames: List<Bitmap>, duration: Float, start: Float, end: Float) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        Row(Modifier.fillMaxSize()) {
            frames.forEach { f ->
                Image(
                    f.asImageBitmap(), null,
                    Modifier.weight(1f).fillMaxHeight(),
                    contentScale = ContentScale.Crop
                )
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            if (duration > 0f) {
                val sx = size.width * (start / duration)
                val ex = size.width * (end / duration)
                val scrim = Color.Black.copy(alpha = 0.55f)
                drawRect(scrim, Offset.Zero, Size(sx, size.height))
                drawRect(scrim, Offset(ex, 0f), Size(size.width - ex, size.height))
                drawRect(accent, Offset(sx, 0f), Size(ex - sx, size.height), style = Stroke(width = 3.dp.toPx()))
            }
        }
    }
}

// ───────────── Mở / chia sẻ ─────────────

fun openUri(ctx: Context, uri: Uri, mime: String) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }
}

fun shareUri(ctx: Context, uri: Uri, mime: String) {
    runCatching {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Chia sẻ"))
    }
}
