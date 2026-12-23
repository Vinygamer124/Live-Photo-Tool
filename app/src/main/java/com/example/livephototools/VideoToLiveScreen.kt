package com.example.livephototools

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Độ dài tối đa đoạn video của Live Photo (giây). */
const val MAX_CLIP_SECONDS = 3f
private const val MIN_CLIP_SECONDS = 0.3f

class VideoToLiveState {
    var videoUri by mutableStateOf<Uri?>(null)
    var meta by mutableStateOf<MediaMeta?>(null)
    var duration by mutableFloatStateOf(0f)
    var rangeStart by mutableFloatStateOf(0f)
    var rangeEnd by mutableFloatStateOf(0f)
    var strip by mutableStateOf<List<Bitmap>>(emptyList())
    var coverMode by mutableIntStateOf(0)          // 0 = khung trong video, 1 = ảnh riêng
    var coverTime by mutableFloatStateOf(0f)
    var coverUri by mutableStateOf<Uri?>(null)
    var videoCrop by mutableStateOf(CropRect())
    var imageCrop by mutableStateOf(CropRect())
    var panel by mutableIntStateOf(0)              // 0 = cắt đoạn, 1 = ảnh bìa
    var busy by mutableStateOf(false)
    var status by mutableStateOf("")
    var isError by mutableStateOf(false)
    var saved by mutableStateOf<Uri?>(null)
    var savedName by mutableStateOf("")
    var savedSize by mutableStateOf(0L)

    val clipLen: Float get() = rangeEnd - rangeStart
    val coverEff: Float get() = coverTime.coerceIn(rangeStart, rangeEnd)

    fun setRange(s0: Float, e0: Float, movedStart: Boolean) {
        var s = s0.coerceIn(0f, duration)
        var e = e0.coerceIn(0f, duration)
        if (e - s > MAX_CLIP_SECONDS) { if (movedStart) e = s + MAX_CLIP_SECONDS else s = e - MAX_CLIP_SECONDS }
        rangeStart = s; rangeEnd = e
        saved = null
    }

    fun setLength(len: Float) {
        val l = minOf(len, duration)
        var s = rangeStart
        var e = s + l
        if (e > duration) { e = duration; s = e - l }
        rangeStart = s; rangeEnd = e
        saved = null
    }

    fun shift(d: Float) {
        val len = clipLen
        val s = (rangeStart + d).coerceIn(0f, maxOf(0f, duration - len))
        rangeStart = s; rangeEnd = s + len
        saved = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoToLiveScreen(st: VideoToLiveState, settings: AppSettings, onCreated: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val m = MediaUtil.videoMeta(ctx, uri)
            val d = m.durationMs / 1000f
            st.videoUri = uri; st.meta = m; st.duration = d; st.saved = null
            st.strip = emptyList(); st.videoCrop = CropRect()
            st.rangeStart = 0f; st.rangeEnd = minOf(d, MAX_CLIP_SECONDS)
            st.coverTime = 0f
            st.isError = d <= 0f
            st.status = if (d <= 0f) "Không đọc được thời lượng video" else ""
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { st.coverUri = uri; st.coverMode = 1; st.imageCrop = CropRect(); st.saved = null }
    }

    // Dải khung hình cho thanh cắt
    LaunchedEffect(st.videoUri, st.duration) {
        val v = st.videoUri
        if (v != null && st.duration > 0.1f) {
            st.strip = withContext(Dispatchers.IO) { MediaUtil.frames(ctx, v, (st.duration * 1000).toLong(), 10, 120) }
        }
    }
    // Khung hình ảnh bìa
    val coverFrame by produceState<Bitmap?>(null, st.videoUri, st.coverEff, st.coverMode) {
        val v = st.videoUri
        if (v == null || st.coverMode != 0) { value = null } else {
            delay(200) // chống giật khi kéo thanh trượt
            value = withContext(Dispatchers.IO) {
                MediaUtil.frameAt(ctx, v, (st.coverEff * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)
            }
        }
    }

    val useImage = st.coverMode == 1 && st.coverUri != null
    val image by produceState<Bitmap?>(null, st.coverUri) {
        val u = st.coverUri
        value = if (u == null) null else withContext(Dispatchers.IO) { MediaUtil.loadBitmap(ctx, u, 1080) }
    }
    val shown = if (useImage) image else coverFrame
    val crop = if (useImage) st.imageCrop else st.videoCrop
    var cropping by remember { mutableStateOf(false) }

    if (st.videoUri == null || st.duration <= 0.1f) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PickPlaceholder("Chạm để chọn video") { videoPicker.launch(arrayOf("video/*")) }
                if (st.isError) StatusBanner(BannerKind.Error, st.status)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LivePreview(
            video = st.videoUri, startMs = (st.rangeStart * 1000).toInt(), endMs = (st.rangeEnd * 1000).toInt(),
            width = st.meta?.width ?: 0, height = st.meta?.height ?: 0, crop = st.videoCrop,
            mute = settings.removeAudio, modifier = Modifier.weight(1f).fillMaxWidth()
        ) { CroppedPreview(shown, crop, Modifier.fillMaxSize()) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ videoPicker.launch(arrayOf("video/*")) }, Modifier.weight(1f)) { Text("Đổi video") }
            OutlinedButton({ cropping = true }, Modifier.weight(1f), enabled = shown != null && !st.busy) {
                Text(if (useImage) "Crop ảnh" else "Crop video")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(st.panel == 0, { st.panel = 0 }, { Text("Cắt đoạn · ${formatSeconds(st.clipLen)}") })
            FilterChip(st.panel == 1, { st.panel = 1 }, { Text("Ảnh bìa") })
        }
        // Chiều cao cố định để giao diện không nhảy khi đổi bảng điều khiển.
        Column(Modifier.fillMaxWidth().height(164.dp)) {
            if (st.panel == 0) {
                FrameStrip(st.strip, st.duration, st.rangeStart, st.rangeEnd)
                RangeSlider(
                    value = st.rangeStart..st.rangeEnd,
                    valueRange = 0f..st.duration,
                    onValueChange = { r -> st.setRange(r.start, r.endInclusive, movedStart = r.start != st.rangeStart) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-0.5f to "−0,5", -0.1f to "−0,1", 0.1f to "+0,1", 0.5f to "+0,5").forEach { (d, label) ->
                        FilledTonalButton({ st.shift(d) }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text(label) }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(st.coverMode == 0, { st.coverMode = 0; st.saved = null }, { Text("Khung video") })
                    FilterChip(st.coverMode == 1, {
                        if (st.coverUri == null) coverPicker.launch(arrayOf("image/*")) else { st.coverMode = 1; st.saved = null }
                    }, { Text("Ảnh riêng") })
                }
                if (st.coverMode == 0 && st.clipLen >= MIN_CLIP_SECONDS) {
                    Slider(st.coverEff, { st.coverTime = it; st.saved = null }, valueRange = st.rangeStart..st.rangeEnd)
                    Text("Khung bìa tại ${formatSeconds(st.coverEff)}")
                } else if (st.coverMode == 1) {
                    OutlinedButton({ coverPicker.launch(arrayOf("image/*")) }, Modifier.fillMaxWidth()) { Text("Đổi ảnh bìa") }
                }
            }
        }
        if (st.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            if (st.clipLen < MIN_CLIP_SECONDS) "Đoạn cắt tối thiểu 0,3 giây" else st.status,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (st.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        st.saved?.let { out ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ openUri(ctx, out, "image/jpeg") }, Modifier.weight(1f)) { Text("Mở") }
                FilledTonalButton({ shareUri(ctx, out, "image/jpeg") }, Modifier.weight(1f)) { Text("Chia sẻ") }
            }
        }
        BigButton("Tạo Live Photo", icon = Icons.Rounded.Star, enabled = st.clipLen >= MIN_CLIP_SECONDS, busy = st.busy) {
            create(ctx, st, settings, scope, onCreated)
        }
    }

