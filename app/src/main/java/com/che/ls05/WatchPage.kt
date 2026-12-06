package com.che.ls05

import android.app.AlertDialog
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.che.ls05.protocol.AlarmSetting
import com.che.ls05.protocol.DndSetting
import com.che.ls05.protocol.FaceCardState
import com.che.ls05.protocol.ProfileSetting
import com.che.ls05.protocol.SyncEntry
import com.che.ls05.protocol.SyncPhase
import com.che.ls05.protocol.UteAlarm
import com.che.ls05.protocol.UteProfile
import com.che.ls05.protocol.WatchType

// =====================================================================
// 3. Saat: üstte durum başlığı; Kadranlar / Bildirimler / Ayarlar. Alarmlar, Hatırlatıcılar ve Hava durumu tam ekran sayfadır
// =====================================================================

class WatchPage(act: MainActivity) : Page(act, "Saat") {

    companion object {
        const val FACES = 0
        const val NOTIFY = 1
        const val SETTINGS = 2
        /** Eski bölüm numaraları: artık sekme değil, MainActivity.openWatchSection bunları tam ekran sayfaya yönlendirir. */
        const val ALARMS = 100
        const val REMINDERS = 101
        private const val FACES_SHOWN = 6
        private const val LAST_SEEN_INFO = "Bağlantı beklenmedik koparsa telefonun konumu kaydedilir. Yalnızca son kayıt tutulur."
    }

    private class SettingViews(
        val main: TextView,
        val sub: TextView,
        val toggle: Toggle,
        val status: StatusLine,
        val retry: Button,
        val card: View? = null,
    )

    private var section = FACES
    private val chips = ArrayList<TextView>()
    private val sections = ArrayList<LinearLayout>()
    private val addFace: View
    private var initDone = false

    // Üst durum başlığı
    private val headName: TextView = ui.text("", 16f, R.color.text, bold = true)
    private val headDot = View(act)
    private val headStatus: TextView = ui.text("", 13f, R.color.accent_text, bold = true)
    private val headFace: TextView = ui.caption("")
    /** Saat pili için ayrılmış yer; pil gösterilene kadar gizli. */
    private val headBattery: TextView = ui.text("", 14f, R.color.text2, bold = true)
    private val headCard: LinearLayout = ui.card(padDp = 14)

    // Kadran klasörü çubuğu
    private val folderBox: LinearLayout = ui.vertical()
    private val folderName: TextView = ui.text("", 13f, R.color.text, bold = true)
    private val folderLine: TextView = ui.caption("")
    private var folderScanning = false
    private var folderError: String? = null
    private var folderLabel: Pair<String, String>? = null
    /** Üstteki "Klasör seç" düğmesi; klasör seçilince gizlenir (kartta "Değiştir" var). */
    private var folderBtn: View? = null
    private var chipScroll: HorizontalScrollView? = null
    /** Açık kadran paneli varsa yükleme ve galeri değişince kendini günceller. */
    private var sheetUpdate: (() -> Unit)? = null

    // ---------- Kadranlar ----------
    private val facesBox: LinearLayout = ui.vertical()
    private val ls05Faces: LinearLayout = ui.vertical()
    private val faceCount: TextView = ui.text("", 12f, R.color.text2)
    private val faceGrid: LinearLayout = ui.vertical()
    private val faceMore: Button = ui.outlineAccent("") { allFaces = !allFaces; refreshFaces() }
    private val faceStatus: TextView = ui.caption("")
    private val faceThumbs = ArrayList<Pair<String, FaceThumbView>>()
    private var faceStates: Map<String, TextView> = emptyMap()
    private var allFaces = false

    /** Band 8 kadran galerisi, yerleşikler ve navigasyon kadranı. MainActivity dosya seçici sonucunu buraya verir. */
    val bandFaces = Band8FaceCard(act)

    // ---------- Alarmlar ----------
    private val alarmsBox: LinearLayout = ui.vertical()
    private val alarms = ArrayList<SettingViews>()
    private val band8Alarms = Band8AlarmsCard(act)
    private val addAlarm: Button = ui.secondary("Alarm ekle") { addAlarm() }
    private val noAlarm: TextView = ui.caption("Henüz alarm yok. Saatte en çok 3 alarm kurulabilir.")
    private val exactBanner: Banner = ui.banner(
        "Tam zamanlı alarm izni yok. Alarm notu ve hatırlatıcılar gecikebilir.",
        "İzin ver",
    ) { requestExactAlarm() }

    // ---------- Bildirimler ve Hatırlatıcılar ----------
    val notify = NotifySection(act)
    private val reminders = RemindersScreen(act)

    // ---------- Saat ayarları ----------
    private val dnd: SettingViews
    private val dndBlock: LinearLayout = ui.vertical()
    private val bandDndRow: LinearLayout = ui.horizontal()
    private var lastDndNowAt = 0L
    private val band8Idle = Band8IdleCard(act)
    private val settingsCard: LinearLayout = ui.card(padDp = 16, padVDp = 4)
    private val settingsBox: LinearLayout = ui.vertical()
    private val infoName: TextView = ui.text("", 15f, R.color.text2)
    private val infoType: TextView = ui.text("", 15f, R.color.text2)
    private val infoState: TextView = ui.text("", 15f, R.color.text2)
    private val infoSync: TextView = ui.text("", 15f, R.color.text2)
    private val infoCard: LinearLayout = ui.card(padDp = 16, padVDp = 4)

    // Ekran ve profil (LS05)
    private val profileBox = ui.collapsible("Ekran ve profil", "Ekran süresi, bilek, adım hedefi", R.drawable.ic_user, open = false)
    private val screenRow: NavRow = ui.navRow(null, "Ekran açık kalma süresi", null, "") { editScreenTime() }
    private val wristRow: SwitchRow = ui.switchRow("Bileği kaldırınca aç", null, ProfileSetting.DEFAULT.raiseWrist) { on ->
        SettingsStore.setProfileDraft(act, SettingsStore.profileDraft(act).copy(raiseWrist = on))
    }
    private val goalRow: NavRow = ui.navRow(null, "Adım hedefi", null, "") { editGoal() }
    private val profileRow: NavRow = ui.navRow(null, "Profil", "", "Düzenle") { editProfile() }
    private val profileStatus: StatusLine = ui.statusLine()
    private val profileSend: Button = ui.tonal("Saate gönder") { sendProfileFirstTime() }
    private val profileRetry: Button = ui.tonal("Yeniden gönder") { SettingsStore.retry(act, ProfileSetting.KEY) }

    // Hava durumu: Ayarlar'da anahtar ve satır; ayrıntılar tam ekran sayfada.
    private val weatherScreen: LinearLayout = ui.vertical()
    private val weatherSwitch: SwitchRow = ui.switchRow(
        "Havayı saate gönder",
        "Open-Meteo'dan saatte bir alınır. Yalnızca açıkken internete çıkılır.",
        Prefs.weatherEnabled(act),
    ) { on ->
        Prefs.setWeatherEnabled(act, on)
        if (on && Prefs.weatherLat(act) == null) pickCity() else if (on) WeatherSync.refresh(act, force = true)
        RainAlerts.reschedule(act)
        refreshExtras()
    }
    private val weatherRow: NavRow = ui.navRow(R.drawable.ic_weather, "Hava durumu", "Şehir, güncelleme, yağmur uyarısı", "") { openWeather() }
    private val weatherCard: LinearLayout = ui.card(padDp = 16, padVDp = 4)
    private val cityRow: NavRow = ui.navRow(null, "Şehir", null, "") { pickCity() }
    private val weatherInfo: TextView = ui.caption("")
    private val rain = RainSection(act)

