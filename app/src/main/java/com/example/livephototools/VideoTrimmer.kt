package com.example.livephototools

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Crop
import androidx.media3.transformer.Effects
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Cắt video [startMs, endMs] ra file MP4 (H.264 + AAC) bằng Media3 Transformer. */
object VideoTrimmer {
    suspend fun trim(
        ctx: Context, src: Uri, startMs: Long, endMs: Long, out: File, removeAudio: Boolean = false,
        crop: CropRect? = null
    ) {
        if (out.exists()) out.delete()
        // Transformer cần chạy trên thread có Looper => Main.
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val clip = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
                val item = MediaItem.Builder().setUri(src).setClippingConfiguration(clip).build()
                val builder = EditedMediaItem.Builder(item).setRemoveAudio(removeAudio)
                if (crop != null && !crop.isFull) {
                    // Media3 dùng toạ độ -1..1, trục y hướng lên.
                    val effect = Crop(2 * crop.l - 1, 2 * crop.r - 1, 1 - 2 * crop.b, 1 - 2 * crop.t)
                    builder.setEffects(Effects(emptyList(), listOf(effect)))
                }
                val edited = builder.build()

                val transformer = Transformer.Builder(ctx)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()
                cont.invokeOnCancellation { transformer.cancel() }
                transformer.start(edited, out.absolutePath)
            }
        }
    }
}
