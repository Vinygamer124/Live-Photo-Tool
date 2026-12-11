package com.example.livephototools

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.OutputStream

/** Lưu file vào thư viện (MediaStore) - không cần quyền lưu trữ trên Android 10+. */
object MediaSaver {
    private const val FOLDER = "LivePhotoTools"

    fun saveVideo(ctx: Context, name: String, write: (OutputStream) -> Unit): Uri =
        insert(ctx, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, name, "video/mp4",
            Environment.DIRECTORY_MOVIES, write)

    fun savePhoto(ctx: Context, name: String, write: (OutputStream) -> Unit): Uri =
        insert(ctx, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, name, "image/jpeg",
            Environment.DIRECTORY_PICTURES, write)

    private fun insert(
        ctx: Context, collection: Uri, name: String, mime: String,
        dir: String, write: (OutputStream) -> Unit
    ): Uri {
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("Không tạo được file trong thư viện")
        try {
            resolver.openOutputStream(uri)?.use { write(it) } ?: error("Không ghi được file")
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    /** Liệt kê file app đã tạo (Pictures/Movies/LivePhotoTools), mới nhất trước. */
    fun list(ctx: Context): List<LibItem> {
        val out = ArrayList<LibItem>()
        fun query(collection: Uri, video: Boolean) {
            runCatching {
                val proj = arrayOf(
                    MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED
                )
                ctx.contentResolver.query(
                    collection, proj,
                    "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("%$FOLDER%"), null
                )?.use { c ->
                    while (c.moveToNext()) {
                        out += LibItem(
                            ContentUris.withAppendedId(collection, c.getLong(0)),
                            c.getString(1) ?: "", c.getLong(2), c.getLong(3), video
                        )
                    }
                }
            }
        }
        query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false)
        query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
        return out.sortedByDescending { it.dateSec }
    }

    fun delete(ctx: Context, uri: Uri): Boolean =
        runCatching { ctx.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
}

data class LibItem(
    val uri: Uri,
    val name: String,
    val size: Long,
    val dateSec: Long,
    val isVideo: Boolean
)
