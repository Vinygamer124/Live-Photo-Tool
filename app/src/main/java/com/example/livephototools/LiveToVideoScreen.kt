package com.example.livephototools

import android.content.Context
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

    fun clearTemp() {
        extracted?.file?.delete()
        extracted = null
    }
}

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
            val my = ++st.token
            scope.launch { analyze(ctx, st, uri, my) }
        }
    }
    val pickImage = { picker.launch(arrayOf("image/*")) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeroCard(
            "Live Photo → Video",
            "Tách đoạn video nhúng trong ảnh chuyển động (Motion Photo) ra file MP4 gốc, không mất chất lượng.",
            listOf("Không quảng cáo", "Không cần mạng", "Giữ nguyên chất lượng")
        )

        SectionCard(
            "Chọn ảnh Live Photo", step = 1,
            subtitle = "Ảnh JPEG/HEIC có video nhúng từ Google Pixel, Samsung, Xiaomi…"
        ) {
            val uri = st.picked
            if (uri == null) {
                PickPlaceholder("Chạm để chọn ảnh", pickImage)
            } else {
                ImagePreview(uri)
                InfoRow("Tên file", st.imgName)
                InfoRow("Dung lượng", formatBytes(st.imgSize))
                if (st.imgDims.isNotEmpty()) InfoRow("Kích thước ảnh", st.imgDims)
                OutlinedButton(onClick = pickImage, modifier = Modifier.fillMaxWidth()) { Text("Chọn ảnh khác") }
            }
        }

        if (st.picked != null) {
            SectionCard("Phân tích & xem thử", step = 2, subtitle = "Kiểm tra ảnh có chứa video nhúng hay không") {
                if (st.analyzing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Đang phân tích ảnh…")
                }
                st.error?.let { StatusBanner(BannerKind.Error, "Lỗi: $it") }
                if (st.notFound) {
                    StatusBanner(
                        BannerKind.Error,
                        "Ảnh này không chứa video nhúng. Live Photo của iPhone gồm ảnh + file .MOV riêng — " +
                            "file .MOV chính là video, bạn có thể dùng trực tiếp."
                    )
                }
                st.extracted?.let { ex ->
                    StatusBanner(BannerKind.Success, "Đã phát hiện video nhúng trong ảnh.")
                    VideoPreview(Uri.fromFile(ex.file), 300)
                    InfoRow("Dung lượng video", formatBytes(ex.file.length()))
                    InfoRow("Thời lượng", formatDuration(ex.meta.durationMs))
                    if (ex.meta.width > 0) InfoRow("Độ phân giải", "${ex.meta.width} × ${ex.meta.height}")
                    if (ex.meta.fps > 0f) InfoRow("Tốc độ khung hình", String.format("%.0f fps", ex.meta.fps))
                    if (ex.meta.bitrate > 0) InfoRow("Bitrate", formatBitrate(ex.meta.bitrate))
                }
            }
        }

        st.extracted?.let { ex ->
            SectionCard("Lưu video", step = 3, subtitle = "Lưu vào Movies/LivePhotoTools") {
                if (st.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                BigButton(
                    if (st.saved == null) "Lưu video vào thư viện" else "Lưu thêm một bản nữa",
                    icon = Icons.Rounded.Check, busy = st.saving
                ) {
                    scope.launch {
                        st.saving = true; st.error = null
                        try {
                            val name = "LivePhoto_${System.currentTimeMillis()}.mp4"
                            val out = withContext(Dispatchers.IO) {
                                MediaSaver.saveVideo(ctx, name) { os -> ex.file.inputStream().use { it.copyTo(os) } }
                            }
                            st.saved = out; st.savedName = name
                            onCreated()
                        } catch (e: Exception) {
                            st.error = e.message ?: "Không lưu được"
                        } finally {
                            st.saving = false
                        }
                    }
                }
                st.saved?.let { out ->
                    StatusBanner(BannerKind.Success, "Đã lưu ${st.savedName} vào Movies/LivePhotoTools")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { openUri(ctx, out, "video/mp4") }, modifier = Modifier.weight(1f)
                        ) { Text("Mở video") }
                        FilledTonalButton(
                            onClick = { shareUri(ctx, out, "video/mp4") }, modifier = Modifier.weight(1f)
                        ) { Text("Chia sẻ") }
                    }
                }
            }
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