    // Uyarılar ve son görülen yer
    private val alertsBox = ui.collapsible("Uzaklaşma uyarısı ve kumanda", null, R.drawable.ic_alert, open = false)
    private val remote: SwitchRow = ui.switchRow(
        "Saatten kumanda",
        "Saatin müzik, ses ve telefonu bul düğmeleri telefonda uygulanır.",
        Prefs.remoteControl(act),
    ) { Prefs.setRemoteControl(act, it) }
    private val lostAlert: SwitchRow = ui.switchRow(
        "Saat uzaklaşınca uyar",
        "Bağlantı beklenmedik koparsa ve 1 dakika içinde geri gelmezse telefonda uyarı çıkar. Konum tutulmaz.",
        Prefs.lostAlert(act),
    ) { on ->
        Prefs.setLostAlert(act, on)
        if (!on) LinkAlert.disarm(act, "ayar kapatıldı")
        if (on && android.os.Build.VERSION.SDK_INT >= 33 &&
            act.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            act.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        refreshExtras()
    }
    private val lostQuiet: SwitchRow = ui.switchRow("Sessiz saatlerde uyarma", "", Prefs.lostQuiet(act)) {
        Prefs.setLostQuiet(act, it)
    }
    private val lastSeenSwitch: SwitchRow = ui.switchRow(
        "Son görülen yeri kaydet",
        LAST_SEEN_INFO,
        Prefs.lastSeenEnabled(act),
    ) { on -> toggleLastSeen(on) }
    private val lastSeenBox: LinearLayout = ui.vertical()
    private var lastSeenAsked = false
    /** Şehir penceresindeki "Konumumu kullan" için izin beklerken devam edecek iş. */
    private var cityLocPending: (() -> Unit)? = null
    private var lastSeenDenied = false

    init {
        val addBtn = ui.horizontal()
        addBtn.gravity = Gravity.CENTER
        addBtn.minimumHeight = ui.dp(40)
        addBtn.setPadding(ui.dp(14), 0, ui.dp(14), 0)
        addBtn.background = ui.ripple(ui.round(ui.color(R.color.accent_fill), 20), null)
        addBtn.isClickable = true
        addBtn.isFocusable = true
        addBtn.contentDescription = "Dosyadan kadran ekle"
        ui.icon(R.drawable.ic_plus, R.color.on_accent)?.let { addBtn.addView(it, LinearLayout.LayoutParams(ui.dp(18), ui.dp(18))) }
        ui.add(addBtn, ui.text("Dosyadan ekle", 14f, R.color.on_accent, bold = true), width = Ui.WRAP, leftDp = 6)
        addBtn.setOnClickListener { addFaceFromFile() }
        // "Klasör seç": kadranları klasörden toplu ekler (Dosyadan ekle'nin yanında).
        val folderPick = ui.horizontal()
        folderPick.gravity = Gravity.CENTER
        folderPick.minimumHeight = ui.dp(40)
        folderPick.setPadding(ui.dp(14), 0, ui.dp(14), 0)
        folderPick.background = ui.ripple(ui.round(ui.color(R.color.accent_bg), 20), null)
        folderPick.isClickable = true
        folderPick.isFocusable = true
        folderPick.contentDescription = "Kadran klasörü seç"
        ui.add(folderPick, ui.text("Klasör seç", 14f, R.color.accent_text, bold = true), width = Ui.WRAP)
        folderPick.setOnClickListener { pickFaceFolder() }
        folderBtn = folderPick
        folderPick.visibility = if (FaceFolderStore.uri(act) == null) View.VISIBLE else View.GONE
        val addBar = ui.horizontal()
        addBar.gravity = Gravity.CENTER_VERTICAL
        ui.add(addBar, addBtn, width = Ui.WRAP)
        ui.add(addBar, folderPick, width = Ui.WRAP, leftDp = 8)
        addFace = addBar
        ui.add(body, ui.header("Saat", addBar))
        buildHeadCard()
        ui.add(body, headCard, topDp = 12)

        // Bölüm kapsülleri: yatay kaydırılır.
        val chipRow = ui.horizontal()
        listOf("Kadranlar", "Bildirimler", "Ayarlar").forEachIndexed { i, n ->
            val c = ui.chip(n) { select(i) }
            chips += c
            ui.add(chipRow, c, width = Ui.WRAP, leftDp = if (i == 0) 0 else 8)
        }
        val chipScroll = HorizontalScrollView(act)
        this.chipScroll = chipScroll
        chipScroll.isHorizontalScrollBarEnabled = false
        // Sığmayan kapsül yarım kesilmesin: kenarlarda solma ve seçilen kapsül görünür alana kaydırılır.
        chipScroll.isHorizontalFadingEdgeEnabled = true
        chipScroll.setFadingEdgeLength(ui.dp(32))
        chipScroll.overScrollMode = View.OVER_SCROLL_NEVER
        chipScroll.clipToPadding = false
        chipScroll.setPadding(ui.dp(16), 0, ui.dp(16), 0)
        chipScroll.addView(chipRow)
        val lp = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP)
        lp.topMargin = ui.dp(10)
        lp.leftMargin = -ui.dp(16)
        lp.rightMargin = -ui.dp(16)
        body.addView(chipScroll, lp)

        buildFaces()
        buildAlarms()
        sections += facesBox
        sections += notify.view
        sections += settingsBox
        sections.forEach { ui.add(body, it, topDp = 14) }

        // Saat ayarları: her bölümün altında.
        val dndRow = ui.horizontal()
        dndRow.minimumHeight = ui.dp(56)
        ui.icon(R.drawable.ic_moon, R.color.text2)?.let { ui.addLeading(dndRow, it, 24, 16) }
        val dndTexts = ui.vertical()
        ui.add(dndTexts, ui.text("Rahatsız etme", 15f))
        val dndMain = ui.text("", 13f, R.color.text2)
        ui.add(dndTexts, dndMain, topDp = 2)
        ui.add(dndRow, dndTexts, width = 0, weight = 1f)
        val dndToggle = ui.toggle(false) { on -> toggleDnd(on) }
        ui.add(dndRow, dndToggle.sw, width = Ui.WRAP, leftDp = 12)
        dndRow.background = ui.pressable(12)
        dndRow.isClickable = true
        dndRow.setOnClickListener { editDnd() }
        ui.add(dndBlock, dndRow)
        ui.add(dndBlock, ui.caption("Saatin kendi sessiz saatleri: bu aralıkta saatin kendisi sessiz kalır. Bildirimlerin saate hiç gönderilmemesi ayrıdır: Bildirimler > Sessiz saatler."), topDp = 2)
        val dndStatus = ui.statusLine()
        ui.add(dndBlock, dndStatus.view)
        val dndRetry = ui.tonal("Yeniden gönder") { SettingsStore.retry(act, DndSetting.KEY) }
        dndRetry.visibility = View.GONE
        ui.add(dndBlock, dndRetry, topDp = 8, width = Ui.WRAP)
        // Band 8: rahatsız etmeyi hemen aç ya da kapat (2/23). Saat aralığı satırla (17/9) ayarlanır.
        ui.add(bandDndRow, ui.tonal("Şimdi aç") { bandDndNow(true) }, width = 0, weight = 1f)
        ui.add(bandDndRow, ui.secondary("Kapat") { bandDndNow(false) }, width = 0, weight = 1f, leftDp = 8)
        ui.add(dndBlock, bandDndRow, topDp = 8)
        ui.add(dndBlock, ui.space(), height = ui.dp(8))
        dnd = SettingViews(dndMain, ui.caption(""), dndToggle, dndStatus, dndRetry)

        ui.add(settingsCard, dndBlock)
        ui.add(settingsCard, band8Idle.view)
        ui.add(settingsBox, settingsCard)

        ui.add(profileBox.content, screenRow.view)
        ui.add(profileBox.content, ui.divider(), height = ui.dp(1))
        ui.add(profileBox.content, wristRow.view)
        ui.add(profileBox.content, ui.divider(), height = ui.dp(1))
        ui.add(profileBox.content, goalRow.view)
        ui.add(profileBox.content, ui.divider(), height = ui.dp(1))
        ui.add(profileBox.content, profileRow.view)
        ui.add(profileBox.content, profileStatus.view, topDp = 4)
        ui.add(profileBox.content, profileSend, topDp = 10, width = Ui.WRAP)
        profileRetry.visibility = View.GONE
        ui.add(profileBox.content, profileRetry, topDp = 10, width = Ui.WRAP)
        ui.add(settingsBox, profileBox.view, topDp = 12)

        ui.add(weatherCard, weatherSwitch.view)
        ui.add(weatherCard, ui.divider(), height = ui.dp(1))
        ui.add(weatherCard, weatherRow.view)
        ui.add(settingsBox, weatherCard, topDp = 12)
        ui.add(weatherScreen, ui.card(padDp = 16, padVDp = 4).also { ui.add(it, cityRow.view) })
        val wxBottom = ui.horizontal()
        ui.add(wxBottom, weatherInfo, width = 0, weight = 1f)
        ui.add(wxBottom, ui.tonal("Güncelle") {
            if (!Prefs.weatherEnabled(act) || Prefs.weatherLat(act) == null) {
                act.toast("Önce hava durumunu aç ve şehir seç.")
            } else {
                weatherInfo.text = "Alınıyor…"
                WeatherSync.refresh(act, force = true) { err ->
                    if (err != null) act.toast(err)
                    refreshExtras()
                }
                rain.reload(force = true)
            }
        }, width = Ui.WRAP, leftDp = 8)
        ui.add(weatherScreen, wxBottom, topDp = 8)
        ui.add(weatherScreen, rain.view, topDp = 8)

        ui.add(alertsBox.content, lostAlert.view)
        ui.add(alertsBox.content, ui.divider(), height = ui.dp(1))
        ui.add(alertsBox.content, lostQuiet.view)
        ui.add(alertsBox.content, ui.divider(), height = ui.dp(1))
        ui.add(alertsBox.content, lastSeenSwitch.view)
        ui.add(alertsBox.content, lastSeenBox)
        ui.add(alertsBox.content, ui.divider(), height = ui.dp(1))
        ui.add(alertsBox.content, remote.view)
        ui.add(settingsBox, alertsBox.view, topDp = 12)

        // Saat bilgisi
        ui.add(infoCard, ui.row("Saat", trailing = infoName))
        ui.add(infoCard, ui.divider(), height = ui.dp(1))
        ui.add(infoCard, ui.row("Model", trailing = infoType))
        ui.add(infoCard, ui.divider(), height = ui.dp(1))
        ui.add(infoCard, ui.row("Bağlantı", trailing = infoState))
        ui.add(infoCard, ui.divider(), height = ui.dp(1))
        ui.add(infoCard, ui.row("Son eşitleme", trailing = infoSync))
        ui.add(settingsBox, ui.section("Saat bilgisi"), topDp = 20)
        ui.add(settingsBox, infoCard, topDp = 8)

        select(FACES)
        initDone = true
    }

