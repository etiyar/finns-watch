package com.che.ls05

import android.content.Context
import android.content.SharedPreferences
import com.che.ls05.protocol.AppTypeMap
import com.che.ls05.protocol.LastSeenRules
import com.che.ls05.protocol.SeenFix
import com.che.ls05.protocol.UteCommand

/** Telefonda saklanan ayarlar. Kimlik yalnızca burada tutulur; depoya ve loga girmez. */
object Prefs {
    private fun p(c: Context): SharedPreferences = c.getSharedPreferences("ls05", Context.MODE_PRIVATE)

    /**
     * Saate ait anahtar: etkin saatin öneki + ad. Göç edilen LS05'te önek boştur (v0.11 anahtarları).
     * Saate ait olanlar: adres, kimlik, profil onayı, son eşitleme, alarm notu/görünürlüğü/hatırlatma günü,
     * kadran, kopma zamanı, son görülen yer. Diğerleri telefona ait ve ortaktır.
     */
    private fun k(c: Context, name: String): String = WatchRegistry.ns(c) + name

    fun userIdText(c: Context, ns: String = WatchRegistry.ns(c)): String = p(c).getString(ns + "userId", "") ?: ""
    fun setUserIdText(c: Context, value: String) = p(c).edit().putString(k(c, "userId"), value.trim()).apply()
    fun userIdBytes(c: Context): ByteArray? = UteCommand.parseUserId(userIdText(c))

    fun address(c: Context, ns: String = WatchRegistry.ns(c)): String? = p(c).getString(ns + "address", null)
    fun setAddress(c: Context, value: String) = p(c).edit().putString(k(c, "address"), value).apply()

    /** Kullanıcı "Durdur" demediyse servis açılışta ve güncellemeden sonra yeniden başlar. */
    fun serviceEnabled(c: Context): Boolean = p(c).getBoolean("serviceEnabled", false)
    fun setServiceEnabled(c: Context, value: Boolean) = p(c).edit().putBoolean("serviceEnabled", value).apply()

    fun forwardingEnabled(c: Context): Boolean = p(c).getBoolean("forwarding", true)
    fun setForwardingEnabled(c: Context, value: Boolean) = p(c).edit().putBoolean("forwarding", value).apply()

    /** Bildirim kuralları (telefona ait, saatler arasında ortak). Biçim: [com.che.ls05.protocol.NotifyRuleSet.encode]. */
    fun notifyRules(c: Context): com.che.ls05.protocol.NotifyRuleSet =
        com.che.ls05.protocol.NotifyRuleSet.decode(p(c).getString("notifyRules", null))
    fun setNotifyRules(c: Context, value: com.che.ls05.protocol.NotifyRuleSet) =
        p(c).edit().putString("notifyRules", value.encode()).apply()

    /** "Okunana kadar tekrar" durumu: yalnızca bildirim anahtarları ve sayaçlar, metin yok. */
    fun repeatState(c: Context): String? = p(c).getString("repeatState", null)
    fun setRepeatState(c: Context, value: String) = p(c).edit().putString("repeatState", value).apply()

    /** Navigasyon yönergelerini saate ilet (varsayılan kapalı). */
    fun navigation(c: Context): Boolean = p(c).getBoolean("navigation", false)
    fun setNavigation(c: Context, value: Boolean) = p(c).edit().putBoolean("navigation", value).apply()

    /** Telefon pili uyarıları (varsayılan kapalı). */
    fun batteryLow(c: Context): Boolean = p(c).getBoolean("batteryLow", false)
    fun setBatteryLow(c: Context, value: Boolean) = p(c).edit().putBoolean("batteryLow", value).apply()
    fun batteryLowThreshold(c: Context): Int = p(c).getInt("batteryLowAt", 15)
    fun setBatteryLowThreshold(c: Context, value: Int) = p(c).edit().putInt("batteryLowAt", value.coerceIn(5, 50)).apply()
    fun batteryFull(c: Context): Boolean = p(c).getBoolean("batteryFull", false)
    fun setBatteryFull(c: Context, value: Boolean) = p(c).edit().putBoolean("batteryFull", value).apply()

