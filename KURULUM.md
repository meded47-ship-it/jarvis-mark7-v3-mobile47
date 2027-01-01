# JARVIS Mark 7 v3 (Android Studio / GitHub Actions APK)

Bu sürüm, paylaştığın **10 maddelik** yol haritasının **Faz 1 çekirdek modüllerini** mevcut çalışan `v2` Android projesinin üzerine ekler:

- **#1 Sesli Asistan & İletişim:** Kesintisiz sesli akış, internetsiz temel komutlar ve konuşma geçmişi (`MemoryStore.kt`).
- **#2 Telefon Kontrol Merkezi:** Kullanıcı onaylı arama ekranı, SMS, WhatsApp mesaj hazırlama, alarm, sayaç, uygulama açma ve Google Haritalar navigasyonu.
- **#3 Kişisel Hafıza:** *"Hafızaya kaydet: ..."*, *"Görev ekle: ..."*, *"Görevlerim"*, *"Eski konuşma ..."* (tamamen cihaz içinde saklanır).
- **#5 İş ve Para Yönetimi (`FinanceManager.kt`):** *"Gider ekle 250 yemek"*, *"Gelir ekle 1500 proje"*, *"Bugün ne kadar harcadım"*, *"Kasa durumu"*, *"500 TL %30 kâr"*, *"1000 TL KDV hesapla"* + Excel/DXF analizi.
- **#6 JARVIS EYE:** Mevcut ön/arka kamera tarayıcısı ve ağ cihaz tarayıcısı korundu.
- **#8 Sabah / Günlük Plan:** *"Sabah planı"* / *"Günlük rapor"* (pil, bekleyen görevler ve günlük kasa özeti).
- **#9 Kişisel Güvenlik Merkezi (`SecurityCenter.kt`):** *"Güvenlik durumu"*, *"Link kontrol ..."* ve *"Yedek al"* (yerel JSON yedekleme).
- **#10 Kişilik & Karar Verme:** Sakin, net, gereksiz soru sormayan, hatalı kararda uyaran ve uydurmayan **Avengers tarzı JARVIS** sistem istemi.

## APK Derleme
GitHub depona yükleyip **Actions → Build APK** üzerinden tek tıkla yeni APK'yı indirebilirsin (ekstra ağır Gradle kütüphanesi eklenmedi, mevcut hızlı derleme düzeni korundu).
