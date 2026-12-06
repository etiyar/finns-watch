# Finn's Watch | Değişiklik günlüğü

Bu dosya kullanıcıya görünen sürüm değişikliklerini kaydeder. Teknik ayrıntılar için Git commit geçmişi, cihaz denemeleri için `docs/TEST_RESULTS.md`, yol haritası için `docs/PLAN.md` kullanılır.

Durum tanımları: **Derlendi** = CI testi ve APK derlemesi başarılı. **Cihazda doğrulandı** = gerçek cihaz denemesi kullanıcı tarafından bildirildi. İkisi aynı şey değildir.

## v0.18.0-alpha1 | Geliştirme (cihazda doğrulanmadı)

Derlendi (CI), cihazda doğrulanmadı. Dal: `dev/v0.18` (0.17.0-alpha9 üstüne). 0.18.0'ın birinci aşaması (A + B); plan proje belgesinde.

- **Yeni hava ekranı** (ana ekrandaki hava kartından ya da Saat > Ayarlar > Hava durumu): ilçe adı (dokununca şehir seçimi), büyük derece, durum, bugünün en yüksek/düşüğü, hissedilen; yağmur özeti cümlesi ("Yağmur 15:00–18:00, en çok %80."). Yana kaydırılan 48 saatlik şerit: simge, derece, sıcaklık eğrisi, yağmur çubukları, gün doğumu/batımı, gün ayracı. 7 günlük liste: yağmur yüzdesi ve haftaya göre ölçekli en düşük-en yüksek çubuğu. Aşağı çekince yenileme, "Son güncelleme".
- **Yağmur uyarısı ayarları** hava ekranında katlanır bölümde. "Akşam uyarı saatleri" yerine "Uyarı saatleri"; saat çipi küçük × ile silinir. Eski "Yağmur tahmini" paneli kaldırıldı (yerini şerit aldı).
- **Tek hava isteği:** saate giden hava ve yağmur uyarısı aynı Open-Meteo yanıtını kullanır; ekranda tek güncelleme saati.
- **Gece kadranları:** güneş batınca saate gece kodları gider (13 açık, 14 bulutlu, 15 yağmurlu). FW Horizon gibi kadranlarda gece sahnesi görünür.
- **Akşam yarının havası:** 20:00'den gece yarısına kadar saatin "bugün" simgesi yarının havasıdır (sıcaklık şimdiki). Saatin kendi hava ekranı da bu saatlerde yarını gösterir.
- **İlçe:** aramada ilçe sonuçları ("Muratpaşa · Antalya"); "Konumumu kullan" ilçeyi konumdan bulur. Konum ve yer adı loga yazılmaz.
- **Ana ekran:** altta hava kartı ve alarm kartı (sıradaki alarm ve kalan süre). "Alarmlar" hızlı düğmesi kalktı; "Hatırlatıcılar" duruyor.
- **Saat sekmesi yeniden düzenlendi:** üstte saat durumu; sekmeler Kadranlar · Bildirimler · Ayarlar. Bildirimler: ana kart (ilet + uygulamalar), Aramalar, Filtreler (kurallar, sessiz saatler), Ek uyarılar, Görünüm, en altta küçük "Test bildirimi gönder". Ayarlar: Rahatsız etme, Ekran ve profil, Havayı saate gönder ve Hava durumu, Uzaklaşma uyarısı ve kumanda, Saat bilgisi. Alarmlar, hatırlatıcılar, hava ve bildirim kuralları tam ekran sayfa olarak açılır.
- Kural metni: "Daha ayrıntılı kural önce uygulanır." Sessiz saatler ve Rahatsız etme birbirine açıklamalı. Telefon pili eşiği görünür çip. "Bildirimden sonra titret" → "Saati ayrıca titret".
- **Kadran yükleme:** sınır 1.048.576 bayt (cihazda 1,02 MB kabul, 1,13 MB red); büyük dosya yüklemeden önce reddedilir. Saatin yükleme yanıtları logda açıklamalı (yapılandırma, blok onayı, yeniden gönderim isteği, kod 1, kod 2). Kod 1 (aktarım hatası) gelirse 3 sn sonra bir kez baştan yeniden denenir; kod 2 (red) denenmez, nedeni yazılır.
- **Araç:** `tools/horizon.py` (FW Horizon) ve `tools/meridian.py` kadran üreticileri.

## v0.17.0-alpha9 | Geliştirme (cihazda doğrulanmadı)

Derlendi (CI), cihazda doğrulanmadı. Yığın: PR #50 (alpha8) üstüne kuruldu.

- Hava durumu özeti "Şu an:" önekiyle başlar ("Antalya · Şu an: 12° Sağanak · 20:01"); saat bugünse yalnızca saat yazılır. Üstteki satır şimdiki hava, yağmur uyarısı ise yarın içindir.
- Yağmur uyarısı durum satırı neyin kontrol edildiğini ve en yüksek olasılığı yazar: "20:01 kontrol: yarın 07–21 yağmur yok (en yüksek %20)" ya da "20:01 kontrol: yarın 08:00–11:00 yağmur, %80". "bugün" yazılmaz; kontrol bugün değilse "dün 20:01" ya da tarih gelir.
- "Şimdi dene" yağmur olmasa da telefona ve saate bildirim gönderir: "Deneme: yarın 07–21 yağmur yok (en yüksek %20)". Zamanlı kontroller eskisi gibi: yağmur yoksa "Yağmur yoksa da bildir" kapalıyken sessiz.
- Yeni "Yağmur tahmini" paneli (Hava durumu bölümünde, yağmur uyarısı kapalıyken de; hava durumu açık ve şehir seçili olmalı): Bugün (kalan saatler) ve Yarın (uyarıdaki saat aralığı) için yağmur blokları ve en yüksek olasılık, günde en çok 3 blok. Aynı eşik ve blok kuralı uyarılarla ortak. Altında önümüzdeki 24 saatin ince çubuk şeridi (eşik ve üstü vurgu rengi, altı soluk, 6 saatte bir saat), ve "Son veri HH:MM".
- Panel verisi önbelleklenir; "Güncelle"ye basınca, ekran açılırken önbellek 1 saatten eskiyse ve her zamanlı kontrolden sonra yenilenir. Yeni izin yok, arka plan servisi yok.
- Şehir değişince eski şehrin yağmur önbelleği silinir.