    fun vibrate(c: Context): Boolean = p(c).getBoolean("vibrate", true)
    fun setVibrate(c: Context, value: Boolean) = p(c).edit().putBoolean("vibrate", value).apply()

    /** Varsayılan kapalı; saat eşitleme komutu cihazda doğrulandı, kullanıcı açar. */
    fun autoTime(c: Context): Boolean = p(c).getBoolean("autoTime", false)
    fun setAutoTime(c: Context, value: Boolean) = p(c).edit().putBoolean("autoTime", value).apply()

    fun appEnabled(c: Context, pkg: String): Boolean = p(c).getBoolean("app:$pkg", pkg in AppTypeMap.defaultOn)
    fun setAppEnabled(c: Context, pkg: String, value: Boolean) = p(c).edit().putBoolean("app:$pkg", value).apply()

    fun seenApps(c: Context): Set<String> = p(c).getStringSet("seenApps", emptySet())?.toSet() ?: emptySet()
    fun addSeenApp(c: Context, pkg: String) {
        val current = seenApps(c)
        if (pkg !in current) p(c).edit().putStringSet("seenApps", current + pkg).apply()
    }

    /** Uygulamadan son bildirimin geldiği zaman (ms); 0 = hiç. */
    fun lastNotified(c: Context, pkg: String): Long = p(c).getLong("last:$pkg", 0L)
    fun setLastNotified(c: Context, pkg: String, at: Long) = p(c).edit().putLong("last:$pkg", at).apply()

    // Günlük adım hedefi v0.5'ten beri profilde (SettingsStore.profileDraft). Bugün ekranı ve saat aynı değeri kullanır.

    /** Gelen arama saate iletilsin mi (varsayılan açık). */
    fun incomingCalls(c: Context): Boolean = p(c).getBoolean("incomingCalls", true)
    fun setIncomingCalls(c: Context, value: Boolean) = p(c).edit().putBoolean("incomingCalls", value).apply()

    /** Cevapsız arama saate iletilsin mi (varsayılan açık). */
    fun rejectFromWatch(c: Context): Boolean = p(c).getBoolean("rejectFromWatch", false)
    fun setRejectFromWatch(c: Context, value: Boolean) = p(c).edit().putBoolean("rejectFromWatch", value).apply()

    fun missedCalls(c: Context): Boolean = p(c).getBoolean("missedCalls", true)
    fun setMissedCalls(c: Context, value: Boolean) = p(c).edit().putBoolean("missedCalls", value).apply()

    /** Saatin müzik, ses ve telefonu bul kumandası uygulansın mı (varsayılan açık). */
    fun remoteControl(c: Context): Boolean = p(c).getBoolean("remoteControl", true)
    fun setRemoteControl(c: Context, value: Boolean) = p(c).edit().putBoolean("remoteControl", value).apply()

    /** Profil taslağı (ProfileSetting metni). Kişisel veri: yalnızca bu dosyada, loga girmez. */
    fun profileDraftText(c: Context): String? = p(c).getString("profileDraft", null)
    fun setProfileDraftText(c: Context, value: String) = p(c).edit().putString("profileDraft", value).apply()

    /** Saat profil paketini en az bir kez onayladı mı. O zamana kadar profil yalnızca elle gönderilir. */
    fun profileVerified(c: Context): Boolean = p(c).getBoolean(k(c, "profileVerified"), false)
    fun setProfileVerified(c: Context, value: Boolean) = p(c).edit().putBoolean(k(c, "profileVerified"), value).apply()

    /** Son başarılı adım geçmişi okuması (ms); 0 = hiç. */
    /** Navigasyonu Band 8'de kadran olarak göster (deneysel, varsayılan kapalı). */
    fun band8NavFace(c: Context): Boolean = p(c).getBoolean("band8NavFace", false)
    fun setBand8NavFace(c: Context, value: Boolean) = p(c).edit().putBoolean("band8NavFace", value).apply()

    /** Navigasyon kadranı açıkken tam metin bildirimi de gitsin mi (varsayılan açık); kapalıysa yalnızca kısa manevra adı. */
    fun band8NavText(c: Context): Boolean = p(c).getBoolean("band8NavText", true)
    fun setBand8NavText(c: Context, value: Boolean) = p(c).edit().putBoolean("band8NavText", value).apply()

