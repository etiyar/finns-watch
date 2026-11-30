# Finn's Watch | DURUM (önce bunu oku)

Her sürümde güncellenir. Son güncelleme: 0.17.0-alpha6.

## Sürüm ve dal
- Geliştirme dalı: `dev/v0.17`. Güncel sürüm: **0.17.0-alpha6** (derlendi, cihazda doğrulanmadı).
- `main` kararlı sürüm içindir. İşe başlamadan uzak dalın son commit'ini ve açık PR'ları kontrol et.

## Saatler
- **LS05 (Haylou Solar):** aktif kullanımda. Bildirim, alarm, kadran yükleme çalışıyor.
- **Band 8 (Xiaomi Smart Band 8):** sıfırlandı, yeniden eşleştirme bekliyor. Önceki kayıt geçersiz.

## Açık işler
- Band 8 yeniden eşleştirme ve kadran/bildirim denemelerinin tekrarı.
- alpha6 özelliklerinin cihazda denenmesi (aşağıda).
- Band 8 bildirim dayanıklılığı: kapalı uygulama filtresi, telefon açılışında bağlantı (`docs/PLAN.md`).
- Band 8 hava, hareketsizlik, kural titreşimi.

## Cihazda doğrulanmamış (alpha6)
- .tbwf resimli ayırıcılar/işaretler, yeni yazı tipleri (oswald_regular, rubik_bold), rakam hücre hizası.
- Kadran klasörü (Klasör seç, otomatik tarama, Yenile) ve kart yazıları.
- Yedekte kadranların ayrı klasöre yazılması.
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