## v0.17.0-alpha8 | Geliştirme (cihazda doğrulanmadı)

Derlendi (CI), cihazda doğrulanmadı. Yığın: PR #49 (alpha7) üstüne kuruldu.

- Yağmur uyarısı (Saat > Hava durumu): akşam, yarın yağmur olacaksa telefona ve saate bildirim. Varsayılan saatler 20:00 ve 21:00; en çok 4 saat, "+ Saat ekle" ile eklenir, dokununca (onayla) silinir.
- Yarın için saat aralığı (varsayılan 07:00-21:00) ve eşik (%40, %50, %60, %70; varsayılan %50). Yağmurlu saat: olasılık eşikte ya da üstünde, 0,3 mm ve üstü yağış, ya da yağmur/sağanak/gök gürültüsü kodu. Art arda saatler aralık olur, en çok 2 aralık yazılır ("Yarın yağmur: 08:00-11:00 ve 17:00-19:00 …, %80"); gök gürültüsünde "Yarın yağmur ve fırtına".
- "Yağmur yoksa da bildir" (varsayılan kapalı): "Yarın yağmur beklenmiyor". Kapalıyken yağmur yoksa bildirim gelmez.
- "Yağmur yaklaşınca uyar" (varsayılan kapalı, 1/2/3 saat): 07:00-22:00 arası saat başı bakılır; aynı yağmur bloğu için günde bir kez "Yağmur 15:00 civarı, %70".
- "Şimdi dene": yarın kontrolünü hemen yapar, sonucu "Deneme:" önekiyle telefona ve saate gönderir. Son kontrolün saati ve sonucu ayarda görünür.
- Bildirim "Yağmur uyarısı" kanalında (varsayılan önem) gelir; saat hazırsa aynı metin "Yağmur" başlığıyla saate de gider, değilse yalnızca telefona.
- Alarmlar: tam zamanlı alarm izni varsa tam zamanlı, yoksa 10 dk'lık pencere (ayarda "±10 dk" notu). Telefon açılışı, güncelleme, saat/saat dilimi değişimi ve ayar değişiminde yeniden kurulur. Her kontrolde taze veri alınır; ağ yoksa 12 saatten genç son veri kullanılır ("(son veri 20:00)"), yoksa bildirim gönderilmez. Yeni izin yok, konum yok, arka plan servisi yok.
- Hava durumu kutusu artık Band 8'de de görünür (şehir seçimi ve yağmur uyarısı için); "saate gönder" anahtarı yalnızca hava desteği olan saatte.
- Yağmur ayarları yedeğe girer; son kontrol, önbellek ve gönderim kaydı girmez.

## v0.17.0-alpha7 | Geliştirme (cihazda doğrulanmadı)

