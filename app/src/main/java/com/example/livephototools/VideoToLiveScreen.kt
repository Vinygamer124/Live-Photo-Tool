package com.example.livephototools

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
            st.strip = emptyList()
            st.rangeStart = 0f; st.rangeEnd = minOf(d, MAX_CLIP_SECONDS)
            st.coverTime = 0f
            st.isError = d <= 0f
            st.status = if (d <= 0f) "Không đọc được thời lượng video" else ""
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { st.coverUri = uri; st.coverMode = 1; st.saved = null }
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeroCard(
            "Video → Live Photo",
            "Cắt đoạn video tối đa ${MAX_CLIP_SECONDS.toInt()} giây, chọn khung ảnh bìa rồi ghép thành Motion Photo " +
                "đọc được bằng Google Photos / Thư viện Samsung.",
            listOf("Cắt chính xác", "Chọn ảnh bìa", "Chuẩn Motion Photo")
        )

        // ── Bước 1
        SectionCard("Chọn video", step = 1, subtitle = "Bất kỳ video nào trên máy") {
            val v = st.videoUri
            val m = st.meta
            if (v == null) {
                PickPlaceholder("Chạm để chọn video") { videoPicker.launch(arrayOf("video/*")) }
            } else if (m != null) {
                InfoRow("Tên file", m.name)
                InfoRow("Dung lượng", formatBytes(m.sizeBytes))
                InfoRow("Thời lượng", formatDuration(m.durationMs))
                if (m.width > 0) InfoRow("Độ phân giải", "${m.width} × ${m.height}")
                if (m.fps > 0f) InfoRow("Tốc độ khung hình", String.format("%.0f fps", m.fps))
                if (m.bitrate > 0) InfoRow("Bitrate", formatBitrate(m.bitrate))
                OutlinedButton(
                    onClick = { videoPicker.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth()
                ) { Text("Chọn video khác") }
            }
            if (st.isError && st.status.isNotEmpty() && st.duration <= 0f) StatusBanner(BannerKind.Error, st.status)
        }

        if (st.videoUri != null && st.duration > 0.1f) {
            // ── Bước 2
            SectionCard(
                "Cắt đoạn video", step = 2,
                subtitle = "Kéo hai đầu để chọn đoạn (tối đa ${MAX_CLIP_SECONDS.toInt()}s)"
            ) {
                FrameStrip(st.strip, st.duration, st.rangeStart, st.rangeEnd)
                RangeSlider(
                    value = st.rangeStart..st.rangeEnd,
                    valueRange = 0f..st.duration,
                    onValueChange = { r ->
                        st.setRange(r.start, r.endInclusive, movedStart = r.start != st.rangeStart)
                    }
                )
                InfoRow("Bắt đầu", formatSeconds(st.rangeStart))
                InfoRow("Kết thúc", formatSeconds(st.rangeEnd))
                InfoRow("Độ dài đoạn cắt", formatSeconds(st.clipLen))

                Text("Độ dài nhanh", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f, 1.5f, 2f, 3f).forEach { len ->
                        FilterChip(
                            selected = kotlin.math.abs(st.clipLen - minOf(len, st.duration)) < 0.05f,
                            onClick = { st.setLength(len) },
                            label = { Text(formatSeconds(len)) }
                        )
                    }
                }
                Text("Dịch cả đoạn", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { st.shift(-0.5f) }, modifier = Modifier.weight(1f)) { Text("−0,5s") }
                    FilledTonalButton(onClick = { st.shift(-0.1f) }, modifier = Modifier.weight(1f)) { Text("−0,1s") }
                    FilledTonalButton(onClick = { st.shift(0.1f) }, modifier = Modifier.weight(1f)) { Text("+0,1s") }
                    FilledTonalButton(onClick = { st.shift(0.5f) }, modifier = Modifier.weight(1f)) { Text("+0,5s") }
                }
                if (st.clipLen < MIN_CLIP_SECONDS) {
                    StatusBanner(BannerKind.Error, "Đoạn cắt quá ngắn (tối thiểu 0,3 giây).")
                }
            }

            // ── Bước 3
            SectionCard("Ảnh bìa", step = 3, subtitle = "Khung tĩnh hiển thị khi chưa phát chuyển động") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = st.coverMode == 0, onClick = { st.coverMode = 0; st.saved = null },
                        label = { Text("Khung trong video") }
                    )
                    FilterChip(
                        selected = st.coverMode == 1,
                        onClick = {
                            if (st.coverUri == null) coverPicker.launch(arrayOf("image/*"))
                            else { st.coverMode = 1; st.saved = null }
                        },
                        label = { Text("Ảnh riêng") }
                    )
                }
                if (st.coverMode == 0) {
                    coverFrame?.let { BitmapPreview(it) }
                    if (st.clipLen >= MIN_CLIP_SECONDS) {
                        Slider(
                            value = st.coverEff,
                            onValueChange = { st.coverTime = it; st.saved = null },
                            valueRange = st.rangeStart..st.rangeEnd
                        )
                    }
                    InfoRow("Khung bìa tại", "${formatSeconds(st.coverEff)} (đoạn cắt: +${formatSeconds(st.coverEff - st.rangeStart)})")
                } else {
                    st.coverUri?.let { ImagePreview(it, 260) }
                    OutlinedButton(
                        onClick = { coverPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (st.coverUri == null) "Chọn ảnh bìa" else "Đổi ảnh bìa") }
                    if (st.coverUri == null) {
                        StatusBanner(BannerKind.Info, "Chưa chọn ảnh — sẽ dùng khung đầu đoạn cắt làm ảnh bìa.")
                    }
                }
            }

            // ── Bước 4
            SectionCard("Tạo Live Photo", step = 4, subtitle = "Lưu vào Pictures/LivePhotoTools") {
                InfoRow("Đoạn cắt", "${formatSeconds(st.rangeStart)} → ${formatSeconds(st.rangeEnd)} (${formatSeconds(st.clipLen)})")
                InfoRow("Ảnh bìa", if (st.coverMode == 1 && st.coverUri != null) "Ảnh riêng" else "Khung ${formatSeconds(st.coverEff)}")
                InfoRow("Âm thanh", if (settings.removeAudio) "Tắt tiếng" else "Giữ nguyên")
                InfoRow("Chất lượng ảnh bìa (JPEG)", "${settings.jpegQuality}%")

                if (st.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (st.status.isNotEmpty() && st.duration > 0f) {
                    StatusBanner(
                        if (st.isError) BannerKind.Error else if (st.saved != null) BannerKind.Success else BannerKind.Info,
                        st.status
                    )
                }
                BigButton(
                    "Tạo Live Photo", icon = Icons.Rounded.Star,
                    enabled = st.clipLen >= MIN_CLIP_SECONDS, busy = st.busy
                ) { create(ctx, st, settings, scope, onCreated) }

                st.saved?.let { out ->
                    ImagePreview(out, 300)
                    InfoRow("Tên file", st.savedName)
                    InfoRow("Dung lượng", formatBytes(st.savedSize))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { openUri(ctx, out, "image/jpeg") }, modifier = Modifier.weight(1f)) {
                            Text("Mở trong thư viện")
                        }
                        FilledTonalButton(onClick = { shareUri(ctx, out, "image/jpeg") }, modifier = Modifier.weight(1f)) {
                            Text("Chia sẻ")
                        }
                    }
                }
            }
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
            VideoTrimmer.trim(ctx, v, startMs, endMs, tmp, settings.removeAudio)

            st.status = "Đang ghép Live Photo…"
            val name = "MotionPhoto_${System.currentTimeMillis()}.jpg"
            val useImage = st.coverMode == 1 && st.coverUri != null
            // Ảnh riêng / chưa chọn ảnh => khung đầu đoạn cắt; chọn khung => đúng thời điểm đã chọn.
            val effCover = if (st.coverMode == 0) st.coverEff else st.rangeStart
            val coverUs = (effCover * 1_000_000).toLong()
            val presentationUs = if (useImage) 0L else ((effCover - st.rangeStart) * 1_000_000).toLong().coerceAtLeast(0L)
            val photo = withContext(Dispatchers.IO) {
                val mp4 = tmp.readBytes()
                val cover = (if (useImage) MediaUtil.loadBitmap(ctx, st.coverUri!!, 4096) else null)
                    ?: MediaUtil.frameAt(ctx, v, coverUs, MediaMetadataRetriever.OPTION_CLOSEST)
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