    val src = shown
    if (cropping && src != null) {
        CropDialog(src, crop, onDismiss = { cropping = false }) {
            if (useImage) st.imageCrop = it else st.videoCrop = it
            st.saved = null; cropping = false
        }
    }
}

private fun create(
    ctx: android.content.Context,
    st: VideoToLiveState,
    settings: AppSettings,
    scope: kotlinx.coroutines.CoroutineScope,
    onCreated: () -> Unit
) {
    val v = st.videoUri ?: return
    if (st.clipLen < MIN_CLIP_SECONDS) return
    scope.launch {
        st.busy = true; st.isError = false; st.status = "Đang cắt video…"; st.saved = null
        val tmp = File(ctx.cacheDir, "clip_${System.currentTimeMillis()}.mp4")
        try {
            val startMs = (st.rangeStart * 1000).toLong()
            val endMs = (st.rangeEnd * 1000).toLong()
            val videoCrop = st.videoCrop
            val imageCrop = st.imageCrop
            VideoTrimmer.trim(ctx, v, startMs, endMs, tmp, settings.removeAudio, videoCrop)

            st.status = "Đang ghép Live Photo…"
            val name = "MotionPhoto_${System.currentTimeMillis()}.jpg"
            val useImage = st.coverMode == 1 && st.coverUri != null
            // Ảnh riêng / chưa chọn ảnh => khung đầu đoạn cắt; chọn khung => đúng thời điểm đã chọn.
            val effCover = if (st.coverMode == 0) st.coverEff else st.rangeStart
            val coverUs = (effCover * 1_000_000).toLong()
            val presentationUs = if (useImage) 0L else ((effCover - st.rangeStart) * 1_000_000).toLong().coerceAtLeast(0L)
            val photo = withContext(Dispatchers.IO) {
                val mp4 = tmp.readBytes()
                val own = if (useImage) MediaUtil.loadBitmap(ctx, st.coverUri!!, 4096) else null
                val cover = own?.cropped(imageCrop)
                    ?: MediaUtil.frameAt(ctx, v, coverUs, MediaMetadataRetriever.OPTION_CLOSEST)?.cropped(videoCrop)
                    ?: error("Không lấy được ảnh bìa")
                val jpg = ByteArrayOutputStream().also {
                    cover.compress(Bitmap.CompressFormat.JPEG, settings.jpegQuality, it)
                }.toByteArray()
                MotionPhotoBuilder.build(jpg, mp4, presentationUs)
            }
            val out = withContext(Dispatchers.IO) {
                MediaSaver.savePhoto(ctx, name) { it.write(photo) }
            }
            st.saved = out; st.savedName = name; st.savedSize = photo.size.toLong()
            st.status = "Đã lưu vào Pictures/LivePhotoTools. Mở bằng Google Photos / Thư viện Samsung để xem chuyển động."
            onCreated()
        } catch (e: Exception) {
            st.isError = true
            st.status = "Lỗi: ${e.message}"
        } finally {
            tmp.delete()
            st.busy = false
        }
    }
}
