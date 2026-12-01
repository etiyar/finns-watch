package com.che.ls05

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import com.che.ls05.protocol.FaceExport
import com.che.ls05.protocol.FaceFolder
import com.che.ls05.protocol.band8.B8FaceFile
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Kadran klasörü: kullanıcının seçtiği klasördeki .tbwf, .tbwf.zip ve Band 8 ve LS05 ham .bin dosyaları galeriye eklenir.
 * Tarama yalnızca Kadranlar sekmesi açılınca ve "Yenile" ile yapılır; arka planda izleme yok.
 * Galeri kendi kopyasını tutar: klasörden silinen dosya galeriden silinmez. Aynı içerik (SHA-256) bir kez eklenir.
 * Klasör adresi cihaza özeldir ve yedeğe girmez. Loga yalnızca sayılar yazılır.
 */
object FaceFolderStore {

    private val main = Handler(Looper.getMainLooper())
    private const val MAX_ENTRIES = 500

    @Volatile
    var busy = false
        private set

    class ScanResult(val tally: FaceFolder.Tally, val error: String?)

    fun uri(c: Context): Uri? = Prefs.faceFolderUri(c)?.let { Uri.parse(it) }

    /** Kalıcı izin hâlâ var mı (okuma). */
    fun hasAccess(c: Context, uri: Uri, write: Boolean = false): Boolean =
        c.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && (!write || it.isWritePermission)
        }

    /** Klasörü kaydeder; eskisinin izni bırakılır (izin sayısı sınırlıdır). */
    fun set(c: Context, uri: Uri) {
        val old = uri(c)
        if (old != null && old != uri) release(c, old)
        Prefs.setFaceFolderUri(c, uri.toString())
    }

    fun clear(c: Context) {
        uri(c)?.let { release(c, it) }
        Prefs.setFaceFolderUri(c, null)
    }

    private fun release(c: Context, uri: Uri) {
        try {
            c.contentResolver.releasePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: Exception) {
        }
    }

    /** Klasörün görünen adı; okunamazsa "Klasör". */
    fun displayName(c: Context, tree: Uri): String = try {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        c.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "Klasör"
    } catch (_: Exception) {
        "Klasör"
    }

    private class Child(val id: String, val name: String, val size: Long, val dir: Boolean)

    private fun children(c: Context, tree: Uri): List<Child> {
        val parent = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = ArrayList<Child>()
        c.contentResolver.query(parent, arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use {
            while (it.moveToNext() && out.size < MAX_ENTRIES) {
                out += Child(it.getString(0), it.getString(1) ?: "", if (it.isNull(2)) -1L else it.getLong(2),
                    it.getString(3) == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        return out
    }

    /** En çok [limit] bayt okur; fazlası varsa null. */
    private fun readLimited(input: InputStream, limit: Int): ByteArray? {
        val buf = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            total += n
            if (total > limit) return null
            buf.write(chunk, 0, n)
        }
        return buf.toByteArray()
    }

    /**
     * Klasörü tarar (arka planda). [retryFailed]: "Yenile"de derlenemeyen kayıtlar yeniden denenir.
     * Sonuç ana iş parçacığında. Aynı anda tek tarama çalışır; çalışırken çağrı yok sayılır.
     */
    fun scan(c: Context, retryFailed: Boolean, done: (ScanResult) -> Unit) {
        val app = c.applicationContext
        val tree = uri(app) ?: return
        if (busy) return
        busy = true
        Thread({
            val tally = FaceFolder.Tally()
            var err: String? = null
            try {
                if (!hasAccess(app, tree)) {
                    err = "Klasöre erişim kalktı. Klasörü yeniden seç."
                } else {
                    if (retryFailed) for (f in FaceLibrary.failed(app)) {
                        if (FaceLibrary.retryFailed(app, f.id).isSuccess) tally.added++ else tally.failed++
                    }
                    scanFiles(app, tree, tally)
                }
            } catch (e: SecurityException) {
                err = "Klasöre erişim kalktı. Klasörü yeniden seç."
            } catch (e: Exception) {
                err = "Klasör okunamadı (${e.javaClass.simpleName})."
            }
            if (err == null) Prefs.setFaceFolderSummary(app, tally.summary(), System.currentTimeMillis())
            WatchHub.log("Kadran klasörü tarandı: ${tally.summary()}${if (err != null) "; hata" else ""}.")
            busy = false
            main.post { done(ScanResult(tally, err)) }
        }, "kadran-klasor").start()
    }

    private fun scanFiles(c: Context, tree: Uri, tally: FaceFolder.Tally) {
        val knownLs = FaceLibrary.tbwfHashes(c)
        val knownB8 = Band8FaceStore.hashes(c)
        val knownFaces = FaceLibrary.faceHashes(c)
        for (ch in children(c, tree).sortedBy { it.name.lowercase() }) {
            if (ch.dir) continue
            val kind = FaceFolder.candidateKind(ch.name) ?: continue
            val limit = maxOf(TbwfCompiler.MAX_TOTAL, B8FaceFile.MAX_SIZE)
            if (ch.size > limit) { tally.failed++; continue }
            val bytes = try {
                val doc = DocumentsContract.buildDocumentUriUsingTree(tree, ch.id)
                c.contentResolver.openInputStream(doc)?.use { readLimited(it, limit) }
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (bytes == null) { tally.failed++; continue }
            val title = ch.name.removeSuffix(".zip").removeSuffix(".ZIP").substringBeforeLast('.').replace('_', ' ')
            val hash = FaceFolder.sha256(bytes)
            if (TbwfCompiler.isTbwf(bytes)) {
                if (bytes.size > TbwfCompiler.MAX_TOTAL) { tally.failed++; continue }
                if (!FaceFolder.isNew(hash, knownLs)) { tally.skipped++; continue }
                val r = FaceLibrary.addTbwf(c, bytes, title)
                if (r.isSuccess) tally.added++
                else {
                    FaceLibrary.storeFailed(c, bytes, title, r.exceptionOrNull()?.message ?: "Derlenemedi.")
                    tally.failed++
                }
            } else if (kind == FaceFolder.Kind.BIN) {
                // .bin iki türdür: Band 8 kadranı ya da LS05 ham kadranı. İkisi de değilse sayılır (sessizce atlanmaz).
                when (FaceFolder.classifyBin(bytes)) {
                    FaceFolder.BinKind.BAND8 -> {
                        val ok = B8FaceFile.parse(bytes) as B8FaceFile.Result.Ok
                        // Aynı kimlikli farklı içerik: galerideki kopya ezilmez.
                        if (!FaceFolder.isNew(hash, knownB8) || Band8FaceStore.has(c, ok.id)) { tally.skipped++; continue }
                        if (Band8FaceStore.save(c, bytes) != null) tally.added++ else tally.failed++
                    }
                    FaceFolder.BinKind.LS05 -> {
                        // Aynı içerik (başlık hariç) galerideyse atlanır; HSWT başlığı saklanırken düzeltilir.
                        if (!FaceFolder.isNew(FaceFolder.faceHash(bytes), knownFaces)) { tally.skipped++; continue }
                        if (FaceLibrary.addBin(c, bytes, title).isSuccess) tally.added++ else tally.failed++
                    }
                    FaceFolder.BinKind.UNKNOWN -> tally.failed++
                }
            } else {
                tally.failed++ // tasarım olmayan .zip
            }
        }
    }

    // ---------- Yedekte kadranlar ----------

    /** Yedeklenecek kaynaklar: LS05 özgün tasarımları (.tbwf.zip) ve Band 8 .bin dosyaları. */
    fun exportItems(c: Context): List<FaceExport.Item> {
        val out = ArrayList<FaceExport.Item>()
        for ((name, zip) in FaceLibrary.tbwfSources(c)) out += FaceExport.Item(name, "tbwf.zip", zip)
        for (e in Band8FaceStore.list(c)) out += FaceExport.Item(e.name, "bin", e.file.readBytes())
        return out
    }

    /**
     * Kaynakları [tree] içindeki "FinnsWatch_Kadranlar" alt klasörüne ayrı dosyalar olarak yazar.
     * Var olan hiçbir dosyanın üzerine yazılmaz; aynı ad ya da aynı içerik varsa atlanır.
     * Arka planda çağrılmalı. Dönen: (yazılan, atlanan).
     */
    fun exportTo(c: Context, tree: Uri, items: List<FaceExport.Item>): Pair<Int, Int> {
        val resolver = c.contentResolver
        val rootDoc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val existingRoot = children(c, tree)
        val sub = existingRoot.firstOrNull { it.dir && it.name == FaceExport.FOLDER }
        val subDoc: Uri = if (sub != null) DocumentsContract.buildDocumentUriUsingTree(tree, sub.id)
        else DocumentsContract.createDocument(resolver, rootDoc, DocumentsContract.Document.MIME_TYPE_DIR, FaceExport.FOLDER)
            ?: throw java.io.IOException("klasör")
        val subTree = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(subDoc))
        val existing = ArrayList<FaceExport.Existing>()
        resolver.query(subTree, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use {
            while (it.moveToNext()) {
                val docId = it.getString(0)
                val size = if (it.isNull(2)) -1L else it.getLong(2)
                existing += FaceExport.Existing(it.getString(1) ?: "", size) {
                    try {
                        resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, docId))?.use { s ->
                            readLimited(s, 16 * 1024 * 1024)?.let { b -> FaceFolder.sha256(b) }
                        }
                    } catch (_: Exception) { null }
                }
            }
        }
        val plan = FaceExport.plan(items, existing)
        var written = 0
        var failed = 0
        for (item in plan.write) {
            val doc = DocumentsContract.createDocument(resolver, subDoc, "application/octet-stream", FaceExport.fileName(item))
            if (doc == null) { failed++; continue }
            try {
                resolver.openOutputStream(doc, "wt")?.use { it.write(item.bytes) } ?: throw java.io.IOException()
                written++
            } catch (e: Exception) {
                failed++
                try { DocumentsContract.deleteDocument(resolver, doc) } catch (_: Exception) { }
            }
        }
        if (failed > 0) throw java.io.IOException("$failed dosya yazılamadı")
        return written to plan.skipped
    }
}
