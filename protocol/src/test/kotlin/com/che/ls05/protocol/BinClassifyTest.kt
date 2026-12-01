package com.che.ls05.protocol

import com.che.ls05.protocol.band8.B8FaceDesign
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** .bin sınıflama ve HSWT başlık düzeltme. Yalnızca sentetik veri; gerçek kadran dosyası yok. */
class BinClassifyTest {

    private fun le16(b: ByteArray, o: Int, v: Int) { b[o] = v.toByte(); b[o + 1] = (v shr 8).toByte() }
    private fun le32(b: ByteArray, o: Int, v: Long) { le16(b, o, (v and 0xFFFF).toInt()); le16(b, o + 2, (v shr 16).toInt()) }

    /** Tek arka plan öğeli 240x240 sentetik LS05 kadranı; [hswt] true ise başlık "HSWTv1.0" imzalı. */
    private fun ls05(hswt: Boolean = false): ByteArray {
        val imgOff = 0x18 + 24 * 2
        val b = ByteArray(imgOff + 240 * 240 * 2)
        le16(b, 12, 240); le16(b, 14, 240)
        val e = 0x18
        le16(b, e, 17); le16(b, e + 2, 240); le32(b, e + 4, imgOff.toLong()); le16(b, e + 8, 240); b[e + 16] = 1
        for (i in imgOff until b.size) b[i] = (i * 5).toByte()
        if (hswt) "HSWTv1.0".toByteArray(Charsets.US_ASCII).copyInto(b)
        else { le16(b, 0, 0x138a); le32(b, 4, (b.size - 24).toLong()) }
        le32(b, 8, FaceFile.crc(b))
        return b
    }

    @Test
    fun classifyBand8() {
        val b8 = B8FaceDesign.simpleDigital(B8FaceDesign.Spec("167299001", "Deneme"))
        assertEquals(FaceFolder.BinKind.BAND8, FaceFolder.classifyBin(b8))
    }

    @Test
    fun classifyLs05() {
        assertEquals(FaceFolder.BinKind.LS05, FaceFolder.classifyBin(ls05()))
        assertEquals(FaceFolder.BinKind.LS05, FaceFolder.classifyBin(ls05(hswt = true)))
    }

    @Test
    fun classifyUnknown() {
        assertEquals(FaceFolder.BinKind.UNKNOWN, FaceFolder.classifyBin(ByteArray(0)))
        assertEquals(FaceFolder.BinKind.UNKNOWN, FaceFolder.classifyBin(ByteArray(5000) { it.toByte() }))
        val bad = ls05(); bad[bad.size - 1] = (bad[bad.size - 1] + 1).toByte()
        assertEquals(FaceFolder.BinKind.UNKNOWN, FaceFolder.classifyBin(bad))
    }

    @Test
    fun hswtHeaderIsNormalised() {
        val src = ls05(hswt = true)
        assertTrue(FaceFile.isHswt(src))
        val out = FaceFile.normalizeHeader(src, 0xF123)
        assertEquals(src.size, out.size)
        assertEquals(0xF123, FaceConfig.fileId(out))
        assertEquals(0, out[2].toInt()); assertEquals(0, out[3].toInt())
        val len = (out[4].toLong() and 0xFF) or ((out[5].toLong() and 0xFF) shl 8) or
            ((out[6].toLong() and 0xFF) shl 16) or ((out[7].toLong() and 0xFF) shl 24)
        assertEquals((src.size - 24).toLong(), len)
        // CRC (8..) ve gövde aynen kalır; dosya doğrulamadan geçer ve kimlik okunur.
        assertContentEquals(src.copyOfRange(8, src.size), out.copyOfRange(8, out.size))
        val parsed = FaceFile.parse(out).getOrThrow()
        assertEquals(0xF123, parsed.id)
        assertTrue(!FaceFile.isHswt(out))
        // Girdi değişmez.
        assertEquals('H'.code.toByte(), src[0])
    }

    @Test
    fun normalHeaderIsLeftAlone() {
        val src = ls05()
        assertTrue(FaceFile.normalizeHeader(src, 0xF000) === src)
    }

    @Test
    fun faceHashIgnoresHeader() {
        val src = ls05(hswt = true)
        val fixed = FaceFile.normalizeHeader(src, 0xF001)
        assertEquals(FaceFolder.faceHash(src), FaceFolder.faceHash(fixed))
        val other = ls05(); other[other.size - 2] = (other[other.size - 2] + 1).toByte()
        assertTrue(FaceFolder.faceHash(src) != FaceFolder.faceHash(other))
    }
}
