# Kadran üreticileri (tbwf / LS05 .bin)

Elle çalıştırılır; çıktı `out/` altına yazılır ve depoya eklenmez.

- `orbit.py` FW Orbit, `core.py` FW Core, `fngeen.py` FNGEEN V3, `lcd.py` FW LCD Pano V2.
- `preview.py <klasör> <çıktı.png> <saniyeler> [ölçek]`: saat benzeri önizleme (RGB565, en yakın piksel döndürme, alanlar ortalı).
- `binwriter.py`, `binface.py`: ham LS05 .bin yazma/okuma, CRC.
- Yazı tipleri: DM Sans, Montserrat (Google Fonts); FNGEEN için Conthrax kadranın kendi paketinden.

Kurallar (cihazda doğrulandı, 30 Kasım 2026): dönen resim en çok ~90 px kare (bkz. docs/LS05_PROTOKOL.md); kenarda dönen küçük işaret sorunsuz; marka yazısı yok, etiketler İngilizce.
