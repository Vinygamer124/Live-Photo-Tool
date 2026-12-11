package com.example.livephototools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.Locale

data class MediaMeta(
    val name: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Float,
    val bitrate: Long
)

object MediaUtil {
    /** Giải mã ảnh (tự xoay theo EXIF), thu nhỏ nếu cạnh dài > maxSide. */
    fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val m = maxOf(info.size.width, info.size.height)
            if (m > maxSide) decoder.setTargetSampleSize(m / maxSide)
        }
    }.getOrNull()

    fun frameAt(
        ctx: Context, uri: Uri, us: Long,
        option: Int = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
    ): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            r.getFrameAtTime(us, option)
        } catch (e: Exception) {
            null
        } finally {
            r.release()
        }
    }

    fun durationMs(ctx: Context, uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            r.release()
        }
    }

    /** Tên file + dung lượng (byte, -1 nếu không rõ). */
    fun nameAndSize(ctx: Context, uri: Uri): Pair<String, Long> {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            return f.name to f.length()
        }
        var name = "—"
        var size = -1L
        runCatching {
            ctx.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        return name to size
    }

    /** Kích thước ảnh (rộng, cao) không cần giải mã hết. */
    fun imageDims(ctx: Context, uri: Uri): Pair<Int, Int>? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }.getOrNull()

    fun videoMeta(ctx: Context, uri: Uri): MediaMeta {
        val (name, size) = nameAndSize(ctx, uri)
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            fun key(k: Int) = r.extractMetadata(k)
            val dur = key(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            var w = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
            val frames = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toFloatOrNull()
            val fps = key(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
                ?: if (frames != null && dur > 0) frames * 1000f / dur else 0f
            val br = key(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            MediaMeta(name, size, dur, w, h, fps, br)
        } catch (e: Exception) {
            MediaMeta(name, size, 0L, 0, 0, 0f, 0L)
        } finally {
            r.release()
        }
    }

    /** Lấy [count] khung hình đều nhau (cao [targetH] px) để vẽ dải thời gian. */
    fun frames(ctx: Context, uri: Uri, durationMs: Long, count: Int, targetH: Int): List<Bitmap> {
        val r = MediaMetadataRetriever()
        val list = ArrayList<Bitmap>()
        try {
            r.setDataSource(ctx, uri)
            for (i in 0 until count) {
                val t = durationMs * 1000L * (2 * i + 1) / (2L * count)
                val b = r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val w = (b.width * (targetH.toFloat() / b.height)).toInt().coerceAtLeast(1)
                val s = Bitmap.createScaledBitmap(b, w, targetH, true)
                if (s !== b) b.recycle()
                list += s
            }
        } catch (_: Exception) {
        } finally {
            r.release()
        }
        return list
    }
}

// ───────────── Định dạng hiển thị ─────────────

fun formatBytes(b: Long): String = when {
    b < 0 -> "—"
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", b / 1048576.0)
}

fun formatSeconds(s: Float): String = String.format(Locale.US, "%.1fs", s)

fun formatDuration(ms: Long): String = String.format(Locale.US, "%.2fs", ms / 1000.0)

fun formatBitrate(bps: Long): String =
    if (bps <= 0) "—" else String.format(Locale.US, "%.1f Mb/s", bps / 1_000_000.0)