    /** Çökme koruması navigasyon kadranını kapattı (build 238 dersi). Elle açılınca sıfırlanır. */
    fun band8NavTripped(c: Context): Boolean = p(c).getBoolean("band8NavTripped", false)
    fun setBand8NavTripped(c: Context, value: Boolean) = p(c).edit().putBoolean("band8NavTripped", value).apply()

    /** Navigasyon başlamadan önce etkin olan kadran (bitince geri etkin yapılır). */
    fun band8NavPrevFace(c: Context): String? = p(c).getString("band8NavPrevFace", null)
    fun setBand8NavPrevFace(c: Context, id: String?) = p(c).edit().putString("band8NavPrevFace", id).apply()

    /** Band 8 bildirim simgesi yüklemesi (deneysel, varsayılan kapalı). */
    fun band8Icons(c: Context): Boolean = p(c).getBoolean("band8Icons", false)
    fun setBand8Icons(c: Context, value: Boolean) = p(c).edit().putBoolean("band8Icons", value).apply()

    /** Özel hatırlatıcılar (telefona ait). Biçim: [com.che.ls05.protocol.CustomReminders.encode]. */
    fun customReminders(c: Context): String? = p(c).getString("customReminders", null)
    fun setCustomReminders(c: Context, value: String) = p(c).edit().putString("customReminders", value).apply()
    fun scheduledCustom(c: Context): Set<Int> =
        p(c).getStringSet("scheduledCustom", emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
    fun setScheduledCustom(c: Context, ids: Set<Int>) = p(c).edit().putStringSet("scheduledCustom", ids.map { it.toString() }.toSet()).apply()
    fun customSentAt(c: Context, id: Int): Long = p(c).getLong("customSent:$id", 0L)
    fun setCustomSentAt(c: Context, id: Int, at: Long) = p(c).edit().putLong("customSent:$id", at).apply()

    /** Takvim eşitlemesi (varsayılan kapalı) ve seçili takvim kimlikleri. Etkinlik başlığı saklanmaz. */
    fun calendarEnabled(c: Context): Boolean = p(c).getBoolean("calendarEnabled", false)
    fun setCalendarEnabled(c: Context, value: Boolean) = p(c).edit().putBoolean("calendarEnabled", value).apply()
    fun calendarIds(c: Context): Set<Long> =
        p(c).getStringSet("calendarIds", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
    fun setCalendarIds(c: Context, ids: Set<Long>) = p(c).edit().putStringSet("calendarIds", ids.map { it.toString() }.toSet()).apply()
    /** Kurulu takvim hatırlatmalarının istek kodları (iptal için). */
    fun calendarScheduled(c: Context): Set<Int> =
        p(c).getStringSet("calendarScheduled", emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
    fun setCalendarScheduled(c: Context, codes: Set<Int>) = p(c).edit().putStringSet("calendarScheduled", codes.map { it.toString() }.toSet()).apply()
    /** Gönderilmiş takvim hatırlatmalarının anahtarları (etkinlik kimliği, başlangıç, an); en çok 200. */
    fun calendarSent(c: Context): Set<String> = p(c).getStringSet("calendarSent", emptySet())?.toSet() ?: emptySet()
    fun addCalendarSent(c: Context, key: String) {
        val cur = calendarSent(c).toMutableList()
        cur += key
        p(c).edit().putStringSet("calendarSent", cur.takeLast(200).toSet()).apply()
    }

    fun lastSync(c: Context): Long = p(c).getLong(k(c, "lastSync"), 0L)
    fun setLastSync(c: Context, at: Long) = p(c).edit().putLong(k(c, "lastSync"), at).apply()

    /** Tema seçimi: sistem, koyu ya da açık. */
    const val THEME_SYSTEM = 0
    const val THEME_DARK = 1
    const val THEME_LIGHT = 2
    fun themeMode(c: Context): Int = p(c).getInt("themeMode", THEME_SYSTEM).coerceIn(THEME_SYSTEM, THEME_LIGHT)
    fun setThemeMode(c: Context, value: Int) = p(c).edit().putInt("themeMode", value).apply()

    /** Alarm hatırlatma notu (en çok 40 karakter). Yalnızca telefonda; saate ve loga gitmez. */
    fun alarmNote(c: Context, slot: Int): String = p(c).getString(k(c, "alarmNote$slot"), "") ?: ""
    fun setAlarmNote(c: Context, slot: Int, value: String) = p(c).edit().putString(k(c, "alarmNote$slot"), value).apply()

    /** Bu yuvanın notunun en son gönderildiği yerel gün (ör. 2026-11-14). Aynı gün tekrarını engeller. */
    fun reminderSentDay(c: Context, slot: Int): String = p(c).getString(k(c, "reminderDay$slot"), "") ?: ""
    fun setReminderSentDay(c: Context, slot: Int, day: String) = p(c).edit().putString(k(c, "reminderDay$slot"), day).apply()

    /** Alarm yuvası Saat ekranında görünsün mü (v0.11: kurulan alarmlar görünür, silinen gizlenir). */
    fun alarmVisible(c: Context, slot: Int): Boolean = p(c).getBoolean(k(c, "alarmVisible$slot"), false)
    fun setAlarmVisible(c: Context, slot: Int, value: Boolean) = p(c).edit().putBoolean(k(c, "alarmVisible$slot"), value).apply()

    /** v0.11 yuva göçü yapıldı mı (bir kez: ayarı olan yuvalar görünür yapılır). */
    fun alarmSlotsMigrated(c: Context): Boolean = p(c).getBoolean(k(c, "alarmSlotsV11"), false)
    fun setAlarmSlotsMigrated(c: Context) = p(c).edit().putBoolean(k(c, "alarmSlotsV11"), true).apply()

    /**
     * v0.10.1 alarm deneyinden silinmeden kalmış yuva (0: yok). Okununca kayıt silinir.
     * Deney kaldırıldı; bu yalnızca güncelleme anında yarım kalan denemeyi temizlemek için.
     */
    fun takeLegacyExperimentSlot(c: Context): Int {
        val slot = p(c).getInt(k(c, "alarmExperimentSlot"), 0)
        if (slot != 0) p(c).edit().remove(k(c, "alarmExperimentSlot")).apply()
        return slot
    }

    // Hava durumu: şehir yalnızca telefonda; loga yazılmaz.
    fun weatherEnabled(c: Context): Boolean = p(c).getBoolean("weatherOn", false)
    fun setWeatherEnabled(c: Context, on: Boolean) = p(c).edit().putBoolean("weatherOn", on).apply()
    fun weatherCityName(c: Context): String = p(c).getString("weatherCity", "") ?: ""
    fun weatherLat(c: Context): Double? = p(c).getString("weatherLat", null)?.toDoubleOrNull()
    fun weatherLon(c: Context): Double? = p(c).getString("weatherLon", null)?.toDoubleOrNull()

    // Sleep as Android (yalnızca Band 8). Nabız değerleri saklanmaz.
    fun saaEnabled(c: Context): Boolean = p(c).getBoolean("saaOn", false)
    fun setSaaEnabled(c: Context, on: Boolean) = p(c).edit().putBoolean("saaOn", on).apply()
    fun saaHeartRate(c: Context): Boolean = p(c).getBoolean("saaHr", true)
    fun setSaaHeartRate(c: Context, on: Boolean) = p(c).edit().putBoolean("saaHr", on).apply()
    /** Hareket: bantta gizli antrenman ve ivme akışı (deneysel, varsayılan kapalı). */
    fun saaMovement(c: Context): Boolean = p(c).getBoolean("saaMove", false)
    fun setSaaMovement(c: Context, on: Boolean) = p(c).edit().putBoolean("saaMove", on).apply()
    fun setWeatherCity(c: Context, name: String, lat: Double, lon: Double) = p(c).edit()
        .putString("weatherCity", name).putString("weatherLat", lat.toString()).putString("weatherLon", lon.toString())
        .remove("weatherCache").putLong("weatherAt", 0L).apply()
    fun weatherCache(c: Context): String? = p(c).getString("weatherCache", null)
    fun weatherFetchedAt(c: Context): Long = p(c).getLong("weatherAt", 0L)
    fun setWeatherCache(c: Context, json: String, at: Long) = p(c).edit().putString("weatherCache", json).putLong("weatherAt", at).apply()
    fun setWeatherSentAt(c: Context, at: Long) = p(c).edit().putLong("weatherSentAt", at).apply()

    // Yağmur uyarısı. Ayarlar yedeğe girer; son kontrol, önbellek ve gönderim kaydı girmez (BackupPolicy).
    fun rainOn(c: Context): Boolean = p(c).getBoolean("rainOn", false)
    fun setRainOn(c: Context, on: Boolean) = p(c).edit().putBoolean("rainOn", on).apply()
    fun rainTimes(c: Context): List<Int> = com.che.ls05.protocol.RainPlanner.decodeTimes(p(c).getString("rainTimes", null))
    fun setRainTimes(c: Context, list: List<Int>) =
        p(c).edit().putString("rainTimes", com.che.ls05.protocol.RainPlanner.encodeTimes(list)).apply()
    fun rainStart(c: Context): Int = p(c).getInt("rainStart", com.che.ls05.protocol.RainPlanner.DEFAULT_START)
    fun rainEnd(c: Context): Int = p(c).getInt("rainEnd", com.che.ls05.protocol.RainPlanner.DEFAULT_END)
    fun setRainWindow(c: Context, start: Int, end: Int) = p(c).edit().putInt("rainStart", start).putInt("rainEnd", end).apply()
    fun rainThreshold(c: Context): Int = p(c).getInt("rainThreshold", com.che.ls05.protocol.RainPlanner.DEFAULT_THRESHOLD)
    fun setRainThreshold(c: Context, v: Int) = p(c).edit().putInt("rainThreshold", v).apply()
    fun rainSoonOn(c: Context): Boolean = p(c).getBoolean("rainSoonOn", false)
    fun setRainSoonOn(c: Context, on: Boolean) = p(c).edit().putBoolean("rainSoonOn", on).apply()
    fun rainSoonLead(c: Context): Int = p(c).getInt("rainSoonLead", 1).coerceIn(1, 3)
    fun setRainSoonLead(c: Context, v: Int) = p(c).edit().putInt("rainSoonLead", v).apply()
    fun rainNone(c: Context): Boolean = p(c).getBoolean("rainNone", false)
    fun setRainNone(c: Context, on: Boolean) = p(c).edit().putBoolean("rainNone", on).apply()
    fun rainSettings(c: Context) = com.che.ls05.protocol.RainSettings(
        startHour = rainStart(c), endHour = rainEnd(c), threshold = rainThreshold(c),
        notifyNone = rainNone(c), soonLeadHours = rainSoonLead(c),
    )
    // Geçici durum.
    fun rainCache(c: Context): String? = p(c).getString("rainCache", null)
    fun rainCacheAt(c: Context): Long = p(c).getLong("rainCacheAt", 0L)
    fun setRainCache(c: Context, json: String, at: Long) = p(c).edit().putString("rainCache", json).putLong("rainCacheAt", at).apply()
    fun clearRainCache(c: Context) = p(c).edit().remove("rainCache").remove("rainCacheAt").apply()
    fun rainSoonKey(c: Context): String? = p(c).getString("rainSoonKey", null)
    fun setRainSoonKey(c: Context, key: String) = p(c).edit().putString("rainSoonKey", key).apply()
    fun rainLastAt(c: Context): Long = p(c).getLong("rainLastAt", 0L)
    fun rainLastResult(c: Context): String = p(c).getString("rainLastResult", "") ?: ""
    fun setRainLast(c: Context, at: Long, result: String) = p(c).edit().putLong("rainLastAt", at).putString("rainLastResult", result).apply()

    /** Kadran klasörü (ACTION_OPEN_DOCUMENT_TREE adresi). Cihaza özel; yedeğe girmez (BackupPolicy). */
    fun faceFolderUri(c: Context): String? = p(c).getString("faceFolderUri", null)?.takeIf { it.isNotEmpty() }
    fun setFaceFolderUri(c: Context, uri: String?) {
        val e = p(c).edit()
        if (uri == null) e.remove("faceFolderUri").remove("faceFolderSummary").remove("faceFolderAt") else e.putString("faceFolderUri", uri)
        e.apply()
    }
    fun faceFolderSummary(c: Context): String = p(c).getString("faceFolderSummary", "") ?: ""
    fun faceFolderAt(c: Context): Long = p(c).getLong("faceFolderAt", 0L)
    fun setFaceFolderSummary(c: Context, text: String, at: Long) =
        p(c).edit().putString("faceFolderSummary", text).putLong("faceFolderAt", at).apply()

    /** Yedek alırken kadran kaynakları ayrı klasöre de yazılsın (varsayılan açık). */
    fun backupFacesSeparate(c: Context): Boolean = p(c).getBoolean("backupFacesSeparate", true)
    fun setBackupFacesSeparate(c: Context, value: Boolean) = p(c).edit().putBoolean("backupFacesSeparate", value).apply()

    /** Saate en son başarıyla yüklenen kadranın kimliği (Kadranlarım). */
    fun currentFace(c: Context): String = p(c).getString(k(c, "currentFace"), "") ?: ""
    fun setCurrentFace(c: Context, id: String) = p(c).edit().putString(k(c, "currentFace"), id).apply()

    /** Bildirim metninde ı/İ sadeleştirilsin mi (varsayılan kapalı). Küme: TurkishFold.DEFAULT. */
    fun foldTurkish(c: Context): Boolean = p(c).getBoolean("foldTurkish", false)
    fun setFoldTurkish(c: Context, value: Boolean) = p(c).edit().putBoolean("foldTurkish", value).apply()

    // "Saat uzaklaştı" uyarısı: kopma zamanı ve ayarlar. Konum yalnızca "son görülen yer" açıksa (aşağıda).
    fun lostAlert(c: Context): Boolean = p(c).getBoolean("lostAlert", false)
    fun setLostAlert(c: Context, value: Boolean) = p(c).edit().putBoolean("lostAlert", value).apply()

    /** Saatin rahatsız etme saatlerinde uyarma (varsayılan açık; o ayar kapalıysa etkisi yok). */
    fun lostQuiet(c: Context): Boolean = p(c).getBoolean("lostQuiet", true)
    fun setLostQuiet(c: Context, value: Boolean) = p(c).edit().putBoolean("lostQuiet", value).apply()

    /** "1 saat sustur" bitiş zamanı (ms); 0 = susturulmadı. */
    fun lostSnoozeUntil(c: Context): Long = p(c).getLong("lostSnoozeUntil", 0L)
    fun setLostSnoozeUntil(c: Context, at: Long) = p(c).edit().putLong("lostSnoozeUntil", at).apply()

    /** Bekleyen kopmanın zamanı (ms); 0 = bekleyen yok. */
    fun lostSince(c: Context): Long = p(c).getLong(k(c, "lostSince"), 0L)
    fun setLostSince(c: Context, at: Long) = p(c).edit().putLong(k(c, "lostSince"), at).apply()

    // Son görülen yer: yalnızca son kayıt tutulur, geçmiş yok, loga yazılmaz.
    fun lastSeenEnabled(c: Context): Boolean = p(c).getBoolean("lastSeenOn", false)
    fun setLastSeenEnabled(c: Context, value: Boolean) {
        val e = p(c).edit().putBoolean("lastSeenOn", value)
        // Kapatılınca bütün saatlerin son görülen yeri silinir.
        if (!value) WatchRegistry.allNamespaces(c).forEach { e.remove(it + "lastSeen") }
        e.apply()
    }
    fun lastSeen(c: Context): SeenFix? = LastSeenRules.decode(p(c).getString(k(c, "lastSeen"), null))
    fun setLastSeen(c: Context, f: SeenFix?) =
        if (f == null) p(c).edit().remove(k(c, "lastSeen")).apply() else p(c).edit().putString(k(c, "lastSeen"), LastSeenRules.encode(f)).apply()


    // Alarm ve rahatsız etme ayarları SettingsStore'a taşındı. Eski "alarm1".."alarm3" ve "dnd"
    // metinleri aynı dosyada kalır; SettingsStore ilk açılışta bunları okur.
}
