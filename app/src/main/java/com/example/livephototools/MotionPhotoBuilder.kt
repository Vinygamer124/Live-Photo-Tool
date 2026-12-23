package com.example.livephototools

import java.io.ByteArrayOutputStream

/** Ghép ảnh bìa JPEG + video MP4 thành Motion Photo (chuẩn Google, Samsung/Google Photos đọc được). */
object MotionPhotoBuilder {

    fun build(jpeg: ByteArray, mp4: ByteArray, presentationUs: Long = 0L): ByteArray {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "Ảnh bìa không phải JPEG" }

        // Samsung Gallery tìm video qua khối SEF ở cuối file, không chỉ qua XMP.
        val header = sefHeader()
        val footer = sefFooter(header.size + mp4.size)
        // Độ dài video trong XMP tính từ 'ftyp' đến hết file (gồm cả đuôi SEF).
        val xmp = xmp(mp4.size + footer.size, header.size, presentationUs)
        val payload = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.ISO_8859_1) +
            xmp.toByteArray(Charsets.UTF_8)
        val segLen = payload.size + 2
        require(segLen <= 0xFFFF)

        // Chèn APP1(XMP) sau APP0 (JFIF) nếu có, nếu không thì ngay sau SOI.
        var pos = 2
        if (jpeg[2] == 0xFF.toByte() && jpeg[3] == 0xE0.toByte()) {
            pos = 4 + (((jpeg[4].toInt() and 0xFF) shl 8) or (jpeg[5].toInt() and 0xFF))
        }

        val out = ByteArrayOutputStream(jpeg.size + mp4.size + payload.size + 8)
        out.write(jpeg, 0, pos)
        out.write(0xFF); out.write(0xE1)
        out.write(segLen shr 8); out.write(segLen and 0xFF)
        out.write(payload)
        out.write(jpeg, pos, jpeg.size - pos)
        out.write(header)
        out.write(mp4)
        out.write(footer)
        return out.toByteArray()
    }

    private fun le32(v: Int) = byteArrayOf(
        v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte()
    )

    private fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)

    /** Đầu khối SEF "MotionPhoto_Data" (loại 0x0A30), đứng ngay trước video. */
    private fun sefHeader(): ByteArray {
        val name = ascii("MotionPhoto_Data")
        return byteArrayOf(0, 0, 0x30, 0x0A) + le32(name.size) + name
    }

    /** Bảng chỉ mục SEFH ... SEFT, đứng sau video. */
    private fun sefFooter(blockSize: Int): ByteArray {
        val dir = ascii("SEFH") + le32(107) + le32(1) +
            byteArrayOf(0, 0, 0x30, 0x0A) + le32(blockSize) + le32(blockSize)
        return dir + le32(dir.size) + ascii("SEFT")
    }

    private fun xmp(videoLen: Int, padding: Int, presentationUs: Long): String = """<?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Adobe XMP Core 5.1.0-jc003">
 <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
  <rdf:Description rdf:about=""
    xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
    xmlns:Container="http://ns.google.com/photos/1.0/container/"
    xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
    GCamera:MotionPhoto="1"
    GCamera:MotionPhotoVersion="1"
    GCamera:MotionPhotoPresentationTimestampUs="$presentationUs"
    GCamera:MicroVideo="1"
    GCamera:MicroVideoVersion="1"
    GCamera:MicroVideoOffset="$videoLen"
    GCamera:MicroVideoPresentationTimestampUs="$presentationUs">
   <Container:Directory>
    <rdf:Seq>
     <rdf:li rdf:parseType="Resource">
      <Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary" Item:Length="0" Item:Padding="$padding"/>
     </rdf:li>
     <rdf:li rdf:parseType="Resource">
      <Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="$videoLen" Item:Padding="0"/>
     </rdf:li>
    </rdf:Seq>
   </Container:Directory>
  </rdf:Description>
 </rdf:RDF>
</x:xmpmeta>
<?xpacket end="w"?>"""
}
