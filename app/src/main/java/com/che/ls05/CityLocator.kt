package com.che.ls05

import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import java.util.Locale

/**
 * Şehir seçiminde "Konumumu kullan": tek bir yaklaşık konum alınır, [Geocoder] ile ilçe adı bulunur.
 * İzin yoksa [LastSeen.hasPermission] ile çağıran ister. Koordinat ve yer adı loga yazılmaz.
 */
object CityLocator {

    private const val WAIT_MS = 15_000L
    /** Şehir seçimi için son bilinen konum bu kadar eskiyse kullanılmaz. */
    private const val MAX_AGE_MS = 24 * 60 * 60_000L

    class Place(val name: String, val lat: Double, val lon: Double)

    private val main = Handler(Looper.getMainLooper())

    /** Sonuç ana iş parçacığında döner: yer ya da hata nedeni (Türkçe). */
    fun locate(c: Context, done: (Place?, String?) -> Unit) {
        val app = c.applicationContext
        if (!LastSeen.hasPermission(app)) { done(null, "Konum izni yok."); return }
        val lm = app.getSystemService(LocationManager::class.java)
        if (lm == null) { done(null, "Konum hizmeti bulunamadı."); return }
        fix(app, lm) { loc ->
            if (loc == null) { done(null, "Konum alınamadı. Konum açık mı kontrol et."); return@fix }
            Thread({
                val name = nameOf(app, loc.latitude, loc.longitude)
                main.post { done(Place(name ?: "Konumum", loc.latitude, loc.longitude), null) }
            }, "city-locate").start()
        }
    }

    private fun providers(lm: LocationManager): List<String> {
        fun on(p: String) = try { lm.isProviderEnabled(p) } catch (_: Exception) { false }
        val out = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER) && on(LocationManager.FUSED_PROVIDER)) out += LocationManager.FUSED_PROVIDER
        if (on(LocationManager.NETWORK_PROVIDER)) out += LocationManager.NETWORK_PROVIDER
        if (on(LocationManager.GPS_PROVIDER)) out += LocationManager.GPS_PROVIDER
        return out
    }

    private fun lastKnown(lm: LocationManager): Location? {
        val now = System.currentTimeMillis()
        return listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } }
            .filter { now - it.time <= MAX_AGE_MS }
            .maxByOrNull { it.time }
    }

    private fun fix(c: Context, lm: LocationManager, done: (Location?) -> Unit) {
        val provider = providers(lm).firstOrNull()
        if (Build.VERSION.SDK_INT < 30 || provider == null) { done(lastKnown(lm)); return }
        val cancel = CancellationSignal()
        var finished = false
        val timeout = Runnable {
            if (finished) return@Runnable
            finished = true
            cancel.cancel()
            done(lastKnown(lm))
        }
        try {
            lm.getCurrentLocation(provider, cancel, c.mainExecutor) { loc ->
                if (finished) return@getCurrentLocation
                finished = true
                main.removeCallbacks(timeout)
                done(loc ?: lastKnown(lm))
            }
            main.postDelayed(timeout, WAIT_MS)
        } catch (e: Exception) {
            finished = true
            done(lastKnown(lm))
        }
    }

    /** İlçe (subAdminArea), yoksa locality, yoksa il (adminArea). Arka plan iş parçacığında. */
    @Suppress("DEPRECATION")
    private fun nameOf(c: Context, lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        return try {
            val a = Geocoder(c, Locale("tr", "TR")).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return null
            listOf(a.subAdminArea, a.locality, a.adminArea).firstOrNull { !it.isNullOrBlank() }?.trim()
        } catch (e: Exception) {
            WatchHub.log("Konumdan yer adı bulunamadı (${e.javaClass.simpleName}).")
            null
        }
    }
}
