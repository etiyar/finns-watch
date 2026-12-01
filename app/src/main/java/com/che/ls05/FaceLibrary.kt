package com.che.ls05

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import com.che.ls05.protocol.FaceConfig
import com.che.ls05.protocol.FaceFile
import com.che.ls05.protocol.FaceFolder
import java.io.File

/**
 * Kadranlarım: kullanıcının eklediği kadran dosyaları. Uygulamanın özel klasöründe kopya olarak durur;
 * kaynak dosya silinse de kaybolmaz. Yedeklenmez (manifestte yedek kapalı).
 */
object FaceLibrary {

    class Entry(val id: String, val name: String, val file: File) {
        val sizeKb: Int get() = (file.length() / 1024).toInt()
    }

    private const val MAX_NAME = 24
    private val previews = HashMap<String, Bitmap?>()

    private fun dir(c: Context): File = File(c.filesDir, "faces").apply { mkdirs() }

    /** Eklenme sırasına göre (eski → yeni). */
    fun list(c: Context): List<Entry> =
        dir(c).listFiles { f -> f.name.endsWith(".face") }.orEmpty()
            .sortedBy { it.name }
            .map { f ->
                val id = f.name.removeSuffix(".face")
                Entry(id, File(dir(c), "$id.name").takeIf { it.exists() }?.readText()?.trim().orEmpty().ifEmpty { "Kadran" }, f)
            }

    fun get(c: Context, id: String): Entry? = list(c).firstOrNull { it.id == id }

    /** Ekleme sonucu: galeri girdisi ve (tbwf ise) çizilemeyen öğe uyarıları. */
    class Added(val entry: Entry, val warnings: List<String>, val compiled: Boolean)

    /**
     * Doğrular ve kopyalar. .tbwf tasarım dosyası ise önce kadrana derlenir; derlenen dosya <id>.face,
     * özgün dosya <id>.tbwf olarak saklanır. İş arka planda yapılır, sonuç ana iş parçacığında [done]'a gelir.
     */
    fun add(c: Context, bytes: ByteArray, name: String, done: (Result<Added>) -> Unit) {
        val app = c.applicationContext
        val main = Handler(app.mainLooper)
        Thread({
            val r = try {
                if (TbwfCompiler.isTbwf(bytes)) addTbwf(app, bytes, name) else addBin(app, bytes, name)
            } catch (e: Throwable) {
                Result.failure(Exception("Kadran eklenemedi (${e.javaClass.simpleName})."))
            }
            main.post { done(r) }
        }, "kadran-ekle").start()
    }

    private fun cleanName(name: String): String =
        name.replace(Regex("\\s+"), " ").trim().take(MAX_NAME).ifEmpty { "Kadran" }

    /** Derlenemeyen tasarım (klasör taramasından): özgün dosya durur, galeride "Derlenemedi" kartı çıkar. */
    class Failed(val id: String, val name: String, val message: String)

    fun failed(c: Context): List<Failed> =
        dir(c).listFiles { f -> f.name.endsWith(".err") }.orEmpty().sortedBy { it.name }.map { f ->
            val id = f.name.removeSuffix(".err")
            Failed(id, File(dir(c), "$id.name").takeIf { it.exists() }?.readText()?.trim().orEmpty().ifEmpty { "Kadran" },
                f.readText().take(300))
        }

    /** Özgün dosyayı ve hata notunu saklar (aynı içerik ikinci kez saklanmaz). */
    fun storeFailed(c: Context, zip: ByteArray, name: String, message: String) {
        var id = System.currentTimeMillis()
        while (File(dir(c), "$id.face").exists() || File(dir(c), "$id.err").exists()) id++
        File(dir(c), "$id.tbwf").writeBytes(zip)
        File(dir(c), "$id.name").writeText(cleanName(name))
        File(dir(c), "$id.err").writeText(message)
    }

    /** Derlenemeyen kaydı yeniden derler (arka planda çağrılmalı). Başarılıysa "Derlenemedi" kalkar. */
    fun retryFailed(c: Context, id: String): Result<Added> {
        val src = File(dir(c), "$id.tbwf")
        if (!src.exists() || !File(dir(c), "$id.err").exists()) return Result.failure(Exception("Kayıt yok."))
        val name = File(dir(c), "$id.name").takeIf { it.exists() }?.readText().orEmpty()
        val out = try {
            TbwfCompiler(c).compile(src.readBytes(), freeFaceId(c), name).getOrElse {
                File(dir(c), "$id.err").writeText(it.message ?: "Derlenemedi.")
                return Result.failure(it)
            }
        } catch (e: Throwable) {
            return Result.failure(Exception("Kadran derlenemedi (${e.javaClass.simpleName})."))
        }
        File(dir(c), "$id.face").writeBytes(out.bytes)
        File(dir(c), "$id.err").delete()
        return Result.success(Added(Entry(id, cleanName(name), File(dir(c), "$id.face")), out.warnings, true))
    }

    private val hashCache = HashMap<String, Triple<Long, Long, String>>()

    /** Galerideki (derlenmiş ve derlenemeyen) tasarım dosyalarının özetleri; klasör taramasında yinelemeyi önler. */
    fun tbwfHashes(c: Context): MutableSet<String> {
        val out = HashSet<String>()
        for (f in dir(c).listFiles { x -> x.name.endsWith(".tbwf") }.orEmpty()) {
            val cached = hashCache[f.name]
            val h = if (cached != null && cached.first == f.length() && cached.second == f.lastModified()) cached.third
            else FaceFolder.sha256(f.readBytes()).also { hashCache[f.name] = Triple(f.length(), f.lastModified(), it) }
            out += h
        }
        return out
    }