Derlendi, cihazda doğrulanmadı. Cihazda doğrulananlar: kadran klasörü (Klasör seç, tarama, Yenile) ve yedekte kadranlar (kullanıcı 30 Kas 2026'da bildirdi).

- Kadran klasörü: Band 8 olmayan .bin dosyaları artık sessizce atlanmıyor. LS05 ham kadranıysa galeriye eklenir (aynı içerik atlanır); tanınmayan .bin ve tasarım olmayan .zip "tanınmadı/hatalı" sayılır.
- "HSWTv1.0" imzalı LS05 kadranları: başlık, galeriye eklenirken ("Dosyadan ekle" ve klasör) galeri biçimine çevrilir (yeni kadran kimliği, veri boyu; CRC aynı). Saatte yükleme denenmedi.
- Klasör kartı özeti: "15 kadran · bugün 11:41"; yeni varsa " · X yeni", sorun varsa " · X tanınmadı/hatalı".
- Kadran detayı alttan açılan panel: büyük önizleme, ad, "Saatte" kapsülü, "Saate yükle" (yüklenirken düğmenin içi yüzdeyle dolar), kırmızı "Sil". Boyut ve öğe sayısı yazısı kalktı.
- Yükleme başarısında galeri altında kalıcı yazı yok; kısa "Kadran saatte" mesajı çıkar (Band 8: "Kadran bantta"). Hata yazıları ekranda kalır.
- Galeri: etkin olmayan kartlarda çerçeve yok, önizleme halkası ince, basınca kart hafifçe küçülür.
- Klasör kartı: klasör seçilince üstteki "Klasör seç" gizlenir; "Kaldır" nötr renkte ve en sonda.
- Bölüm kapsülleri kenarda solar ve seçilen kapsül görünür alana kaydırılır.
- Saat ayarları: Rahatsız etme altında "Henüz saate gönderilmedi" kapalıyken görünmez; "Saati bul" açıklaması "30 sn titrer."; tüm satırlarda ikon.
- Ayarlar: altbilgi "Finn's Watch 0.17.0-alpha7"; dokununca tam yapı satırı ve "Kopyala". Saatlerim kartında saatin resmi (LS05'te saattaki kadranın önizlemesi); kullanıcı kimliği satırı oku açılan saat ayrıntı paneline taşındı (Göster onay ister, Kopyala panoyu 30 sn sonra temizler; davranış aynı).
- Yedek özeti "24 kadran (tüm saatler)" diye etiketlenir; galeri başlığı etkin LS05 galerisini sayar.
- Diyalog düğmeleri büyük harfe çevrilmez ("Sil" artık "SIL" değil); "Sil" düğmeleri kırmızı.
- Hareket: sayfa ve bölüm geçişinde 160 ms belirme, açılır bölümlerde 180 ms yükseklik animasyonu, düğmelerde basma ölçeği. Sistemde animasyonlar kapalıysa hiçbiri çalışmaz.

## v0.17.0-alpha6 | Geliştirme (cihazda doğrulanmadı)

Derlendi, cihazda doğrulanmadı.

- .tbwf kadranlar: resimli ayırıcılar (saat, tarih, yıl; _colon, _dot, _slash, _hyphen/_minus), resimli derece ve yüzde işaretleri. Yazı tipiyle çizim aynen sürer. Yazı tipi yoksa karakter resmine, resim de yoksa uyarıya düşer.
- Yeni gömülü yazı tipleri: Oswald Regular, Rubik Bold (OFL). Eski eşlemeler korunur.
- Rakam resimlerinde virgül, nokta, iki nokta gibi dar karakterler hücreyi doldurmak için büyütülmez; rakamla aynı ölçekte çizilir ("3,42").
- Saat > Kadranlar: "Klasör seç". Klasördeki .tbwf, .tbwf.zip ve Band 8 .bin dosyaları Kadranlar sekmesi her açıldığında ve "Yenile" ile galeriye eklenir; aynı içerik atlanır, klasörden silinen dosya galeriden silinmez. Özet: "N eklendi, M atlandı, K hata". Klasör değiştirilir ya da kaldırılır; klasör adresi yedeğe girmez.
- Kart yazıları: etkin kadranda yeşil çerçeve ve "Saatte" (Band 8: "Etkin"); diğer kartlarda yazı yok. Yalnızca durum varsa "Yükleniyor %N" ya da "Derlenemedi" çıkar. Kart yüksekliği aynı kalır.
- Yedek: "Kadranları ayrı klasöre de yaz" (varsayılan açık). Kadran klasörü seçiliyse oraya, değilse yedekten sonra sorulan klasöre, "FinnsWatch_Kadranlar" altına .tbwf.zip ve .bin dosyaları ayrı yazılır. Var olanların üzerine yazılmaz, aynı içerik atlanır. .fwb yedeği ve parola davranışı aynı.
- DURUM.md eklendi (yeni oturumlar için tek sayfalık güncel durum).

## v0.17.0-alpha5 | Geliştirme (cihazda doğrulanmadı)

- Yedekleme: "Yedek yazılamadı (SecurityException)" hatası giderildi. Dosya seçme ekranı kapanınca geçici yazma izni düşüyordu; artık kalıcı izin alınıyor.
- İmza: derleme anahtarı artık GitHub gizli değerinde (LS05_KEYSTORE_B64) tutuluyor. Önceki anahtar 7 gün erişilmeyen önbellekle silindiği için alpha4 üstüne kurulamadı. Bu sürüme geçişte bir kez kaldırıp kurmak gerekir; sonrakiler üstüne kurulur.

## v0.17.0-alpha4 | Geliştirme (cihazda doğrulanmadı)

- Saat > Kadranlar: 3'ten fazla kadran varsa ikinci satır görünmüyordu. Izgara düzeltildi; ilk 6 kadran görünür, fazlası "Tümünü göster" ile açılır.
- Hava durumu: şehir seçme penceresi hiç açılmıyordu (yeni tasarımda eksik kalmıştı). Pencere açılır, klavyedeki ara tuşu da arar, arama ya da indirme hatasının nedeni ekranda yazar.
- Saati bul (LS05): Durdur'da artık aramadaki bitiş sırası gider (arama bitti, sonra titreşimi durdur). Cihazda denenmeli.
- Saat sekmesindeki bölüm kapsüllerinde yazı kenara yapışmıyor.
- Ayarlar > Sleep as Android: LS05 etkinken "Yalnızca Band 8 ile çalışır" yazar.

## v0.17.0-alpha3 | Geliştirme (cihazda doğrulanmadı)

### Navigasyon kadranı: acil düzeltme (build 238)

- Sorun: otomatik navigasyon kadranı açılınca bant tekrar tekrar yeniden başladı. Kadran değişir değişmez navigasyon kadranı siliniyor, hemen ardından sağlık verisi çekiliyordu.
- Navigasyon sürerken artık hiçbir kadran silinmez. İki kimlik sırayla kullanılır: yeni kare boştaki kimliğe yüklenir ve etkin yapılır.
- Navigasyon bitince önceki kadran etkin yapılır, doğrulanır ve navigasyon kadranları beklemelerle tek tek silinir. Bağlanınca kalıntı varsa 20 sn sonra aynı yavaş temizlik.
- Kadran işleri sürerken ve sonraki 10 sn sağlık verisi çekilmez.
- Çökme koruması: kadran işinden hemen sonra bağlantı iki kez koparsa navigasyon kadranı kendiliğinden kapanır ve telefonda uyarı çıkar.
- Navigasyon bildirimlerine kural titreşimi uygulanmaz; kadran açıkken yalnızca manevra değişince tek kısa bildirim gider.
- Varsayılan yine kapalı.

## v0.17.0-alpha2 | Geliştirme (cihazda doğrulanmadı)

### Yeni tasarım

- Dört sekme: Ana, Sağlık, Saat, Ayarlar. Alt menüde simgeler.
- İki tema: koyu (gerçek siyah zemin) ve açık. Ayarlar > Görünüm > Tema: Sistem, Koyu, Açık. Pencereler ve sistem çubukları da temaya uyar.
- Kartlar ince çerçeveli, gölgesiz. Sayılar eşit genişlikte yazılır.
- Ana: etkin saat kartı (kadran önizlemesi, bağlantı, pil, son eşitleme). Karta dokununca saat seçilir. Altında adım, nabız, uyku ve kadran kutuları. Hızlı işlemler: Bandı bul ve Müzik. Aşağı çekince veriler yenilenir.
- Sağlık: gün seçimi (30 güne kadar geri). Uyku evreleri satır satır zaman çizelgesinde, evre süreleri ve yatakta geçen süre. Nabız grafiği günün en düşük ve en yüksek değerine göre ölçeklenir. Saatlik adım çubukları ve hedef. Geçmiş (7 ve 30 gün) aynen kaldı.
- Saat: Kadranlar, Alarmlar, Bildirimler, Hatırlatıcılar bölümleri. Kadranlar üç sütunlu galeri; ilk 6 kadran görünür, gerisi "Tümünü göster" ile. Band 8'de bantta yerleşik kadranlar katlanır listede. "Dosyadan ekle" sağ üstte. Navigasyon kadranı da burada.
- Saat ayarları (Saat sekmesinin altında): rahatsız etme, bandı bul, hareketsizlik uyarısı, ekran ve profil, hava durumu, uzaklaşma uyarısı ve son görülen yer.
- Ayarlar: Saatlerim (etkin, bağlı, pil, "Etkin yap", kimlik satırı, "Saat ekle"), bağlantı ve eşleştirme, Görünüm, Yedekleme, Bağlantılar ve veriler (Sleep as Android, sağlık verilerini dışa aktar, İzinler, Gelişmiş ve log). En altta sürüm satırı.

### Temizlik

- Gelişmiş ekranından doğrulanmış denemeler kaldırıldı: arama ekranı denemesi, emoji testi, canlı nabız ve gizli antrenman denemeleri, cevapsız arama denemesi, alarm denemeleri, rahatsız etme denemeleri, test şarkısı, sağlık dosyalarını çek. Bunların hepsi normal ekranlarda var.
- Taşınanlar: Bandı bul Ana ve Saat ayarlarına. Band 8 titreşim deseni bildirim kuralına (kuraldaki titreşim sayısı Band 8'de de uygulanır, son titreşim uzun). Uygulama simgesi gönderme Saat > Bildirimler'e. Band 8 kadran galerisi Saat > Kadranlar'a.
- Gelişmiş'te kalanlar katlanır gruplarda: saati elle eşitle (LS05), test alarmlarını temizle, hava durumu, hareketsizlik, otomatik nabız ölçümü, Band 8 ham verisi, log.
- Gereksiz tanı logları kaldırıldı ya da yalnızca hata durumuna indirildi (alarm listesi biçimi, müzik olayı ve ses, simge biçimi, arama olayı).

## v0.17.0-alpha1 | Geliştirme (cihazda doğrulanmadı)

### Yedekle ve geri yükle, kimlik gösterimi

- Ayarlar > Yedekle ve geri yükle: ayarlar, bildirim kuralları, hatırlatıcılar, alarm notları, Saatlerim ve kadranlar tek .fwb dosyasına yazılır. Sağlık verisi ve log girmez. "Kimlik anahtarlarını dahil et" açıksa yedek parolayla şifrelenir (PBKDF2 + AES-256-GCM). Geri yüklemede özet ve onay, önce otomatik kopya; yanlış parolada hiçbir şey değişmez. Saat kartında kimlik maskeli; göster onayla, kopyalanan değer 30 sn sonra panodan silinir.

### Band 8 kadran galerisi

- Gelişmiş > Band 8 kadran galerisi: eklenen her .bin uygulamada saklanır (kimlik, ad, önizleme). İki sütunlu önizleme ızgarası; dokununca banda yükle, etkin yap, banttan sil, galeriden kaldır.
- Bantta olup galeride olmayan kadranlar (yerleşikler) adla, resimsiz listelenir.
- Dosya seçince onay penceresinde kadranın önizlemesi görünür.
- Kimlik öneki notu yumuşadı: 167 ve 266 bu bantta çalışıyor, uyarı çıkmaz.
- Renk seçenekli kadranların ("ayar çarkı") dosya yapısı belgelendi (docs/BAND8_KADRAN_BICIMI.md bölüm 9).

### Band 8 navigasyon kadranı (deneysel)

- Maps yönergesi bantta kadran olur: büyük ok, mesafe, sokak, üstte saat. Her manevrada yüklenip etkin yapılır; navigasyon bitince önceki kadran geri gelir ve navigasyon kadranı silinir.
- Yalnızca manevra değişince yüklenir; mesafe tek başına yükleme yapmaz.
- Her manevrada bildirim de gider (bant kendiliğinden uyanmıyor): tam metin ya da yalnızca kısa manevra adı.
- Gelişmiş: "Örnek okla dene" (yükleme süresi ve boy loga yazılır), "Kaldır, eskiye dön". Otomatik akış varsayılan kapalı.

## v0.16.0 | 21 Kasım 2026 (kararlı sürüm)

- **Sleep as Android:** Band 8 canlı nabız ve bant ivmesiyle hareket verisi (gizli uyku antrenmanı), akıllı alarm bantta titreşimle, banttan kapat/ertele, rüya ve horlama ipuçları. Cihazda bir gece doğrulandı: hareket ve nabız grafikleri dolu, alarm çalıştı. Gece pil tüketimi yaklaşık %12.
- **Band 8 veri yükleme kanalı:** uygulama simgeleri (Gelişmiş'ten açılır, cihazda doğrulandı) ve deneysel kadran yükleme, etkin yapma, silme (resmi .bin dosyasıyla cihazda doğrulandı).
- LS05 bu sürümde cihazda yeniden denenmedi; LS05 kodu değişmedi.

## v0.16.0-alpha2 | Geliştirme (cihazda doğrulanmadı)

### Sleep as Android

- Sorun (build 212): Sleep as Android bağlandı ama sensör testi grafik göstermedi. Nabız gidiyordu, hareket verisi gitmiyordu. Sleep as Android uyku grafiği için hareket ister.
- Yeni "Hareket gönder (deneysel)" anahtarı: bantta gizli bir uyku antrenmanı açılır, bandın ivme verisi 10 sn'lik pencerelerle Sleep as Android'e gider. Varsayılan kapalı.
- Gelişmiş > Band 8 denemeleri: "Gizli antrenman 30 sn". Logda ivme komutu ve örnek sayısı, değer yazılmaz.
- Log: Sleep as Android'e giden her yayının tam adı ve değer sayısı yazılır.

### Band 8 kadran üretici

- Band 8 kadran üretici (deneysel): kendi kadranımızı yazı tipi gerektirmeden üretir. Yerleşim kullanıcının gerçek kadran dosyalarıyla aynı. Ayrıntı: docs/BAND8_KADRAN_BICIMI.md.
- Gelişmiş > Band 8 kadran: "Deneme kadranı: Finn Dijital" (siyah zemin, büyük saat, küçük tarih; AOD'de gri saat).
- Yüklemeden önce yapı denetimi: onay penceresinde sonuç görünür; kendi kadranımız denetimden geçmezse gönderilmez.
- Kimlik öneki banttaki yüklü kadranlarınkinden farklıysa onay penceresinde önekler gösterilir.
- Cihazda doğrulanan (build 212/215): internetten indirilen kadran yüklendi, listede göründü.

## v0.16.0-alpha1 | Geliştirme (cihazda doğrulanmadı)

### Sleep as Android

- Ayarlar > Sleep as Android kartı: aç/kapat, nabız gönder, kurulum adımları ve durum. Sleep as Android'de Wearables > DIY seçilir, paket adı yazılır.
- Takip başlayınca Band 8 canlı nabzı (8/45) açılır, nabız paketler hâlinde Sleep as Android'e gider. Takip bitince, duraklatmada ya da ayar kapanınca akış durur (8/46).
- Akıllı alarm: bantta "Alarm" ekranı ve 5 sn'de bir titreşim, en çok 5 dk. Bantta reddet alarmı kapatır, sessize al erteler.
- Lüsid rüya ve horlama ipuçları kısa titreşim olarak banda gider.
- Band 8 hareket verisi göndermez; yalnızca nabız gider. LS05 için özellik yok.
- Gelişmiş > Band 8 denemeleri: "Canlı nabız 30 sn". Logda yalnızca olay sayısı, nabız değeri yazılmaz.
- Ayrıntı: docs/SLEEP_AS_ANDROID.md.

### Band 8 veri yükleme, simge ve kadran

- Band 8 veri yükleme kanalı (0x0055): 22/0 isteği, MD5 ve CRC32, 4096 baytlık bölümler, yeniden gönderme ve ret. Yapı Notify kaydındaki üç simge yüklemesiyle birebir.
- Band 8 bildirim simgesi (deneysel, Gelişmiş, varsayılan kapalı): band bir uygulamanın simgesini isteyince o uygulamanın simgesi istenen boyda gider.
- Band 8 kadran (deneysel, Gelişmiş): kadran listesini oku, .bin kadran dosyası yükle, etkin yap, sil. Her adım elle; yüklenen kadran kendiliğinden seçilmez.
- Kadran dosya biçimi ve kurulum komutu belgelendi (docs/BAND8_PROTOKOL.md bölüm 18). Navigasyon oku sonraki adım.

## v0.15.0 | 20 Kasım 2026 (kararlı sürüm)

İlk Band 8 sürümü. v0.13.1–v0.15.0-rc2 arasındaki tüm değişiklikleri içerir.

- Xiaomi Smart Band 8 desteği: bağlantı, kimlik doğrulama, yabancı istemci uyarısı (Mi Fitness, Notify).
- Bildirim, gelen ve cevapsız arama, banttan reddetme, bilekliği bul, rahatsız etme, alarmlar (10 yuva), müzik kumandası ve ses düzeyi.
- Band 8 sağlık verisi: uyku (derin, hafif, REM, uyanma, nabız), adım, nabız; LS05 ile birleşik görünüm, CSV'de kaynak sütunu.
- Bildirim kuralları (filtre, iş profili, sessiz saatler, okunana kadar tekrar, titreşim), navigasyon yönergeleri, WhatsApp/Telegram aramaları, telefon pili uyarısı, emojinin metne çevrilmesi.
- Hatırlatıcılar, takvim hatırlatmaları, Band 8 hareketsizlik ayarı (deneysel).
- Cihazda doğrulanan (build 200): müzik ses düzeyi kademeli değişiyor, navigasyon bildirimi kısa manevra başlığıyla görünüyor.

## v0.15.0-rc2 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

- Band 8 müzik sesi: banda telefon müzik sesinin yüzdesi bildirilir. Bandın ses olayı bu yüzdeye yakınsa uygulanır, uzaksa telefon sesi bir çentik oynar; uca sıçrama olmaz. Log bandın ham değerlerini (yalnızca sayılar) yazar.
- Navigasyon bildirimi: başlık kısa manevra adı ("Sola dön", "Hafif sağa", "Göbek", "Varış"), gövde mesafe, yönerge ve sokak. Uzun başlık sağdan kısalır, baş her zaman görünür.
- Takvim: hatırlatmamız ile takvim uygulamasının bildirimi aynı başlıkla 3 dk içinde gelirse yalnızca biri gider. Takvim bölümüne not eklendi.
- Band 8 navigasyon ekranı araştırıldı: ayrı bir protokol komutu bulunmadı (docs/BAND8_PROTOKOL.md 17.8).
- Cihazda doğrulanan (build 197): hatırlatıcılar, gelen arama ve açınca kapanma, WhatsApp ve okunana kadar tekrar, hareketsizlik ayarı okuma, takvim hatırlatmasının zamanı.

## v0.15.0-rc1 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

- Band 8 müzik ses düzeyi: bandın gönderdiği düzey (0-100) telefonun müzik sesine aynen çevrilir, sistem ses çubuğu gösterilmez; güncel düzey banda geri gider. Önce ses en yükseğe ya da sıfıra gidiyordu.
- Navigasyon Band 8'e gider: uygulama filtresi Maps bildirimini sessizce atıyordu. Başlık manevra, gövde mesafe ve sokak; manevra değişince hemen, yalnızca mesafe değişince en sık 30 sn'de bir. LS05'te de aynı.
- Band 8 bildirimi iletim kapalı ya da uygulama filtresi nedeniyle atlanınca logda nedeni yazar.
- Takvim sorguları arka planda yapılır.
- Cihazda doğrulanan (build 191): Band 8 müzik bilgisi ve tuşları, titreşim deseni, bildirim kuralları, emoji metni.

## v0.15.0-beta4 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

- **Hatırlatıcılar** (Saat > Hatırlatıcılar ve takvim): başlık, ilk gün, saat ve tekrar (bir kez, her gün, hafta içi, seçili günler, her N günde). Zamanı gelince telefon etkin saate bildirim gönderir; alarm notlarıyla aynı tam zamanlı alarm yolu, telefon açılışı ve saat değişiminde yeniden kurulur. 5 dakikadan çok geciken hatırlatma gönderilmez.
- **Telefon takvimi** (isteğe bağlı, takvim izni): seçili takvimlerin etkinlikleri, etkinliğin kendi hatırlatma süresiyle (yoksa 10 dk önce; tüm gün etkinliği o gün 09:00) saate gider. Reddedilen etkinlik atlanır. Takvim değişince ve 30 dakikada bir yeniden okunur. Etkinlik başlığı saklanmaz, gönderim anında takvimden okunur.
- **Band 8 hareketsizlik uyarısı (deneysel):** Saat sayfasında açık/kapalı ve saat aralığı. Bandın ayarı önce okunur, yalnızca bu alanlar değişir; gün seçimi protokolde bilinmediği için bandın kendi ayarında kalır.
- Band 8'de kurala göre titreşim, 2/59 deseni cihazda doğrulanana kadar yalnızca Gelişmiş denemesinde.

## v0.15.0-beta3 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

v0.15, v0.16 ve v0.17 planları tek sürümde (v0.15.0) toplandı.

- **Bildirim kuralları** (Bildirimler > Bildirim kuralları), iki saat için ortak: uygulamaya, kişiye ya da gruba (başlık) ve kelimeye göre izin ver / engelle. Kişisel WhatsApp ve WhatsApp Business ayrı uygulama olarak seçilir. Büyük/küçük harf ve Türkçe harf farkı gözetilmez. En çok alanı dolu kural geçerlidir.
- **Sessiz saatler:** birden çok aralık, gün seçimi, gece yarısını geçen aralık; istisna uygulamalar ve kelimeler yine geçer.
- **Okunana kadar tekrar:** kurala göre bildirim telefonda durdukça X dakikada bir, en çok N kez yeniden gider; telefonda kapatılınca durur. Saatte en çok 20 tekrar. Servis yeniden başlasa da sayaçlar sürer (metin saklanmaz).
- **Titreşim:** LS05'te kurala göre titreşimsiz ya da 1-5 titreşim. Band 8'de Gelişmiş'te "Titreşim deseni testi" (2/59); kurallarda henüz kullanılmaz.
- **Navigasyon:** Google Maps yönergesi değişince saate gider; yalnızca mesafe değişirse en sık 10 sn'de bir, aynı yönerge tekrar gitmez (varsayılan kapalı). OsmAnd ve Komoot denenmedi.
- **VoIP aramalar:** WhatsApp, Telegram, Signal gibi uygulamaların çalan arama bildirimi saatte arama ekranı açar. Saatten reddetme yalnızca bildirimdeki reddet eylemiyle; telefon araması kapatılmaz.
- **Telefon pili:** isteğe bağlı düşük pil (eşik varsayılan %15) ve dolu pil uyarısı, her geçişte bir kez.
- **Emoji:** iki saat de emoji çizemiyor (Band 8'de boş kutucuk). Yaygın emojiler kısa metne döner (❤️ → <3, 👍 → (+1), 😂 → :D, 😮 → :O, 😢 → :(, 🙏 → (dua)); diğer emojiler çıkar. "Reacted 👍 to" → "Reacted (+1) to".
- **Band 8 alarmları:** Saat > Alarmlar'da bandın kendi alarm listesi. Ekle, saat/gün/açık-kapalı düzenle, sil; bandın en çok alarm sayısına kadar. Her değişiklikten sonra liste yeniden okunur. Kurma, düzenleme ve silme komutları cihazda doğrulandı; deneme düğmeleri Gelişmiş'te kalır.
- **Band 8 müzik:** band müzik bilgisi isteyince (18/0) telefondaki çalan medyanın durumu, şarkı, sanatçı, süre ve ses düzeyi gider; değişince en sık 1,5 sn'de bir güncellenir. Band tuşları (çal, duraklat, önceki, sonraki, ses) telefonu kumanda eder. Yapı tahmin; gelen 18/x alan biçimi loga yazılır.

## v0.15.0-beta2 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

- Band 8 bildirimlerinde emoji korunur (ZWJ dizileri, değişken seçiciler, ten rengi dahil). Kontrol karakterleri çıkar, uzun metin emoji bölünmeden kısaltılır. LS05 metni eskisi gibi temizlenir.
- Gelişmiş > Band 8 denemeleri: "Emoji testi" sabit emojili bir test bildirimi gönderir.
- Band 8'de gerçek gelen arama: telefon çalınca bantta arama ekranı açılır, arama cevaplanınca, reddedilince ya da bitince kapanır. Bantta reddet, "Saatten aramayı reddet" ayarı açıksa aramayı reddeder; sessize al zili susturmayı dener. Arayan adı ve numarası loga yazılmaz.
- Alarm denemesi: bandın yazmadığı sıfır alanlar (bir kez, dakika 0) artık doğru okunur; test alarmı bu yüzden listede bulunamıyordu. Liste loga alan biçimiyle (değersiz) yazılır. Düzenlemenin yeni saati band kabul edince kaydedilir.

## v0.15.0-beta1 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

- Band 8 adım, nabız ve uyku Bugün ekranında görünür. Uyku evrelerinde REM ayrı renkte; REM, derin, hafif, uyanık süreleri, uyanma sayısı ve uyku boyunca ortalama nabız gösterilir. Veri, arşivdeki dosyalardan uygulama açılışında ve her çekme bitince ayrıştırılır. Aynı arşiv yeniden ayrıştırılınca çift kayıt oluşmaz.
- Birleşik sağlık görünümü: adımda her saat için saatlerin en büyüğü alınır, toplanmaz. Gün toplamı, saatlik toplam ile bandın günlük özetinin büyüğüdür. Nabızda her dakika için o an etkin saat seçilir. Uykuda çakışan gecelerden daha ayrıntılı, sonra kesintisiz, sonra uzun olan seçilir. Yalnızca LS05 verisi olan günler v0.12'deki gibi görünür.
- CSV dışa aktarmada her dosyanın sonuna `kaynak` sütunu eklendi. Uyku dosyasına REM satırları eklendi.
- Bugün ekranını aşağı çekmek Band 8'de sağlık dosyalarını hemen çeker.
- Band 8 cevapsız aramaları otomatik iletir (Bildirimler > Cevapsız aramalar ayarıyla).
- Band 8'de rahatsız etme kartı açıldı: saat aralığı bantta zamanlı uyku modu olarak ayarlanır, "Şimdi aç" ve "Kapat" hemen uygular.
- Band 8 denemeleri: her düğme 2 saniyede en çok bir komut gönderir. Test alarmı artık listedeki saatinden bulunur; kurma, düzenleme ve silme taze liste ister. "Test alarmlarını temizle" deneme imzalı (bir kez, akıllı olmayan) alarmları saatleriyle gösterip onayla siler. Alarm, müzik, hava ve hareketsizlik yalnızca elle denemede kalır.

## v0.15.0-alpha1 | 20 Kasım 2026 (geliştirme, cihazda doğrulanmadı)

- Band 8'e aynı anda başka bir uygulama (Mi Fitness, Notify) bağlıysa uyarı: "Banda başka bir uygulama bağlı (Mi Fitness, Notify). O uygulamayı kaldır ya da Bluetooth iznini kapat." Uygulama en çok 5 dakikada bir tam yeniden bağlanır. Logda yalnızca çerçeve başlığı baytları görünür. #16'nın kök nedeni buydu.
- Band 8 sağlık dosyaları oturum hazır olunca ve bağlıyken 6 saatte bir okunur, CRC denetlenir ve telefonda arşivlenir. Bandan silme komutu gönderilmez. Bildirimler önce gider; çekme komut kanalı boşken ilerler. Değerler gösterilmez, loga yalnızca dosya türü sayısı, bayt ve CRC sonucu yazılır.
- Gelişmiş > Band 8 denemeleri: "Band 8 ham verisini dışa aktar" arşivi index.txt ile tek zip olarak kaydeder. Dosyalar şifresi çözülmüş hâldedir.
- Gelişmiş > Band 8 denemeleri: cevapsız arama, alarm (liste, test alarmı kur, düzenle, sil), rahatsız etme (aç, kapat, 22:00–07:00 zamanla), hava durumu (konum, anlık, tahmin), hareketsizlik uyarısı (oku, aç, kapat), müzik test şarkısı ve sağlık dosyalarını şimdi çek. Her düğme tek komut gönderir.
- Arama ekranı denemesindeki arayan metni "Test arama" oldu.
- `versionCode` CI çalıştırma numarasından gelir (1000 + numara).

## v0.13.1-beta1 sürüm adayı | 18 Kasım 2026

- `versionCode` 34 oldu. `0.13.1-alpha1` üzerine güncelleme için APK ve imza uyumu ayrıca gerçek cihazda doğrulanacak; sürüm adayı henüz `main` üzerinde değildir.
- Band 8 kayıt kurtarma ve kalıcılığı, pil/cihaz bilgisi, normal bildirimler ve bilekliği bul işlevleri önceki geliştirme APK'sıyla kullanıcı testinde çalıştı. Telefon kilitliyken bildirim, Bluetooth kapat/aç sonrası bildirim ve bulma, LS05 bildirim kontrolü de kullanıcı bildirimine göre geçti.
- Band 8 gelen/cevapsız arama, müzik ve sağlık eşitlemesi bu adayda tamamlanmış değildir. Kapalı uygulama filtresi ve uygulama elle açılmadan telefon açılışı ayrı doğrulanacaktır. Önceki tek seferlik komut reddinin kök nedeni bilinmiyor.

## v0.13.1-alpha1 | 18 Kasım 2026

- Geliştirme dalında saat listesini tek satırlı biçimde saklama ve eski biçimi okuma eklendi. Bozuk listeden Band 8 kurtarma, yazma kontrolü ve maskeli tanılama eklendi. Kullanıcı iki uygulama yeniden açma denemesi ve telefon yeniden başlatma sonrasında kayıt kaybı görmedi. Arka planda otomatik bağlantı ayrıca doğrulanacak.
- Band 8'e normal Android bildirimleri, mevcut uygulama filtresiyle iletilir. Türkçe metin ve kaynak uygulama bilgisi korunur. WhatsApp ve test bildirimi saatte görüldü; ekran kilitli ve Bluetooth kapat/aç sonrası bildirim denemeleri kullanıcı bildirimine göre geçti. Kapalı uygulama filtresi ayrıca doğrulanacak.
- Band 8 bağlıyken Gelişmiş ve log bölümünde elle başlatma ve durdurma denetimleri bulunur. Uygulamadan ve bileklikten durdurma, Bluetooth kapat/aç sonrası saati bul ve LS05 bildirim kontrolü kullanıcı testinde geçti. Önceki tek seferlik başarısızlığın kök nedeni bilinmiyor.
- Gelen ve cevapsız aramalar, müzik ve sağlık eşitlemesi sonraki işlerdir.

## v0.13.0-beta8 | 18 Kasım 2026

- Saatlerim, kaydı bulunmayan Haylou LS05 ve Xiaomi Smart Band 8 modellerini kurulum kısayolu olarak gösterir.
- Kısayol, mevcut saat kayıtları ve etkin seçim korunarak doğrudan bağlantı ayarlarını açar. Bluetooth adresi ve doğrulama anahtarı kurulumda telefonda saklanır.
- Saat eklenirken görünen genel kurulum uyarısı kaldırıldı; bağlantı tamamlandığında kurulum ilerleme yazısı temizlenir.
- Kayıt tanılaması, yükleme kaynağını, etkin saat için adres ve Band 8 anahtar zarfı bulunup bulunmadığını gösterir. Cihazda kayıt kalıcılığı testi bekliyor.

## v0.13.0-beta7 | 18 Kasım 2026

**Kayıt ve bağlantı güvenliği**
- Saat listesi için ayrı yerel kurtarma kopyası; bozuk/eksik birincil kayıt durumunda geri yükleme.
- İki kayıt da geçersizse otomatik boş listeyle üzerine yazma önlenir.
- Saat ekleme ve değiştirmede kayıt yazımı başarısızlığı kullanıcıya bildirilir; aktif saat değişimi iptal edilir.
- Kimlik anahtarı ve Bluetooth adresi içermeyen kısa kayıt tanılama özeti.
- Birincil ve yedek kayıt seçimi için Kotlin regresyon testleri.
- **Gerçek cihaz doğrulaması bekliyor:** beta6'da uygulama kapat/aç ile Band 8 kaydı korunmadı; beta7 bunun için deneme sürümüdür.

## v0.13.0-beta6 | 18 Kasım 2026
**Düzeltme (geliştirme dalı)**
- Saat listesi diske yazılamazsa RAM önbelleğinin hatalı biçimde güncellenmesi önlendi.
- Okunamayan mevcut saat listesi, yeniden oluşturulmadan önce uygulamanın özel yerel yedeğinde saklanıyor.
- Band 8 kimlik doğrulama durması daha anlaşılır ve yeniden deneme yönlendirmeli gösteriliyor.
- **Gerçek cihaz testi (18 Kasım):** Uygulama yeniden açıldığında Band 8 kaydı korunmadı (**BAŞARISIZ**). LS05 kadranı yanlış uyarı olmadan yüklendi (**GEÇTİ**). Telefon yeniden başlatma testi yapılmadı.
- Cihaz kayıt kaybının kesin kök nedeni belirlenmedi. v0.13.0-beta6 kabul edilmedi; ek hata incelemesi gerekiyor.

## v0.13.0-beta5 | 18 Kasım 2026
**Eklenen**
- Band 8 için Android BLE sürücüsü, kimlik doğrulama, pil ve cihaz bilgisi okuma.
- Bluetooth reklam taramasında ismi farklı veya isimsiz adayları görme.
- Band 8 cihazı seçildikten ve Xiaomi FE95 protokol servisi doğrulandıktan sonra anahtar isteme.
- Telefonda eşleştirilmiş cihazları listeleme ve Bluetooth adresi girerek doğrudan bağlanma.
- Anahtarı Android Keystore ile şifreli saklama ve kayıtlı Band 8 için anahtar değiştirme seçeneği.

**Düzeltilen**
- LS05 kadranı başarıyla yüklenirken yanlış 'Bu saatte kadran yüklenemez' uyarısının çıkmasına neden olan null kontrolü.
- Tarama sonuçlarının yalnızca sabit cihaz adlarıyla filtrelenmesi.
- Tarama ilerlemesi ve sonuç bulunamadığında bilgilendirme.

**Durum**
- beta5 GitHub Actions testleri ve APK derlemesi başarılı.
- **Cihazda doğrulandı:** Band 8 bilinen Bluetooth adresiyle bağlandı; şarj yüzdesi kullanıcı tarafından doğru bulundu.
- **Cihazda doğrulandı:** Bluetooth kapat/aç sonrası otomatik yeniden bağlanma ve saat değiştirirken bağlantı kurma.
- **Açık hata:** Bir oturumda doğrulama durdu mesajı ve uygulama tekrar açılınca Band 8 kaydının kaybolması bildirildi.
- **Henüz doğrulanmadı:** Telefon yeniden başlatma sonrası kayıt kalıcılığı, taramayla Band 8 bulma, kadran uyarısının yeni APK üzerinde teyidi.
- Band 8 bildirim, arama, müzik, sağlık ve ayar komutları bu sürümün kapsamına dahil değildir.

## v0.12.0 | 17 Kasım 2026
- Çoklu saat kayıt altyapısı, WatchDriver ve Ls05Driver, WatchManager, saat seçimi ve Android Keystore anahtar deposu eklendi.
- LS05 ayar ve sağlık kayıtlarının eski yolları korundu.
- Kullanıcı LS05'in temel saat işlevlerinde sorun olmadığını, kadran yüklemede ise yanlış uyarıya rağmen aktarımın başarıyla tamamlandığını bildirdi.
- Mevcut uygulamanın üzerine kurulum ve tüm sağlık verilerinin bütünlüğü ayrıca teyit edilmeli.

## Önceki sürümler
- LS05 bildirim, alarm, DND, sağlık geçmişi, kadran yükleme ve özel kadran araçları aşamalı eklendi.
- Ayrıntılı tarihçe `docs/PLAN.md` önceki bölümlerinde ve Git commit geçmişinde korunmaktadır.

### Gizlilik
Bu dosyaya Bluetooth MAC adresi, kimlik doğrulama anahtarı, bireysel sağlık ölçümü veya cihaz logu eklenmez.
