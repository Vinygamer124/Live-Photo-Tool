package com.example.livephototools

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.widget.VideoView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Video đã tách khỏi Motion Photo, đang nằm trong cache để xem thử. */
class ExtractedVideo(val file: File, val meta: MediaMeta)

/** Trạng thái giữ nguyên khi chuyển tab. */
class LiveToVideoState {
    var picked by mutableStateOf<Uri?>(null)
    var imgName by mutableStateOf("")
    var imgSize by mutableStateOf(-1L)
    var imgDims by mutableStateOf("")
    var analyzing by mutableStateOf(false)
    var extracted by mutableStateOf<ExtractedVideo?>(null)
    var notFound by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
    var saved by mutableStateOf<Uri?>(null)
    var savedName by mutableStateOf("")
    var token by mutableIntStateOf(0)
    var view by mutableIntStateOf(0)               // 0 = video, 1 = ảnh
    var videoCrop by mutableStateOf(CropRect())
    var imageCrop by mutableStateOf(CropRect())
    var savedMime by mutableStateOf("video/mp4")

    fun clearTemp() {
        extracted?.file?.delete()
        extracted = null
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LiveToVideoScreen(st: LiveToVideoState, onCreated: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            st.clearTemp()
            st.picked = uri
            st.saved = null
            st.notFound = false
            st.error = null
            st.analyzing = true
            st.videoCrop = CropRect(); st.imageCrop = CropRect(); st.view = 0
            val my = ++st.token
            scope.launch { analyze(ctx, st, uri, my) }
        }
    }
    val pickImage = { picker.launch(arrayOf("image/*")) }

    val uri = st.picked
    if (uri == null) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            PickPlaceholder("Chạm để chọn ảnh Live Photo", pickImage)
        }
        return
    }

    val photo by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { MediaUtil.loadBitmap(ctx, uri, 1080) }
    }
    val ex = st.extracted
    val videoFrame by produceState<Bitmap?>(null, ex) {
        value = ex?.let { withContext(Dispatchers.IO) { MediaUtil.frameAt(ctx, Uri.fromFile(it.file), 0L) } }
    }
    val showVideo = st.view == 0 && ex != null
    val source = if (showVideo) videoFrame else photo
    val crop = if (showVideo) st.videoCrop else st.imageCrop
    var cropping by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (showVideo && crop.isFull && ex != null && ex.meta.width > 0 && ex.meta.height > 0) {
                key(ex.file) {
                    AndroidView(
                        modifier = Modifier.aspectRatio(ex.meta.width.toFloat() / ex.meta.height),
                        factory = { c ->
                            VideoView(c).apply {
                                setVideoURI(Uri.fromFile(ex.file))
                                setOnPreparedListener { mp -> mp.isLooping = true; start() }
                                setOnClickListener { if (isPlaying) pause() else start() }
                            }
                        }
                    )
                }
            } else if (!showVideo && ex != null) {
                LivePreview(
                    video = Uri.fromFile(ex.file), startMs = 0, endMs = ex.meta.durationMs.toInt(),
                    width = ex.meta.width, height = ex.meta.height, crop = st.videoCrop,
                    mute = false, modifier = Modifier.fillMaxSize()
                ) { CroppedPreview(source, crop, Modifier.fillMaxSize()) }
            } else {
                CroppedPreview(source, crop, Modifier.fillMaxSize())
            }
        }
        Text(
            if (showVideo && ex != null) "${formatDuration(ex.meta.durationMs)} · ${ex.meta.width}×${ex.meta.height} · ${formatBytes(ex.file.length())}"
            else "${st.imgName} · ${st.imgDims} · ${formatBytes(st.imgSize)}",
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall
        )
        if (st.analyzing || st.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        st.error?.let { StatusBanner(BannerKind.Error, "Lỗi: $it") }
        if (st.notFound) StatusBanner(BannerKind.Error, "Ảnh này không chứa video nhúng.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(showVideo, { st.view = 0; st.saved = null }, { Text("Video") }, enabled = ex != null)
            FilterChip(!showVideo, { st.view = 1; st.saved = null }, { Text("Ảnh") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(pickImage, Modifier.weight(1f), enabled = !st.saving) { Text("Đổi ảnh") }
            OutlinedButton({ cropping = true }, Modifier.weight(1f), enabled = source != null && !st.saving) {
                Text(if (showVideo) "Crop video" else "Crop ảnh")
            }
        }
        st.saved?.let { out ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ openUri(ctx, out, st.savedMime) }, Modifier.weight(1f)) { Text("Mở") }
                FilledTonalButton({ shareUri(ctx, out, st.savedMime) }, Modifier.weight(1f)) { Text("Chia sẻ") }
            }
        }
        BigButton(
            if (showVideo) "Lưu video" else "Lưu ảnh", icon = Icons.Rounded.Check,
            enabled = source != null && !st.analyzing, busy = st.saving
        ) {
            scope.launch {
                st.saving = true; st.error = null; st.saved = null
                val tmp = File(ctx.cacheDir, "crop_${System.currentTimeMillis()}.mp4")
                try {
                    val stamp = System.currentTimeMillis()
                    val out = if (showVideo && ex != null) {
                        var file = ex.file
                        if (!crop.isFull) {
                            VideoTrimmer.trim(ctx, Uri.fromFile(ex.file), 0L, ex.meta.durationMs, tmp, crop = crop)
                            file = tmp
                        }
                        withContext(Dispatchers.IO) {
                            MediaSaver.saveVideo(ctx, "LivePhoto_$stamp.mp4") { os -> file.inputStream().use { it.copyTo(os) } }
                        }
                    } else {
                        withContext(Dispatchers.IO) {
                            val bmp = MediaUtil.loadBitmap(ctx, uri, 4096)?.cropped(crop) ?: error("Không đọc được ảnh")
                            MediaSaver.savePhoto(ctx, "Photo_$stamp.jpg") { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                        }
                    }
                    st.savedMime = if (showVideo) "video/mp4" else "image/jpeg"
                    st.saved = out
                    onCreated()
                } catch (e: Exception) {
                    st.error = e.message ?: "Không lưu được"
                } finally {
                    tmp.delete()
                    st.saving = false
                }
            }
        }
    }

    val src = source
    if (cropping && src != null) {
        CropDialog(src, crop, onDismiss = { cropping = false }) {
            if (showVideo) st.videoCrop = it else st.imageCrop = it
            st.saved = null; cropping = false
        }
    }
}

private suspend fun analyze(ctx: Context, st: LiveToVideoState, uri: Uri, token: Int) {
    try {
        val (name, size) = MediaUtil.nameAndSize(ctx, uri)
        val dims = MediaUtil.imageDims(ctx, uri)
        st.imgName = name; st.imgSize = size
        st.imgDims = dims?.let { "${it.first} × ${it.second}" } ?: ""

        val result = withContext(Dispatchers.IO) {
            val data = MotionPhotoExtractor.readAll(ctx, uri)
            val video = MotionPhotoExtractor.extractVideo(data) ?: return@withContext null
            val f = File(ctx.cacheDir, "extracted_${System.currentTimeMillis()}.mp4")
            f.writeBytes(video)
            ExtractedVideo(f, MediaUtil.videoMeta(ctx, Uri.fromFile(f)))
        }
        if (token != st.token) { result?.file?.delete(); return }   // đã chọn ảnh khác
        if (result == null) st.notFound = true else st.extracted = result
    } catch (e: Exception) {
        if (token == st.token) st.error = e.message ?: "Không đọc được ảnh"
    } finally {
        if (token == st.token) st.analyzing = false
    }
}
