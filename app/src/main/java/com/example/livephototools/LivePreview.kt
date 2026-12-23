package com.example.livephototools

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/** Ảnh tĩnh; nhấn giữ để phát đoạn [startMs, endMs] như Live Photo, thả tay thì dừng. */
@Composable
fun LivePreview(
    video: Uri?, startMs: Int, endMs: Int, width: Int, height: Int,
    crop: CropRect, mute: Boolean, modifier: Modifier, still: @Composable () -> Unit
) {
    var holding by remember { mutableStateOf(false) }
    val ready = video != null && width > 0 && height > 0 && endMs > startMs
    Box(
        modifier.pointerInput(ready) {
            if (ready) detectTapGestures(onPress = {
                holding = true
                try { tryAwaitRelease() } finally { holding = false }
            })
        },
        contentAlignment = Alignment.Center
    ) {
        still()
        if (holding && ready) {
            // Nền đặc che ảnh tĩnh khi tỉ lệ video khác ảnh bìa.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                val aspect = width * (crop.r - crop.l) / (height * (crop.b - crop.t))
                ClipPlayer(video!!, startMs, endMs, crop, mute, Modifier.aspectRatio(aspect))
            }
        }
        if (ready && !holding) {
            Text(
                "◉ LIVE · giữ để xem",
                Modifier.align(Alignment.TopStart).padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                color = Color.White, style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun ClipPlayer(uri: Uri, startMs: Int, endMs: Int, crop: CropRect, mute: Boolean, modifier: Modifier) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    // Lặp lại đúng đoạn đã chọn.
    LaunchedEffect(player) {
        val p = player ?: return@LaunchedEffect
        while (true) {
            delay(30)
            if (p.currentPosition >= endMs || !p.isPlaying) {
                p.seekTo(startMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                p.start()
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            player = null
        }
    }
    AndroidView(modifier = modifier, factory = { c ->
        TextureView(c).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    // Phóng và dịch khung để chỉ thấy vùng crop.
                    val sx = 1f / (crop.r - crop.l)
                    val sy = 1f / (crop.b - crop.t)
                    setTransform(Matrix().apply {
                        setScale(sx, sy)
                        postTranslate(-crop.l * sx * w, -crop.t * sy * h)
                    })
                    val surface = Surface(st)
                    val p = MediaPlayer()
                    runCatching {
                        p.setDataSource(c, uri)
                        p.setSurface(surface)
                        if (mute) p.setVolume(0f, 0f)
                        p.setOnPreparedListener {
                            it.seekTo(startMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                            it.start()
                            player = it
                        }
                        p.prepareAsync()
                    }.onFailure { p.release() }
                    tag = p
                }

                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    // Giải phóng cả khi thả tay trước lúc video chuẩn bị xong.
                    player = null
                    (tag as? MediaPlayer)?.release()
                    tag = null
                    return true
                }
            }
        }
    })
}