    /** Kaynak klasörü için: derlenen kadranların özgün tasarım dosyaları (ad, içerik). */
    fun tbwfSources(c: Context): List<Pair<String, ByteArray>> = list(c).mapNotNull { e ->
        val t = File(dir(c), "${e.id}.tbwf")
        if (t.exists()) e.name to t.readBytes() else null
    }

    /**
     * Ham LS05 kadranı (.bin): doğrular, aynı içerik varsa var olanı döndürür, yoksa kopyalar.
     * "HSWT" imzalı dosyanın başlığı saklanmadan önce galeri biçimine çevrilir (yeni kadran kimliğiyle).
     * Arka planda çağrılmalı.
     */
    fun addBin(c: Context, bytes: ByteArray, name: String): Result<Added> {
        FaceFile.parse(bytes).exceptionOrNull()?.let { return Result.failure(it) }
        val h = FaceFolder.faceHash(bytes)
        list(c).firstOrNull { faceHashOf(it.file) == h }?.let { return Result.success(Added(it, emptyList(), false)) }
        val stored = if (FaceFile.isHswt(bytes)) FaceFile.normalizeHeader(bytes, freeFaceId(c)) else bytes
        return Result.success(Added(store(c, stored, null, cleanName(name)), emptyList(), false))
    }

    private val faceHashCache = HashMap<String, Triple<Long, Long, String>>()

    private fun faceHashOf(f: File): String {
        val cached = faceHashCache[f.name]
        if (cached != null && cached.first == f.length() && cached.second == f.lastModified()) return cached.third
        return FaceFolder.faceHash(f.readBytes()).also { faceHashCache[f.name] = Triple(f.length(), f.lastModified(), it) }
    }

    /** Galerideki ham ve derlenmiş kadranların (.face) içerik özetleri; klasör taramasında yinelemeyi önler. */
    fun faceHashes(c: Context): MutableSet<String> {
        val out = HashSet<String>()
        for (f in dir(c).listFiles { x -> x.name.endsWith(".face") }.orEmpty()) out += faceHashOf(f)
        return out
    }

    fun addTbwf(c: Context, zip: ByteArray, name: String): Result<Added> {
        list(c).firstOrNull { e ->
            val t = File(dir(c), "${e.id}.tbwf")
            t.exists() && t.length() == zip.size.toLong() && t.readBytes().contentEquals(zip)
        }?.let { return Result.success(Added(it, emptyList(), true)) }
        val out = TbwfCompiler(c).compile(zip, freeFaceId(c), name).getOrElse { return Result.failure(it) }
        return Result.success(Added(store(c, out.bytes, zip, cleanName(out.name)), out.warnings, true))
    }

    private fun store(c: Context, face: ByteArray, tbwf: ByteArray?, name: String): Entry {
        var id = System.currentTimeMillis()
        while (File(dir(c), "$id.face").exists()) id++
        File(dir(c), "$id.face").writeBytes(face)
        if (tbwf != null) File(dir(c), "$id.tbwf").writeBytes(tbwf)
        File(dir(c), "$id.name").writeText(name)
        return Entry(id.toString(), name, File(dir(c), "$id.face"))
    }

    /** Saatin 1a 01 yanıtında bildirdiği kimlik: dosyanın ilk 2 baytı (u16 LE). Okunamazsa null. */
    fun headerId(e: Entry): Int? = try {
        e.file.inputStream().use { s ->
            val b = ByteArray(2)
            if (s.read(b) == 2) FaceConfig.fileId(b) else null
        }
    } catch (_: Exception) {
        null
    }

    /** Galeri kaydı → dosya kimliği (kadran eşleme için). */
    fun headerIds(c: Context): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (e in list(c)) headerId(e)?.let { out[e.id] = it }
        return out
    }

    /** Derlenen kadranlar için galeride kullanılmayan kimlik (0xF000..0xFFFE). */
    private fun freeFaceId(c: Context): Int {
        val used = HashSet<Int>(headerIds(c).values)
        for (id in 0xF000..0xFFFE) if (id !in used) return id
        return 0xF000
    }

    fun delete(c: Context, id: String) {
        File(dir(c), "$id.face").delete()
        File(dir(c), "$id.name").delete()
        File(dir(c), "$id.tbwf").delete()
        File(dir(c), "$id.err").delete()
        previews.remove(id)
        if (Prefs.currentFace(c) == id) Prefs.setCurrentFace(c, "")
    }

    /** Geri yüklemeden sonra önizleme önbelleği boşaltılır. */
    fun clearPreviews() = previews.clear()

    fun load(e: Entry): FaceFile? = FaceFile.parse(e.file.readBytes()).getOrNull()

    /** Dosyadaki önizleme resmi (240x240). Bir kez çözülür, sonra bellekten. */
    fun preview(e: Entry): Bitmap? = previews.getOrPut(e.id) {
        val f = load(e) ?: return@getOrPut null
        val px = f.previewPixels() ?: return@getOrPut null
        Bitmap.createBitmap(px, f.width, f.height, Bitmap.Config.ARGB_8888)
    }
}