    /** Bölüm seçimi (Ana > Galeriyi aç da kullanır). */
    fun select(i: Int) {
        section = i.coerceIn(0, sections.size - 1)
        chips.forEachIndexed { k, c -> ui.setChip(c, k == section) }
        chips.getOrNull(section)?.let { c -> chipScroll?.post { chipScroll?.smoothScrollTo(maxOf(0, c.left - ui.dp(32)), 0) } }
        val before = sections.indexOfFirst { it.visibility == View.VISIBLE }
        sections.forEachIndexed { k, v -> v.visibility = if (k == section) View.VISIBLE else View.GONE }
        if (initDone && before != section) Motion.fadeIn(sections[section])
        addFace.visibility = if (section == FACES && WatchRegistry.active(act) != null) View.VISIBLE else View.GONE
        when (section) {
            FACES -> { refreshFaces(); if (initDone) autoScan() }
            NOTIFY -> notify.refresh()
            SETTINGS -> refresh()
        }
    }

    // ---------- Tam ekran sayfalar ----------

    /** Alarmlar (her sekmeden açılır). */
    fun openAlarms() {
        refresh()
        act.showScreen("Alarmlar", alarmsBox)
    }

    /** Hatırlatıcılar (her sekmeden açılır). */
    fun openReminders() {
        reminders.render()
        act.showScreen("Hatırlatıcılar", reminders.view)
    }

    /** Hava durumu bölümü: şehir, güncelleme ve yağmur uyarısı. */
    fun openWeather() {
        refreshExtras()
        rain.reload(force = false)
        act.showScreen("Hava durumu", weatherScreen)
    }

    // ---------- Durum başlığı ----------

