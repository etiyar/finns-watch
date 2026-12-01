package com.che.ls05.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** alpha6: resimli ayırıcılar, yazı tipi tablosu, karakter ölçeği, kadran klasörü, kart yazıları, yedek dışa aktarma. */
class TbwfRulesTest {

    // ---------- Karakter resimleri ----------

    @Test
    fun separatorCharacterFiles() {
        assertEquals(listOf("_colon"), TbwfChars.candidates(':'))
        assertEquals("_dot", TbwfChars.candidates('.').first())
        assertEquals("_slash", TbwfChars.candidates('/').first())
        assertEquals(listOf("_hyphen", "_minus", "_dash"), TbwfChars.candidates('-'))
        assertEquals(listOf("_percent"), TbwfChars.candidates('%'))
        assertEquals(listOf("_degree"), TbwfChars.candidates('°'))
        assertEquals(listOf("_celsius"), TbwfChars.candidates('℃'))
        assertTrue(TbwfChars.candidates('x').isEmpty())
        // Eski tablo ile ilk aday aynı.
        for (c in "0123456789,.:-/%°℃℉") assertEquals(TbwfSpec.characterFile(c), TbwfChars.candidates(c).first())
    }

    @Test
    fun findPicksExistingAlias() {
        val dir = "resourceCharacter/Aaa/"
        assertEquals("${dir}_colon.png", TbwfChars.find(setOf("${dir}_colon.png", "${dir}_0.png"), dir, ':'))
        // _minus yalnızca _hyphen yoksa.
        assertEquals("${dir}_minus.png", TbwfChars.find(setOf("${dir}_minus.png"), dir, '-'))
        assertEquals("${dir}_hyphen.png", TbwfChars.find(setOf("${dir}_minus.png", "${dir}_hyphen.png"), dir, '-'))
        // Büyük/küçük harf gözetmez.
        assertEquals("${dir}_Colon.PNG".replace("PNG", "png"), TbwfChars.find(setOf("${dir}_Colon.png"), dir, ':'))
        assertNull(TbwfChars.find(setOf("${dir}_0.png"), dir, ':'))
        assertNull(TbwfChars.find(setOf("${dir}_colon.png"), dir, 'x'))
    }

    @Test
    fun narrowCharactersKeepDigitScale() {
        // Rakamlar 63x101 (uzun kenar 101), iki nokta 10x98, nokta 10x10; size 0.4 → uzun kenar 96.
        val dims = mapOf('0' to intArrayOf(63, 101), '1' to intArrayOf(63, 101), ':' to intArrayOf(10, 98), '.' to intArrayOf(10, 10))
        val out = CellLayout.charImageSizes(dims, 0.4)
        assertEquals(CellLayout.imageSize(63, 101, 0.4).toList(), out.getValue('0').toList())
        // Nokta hücreyi doldurmak için büyütülmez: rakamla aynı ölçek (96/101).
        assertEquals(listOf(10, 10), out.getValue('.').toList())
        assertEquals(listOf(10, 93), out.getValue(':').toList())
        // Rakam yoksa tek tek eski kural.
        val only = CellLayout.charImageSizes(mapOf(':' to intArrayOf(10, 98)), 0.4)
        assertEquals(CellLayout.imageSize(10, 98, 0.4).toList(), only.getValue(':').toList())
    }

    // ---------- Yazı tipleri ----------

    @Test
    fun bundledFonts() {
        for (f in listOf("oswald_regular", "oswald_medium", "rubik_bold", "rubik_medium", "rubik_light")) {
            assertTrue(f in TbwfFonts.BUNDLED, f)
            assertFalse(TbwfFonts.isHaylouEmbedded(f), f)
        }
        // Gömülü olmayan Hello Haylou ailesi benzeriyle değiştirilir.
        assertTrue(TbwfFonts.isHaylouEmbedded("oswald_bold"))
        assertTrue(TbwfFonts.isHaylouEmbedded("rubik_black"))
        assertFalse(TbwfFonts.isHaylouEmbedded("sans-serif"))
        assertFalse(TbwfFonts.isHaylouEmbedded("/font/DSDIGIB.ttf"))
        val s = TbwfFonts.similar("oswald_bold")
        assertEquals("sans-serif-condensed", s.systemFamily); assertTrue(s.bold)
        assertEquals("sans-serif-thin", TbwfFonts.similar("rubik_thin").systemFamily)
        assertEquals("sans-serif-condensed-medium", TbwfFonts.similar("oswald_medium").systemFamily)
        assertTrue("sans-serif-medium" in TbwfFonts.SYSTEM)
    }

