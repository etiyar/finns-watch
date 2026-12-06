# Finn's Watch | DURUM (önce bunu oku)

Her sürümde güncellenir. Son güncelleme: 0.18.0-alpha1.

## Sürüm ve dal
- Geliştirme dalı: `dev/v0.18` (0.17.0-alpha9 üstüne). Güncel sürüm: **0.18.0-alpha1** (derlendi, cihazda doğrulanmadı). #49, #50 ve alpha9 (#51) bu dalın içinde; birleştirme kullanıcının kararı.
- 0.18.0 planı iki aşama: birinci aşama (alpha1) hava verisi, kadran düzeltmeleri, hava ekranı, ana ekran kartları, Saat sekmesi; ikinci aşama hızlı ayar kutuları, saat pili, bağlantı koptu uyarısı, ana ekran bileşeni, odak özellikleri (#52, önce kullanıcıyla tasarım konuşması).
- `main` kararlı sürüm içindir. İşe başlamadan uzak dalın son commit'ini ve açık PR'ları kontrol et.

## Saatler
- **LS05 (Haylou Solar):** aktif kullanımda. Bildirim, alarm, kadran yükleme çalışıyor.
- **Band 8 (Xiaomi Smart Band 8):** sıfırlandı, yeniden eşleştirme bekliyor. Önceki kayıt geçersiz.

## Açık işler
- Band 8 yeniden eşleştirme ve kadran/bildirim denemelerinin tekrarı.
- alpha6, alpha7, alpha8 ve alpha9 özelliklerinin cihazda denenmesi (aşağıda).
- Band 8 bildirim dayanıklılığı: kapalı uygulama filtresi, telefon açılışında bağlantı (`docs/PLAN.md`).
- Band 8 hava, hareketsizlik, kural titreşimi.

## Cihazda doğrulandı
- Kadran klasörü (Klasör seç, otomatik tarama, Yenile) ve yedekte kadranlar: kullanıcı 30 Kas 2026'da cihazda klasör seçmenin çalıştığını ve testlerinin geçtiğini bildirdi.

## Cihazda doğrulanmamış (0.18.0-alpha1)
- Hava ekranı (şerit, eğri, 7 gün, aşağı çekme, açık/koyu tema), ana ekran hava ve alarm kartları.
- Gece kodları ve 20:00 sonrası yarının havası (FW Horizon ile görülebilir).
- İlçe araması ve "Konumumu kullan".
- Saat sekmesinin yeni düzeni: üç sekmenin ekrana sığması, tam ekran sayfalar (geri tuşu, sekme değişimi).
- Kadran yüklemede kod 1 sonrası tek yeniden deneme; 1 MB üstü dosyanın yüklemeden önce reddi.

## Cihazda doğrulanmamış (alpha9)
- Hava özeti "Şu an:" öneki; yağmur durum satırı ("20:01 kontrol: yarın 07–21 yağmur yok (en yüksek %20)").
- "Şimdi dene" yağmur yokken de telefona ve saate bildirir; zamanlı kontrol yağmur yokken ("Yağmur yoksa da bildir" kapalı) sessiz kalır (alpha8 cihaz testinde 20:00 alarmı çalıştı, bildirim yoktu: tasarım gereği).
- "Yağmur tahmini" paneli (Bugün/Yarın blokları, 24 saatlik çubuk şeridi, "Son veri"): açık/koyu temada görünüm, uyarı kapalıyken görünmesi, Güncelle ve ekran açılışında yenileme.

## Cihazda doğrulanmamış (alpha8)
- Yağmur uyarısı (Saat > Hava durumu): akşam saatlerinde (varsayılan 20:00, 21:00) alarmın gerçekten zamanında çalışması, tam zamanlı izin yokken pencere gecikmesi, Doze/uyku altında davranış, telefon yeniden başlatınca ve saat dilimi değişince yeniden kurulum.
- "Şimdi dene", telefon bildirimi ("Yağmur uyarısı" kanalı) ve saate gidiş (LS05 ve Band 8); saat bağlı değilken yalnızca telefon.
- Gün içi "Yağmur yaklaşınca uyar" (saat başı kontrol, aynı blok için tek uyarı).
- Band 8'de Hava durumu kutusunun görünmesi (yalnızca şehir ve yağmur uyarısı).

## Cihazda doğrulanmamış (alpha7)
- Klasör taraması: LS05 ham .bin dosyaları eklenir; tanınmayan .bin ve tasarım olmayan .zip "tanınmadı/hatalı" sayılır. Klasör kartı özeti "N kadran · X yeni · Y tanınmadı/hatalı".
- "HSWTv1.0" imzalı LS05 kadranlarının başlığı galeriye eklenirken düzeltilir ("Dosyadan ekle" ve klasör). Saatte yüklenip çalıştığı denenmedi.
- Kadran detayı alttan açılan panel (Saate yükle düğmesinde yüzde, Saatte, Sil); yükleme sonrası kısa "Kadran saatte" mesajı.
- Galeri cilası (çerçevesiz döşeme, basınca küçülme), klasör kartı ve bölüm kapsülleri düzeni, Saat ayarları ikonları.
- Ayarlar: kısa sürüm satırı ve yapı bilgisi penceresi; Saatlerim kartında kadran önizlemeli resim, kimlik satırı saat ayrıntı panelinde.
- Diyalog düğmeleri büyük harfe çevrilmez ("Sil"), "Sil" kırmızı.
- Yedek özetinde "N kadran (tüm saatler)" etiketi; galeri sayısı yalnızca etkin LS05 galerisini sayar.
- Sayfa, bölüm ve açılır bölüm geçişlerinde kısa hareket (sistemde animasyonlar kapalıysa yok).

## Cihazda doğrulanmamış (alpha6)
- .tbwf resimli ayırıcılar/işaretler, yeni yazı tipleri (oswald_regular, rubik_bold), rakam hücre hizası.
- Kart yazıları.
- alpha3-alpha5 değişiklikleri (navigasyon kadranı, galeri ızgarası, hava şehri, saati bul durdurma, yedek izni) cihazda doğrulanmadı.

## Çalışma kuralları
- Gizlilik: MAC, anahtar, kullanıcı kimliği, bildirim içeriği, konum, sağlık verisi loglanmaz ve commit edilmez.
- Kadran, .bin, .tbwf, APK ve yakalama dosyaları repoya girmez (testler küçük sentetik veri üretir).
- Band 8'e 8/5 asla gönderilmez.
- Doğrulanmamış band komutları yalnızca Gelişmiş denemeleriyle çalışır.
- Gadgetbridge (AGPL) ve Notify kodu kopyalanmaz.
- CI geçmesi cihaz testi yerine geçmez; cihaz sonucunu kullanıcı bildirir.
- Kullanıcıya görünen metinler Türkçe. Kodda ve çalışma sistemlerinde yapay zeka izi bırakılmaz.

## CI notları
- İmza anahtarı `LS05_KEYSTORE_B64` gizli değerinde; sürümler üstüne kurulur.
- `gh` GraphQL kapalı: REST kullan (`gh api repos/etiyar/finns-watch/pulls ...`). Dal oluşturma API ile 403 verir, `git push` kullan.
- Aday yayını: `workflow_dispatch` ile `publish_candidate=true`. Birleştirme ve aday yayını kullanıcıya aittir.
- Yerel test: `cd /home/claude && kt-core/run_all.sh <worktree>` (protocol testleri, /home/claude içinden).

## Ayrıntı için
- [CHANGELOG.md](CHANGELOG.md) sürüm geçmişi
- [docs/TEST_RESULTS.md](docs/TEST_RESULTS.md) cihaz sonuçları
- [docs/V12_BAND8_PLAN.md](docs/V12_BAND8_PLAN.md) Band 8 planı
- [docs/BAND8_PROTOKOL.md](docs/BAND8_PROTOKOL.md) Band 8 protokolü
- [docs/LS05_PROTOKOL.md](docs/LS05_PROTOKOL.md) LS05 protokolü ve kadran biçimi