    private fun buildHeadCard() {
        val row = ui.horizontal()
        row.gravity = Gravity.CENTER_VERTICAL
        val col = ui.vertical()
        headName.maxLines = 1
        headName.ellipsize = android.text.TextUtils.TruncateAt.END
        ui.add(col, headName)
        val st = ui.horizontal()
        st.gravity = Gravity.CENTER_VERTICAL
        st.addView(headDot, LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)))
        ui.add(st, headStatus, width = 0, weight = 1f, leftDp = 6)
        ui.add(col, st, topDp = 4)
        headFace.maxLines = 1
        headFace.ellipsize = android.text.TextUtils.TruncateAt.END
        ui.add(col, headFace, topDp = 2)
        ui.add(row, col, width = 0, weight = 1f)
        headBattery.visibility = View.GONE // pil gösterimi sonraki sürümde
        ui.add(row, headBattery, width = Ui.WRAP, leftDp = 12)
        ui.add(headCard, row)
    }

    private fun refreshHead() {
        val w = WatchRegistry.active(act)
        if (w == null) {
            headName.text = "Saat eklenmedi"
            headStatus.text = "Ayarlar > Saatlerim ile ekle"
            headStatus.setTextColor(ui.color(R.color.text2))
            headDot.background = ui.round(ui.color(R.color.text2), 4)
            headFace.visibility = View.GONE
            return
        }
        headName.text = w.name
        val (text, colorId) = when {
            WatchHub.ready -> "Bağlı" to R.color.accent_text
            WatchHub.status.endsWith("…") -> WatchHub.status to R.color.text2
            else -> "Bağlı değil" to R.color.warning
        }
        headStatus.text = text
        headStatus.setTextColor(ui.color(colorId))
        headDot.background = ui.round(ui.color(if (colorId == R.color.accent_text) R.color.accent else colorId), 4)
        val face = if (w.type == WatchType.BAND8) {
            Band8Faces.faces?.firstOrNull { it.active }?.name?.ifBlank { null }
        } else {
            FaceLibrary.get(act, Prefs.currentFace(act))?.name
        }
        headFace.text = if (face == null) "Kadran bilinmiyor" else "Kadran: $face"
        headFace.visibility = View.VISIBLE
    }

    private fun refreshInfo() {
        val w = WatchRegistry.active(act)
        infoName.text = w?.name ?: "—"
        infoType.text = w?.type?.label ?: "—"
        infoState.text = if (WatchHub.ready) "Bağlı" else "Bağlı değil"
        val last = Prefs.lastSync(act)
        infoSync.text = if (last == 0L) "Henüz eşitlenmedi" else Fmt.ago(last)
    }

    // ---------- Kadranlar ----------

    override fun onShown() {
        if (section == FACES) autoScan()
    }

    // ---------- Kadran klasörü ----------

    private fun buildFolderBar() {
        val card = ui.card(padDp = 14)
        ui.add(card, folderName)
        ui.add(card, folderLine, topDp = 2)
        val row = ui.horizontal()
        ui.add(row, ui.textButton("Yenile") { startScan(force = true) }.also { it.setTextColor(ui.color(R.color.accent_text)) }, width = Ui.WRAP)
        ui.add(row, ui.textButton("Değiştir") { pickFaceFolder() }, width = Ui.WRAP, leftDp = 4)
        // Kaldır sona ve nötr: kırmızı ve öne çıkan değil; yine de onay penceresi sorar.
        ui.add(row, ui.textButton("Kaldır") { removeFaceFolder() }, width = Ui.WRAP, leftDp = 4)
        ui.add(card, row, topDp = 6)
        ui.add(folderBox, card)
        folderBox.setPadding(0, 0, 0, ui.dp(12))
        folderBox.visibility = View.GONE
    }

    private fun refreshFolderBar() {
        val uri = FaceFolderStore.uri(act)
        folderBox.visibility = if (uri == null) View.GONE else View.VISIBLE
        folderBtn?.visibility = if (uri == null) View.VISIBLE else View.GONE
        if (uri == null) return
        val key = uri.toString()
        val label = folderLabel?.takeIf { it.first == key }?.second
            ?: FaceFolderStore.displayName(act, uri).also { folderLabel = key to it }
        folderName.text = "Klasör: $label"
        val at = Prefs.faceFolderAt(act)
        val summary = Prefs.faceFolderSummary(act)
        folderLine.text = when {
            folderScanning -> "Taranıyor…"
            folderError != null -> folderError
            summary.isEmpty() -> "Henüz taranmadı."
            else -> "$summary · ${Fmt.dayMs(at)}"
        }
        folderLine.setTextColor(ui.color(if (folderError != null && !folderScanning) R.color.warning else R.color.text2))
    }

    /** Kadranlar sekmesi açılınca: klasör seçiliyse bir kez taranır (derlenemeyenler yeniden denenmez). */
    private fun autoScan() = startScan(force = false)

    private fun startScan(force: Boolean) {
        if (FaceFolderStore.uri(act) == null) { refreshFolderBar(); return }
        if (FaceFolderStore.busy || folderScanning) return
        folderScanning = true
        folderError = null
        refreshFolderBar()
        FaceFolderStore.scan(act, retryFailed = force) { r ->
            folderScanning = false
            folderError = r.error
            if (act.isFinishing || act.isDestroyed) return@scan
            if (r.tally.added > 0 || r.tally.failed > 0 || force) {
                FaceLibrary.clearPreviews()
                refreshFaces()
            }
            refreshFolderBar()
            if (force) act.toast(r.error ?: r.tally.summary())
        }
    }

    private fun pickFaceFolder() {
        BackupFileActivity.openTree(act) { uri ->
            if (uri == null) return@openTree
            FaceFolderStore.set(act, uri)
            folderLabel = null
            refreshFolderBar()
            startScan(force = false)
        }
    }

    private fun removeFaceFolder() {
        val d = AlertDialog.Builder(act).setTitle("Klasörü kaldır")
            .setMessage("Kadran klasörü bağlantısı kaldırılır. Galerideki kadranlar ve klasördeki dosyalar silinmez.")
            .setPositiveButton("Kaldır") { _, _ ->
                FaceFolderStore.clear(act)
                folderLabel = null
                folderError = null
                refreshFolderBar()
            }
            .setNegativeButton("Vazgeç", null).create()
        act.track(d)
        d.show()
    }

    private fun buildFaces() {
        buildFolderBar()
        ui.add(facesBox, folderBox)
        val head = ui.horizontal()
        ui.add(head, ui.text("Galeri", 13f, R.color.text2, bold = true), width = 0, weight = 1f)
        ui.add(head, faceCount, width = Ui.WRAP)
        ui.add(ls05Faces, head)
        faceStatus.visibility = View.GONE
        ui.add(ls05Faces, faceStatus, topDp = 8)
        ui.add(ls05Faces, faceGrid, topDp = 8)
        ui.add(ls05Faces, faceMore, topDp = 12)
        ui.add(facesBox, ls05Faces)
        ui.add(facesBox, bandFaces.view)
    }

    private fun addFaceFromFile() {
        if (WatchRegistry.active(act)?.type == WatchType.BAND8) bandFaces.pick() else act.pickFace()
    }

    /** Galeriyi yeniden kurar (ekleme, silme, yükleme sonrası). Etkin saate göre LS05 ya da Band 8 galerisi. */
    fun refreshFaces() {
        val band = WatchRegistry.active(act)?.type == WatchType.BAND8
        ls05Faces.visibility = if (band) View.GONE else View.VISIBLE
        bandFaces.view.visibility = if (band) View.VISIBLE else View.GONE
        if (band) {
            bandFaces.refresh()
            return
        }
        faceGrid.removeAllViews()
        faceThumbs.clear()
        val all = FaceLibrary.list(act).reversed() // en yeni önce
        val current = currentFace(all)
        // Saattekiler önce.
        val ordered = all.filter { it.id == current } + all.filter { it.id != current }
        if (all.isEmpty() && FaceLibrary.failed(act).isEmpty()) {
            ui.add(faceGrid, ui.caption("Henüz kadran yok. \"Dosyadan ekle\" ile .bin ya da .tbwf kadran dosyası seç."))
        }
        // Derlenemeyen tasarımlar (klasör taramasından) en sonda "Derlenemedi" kartıyla.
        val failed = FaceLibrary.failed(act)
        // Sayım: etkin LS05 galerisindeki her kayıt (derlenemeyenler dahil). Yedek özeti ise tüm saatlerin derlenmiş
        // kadranlarını sayar ve "(tüm saatler)" diye etiketlenir; Band 8 galerisi kendi başlığında ayrıca sayılır.
        faceCount.text = "${all.size + failed.size} kadran"
        val shown = if (allFaces) ordered else ordered.take(FACES_SHOWN)
        val shownFailed = if (allFaces) failed else failed.take(maxOf(0, FACES_SHOWN - shown.size))
        val tiles = shown.map { e ->
            val th = FaceThumbView(act)
            th.compact = true
            th.set(FaceLibrary.preview(e), e.id == current)
            faceThumbs += e.id to th
            val state = FaceCardState.label(e.id == current, uploadPercent(e.id), false, "Saatte")
            FaceGrid.Tile(e.id, e.name, state, e.id == current, th, ui.dp(84), ui.dp(84)) { openFace(e) }
        } + shownFailed.map { f ->
            val th = FaceThumbView(act)
            th.compact = true
            th.set(null, false)
            FaceGrid.Tile("fail:${f.id}", f.name, FaceCardState.label(false, null, true, "Saatte"), false, th, ui.dp(84), ui.dp(84)) { openFailed(f) }
        }
        faceStates = FaceGrid.build(ui, faceGrid, tiles)
        val total = all.size + failed.size
        faceMore.visibility = if (total > FACES_SHOWN) View.VISIBLE else View.GONE
        faceMore.text = if (allFaces) "Daha az göster" else "Tümünü göster ($total)"
        refreshFaceProgress()
    }

    /** Bu kartın yüklemesi sürüyorsa yüzde, değilse null. */
    private fun uploadPercent(id: String): Int? = if (WatchHub.faceBusy && WatchHub.faceId == id) WatchHub.facePercent else null

    /** Derlenemeyen kayıt: hata notu, yeniden dene, sil. */
    private fun openFailed(f: FaceLibrary.Failed) {
        val d = AlertDialog.Builder(act).setTitle(f.name)
            .setMessage("Bu tasarım kadrana derlenemedi.\n\n${f.message}")
            .setPositiveButton("Yeniden dene") { _, _ ->
                val app = act.applicationContext
                Thread({
                    FaceLibrary.retryFailed(app, f.id)
                    act.runOnUiThread { if (!act.isFinishing && !act.isDestroyed) refreshFaces() }
                }, "kadran-yeniden").start()
            }
            .setNeutralButton("Sil") { _, _ -> FaceLibrary.delete(act, f.id); refreshFaces() }
            .setNegativeButton("Vazgeç", null).create()
        act.track(d)
        d.show()
    }

    /** Yükleme ilerlemesi: ilgili önizlemenin halkası ve durum satırı. */
    fun refreshFaceProgress() {
        val busy = WatchHub.faceBusy
        val id = WatchHub.faceId
        faceThumbs.forEach { (k, v) -> v.setProgress(if (busy && k == id) WatchHub.facePercent else -1) }
        val current = Prefs.currentFace(act)
        faceStates.forEach { (k, v) ->
            if (!k.startsWith("fail:")) FaceGrid.setState(ui, v, FaceCardState.label(k == current, uploadPercent(k), false, "Saatte"), k == current)
        }
        val text = WatchHub.faceText
        faceStatus.text = text
        faceStatus.setTextColor(ui.color(if (WatchHub.facePhase == FaceUpload.Phase.FAILED) R.color.warning else R.color.text2))
        faceStatus.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        sheetUpdate?.invoke()
    }

    // ---------- Alarmlar ----------

    private fun buildAlarms() {
        // Band 8: bandın kendi alarm listesi (LS05 yuvaları yerine).
        ui.add(alarmsBox, band8Alarms.view)
        for (slot in 1..UteAlarm.SLOTS) {
            val key = AlarmSetting.key(slot)
            alarms += alarmCard(
                top = if (slot == 1) 0 else 10,
                onEdit = { AlarmSheet(act, slot, isNew = false).show() },
                onToggle = { on -> toggleAlarm(slot, on) },
                onRetry = { SettingsStore.retry(act, key) },
            )
        }
        noAlarm.setPadding(ui.dp(4), 0, ui.dp(4), 0)
        ui.add(alarmsBox, noAlarm, topDp = 8)
        ui.add(alarmsBox, addAlarm, topDp = 10, width = Ui.WRAP)
        exactBanner.view.visibility = View.GONE
        ui.add(alarmsBox, exactBanner.view, topDp = 10)
    }

    override fun refresh() {
        val caps = WatchManager.caps(act)
        val active = WatchRegistry.active(act)
        val band = active?.type == WatchType.BAND8
        fun show(v: View?, on: Boolean) { v?.visibility = if (on) View.VISIBLE else View.GONE }
        addFace.visibility = if (section == FACES && active != null) View.VISIBLE else View.GONE

        // Alarmlar
        val slots = if (band) 0 else minOf(caps.alarmSlots, UteAlarm.SLOTS)
        show(band8Alarms.view, band)
        if (band) band8Alarms.refresh()
        val visible = SettingsStore.visibleAlarms(act).filter { it <= slots }
        for (slot in 1..UteAlarm.SLOTS) {
            val e = SettingsStore.entry(act, AlarmSetting.key(slot))
            val a = AlarmSetting.decode(e.desired) ?: AlarmSetting.DEFAULT
            val v = alarms[slot - 1]
            v.card?.visibility = if (slot in visible) View.VISIBLE else View.GONE
            v.main.text = Fmt.hm(a.hour, a.minute)
            v.main.setTextColor(ui.color(if (a.enabled) R.color.text else R.color.muted))
            // Ör. "Hafta içi · Sabah ilacı · 20 sn"
            v.sub.text = listOf(UteAlarm.maskLabel(a.mask), Reminders.note(act, slot), UteAlarm.vibesLabel(a.vibes))
                .filter { it.isNotEmpty() }.joinToString(" · ")
            v.toggle.set(a.enabled)
            v.toggle.sw.contentDescription = "Alarm $slot"
            showStatus(v, e)
        }
        noAlarm.visibility = if (visible.isEmpty() && slots > 0) View.VISIBLE else View.GONE
        addAlarm.visibility = if (slots > 0 && visible.size < slots) View.VISIBLE else View.GONE
        exactBanner.view.visibility =
            if (Reminders.anyActive(act) && !Reminders.canExact(act)) View.VISIBLE else View.GONE

        // Saat ayarları
        show(dndBlock, caps.dnd)
        show(bandDndRow, band)
        val e = SettingsStore.entry(act, DndSetting.KEY)
        val d = DndSetting.decode(e.desired) ?: DndSetting.DEFAULT
        dnd.main.text = "${Fmt.hm(d.startHour, d.startMinute)} → ${Fmt.hm(d.endHour, d.endMinute)}"
        dnd.toggle.set(d.enabled)
        dnd.toggle.sw.contentDescription = "Rahatsız etme"
        showStatus(dnd, e)
        // Eşitleme yazısı yalnızca anlamlıysa: kapalıyken "Henüz saate gönderilmedi" ya da eski onay görünmez.
        dnd.status.view.visibility = when (e.phase) {
            SyncPhase.IDLE, SyncPhase.CONFIRMED -> if (d.enabled) View.VISIBLE else View.GONE
            else -> View.VISIBLE
        }
        refreshHead()
        refreshInfo()
        show(band8Idle.view, band)
        if (band) band8Idle.refresh()
        show(profileBox.view, caps.profile && active != null)
        // Yağmur uyarısı saatin hava özelliğine bağlı değildir; kutu her etkin saatte görünür.
        show(weatherCard, active != null)
        show(weatherSwitch.view, caps.weather)
        weatherCard.getChildAt(1)?.visibility = if (caps.weather) View.VISIBLE else View.GONE
        show(remote.view, caps.musicRemote || caps.findPhone)
        show(settingsCard, active != null)
        refreshProfile()
        refreshExtras()

        when (section) {
            FACES -> refreshFaces()
            NOTIFY -> notify.refresh()
        }
    }

    private fun bandDndNow(on: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastDndNowAt < 2_000L) return
        lastDndNowAt = now
        val s = act.readyService() ?: return
        val err = s.bandDndNow(on)
        act.toast(err ?: if (on) "Rahatsız etme açılıyor." else "Rahatsız etme kapatılıyor.")
    }

    private fun faceOnWatch(): String = currentFace(FaceLibrary.list(act))

    /** Hava durumu ve uyarı satırları (eski Ayarlar bölümleri). */
    fun refreshExtras() {
        weatherSwitch.toggle.set(Prefs.weatherEnabled(act))
        cityRow.value.text = Prefs.weatherCityName(act).ifEmpty { "Seçilmedi" }
        weatherRow.value.text = Prefs.weatherCityName(act).ifEmpty { "Şehir seçilmedi" }
        weatherRow.value.visibility = View.VISIBLE
        weatherInfo.text = WeatherSync.summary(act)
        rain.refresh()
        remote.toggle.set(Prefs.remoteControl(act))
        lostAlert.toggle.set(Prefs.lostAlert(act))
        lostQuiet.toggle.set(Prefs.lostQuiet(act))
        ui.enable(lostQuiet.view, Prefs.lostAlert(act))
        lostQuiet.toggle.sw.isEnabled = Prefs.lostAlert(act)
        // Sessiz saatler saatin rahatsız etme penceresidir; ayrı saat seçimi yok (bkz. LinkAlert).
        val dnd = DndSetting.decode(SettingsStore.entry(act, DndSetting.KEY).desired) ?: DndSetting.DEFAULT
        lostQuiet.subtitle.text = if (dnd.enabled) {
            "Saatin rahatsız etme saatleri: ${Fmt.hm(dnd.startHour, dnd.startMinute)}-${Fmt.hm(dnd.endHour, dnd.endMinute)}."
        } else {
            "Saatin rahatsız etme saatleri kullanılır. Rahatsız etme şu an kapalı."
        }
        lostQuiet.subtitle.visibility = View.VISIBLE
        refreshLastSeen()
    }

    /** Alarm kartı: ikon, saat, günler, durum satırı, anahtar. Karta dokununca düzenleme açılır. */
    private fun alarmCard(
        top: Int,
        onEdit: () -> Unit,
        onToggle: (Boolean) -> Unit,
        onRetry: () -> Unit,
    ): SettingViews {
        val card = ui.card(onEdit, padDp = 14)
        val row = ui.horizontal()
        ui.icon(R.drawable.ic_alarm, R.color.text2)?.let {
            val lp = LinearLayout.LayoutParams(ui.dp(24), ui.dp(24))
            lp.rightMargin = ui.dp(14)
            row.addView(it, lp)
        }
        val left = ui.vertical()
        val main = ui.big("", 28f)
        val sub = ui.caption("")
        val status = ui.statusLine()
        ui.add(left, main)
        ui.add(left, sub, topDp = 3)
        ui.add(left, status.view, topDp = 4)
        ui.add(row, left, width = 0, weight = 1f)
        val tg = ui.toggle(false, onToggle)
        ui.add(row, tg.sw, width = Ui.WRAP, leftDp = 12)
        ui.add(card, row)
        val retry = ui.tonal("Yeniden gönder", onRetry)
        retry.visibility = View.GONE
        ui.add(card, retry, topDp = 8, width = Ui.WRAP)
        ui.add(alarmsBox, card, topDp = top)
        return SettingViews(main, sub, tg, status, retry, card)
    }

    /** İlk gizli yuva için boş alarm paneli. */
    private fun addAlarm() {
        val slots = minOf(WatchManager.caps(act).alarmSlots, UteAlarm.SLOTS)
        val slot = (1..slots).firstOrNull { !Prefs.alarmVisible(act, it) } ?: return
        AlarmSheet(act, slot, isNew = true).show()
    }


    private fun alarm(slot: Int): AlarmSetting =
        AlarmSetting.decode(SettingsStore.entry(act, AlarmSetting.key(slot)).desired) ?: AlarmSetting.DEFAULT

    private fun dndSetting(): DndSetting =
        DndSetting.decode(SettingsStore.entry(act, DndSetting.KEY).desired) ?: DndSetting.DEFAULT

    private fun toggleAlarm(slot: Int, on: Boolean) {
        SettingsStore.set(act, AlarmSetting.key(slot), alarm(slot).copy(enabled = on).encode())
    }

    private fun toggleDnd(on: Boolean) {
        SettingsStore.set(act, DndSetting.KEY, dndSetting().copy(enabled = on).encode())
    }
    /** Saatteki kadran: uygulamanın kaydı (en son yüklenen). Galeride yoksa boş. Otomatik sorgu kullanılmaz. */
    private fun currentFace(all: List<FaceLibrary.Entry>): String {
        val id = Prefs.currentFace(act)
        return if (all.any { it.id == id }) id else ""
    }

    /**
     * Kadran paneli (alttan açılır): büyük önizleme, ad, "Saatte" kapsülü, ana düğme ve altta kırmızı "Sil".
     * Ana düğme: "Saate yükle"; yüklenirken içi yüzdeyle dolar; kadran saatteyse onay işaretli "Saatte".
     * Boyut ve öğe sayısı gibi teknik yazı yok.
     */
    private fun openFace(e: FaceLibrary.Entry) {
        val f = FaceLibrary.load(e)
        val sheet = Sheet(act)
        val box = sheet.content
        val width = act.resources.displayMetrics.widthPixels
        val size = (width * 0.6f).toInt().coerceAtMost(ui.dp(280))
        val big = FaceThumbView(act)
        val bigLp = LinearLayout.LayoutParams(size, size)
        bigLp.topMargin = ui.dp(4)
        box.addView(big, bigLp)
        val name = ui.text(e.name, 18f, R.color.text, bold = true)
        name.gravity = Gravity.CENTER
        name.maxLines = 2
        ui.add(box, name, topDp = 14)
        val chip = ui.pill("Saatte", Tone.OK)
        ui.add(box, chip, topDp = 8, width = Ui.WRAP)
        if (f == null) ui.add(box, ui.caption("Dosya okunamadı."), topDp = 8)
        val primary = ProgressButton(ui)
        ui.add(box, primary, topDp = 20, height = ui.dp(52))
        val del = ui.textButton("Sil") { confirmDeleteFace(e, sheet) }
        del.setTextColor(ui.color(R.color.danger))
        ui.add(box, del, topDp = 8, width = Ui.WRAP)

        // Durum her yükleme ve galeri değişiminde yeniden boyanır.
        fun update() {
            val onWatch = faceOnWatch() == e.id
            val uploading = WatchHub.faceBusy && WatchHub.faceId == e.id
            big.set(FaceLibrary.preview(e), onWatch)
            chip.visibility = if (onWatch) View.VISIBLE else View.GONE
            when {
                uploading -> primary.set(ProgressButton.Mode.BUSY, "Yükleniyor %${WatchHub.facePercent}", WatchHub.facePercent)
                onWatch -> primary.set(ProgressButton.Mode.ON_WATCH, "Saatte")
                f != null && WatchHub.ready && !WatchHub.faceBusy -> primary.set(ProgressButton.Mode.READY, "Saate yükle")
                else -> primary.set(ProgressButton.Mode.OFF, "Saate yükle")
            }
        }
        primary.setOnClickListener {
            when {
                f == null -> Unit
                WatchHub.faceBusy -> act.toast("Kadran yükleniyor; bitince tekrar dene.")
                !WatchHub.ready -> act.toast("Saat bağlı değil.")
                else -> confirmUpload(e, f)
            }
            update()
        }
        update()
        sheetUpdate = { update() }
        sheet.onDismiss = { sheetUpdate = null }
        sheet.show()
    }

    /** Silmeden önce sorar; yüklenmekte olan kadran silinmez. */
    private fun confirmDeleteFace(e: FaceLibrary.Entry, sheet: Sheet) {
        if (WatchHub.faceBusy && WatchHub.faceId == e.id) {
            act.toast("Bu kadran şu an yükleniyor.")
            return
        }
        val d = AlertDialog.Builder(act)
            .setMessage("\"${e.name}\" galeriden silinsin mi? Saatteki kadran değişmez.")
            .setPositiveButton("Sil") { _, _ ->
                FaceLibrary.delete(act, e.id)
                sheet.dismiss()
                refreshFaces()
            }
            .setNegativeButton("Vazgeç", null)
            .create()
        act.track(d)
        d.show()
    }

    /** Onay penceresi yok: doğrudan yükler. Pil sınırın altındaysa ya da saat hazır değilse nedeni gösterilir. */
    private fun confirmUpload(e: FaceLibrary.Entry, f: com.che.ls05.protocol.FaceFile) {
        val s = act.readyService() ?: return
        val err = s.startFace(f, e.id)
        if (err != null) {
            AlertDialog.Builder(act).setMessage(err).setPositiveButton("Tamam", null).show()
        }
    }
    private fun refreshProfile() {
        val p = SettingsStore.profileDraft(act)
        screenRow.value.text = "${p.screenSec} sn"
        wristRow.toggle.set(p.raiseWrist)
        goalRow.value.text = Fmt.num(p.stepGoal)
        profileRow.subtitle.text =
            if (p.personalComplete) "Boy, kilo, yaş ve cinsiyet girildi." else "Boy, kilo, yaş ve cinsiyet girilmedi."

        val e = SettingsStore.entry(act, ProfileSetting.KEY)
        val verified = Prefs.profileVerified(act)
        val phase = e.phase
        when {
            !p.personalComplete ->
                ui.setStatus(profileStatus, StatusKind.NO_ACK, "Profil girilmeden saate hiçbir şey gönderilmez.")
            !verified && phase == SyncPhase.SENDING ->
                ui.setStatus(profileStatus, StatusKind.SENDING, "Gönderiliyor…")
            !verified && phase == SyncPhase.NO_ACK ->
                ui.setStatus(profileStatus, StatusKind.NO_ACK, "Onay gelmedi. Saatteki durum bilinmiyor.")
            !verified ->
                ui.setStatus(
                    profileStatus, StatusKind.IDLE,
                    "İlk gönderim elle yapılır: Saate gönder, sonra saatteki ekran süresini kontrol et.",
                )
            e.desired != null && e.desired != p.encode() && phase != SyncPhase.SENDING ->
                ui.setStatus(profileStatus, StatusKind.WAITING, "Bağlanınca gönderilecek")
            else -> {
                val (kind, text) = statusText(e)
                ui.setStatus(profileStatus, kind, text)
            }
        }
        profileSend.visibility = if (p.personalComplete && !verified) View.VISIBLE else View.GONE
        ui.enable(profileSend, WatchHub.ready && phase != SyncPhase.SENDING)
        profileRetry.visibility =
            if (verified && (phase == SyncPhase.NO_ACK || phase == SyncPhase.UNKNOWN)) View.VISIBLE else View.GONE
    }

    /** İlk gönderim kontrollü testtir: yalnızca kullanıcı dokununca ve saat bağlıyken. */
    private fun sendProfileFirstTime() {
        val p = SettingsStore.profileDraft(act)
        if (p.command() == null) {
            act.toast("Önce profili eksiksiz gir.")
            return
        }
        act.readyService() ?: return
        WatchHub.log("Profil ve ekran ayarı elle saate gönderiliyor (ilk kontrollü test).")
        SettingsStore.set(act, ProfileSetting.KEY, p.encode())
    }

    private fun editScreenTime() {
        val cur = SettingsStore.profileDraft(act)
        val options = UteProfile.SCREEN_SECONDS
        val labels = options.map { "$it sn" }.toTypedArray()
        val dialog = AlertDialog.Builder(act)
            .setTitle("Ekran açık kalma süresi")
            .setSingleChoiceItems(labels, options.indexOf(cur.screenSec)) { d, which ->
                SettingsStore.setProfileDraft(act, SettingsStore.profileDraft(act).copy(screenSec = options[which]))
                d.dismiss()
            }
            .setNegativeButton("Vazgeç", null)
            .create()
        act.track(dialog)
        dialog.show()
    }

    private fun editGoal() {
        val cur = SettingsStore.profileDraft(act)
        val box = ui.dialogBox()
        ui.add(box, ui.caption("Sağlık ekranındaki hedef ve saatin hedefi aynıdır."), topDp = 8)
        val input = ui.field("Adım")
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.setText(cur.stepGoal.toString())
        ui.add(box, input, topDp = 16)
        val dialog = AlertDialog.Builder(act)
            .setTitle("Adım hedefi")
            .setView(box)
            .setPositiveButton("Kaydet", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val v = input.text.toString().trim().toIntOrNull()
                val range = UteProfile.GOAL_RANGE
                if (v == null || v !in range) {
                    act.toast("Hedef ${Fmt.num(range.first)} ile ${Fmt.num(range.last)} arasında olmalı.")
                } else {
                    SettingsStore.setProfileDraft(act, SettingsStore.profileDraft(act).copy(stepGoal = v))
                    dialog.dismiss()
                }
            }
        }
        act.track(dialog)
        dialog.show()
    }

    /** Boy, kilo, yaş, cinsiyet. Değerler yalnızca telefonda saklanır, logda gösterilmez. */
    fun editProfile() {
        val cur = SettingsStore.profileDraft(act)
        val box = ui.dialogBox()
        ui.add(box, ui.caption("Yalnızca telefonda saklanır, logda gösterilmez. Saate ekran ayarlarıyla aynı pakette gider."), topDp = 8)

        fun numberField(title: String, value: Int?): android.widget.EditText {
            ui.add(box, ui.cardTitle(title), topDp = 16)
            val f = ui.field(title)
            f.inputType = InputType.TYPE_CLASS_NUMBER
            f.setText(value?.toString() ?: "")
            ui.add(box, f, topDp = 4)
            return f
        }
        val height = numberField("Boy (cm)", cur.heightCm)
        val weight = numberField("Kilo (kg)", cur.weightKg)
        val age = numberField("Yaş", cur.age)

        ui.add(box, ui.cardTitle("Cinsiyet"), topDp = 16)
        val male = ui.check("Erkek", cur.sex == UteProfile.SEX_MALE)
        val female = ui.check("Kadın", cur.sex == UteProfile.SEX_FEMALE)
        male.setOnCheckedChangeListener { _, on -> if (on) female.isChecked = false }
        female.setOnCheckedChangeListener { _, on -> if (on) male.isChecked = false }
        val sexRow = ui.horizontal()
        ui.add(sexRow, male, width = 0, weight = 1f)
        ui.add(sexRow, female, width = 0, weight = 1f)
        ui.add(box, sexRow, topDp = 4)

        val dialog = AlertDialog.Builder(act)
            .setTitle("Profil")
            .setView(ui.scroll(box))
            .setPositiveButton("Kaydet", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val h = height.text.toString().trim().toIntOrNull()
                val w = weight.text.toString().trim().toIntOrNull()
                val a = age.text.toString().trim().toIntOrNull()
                val sex = when {
                    male.isChecked -> UteProfile.SEX_MALE
                    female.isChecked -> UteProfile.SEX_FEMALE
                    else -> null
                }
                val error = when {
                    h == null || h !in UteProfile.HEIGHT_RANGE ->
                        "Boy ${UteProfile.HEIGHT_RANGE.first} ile ${UteProfile.HEIGHT_RANGE.last} cm arasında olmalı."
                    w == null || w !in UteProfile.WEIGHT_RANGE ->
                        "Kilo ${UteProfile.WEIGHT_RANGE.first} ile ${UteProfile.WEIGHT_RANGE.last} kg arasında olmalı."
                    a == null || a !in UteProfile.AGE_RANGE ->
                        "Yaş ${UteProfile.AGE_RANGE.first} ile ${UteProfile.AGE_RANGE.last} arasında olmalı."
                    sex == null -> "Cinsiyet seç."
                    else -> null
                }
                if (error != null) {
                    act.toast(error)
                } else {
                    SettingsStore.setProfileDraft(
                        act,
                        SettingsStore.profileDraft(act).copy(heightCm = h, weightKg = w, age = a, sex = sex),
                    )
                    WatchHub.log("Profil kaydedildi (değerler loga yazılmaz).")
                    dialog.dismiss()
                }
            }
        }
        act.track(dialog)
        dialog.show()
    }

    private fun showStatus(v: SettingViews, e: SyncEntry) {
        val (kind, text) = statusText(e)
        ui.setStatus(v.status, kind, text)
        val phase = e.phase
        v.retry.visibility =
            if (phase == SyncPhase.NO_ACK || phase == SyncPhase.UNKNOWN) View.VISIBLE else View.GONE
    }

    /** Şartname bölüm 4: altı hal. Onayı gelmeyen komut başarısız sayılmaz; kırmızı kullanılmaz. */
    private fun statusText(e: SyncEntry): Pair<StatusKind, String> = when (e.phase) {
        SyncPhase.SENDING -> StatusKind.SENDING to "Gönderiliyor…"
        SyncPhase.CONFIRMED ->
            StatusKind.CONFIRMED to
                (if (e.confirmedAt == 0L) "Saat onayladı" else "Saat onayladı · ${Fmt.dayMs(e.confirmedAt)}")
        SyncPhase.PENDING ->
            if (WatchHub.ready) StatusKind.SENDING to "Gönderiliyor…" else StatusKind.WAITING to "Bağlanınca gönderilecek"
        SyncPhase.NO_ACK -> StatusKind.NO_ACK to "Onay gelmedi. Saatteki durum bilinmiyor."
        SyncPhase.UNKNOWN -> StatusKind.UNKNOWN to "Saat sıfırlanmış olabilir."
        SyncPhase.IDLE -> StatusKind.IDLE to "Henüz saate gönderilmedi"
    }

    /** Android 12 ve sonrasında tam zamanlı alarm izni ekranını açar. */
    private fun requestExactAlarm() {
        if (android.os.Build.VERSION.SDK_INT < 31) return
        act.openSettings(
            android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(android.net.Uri.parse("package:${act.packageName}")),
        )
    }

    private fun editDnd() {
        val cur = dndSetting()
        var sh = cur.startHour
        var sm = cur.startMinute
        var eh = cur.endHour
        var em = cur.endMinute

        val box = ui.dialogBox()
        val startBtn = ui.secondary(Fmt.hm(sh, sm)) {}
        startBtn.setOnClickListener {
            act.pickTime(sh, sm) { h, m ->
                sh = h
                sm = m
                startBtn.text = Fmt.hm(h, m)
            }
        }
        val endBtn = ui.secondary(Fmt.hm(eh, em)) {}
        endBtn.setOnClickListener {
            act.pickTime(eh, em) { h, m ->
                eh = h
                em = m
                endBtn.text = Fmt.hm(h, m)
            }
        }
        ui.add(box, ui.row("Başlangıç", trailing = startBtn), topDp = 8)
        ui.add(box, ui.row("Bitiş", trailing = endBtn))
        val enabledBox = ui.check("Açık", cur.enabled)
        ui.add(box, enabledBox, topDp = 8)

        val dialog = AlertDialog.Builder(act)
            .setTitle("Rahatsız etme")
            .setView(ui.scroll(box))
            .setPositiveButton("Kaydet") { _, _ ->
                SettingsStore.set(act, DndSetting.KEY, DndSetting(enabledBox.isChecked, sh, sm, eh, em).encode())
            }
            .setNegativeButton("Vazgeç", null)
            .create()
        act.track(dialog)
        dialog.show()
    }

    // ---------- Hava durumu ve son görülen yer ----------

    /** Seçilen yeri kaydeder, ayarları ve veriyi yeniler. */
    private fun applyCity(name: String, lat: Double, lon: Double, dialog: AlertDialog) {
        Prefs.setWeatherCity(act, name, lat, lon)
        Prefs.setWeatherEnabled(act, true)
        RainAlerts.reschedule(act)
        dialog.dismiss()
        refreshExtras()
        WeatherSync.refresh(act, force = true) { e ->
            if (e != null) act.toast(e)
            refreshExtras()
        }
    }

    /** "Konumumu kullan": izin gerekirse ister, tek yaklaşık konumdan ilçeyi bulur. */
    private fun useMyLocation(dialog: AlertDialog, status: android.widget.TextView) {
        val go = {
            status.text = "Konum alınıyor…"
            CityLocator.locate(act) { place, err ->
                if (err != null || place == null) status.text = err ?: "Konum alınamadı."
                else applyCity(place.name, place.lat, place.lon, dialog)
            }
        }
        if (LastSeen.hasPermission(act)) { go(); return }
        cityLocPending = go
        val perms = if (android.os.Build.VERSION.SDK_INT >= 31) {
            arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        act.requestPermissions(perms, MainActivity.REQ_LOCATION)
    }

    /** Şehir arama penceresi. */
    private fun pickCity() {
        val box = ui.vertical()
        box.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0)
        val field = ui.field("Şehir ya da ilçe adı, ör. Muratpaşa")
        field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        ui.add(box, field)
        field.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        val list = ui.vertical()
        val status = ui.caption("")
        ui.add(box, status, topDp = 8)
        ui.add(box, list, topDp = 4)
        val dialog = AlertDialog.Builder(act)
            .setTitle("Şehir seç")
            .setView(ui.scroll(box))
            .setPositiveButton("Ara", null)
            .setNeutralButton("Konumumu kullan", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { useMyLocation(dialog, status) }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val q = field.text.toString().trim()
                if (q.length < 2) { status.text = "En az 2 harf yaz."; return@setOnClickListener }
                status.text = "Aranıyor…"
                list.removeAllViews()
                WeatherSync.search(q) { cities, err ->
                    when {
                        err != null -> status.text = err
                        cities.isNullOrEmpty() -> status.text = "Sonuç bulunamadı."
                        else -> {
                            status.text = "Birini seç:"
                            for (city in cities) {
                                val r = ui.navRow(null, city.label, null, null) {
                                    applyCity(city.name, city.lat, city.lon, dialog)
                                }
                                ui.add(list, r.view)
                            }
                        }
                    }
                }
            }
            // Klavyedeki ara tuşu da arar.
            field.setOnEditorActionListener { _, _, _ ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                true
            }
        }
        dialog.setOnDismissListener { cityLocPending = null }
        act.track(dialog)
        dialog.show()
    }

    // ---------- Son görülen yer ----------

    private fun toggleLastSeen(on: Boolean) {
        lastSeenDenied = false
        if (!on) {
            Prefs.setLastSeenEnabled(act, false)
            WatchHub.service?.refreshForegroundType()
            refreshLastSeen()
            return
        }
        if (LastSeen.hasPermission(act)) {
            enableLastSeen()
            return
        }
        // İzin gelene kadar anahtar kapalı kalır. Android 12+ pencerede yaklaşık ya da kesin seçilir.
        lastSeenSwitch.toggle.set(false)
        lastSeenAsked = true
        val perms = if (android.os.Build.VERSION.SDK_INT >= 31) {
            arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        act.requestPermissions(perms, MainActivity.REQ_LOCATION)
    }

    private fun enableLastSeen() {
        Prefs.setLastSeenEnabled(act, true)
        val s = WatchHub.service
        if (s != null) {
            act.toast(if (s.refreshForegroundType()) "Servis konum için güncellendi." else "Servis konuma erişemedi; logu kontrol et.")
        }
        refreshLastSeen()
    }

    /** Konum izni penceresi kapandı. */
    fun onLocationPermission(granted: Boolean) {
        cityLocPending?.let {
            cityLocPending = null
            if (granted) it() else act.toast("Konum izni verilmedi.")
            return
        }
        if (!lastSeenAsked) return
        lastSeenAsked = false
        if (granted) {
            enableLastSeen()
        } else {
            lastSeenDenied = true
            refreshLastSeen()
        }
    }

    private fun refreshLastSeen() {
        // İzin sonradan geri alındıysa ayar kapanır, kayıt silinir.
        if (Prefs.lastSeenEnabled(act) && !LastSeen.hasPermission(act)) Prefs.setLastSeenEnabled(act, false)
        val on = Prefs.lastSeenEnabled(act)
        lastSeenSwitch.toggle.set(on)
        ui.enable(lastSeenSwitch.view, true)
        if (lastSeenDenied && !on) {
            lastSeenSwitch.subtitle.text = "Konum izni verilmedi; kayıt kapalı. İzni uygulama ayarlarından da verebilirsin."
            lastSeenSwitch.subtitle.setTextColor(ui.color(R.color.warning))
        } else {
            lastSeenSwitch.subtitle.text = LAST_SEEN_INFO
            lastSeenSwitch.subtitle.setTextColor(ui.color(R.color.text2))
        }
        lastSeenBox.removeAllViews()
        if (!on) return
        val f = Prefs.lastSeen(act)
        if (f == null) {
            ui.add(lastSeenBox, ui.row("Henüz kayıt yok", "Bağlantı beklenmedik koparsa kaydedilir."))
            return
        }
        val del = ui.textButton("Sil") {
            Prefs.setLastSeen(act, null)
            refreshLastSeen()
        }
        ui.add(lastSeenBox, ui.row(LastSeen.label(f), "${Fmt.dayMs(f.at)} · Haritada açmak için dokun", trailing = del) {
            if (!LastSeen.openMap(act, f)) act.toast("Harita uygulaması bulunamadı.")
        })
    }
}