    // ---------- Metin kaynağı ve işaret ----------

    @Test
    fun textSource() {
        assertEquals(TbwfText.Source.FONT, TbwfText.source(true, true))
        assertEquals(TbwfText.Source.FONT, TbwfText.source(true, false))
        assertEquals(TbwfText.Source.IMAGES, TbwfText.source(false, true))
        assertEquals(TbwfText.Source.NONE, TbwfText.source(false, false))
        assertEquals("°", TbwfText.signText(4))
        assertEquals("℃", TbwfText.signText(1))
    }

    @Test
    fun inlineSignFit() {
        // Boy 10 birim küçüldükçe kutu orantılı küçülür; hücre 20x20.
        val measure = { z: Float -> GlyphBox(0, 0, (z * 2).toInt(), (z * 2).toInt()) }
        val z = TbwfText.fitSignSize(40f, 20, 20, measure)
        assertTrue(measure(z).width <= 20 && measure(z).height <= 20)
        assertTrue(z > 8f)
        // Zaten sığıyorsa değişmez.
        assertEquals(8f, TbwfText.fitSignSize(8f, 20, 20, measure))
        // Hiç sığmayan: 40 adımda durur.
        val never = TbwfText.fitSignSize(100f, 0, 0) { GlyphBox(0, 0, 5, 5) }
        assertTrue(never < 100f)
    }

