package com.example.livephototools

import android.content.Context
import android.net.Uri

/**
 * Tách video MP4 nhúng trong Motion Photo (Google Pixel / Samsung / Xiaomi... : JPEG hoặc HEIC + MP4 nối đuôi).
 * Cách 1: đọc XMP (MicroVideoOffset hoặc Item:Length của video/mp4).
 * Cách 2: quét tìm hộp 'ftyp' của MP4.
 */
object MotionPhotoExtractor {
    private val IMAGE_BRANDS = setOf("heic", "heix", "hevc", "mif1", "msf1", "avif", "avis", "heim", "heis")

    fun readAll(ctx: Context, uri: Uri): ByteArray =
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Không đọc được file")

    /** Trả về bytes MP4, hoặc null nếu ảnh không chứa video. */
    fun extractVideo(d: ByteArray): ByteArray? {
        val start = locate(d) ?: return null
        val end = mp4End(d, start)
        return d.copyOfRange(start, end)
    }

    private fun locate(d: ByteArray): Int? {
        val head = String(d, 0, minOf(d.size, 1_000_000), Charsets.ISO_8859_1)
        val candidates = ArrayList<Int>()
        Regex("MicroVideoOffset=\"(\\d+)\"").find(head)
            ?.groupValues?.get(1)?.toIntOrNull()?.let { candidates += d.size - it }
        Regex("Item:Mime=\"video/mp4\"[^>]*?Item:Length=\"(\\d+)\"").find(head)
            ?.groupValues?.get(1)?.toIntOrNull()?.let { candidates += d.size - it }
        for (c in candidates) if (isMp4At(d, c)) return c
        return scan(d)
    }

    private fun isMp4At(d: ByteArray, c: Int): Boolean =
        c >= 0 && c + 12 <= d.size &&
            d[c + 4] == 'f'.code.toByte() && d[c + 5] == 't'.code.toByte() &&
            d[c + 6] == 'y'.code.toByte() && d[c + 7] == 'p'.code.toByte()

    private fun scan(d: ByteArray): Int? {
        val f = 'f'.code.toByte()
        for (i in 32 until d.size - 12) {
            if (d[i] != f || !isMp4At(d, i - 4)) continue
            val size = readInt(d, i - 4)
            if (size !in 16..512) continue
            val brand = String(d, i + 4, 4, Charsets.ISO_8859_1)
            if (brand !in IMAGE_BRANDS) return i - 4
        }
        return null
    }

    /** Đi qua các box cấp cao nhất để cắt bỏ phần đuôi rác (vd: trailer Samsung). */
    private fun mp4End(d: ByteArray, start: Int): Int {
        var p = start
        while (p + 8 <= d.size) {
            var size = readInt(d, p).toLong() and 0xFFFFFFFFL
            var valid = true
            for (k in 4..7) {
                val c = d[p + k].toInt() and 0xFF
                if (c != 0xA9 && (c < 0x20 || c > 0x7E)) valid = false
            }
            if (!valid) break
            if (size == 1L) {
                if (p + 16 > d.size) break
                size = readLong(d, p + 8)
            } else if (size == 0L) return d.size
            if (size < 8 || p + size > d.size) break
            p += size.toInt()
        }
        return if (p <= start) d.size else p
    }

    private fun readInt(d: ByteArray, p: Int): Int =
        ((d[p].toInt() and 0xFF) shl 24) or ((d[p + 1].toInt() and 0xFF) shl 16) or
            ((d[p + 2].toInt() and 0xFF) shl 8) or (d[p + 3].toInt() and 0xFF)

    private fun readLong(d: ByteArray, p: Int): Long =
        (readInt(d, p).toLong() shl 32) or (readInt(d, p + 4).toLong() and 0xFFFFFFFFL)
}
