package com.che.ls05.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Kadran yükleme yanıtlarının log açıklamaları ve boyut sınırı (6 Ara 2026 cihaz kaydı). */
class FaceRepliesTest {

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test
    fun configReply() {
        val v = bytes(0x1a, 0x01, 0xff, 0xff, 0xff, 0xff, 0x00, 0xf0, 0x00, 0xf0, 0x00, 0x00, 0x10, 0x00, 0x00)
        assertEquals("Kadran yapılandırma yanıtı: yerleşik kadran, ekran 240x240", FaceReplies.describe(v))
        assertIs<UteFrame.FaceReply>(UteParser.parse(v))
    }

    @Test
    fun transferCodes() {
        assertEquals("Kadran yükleme başlatıldı", FaceReplies.describe(bytes(0x1a, 0x02)))
        assertEquals("Saat 380. paketten yeniden gönderim istedi", FaceReplies.describe(bytes(0x1a, 0x03, 0x03, 0x01, 0x7c)))
        assertEquals("Saat aktarım hatası bildirdi (kod 1)", FaceReplies.describe(bytes(0x1a, 0x03, 0x01)))
        assertEquals("Saat dosyayı reddetti (kod 2)", FaceReplies.describe(bytes(0x1a, 0x03, 0x02)))
        assertEquals("Kadran saatte kaydedildi", FaceReplies.describe(bytes(0x1a, 0x03, 0x00)))
        assertEquals("Blok onaylandı", FaceReplies.describe(bytes(0x26, 0x03, 0x04)))
        assertNull(FaceReplies.describe(bytes(0x11, 0x01)))
    }

    @Test
    fun sizeLimitMatchesDevice() {
        // 1.045.138 bayt kabul edildi, 1.161.494 bayt reddedildi.
        assertTrue(1_045_138 <= FaceFile.MAX_SIZE)
        assertTrue(1_161_494 > FaceFile.MAX_SIZE)
        assertEquals(FaceFile.MAX_SIZE, FaceWriter.MAX_SIZE)
    }
}
