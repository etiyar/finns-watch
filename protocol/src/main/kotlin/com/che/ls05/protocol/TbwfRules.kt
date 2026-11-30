package com.che.ls05.protocol

import java.security.MessageDigest

/*
 * .tbwf derleyicisinin ve kadran klasörünün saf kuralları (uygulama ile JVM çalıştırıcısı ortak kullanır).
 */

/** resourceCharacter klasöründeki karakter resimleri. */
object TbwfChars {

    /** Karakterin dosya adı adayları (uzantısız), öncelik sırasıyla. Tanınmayan karakter için boş. */
    fun candidates(c: Char): List<String> = when (c) {
        in '0'..'9' -> listOf("_$c")
        ',' -> listOf("_comma")
        '.' -> listOf("_dot", "_period")
        ':' -> listOf("_colon")
        '-' -> listOf("_hyphen", "_minus", "_dash")
        '/' -> listOf("_slash")
        '%' -> listOf("_percent")
        '°' -> listOf("_degree")
        '℃' -> listOf("_celsius")
        '℉' -> listOf("_fahrenheit")
        else -> emptyList()
    }

    /**
     * Zip içindeki ilk var olan resmin yolu ([dir] "…/" ile biter). Önce tam eşleşme, sonra büyük/küçük harf
     * gözetmeden. [names]: zip girdi adları (baştaki "/" olmadan).
     */
    fun find(names: Collection<String>, dir: String, c: Char): String? {
        for (n in candidates(c)) {
            val exact = "$dir$n.png"
            if (exact in names) return exact
            names.firstOrNull { it.equals(exact, ignoreCase = true) }?.let { return it }
        }
        return null
    }
}

/** Yazı tipi adları: uygulamaya gömülü, sistem ve en yakın karşılık. */
object TbwfFonts {

    /** res/font içindeki gömülü yazı tipleri (Oswald ve Rubik OFL, Fira Sans Condensed OFL). */
    val BUNDLED = setOf(
        "oswald_regular", "oswald_medium",
        "rubik_bold", "rubik_medium", "rubik_light",
        "fira_sans_condensed_regular", "fira_sans_condensed_medium",
    )

    val SYSTEM = setOf(
        "sans-serif", "sans-serif-thin", "sans-serif-light", "sans-serif-medium", "sans-serif-black",
        "sans-serif-condensed", "sans-serif-condensed-light", "sans-serif-condensed-medium",
        "monospace", "casual", "serif", "cursive", "sans-serif-smallcaps", "serif-monospace",
    )

    private val HAYLOU_PREFIX = listOf("oswald_", "rubik_", "fira_sans_condensed_", "big_shoulders_text_")

    /** Hello Haylou'ya gömülü ama uygulamada olmayan aile mi. */
    fun isHaylouEmbedded(family: String): Boolean = HAYLOU_PREFIX.any { family.startsWith(it) } && family !in BUNDLED

    class Similar(val systemFamily: String, val bold: Boolean)

    /** Hello Haylou'ya gömülü bir ailenin en yakın sistem karşılığı. */
    fun similar(family: String): Similar {
        val weight = family.substringAfterLast('_')
        val condensed = !family.startsWith("rubik_")
        val base = when (weight) {
            "thin", "extralight" -> if (condensed) "sans-serif-condensed-light" else "sans-serif-thin"
            "light" -> if (condensed) "sans-serif-condensed-light" else "sans-serif-light"
            "medium", "semibold" -> if (condensed) "sans-serif-condensed-medium" else "sans-serif-medium"
            "black", "extrabold" -> if (condensed) "sans-serif-condensed" else "sans-serif-black"
            else -> if (condensed) "sans-serif-condensed" else "sans-serif"
        }
        val bold = weight == "bold" || weight == "extrabold" || (condensed && weight == "black")
        return Similar(base, bold)
    }
}

/** Rakam, ayırıcı ve işaret metninin kaynağı. */
object TbwfText {
    enum class Source { FONT, IMAGES, NONE }

    /** Yazı tipi varsa onunla; yoksa karakter resimleriyle; ikisi de yoksa çizilmez. */
    fun source(hasFont: Boolean, hasCharacterFolder: Boolean): Source = when {
        hasFont -> Source.FONT
        hasCharacterFolder -> Source.IMAGES
        else -> Source.NONE
    }

    /** Resimli işaret metni: ° ve ℃ karakter adlarıyla (resim klasöründe "°C" harfleri yoktur). */
    fun signText(properties: Int): String = TbwfSpec.unitSign(properties, character = true)

    /**
     * Satır içi işaret (yüzde, derece) hücreye sığana dek yazı boyunu %10 küçültür. Sığmazsa 40 adımda durur.
     * [measure]: yazı boyu → işaretin çizim kutusu. Dönen: kullanılacak boy.
     */
    fun fitSignSize(startSize: Float, cellWidth: Int, cellHeight: Int, measure: (Float) -> GlyphBox): Float {
        var size = startSize
        var g = measure(size)
        var guard = 0
        while ((g.width > cellWidth || g.height > cellHeight) && guard++ < 40) {
            size *= 0.9f
            g = measure(size)
        }
        return size
    }
}

/** .tbwf (zip) tanıma. */
object TbwfFormat {
    private const val JSON = "TiBoWaFe.json"

    /** "PK" ile başlayan ve TiBoWaFe.json girdisi olan zip (ad, zip dizininde düz metin durur). */
    fun isTbwf(b: ByteArray): Boolean {
        if (b.size < 4 || b[0] != 'P'.code.toByte() || b[1] != 'K'.code.toByte()) return false
        val key = JSON.toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..b.size - key.size) {
            for (j in key.indices) if (b[i + j] != key[j]) continue@outer
            return true
        }
        return false
    }
}

