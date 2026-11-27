package com.example.livephototools

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Độ dài tối đa đoạn video của Live Photo (giây). */
const val MAX_CLIP_SECONDS = 3f

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }
}

@Composable
fun App() {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            listOf("Live Photo → Video", "Video → Live Photo").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        if (tab == 0) LiveToVideoScreen() else VideoToLiveScreen()
    }
}

// ───────────────────────── Live Photo → Video ─────────────────────────

@Composable
fun LiveToVideoScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<Uri?>(null) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { picked = uri; saved = null; status = "" }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(onClick = { picker.launch(arrayOf("image/*")) }) { Text("Chọn ảnh Live Photo") }

        picked?.let { uri ->
            ImagePreview(uri)
            Button(enabled = !busy, onClick = {
                scope.launch {
                    busy = true; status = ""
                    try {
                        val out = withContext(Dispatchers.IO) {
                            val data = MotionPhotoExtractor.readAll(ctx, uri)
                            val video = MotionPhotoExtractor.extractVideo(data)
                            if (video == null) null
                            else MediaSaver.saveVideo(ctx, "LivePhoto_${System.currentTimeMillis()}.mp4") { it.write(video) }
                        }
                        if (out == null) {
                            status = "Ảnh này không chứa video nhúng. (Live Photo iPhone gồm ảnh + file .MOV riêng — file .MOV chính là video.)"
                        } else {
                            saved = out
                            status = "Đã lưu vào Movies/LivePhotoTools"
                        }
                    } catch (e: Exception) {
                        status = "Lỗi: ${e.message}"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Tách video") }
        }

        if (busy) CircularProgressIndicator()
        if (status.isNotEmpty()) Text(status)
        saved?.let { VideoPreview(it) }
    }
}

// ───────────────────────── Video → Live Photo ─────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoToLiveScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var duration by remember { mutableStateOf(0f) }
    var range by remember { mutableStateOf(0f..0f) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val d = MediaUtil.durationMs(ctx, uri) / 1000f
            videoUri = uri; duration = d; saved = null
            range = 0f..minOf(d, MAX_CLIP_SECONDS)
            status = if (d <= 0f) "Không đọc được thời lượng video" else ""
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { coverUri = uri; saved = null }
    }

    val thumb by produceState<Bitmap?>(null, videoUri, range.start) {
        val v = videoUri
        if (v == null) { value = null } else {
            delay(200) // chống giật khi kéo thanh trượt
            value = withContext(Dispatchers.IO) { MediaUtil.frameAt(ctx, v, (range.start * 1_000_000).toLong()) }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(onClick = { videoPicker.launch(arrayOf("video/*")) }) { Text("Chọn video") }

        if (videoUri != null && duration > 0.1f) {
            thumb?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    contentScale = ContentScale.Fit)
            }
            Text("Đoạn cắt: %.1fs → %.1fs  (dài %.1fs, tối đa %.0fs)".format(
                range.start, range.endInclusive, range.endInclusive - range.start, MAX_CLIP_SECONDS))
            RangeSlider(
                value = range,
                valueRange = 0f..duration,
                onValueChange = { new ->
                    var s = new.start
                    var e = new.endInclusive
                    if (e - s > MAX_CLIP_SECONDS) {
                        if (s != range.start) e = s + MAX_CLIP_SECONDS else s = e - MAX_CLIP_SECONDS
                    }
                    range = s..e
                }
            )

            OutlinedButton(onClick = { coverPicker.launch(arrayOf("image/*")) }) {
                Text(if (coverUri == null) "Chọn ảnh bìa (tuỳ chọn)" else "Đổi ảnh bìa")
            }
            if (coverUri != null) coverUri?.let { ImagePreview(it) }
            else Text("Mặc định: dùng khung hình đầu đoạn cắt làm ảnh bìa.")

            Button(enabled = !busy, onClick = {
                val v = videoUri ?: return@Button
                if (range.endInclusive - range.start < 0.3f) { status = "Đoạn cắt quá ngắn"; return@Button }
                scope.launch {
                    busy = true; status = "Đang cắt video..."; saved = null
                    val tmp = File(ctx.cacheDir, "clip_${System.currentTimeMillis()}.mp4")
                    try {
                        val startMs = (range.start * 1000).toLong()
                        val endMs = (range.endInclusive * 1000).toLong()
                        VideoTrimmer.trim(ctx, v, startMs, endMs, tmp)

                        status = "Đang ghép Live Photo..."
                        val result = withContext(Dispatchers.IO) {
                            val mp4 = tmp.readBytes()
                            val cover = coverUri?.let { MediaUtil.loadBitmap(ctx, it, 4096) }
                                ?: MediaUtil.frameAt(ctx, v, startMs * 1000)
                                ?: error("Không lấy được ảnh bìa")
                            val jpg = ByteArrayOutputStream().also { cover.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                                .toByteArray()
                            val photo = MotionPhotoBuilder.build(jpg, mp4, 0L)
                            MediaSaver.savePhoto(ctx, "MotionPhoto_${System.currentTimeMillis()}.jpg") { it.write(photo) }
                        }
                        saved = result
                        status = "Đã lưu vào Pictures/LivePhotoTools. Mở bằng Google Photos / Thư viện Samsung để xem chuyển động."
                    } catch (e: Exception) {
                        status = "Lỗi: ${e.message}"
                    } finally {
                        tmp.delete()
                        busy = false
                    }
                }
            }) { Text("Tạo Live Photo") }
        }

        if (busy) CircularProgressIndicator()
        if (status.isNotEmpty()) Text(status)
        saved?.let { uri ->
            ImagePreview(uri)
            OutlinedButton(onClick = {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }) { Text("Mở trong thư viện") }
        }
    }
}

// ───────────────────────── Thành phần dùng chung ─────────────────────────

@Composable
fun ImagePreview(uri: Uri) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { MediaUtil.loadBitmap(ctx, uri, 1080) }
    }
    bmp?.let {
        Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 300.dp),
            contentScale = ContentScale.Fit)
    }
}

@Composable
fun VideoPreview(uri: Uri) {
    androidx.compose.runtime.key(uri) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(320.dp),
            factory = { c ->
                VideoView(c).apply {
                    setVideoURI(uri)
                    setOnPreparedListener { mp -> mp.isLooping = true; start() }
                }
            }
        )
    }
}