    @Test
    fun tbwfRecognition() {
        val zip = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4) + "xxTiBoWaFe.jsonyy".toByteArray()
        assertTrue(TbwfFormat.isTbwf(zip))
        assertFalse(TbwfFormat.isTbwf(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4) + "other.txt".toByteArray()))
        assertFalse(TbwfFormat.isTbwf("TiBoWaFe.json".toByteArray()))
        assertFalse(TbwfFormat.isTbwf(ByteArray(2)))
    }

    // ---------- Kart yazıları ----------

    @Test
    fun cardStateText() {
        assertEquals("Saatte", FaceCardState.label(true, null, false, "Saatte"))
        assertEquals("Etkin", FaceCardState.label(true, null, false, "Etkin"))
        assertEquals("", FaceCardState.label(false, null, false, "Saatte"))
        assertEquals("Yükleniyor %37", FaceCardState.label(false, 37, false, "Saatte"))
        assertEquals("Yükleniyor %100", FaceCardState.label(true, 140, false, "Saatte"))
        assertEquals("Yükleniyor %0", FaceCardState.label(false, -5, false, "Saatte"))
        assertEquals("Derlenemedi", FaceCardState.label(false, null, true, "Saatte"))
        assertEquals("Derlenemedi", FaceCardState.label(true, 10, true, "Saatte"))
    }

    // ---------- Kadran klasörü ----------

    @Test
    fun folderCandidates() {
        assertEquals(FaceFolder.Kind.TBWF, FaceFolder.candidateKind("VRL-1538.tbwf"))
        assertEquals(FaceFolder.Kind.TBWF, FaceFolder.candidateKind("VRL-1538.TBWF.ZIP"))
        assertEquals(FaceFolder.Kind.TBWF, FaceFolder.candidateKind("x.zip"))
        assertEquals(FaceFolder.Kind.BIN, FaceFolder.candidateKind("face.bin"))
        assertNull(FaceFolder.candidateKind("notlar.txt"))
        assertNull(FaceFolder.candidateKind("resim.png"))
    }

    @Test
    fun folderDedupeAndSummary() {
        val known = mutableSetOf(FaceFolder.sha256("a".toByteArray()))
        val t = FaceFolder.Tally()
        for (data in listOf("a", "b", "b", "c")) {
            if (FaceFolder.isNew(FaceFolder.sha256(data.toByteArray()), known)) t.added++ else t.skipped++
        }
        t.failed = 1
        assertEquals("4 kadran · 2 yeni · 1 tanınmadı/hatalı", t.summary())
        assertEquals("15 kadran", FaceFolder.Tally(added = 0, skipped = 15, failed = 0).summary())
        assertEquals("3 kadran · 3 yeni", FaceFolder.Tally(added = 3).summary())
        assertEquals("0 kadran · 1 tanınmadı/hatalı", FaceFolder.Tally(failed = 1).summary())
        assertEquals(64, FaceFolder.sha256(ByteArray(0)).length)
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", FaceFolder.sha256(ByteArray(0)))
    }

    // ---------- Yedekte kadran klasörü ----------

    @Test
    fun exportNames() {
        assertEquals("Kadran", FaceExport.safeName("   "))
        assertEquals("a_b_c", FaceExport.safeName("a/b:c"))
        assertEquals(40, FaceExport.safeName("x".repeat(80)).length)
        val a = FaceExport.Item("Casio / 1", "tbwf.zip", "one".toByteArray())
        val b = FaceExport.Item("Casio / 1", "tbwf.zip", "two".toByteArray())
        assertTrue(FaceExport.fileName(a).endsWith(".tbwf.zip"))
        assertTrue(FaceExport.fileName(a).startsWith("Casio _ 1-"))
        assertTrue(FaceExport.fileName(a) != FaceExport.fileName(b))
        assertEquals(FaceExport.fileName(a), FaceExport.fileName(FaceExport.Item("Casio / 1", "tbwf.zip", "one".toByteArray())))
    }

    @Test
    fun exportPlanNeverOverwrites() {
        val a = FaceExport.Item("A", "tbwf.zip", "aaa".toByteArray())
        val b = FaceExport.Item("B", "bin", "bbbb".toByteArray())
        val c = FaceExport.Item("C", "bin", "cc".toByteArray())
        val dupOfB = FaceExport.Item("B kopya", "bin", "bbbb".toByteArray())
        // Boş klasör: hepsi yazılır, aynı içerik bir kez.
        val p0 = FaceExport.plan(listOf(a, b, c, dupOfB), emptyList())
        assertEquals(listOf("A", "B", "C"), p0.write.map { it.name })
        assertEquals(1, p0.skipped)
        // Aynı ada sahip dosya var: atlanır.
        val p1 = FaceExport.plan(listOf(a), listOf(FaceExport.Existing(FaceExport.fileName(a), 3) { null }))
        assertTrue(p1.write.isEmpty()); assertEquals(1, p1.skipped)
        // Başka adla ama aynı içerik (kullanıcının özgün dosyası): atlanır.
        val orig = FaceExport.Existing("VRL-1538.tbwf.zip", 3) { FaceFolder.sha256("aaa".toByteArray()) }
        val p2 = FaceExport.plan(listOf(a, b), listOf(orig))
        assertEquals(listOf("B"), p2.write.map { it.name })
        // Boyutu tutmayan dosyanın özeti hiç alınmaz.
        var hashed = 0
        val other = FaceExport.Existing("x.bin", 999) { hashed++; "z" }
        FaceExport.plan(listOf(a), listOf(other))
        assertEquals(0, hashed)
        // Aynı boyut, farklı içerik: yazılır (üzerine yazılmaz, yeni ad).
        val same = FaceExport.Existing("y.bin", 3) { FaceFolder.sha256("zzz".toByteArray()) }
        assertEquals(1, FaceExport.plan(listOf(a), listOf(same)).write.size)
    }

    // ---------- Yedek ilkesi ----------

    @Test
    fun folderUriStaysOutOfBackup() {
        val all = mapOf(
            "faceFolderUri" to com.che.ls05.protocol.backup.PrefValue.Str("content://tree/x"),
            "faceFolderSummary" to com.che.ls05.protocol.backup.PrefValue.Str("1 eklendi, 0 atlandı, 0 hata"),
            "backupFacesSeparate" to com.che.ls05.protocol.backup.PrefValue.Bool(true),
        )
        val kept = com.che.ls05.protocol.backup.BackupPolicy.filterMain(all, false)
        assertEquals(setOf("backupFacesSeparate"), kept.keys)
        // Geri yüklemede mevcut klasör korunur, yedekteki (varsa) alınmaz.
        val merged = com.che.ls05.protocol.backup.BackupPolicy.mergeMain(all, emptyMap(), false)
        assertTrue("faceFolderUri" in merged.keys)
        assertTrue(com.che.ls05.protocol.backup.BackupPolicy.isAllowedFile("faces/123.err"))
        assertFalse(com.che.ls05.protocol.backup.BackupPolicy.isAllowedFile("faces/123.exe"))
    }
}