/** Galeri kartındaki durum yazısı: yalnızca durum varsa. */
object FaceCardState {
    /**
     * Öncelik: derlenemedi, yükleniyor, etkin. Hiçbiri yoksa boş (kart altında yazı yok).
     * [uploadPercent] yalnızca bu kartın yüklemesi sürerken (0..100), değilse null.
     */
    fun label(active: Boolean, uploadPercent: Int?, failed: Boolean, activeText: String): String = when {
        failed -> "Derlenemedi"
        uploadPercent != null -> "Yükleniyor %${uploadPercent.coerceIn(0, 100)}"
        active -> activeText
        else -> ""
    }
}

/** Kadran klasörü: dosya adı süzgeci, özet, sonuç satırı. */
object FaceFolder {

    enum class Kind { TBWF, BIN }

    /** Taranacak aday mı: .tbwf, .zip (ör. .tbwf.zip) ya da .bin. Tanı içerikle yapılır. */
    fun candidateKind(fileName: String): Kind? {
        val n = fileName.lowercase()
        return when {
            n.endsWith(".tbwf") || n.endsWith(".zip") -> Kind.TBWF
            n.endsWith(".bin") -> Kind.BIN
            else -> null
        }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** .bin dosyasının türü: Band 8 kadranı, LS05 ham kadranı ya da hiçbiri. */
    enum class BinKind { BAND8, LS05, UNKNOWN }

    /**
     * .bin içeriğini sınıflar. Önce Band 8 ("5A A5" imzası), değilse LS05 doğrulaması (boy, CRC, öğe tablosu).
     * İkisi de tutmazsa UNKNOWN: çağıran sessizce atlamaz, hata olarak sayar.
     */
    fun classifyBin(bytes: ByteArray): BinKind = when {
        com.che.ls05.protocol.band8.B8FaceFile.parse(bytes) is com.che.ls05.protocol.band8.B8FaceFile.Result.Ok -> BinKind.BAND8
        FaceFile.parse(bytes).isSuccess -> BinKind.LS05
        else -> BinKind.UNKNOWN
    }

    /** Tek taramanın sayıları. */
    class Tally(var added: Int = 0, var skipped: Int = 0, var failed: Int = 0) {
        /** Klasörde tanınan dosya sayısı (eklenen + zaten galeride olan). */
        val recognised: Int get() = added + skipped

        /** Özet: "15 kadran", yeni ya da tanınmayan varsa "15 kadran · 2 yeni · 1 tanınmadı/hatalı". */
        fun summary(): String = buildString {
            append(recognised).append(" kadran")
            if (added > 0) append(" · ").append(added).append(" yeni")
            if (failed > 0) append(" · ").append(failed).append(" tanınmadı/hatalı")
        }
    }

    /**
     * Ham LS05 kadranının içerik özeti: ilk 8 bayt (kimlik ve boy ya da "HSWT" imzası) hariç SHA-256.
     * Aynı tasarım farklı başlıkla (ör. kimliği yenilenmiş HSWT dosyası) gelse de aynı özeti verir.
     */
    fun faceHash(bytes: ByteArray): String = sha256(bytes.copyOfRange(minOf(8, bytes.size), bytes.size))

    /** Bir dosyanın özeti galeride zaten varsa atlanır; yoksa eklenecek (ve özet bilinenlere katılır). */
    fun isNew(hash: String, known: MutableSet<String>): Boolean = known.add(hash)
}

/** Yedekte kadran kaynaklarının ayrı klasöre yazılması. */
object FaceExport {

    const val FOLDER = "FinnsWatch_Kadranlar"

    class Item(val name: String, val ext: String, val bytes: ByteArray)

    /** Dosya sistemi için güvenli ad: harf, rakam, boşluk, - _ ; en çok 40 karakter. */
    fun safeName(name: String): String {
        val s = name.map { if (it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_') it else '_' }
            .joinToString("").trim().take(40).trim()
        return s.ifEmpty { "Kadran" }
    }

    /** Ad içeriğin özetinden türer: aynı içerik aynı ad, farklı içerik farklı ad (hiçbir şeyin üzerine yazılmaz). */
    fun fileName(item: Item): String = "${safeName(item.name)}-${FaceFolder.sha256(item.bytes).take(8)}.${item.ext}"

    class Existing(val name: String, val size: Long, val hash: (() -> String?))

    class Plan(val write: List<Item>, val skipped: Int)

    /**
     * Yazılacaklar ve atlananlar. Aynı ada ya da aynı içeriğe sahip dosya varsa atlanır (boyutu tutan
     * mevcut dosyaların özeti [Existing.hash] ile alınır). Aynı çalıştırmada iki kez aynı içerik yazılmaz.
     */
    fun plan(items: List<Item>, existing: List<Existing>): Plan {
        val names = existing.map { it.name.lowercase() }.toMutableSet()
        val write = ArrayList<Item>()
        var skipped = 0
        val seen = HashSet<String>()
        for (it in items) {
            val h = FaceFolder.sha256(it.bytes)
            val n = fileName(it).lowercase()
            val dupe = !seen.add(h) || n in names ||
                existing.any { e -> e.size == it.bytes.size.toLong() && e.hash() == h }
            if (dupe) { skipped++; continue }
            names += n
            write += it
        }
        return Plan(write, skipped)
    }
}
