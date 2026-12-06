<div align="center">
  <img src="docs/logo.svg" alt="Dizdar Dosya Logo" width="112" height="112" />
  <h1>Dizdar Dosya</h1>
  <p>
    <strong>v1.0.0</strong> &bull;
    Android TV, Google TV, Android Box &amp; Android Cihazlar İçin Ultra Hafif Dosya Yöneticisi<br />
    <em>Ultra-Lightweight File Manager for Android TV, Google TV, Android Box &amp; Android Devices</em>
  </p>
  <p>
    <a href="https://github.com/edizdar/DizdarDosya/releases/latest">
      <img src="https://img.shields.io/badge/version-v1.0.0-00E5FF?style=for-the-badge" alt="Version v1.0.0" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/license-MIT-10B981?style=for-the-badge" alt="MIT License" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge" alt="Kotlin & Jetpack Compose" />
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge" alt="Android 7.0+" />
  </p>
  <p>
    <a href="#türkçe">Türkçe</a> &bull; <a href="#english">English</a>
  </p>
</div>

---

## Ekran Görüntüleri / Screenshots

| Ana Ekran (TV Dashboard) | Dosya Gezgini / File Browser |
| :---: | :---: |
| ![Dashboard](docs/screenshots/dashboard_tr.png) | ![File Browser](docs/screenshots/browser.png) |

| Uzaktan Yönetim (Web & FTP) | Hakkında & Güncelleme / About & Updates |
| :---: | :---: |
| ![Remote Management](docs/screenshots/remote.png) | ![About Dialog](docs/screenshots/about.png) |

---

<a id="türkçe"></a>
## Türkçe

**Dizdar Dosya**, Android TV, Google TV, Android Box, tablet ve telefonlar için geliştirilmiş; **sıfır ekstra üçüncü parti kütüphane** kullanan, kumanda (D-pad) odaklı, hızlı ve tamamen responsive bir dosya yöneticisidir.

### Öne Çıkan Özellikler
- **Responsive & Kumanda (D-pad) Odaklı Arayüz:** 1080p TV ekranlarında tek ekrana sığan 6 sütunlu ana sayfa (tablet ve telefonlarda otomatik 4/3 sütuna uyum sağlar) ve geniş ekranlarda sabit sol navigasyon menüsü.
- **Depolama & Harici USB Desteği:** Dahili depolama ile bağlı tüm USB / harici diskleri otomatik algılar ve doluluk özetlerini gösterir.
- **Akıllı Kategoriler & Depolama Analizi:** Tüm APK'lar, İndirilenler, Resimler, Videolar (`.m3u` / `.m3u8` dahil), Müzik, Belgeler, Sıkıştırılmış (ZIP/RAR/7Z) kategorileri; disk doluluk grafiği, kategori bazlı dağılım ve en büyük dosyalar listesi.
- **Gerçek Resim & Video Önizlemeleri + Dahili Resim Görüntüleyici:** Düşük bellekli LRU önbellekli küçük resimler ve kumandadan Sol/Sağ tuşlarıyla gezilebilen tam ekran resim görüntüleyici.
- **Wi-Fi / LAN Web Transfer (`http://TV-IP:8080`):** Ekstra uygulama gerekmeden bilgisayar veya telefon tarayıcısından doğrudan diske akışlı (OOM-korumalı, 4 GB'a kadar) dosya yükleme ve indirme. TR/EN çift dilli responsive web arayüzü.
- **Pasif FTP Sunucusu (`ftp://TV-IP:2121`):** Windows Gezgini, FileZilla ve mobil FTP istemcileriyle uyumlu dahili anonim FTP sunucusu.
- **Bluetooth & Bulut Sürücüler:** Dahili Bluetooth durum/eşleştirme paneli, sistem paylaşım desteği ve Google Drive, OneDrive, Dropbox, Yandex Disk hızlı erişimi.
- **Gelişmiş Dosya İşlemleri:** Çoklu seçim, Kopyala/Kes/Yapıştır, Yeniden Adlandır, Yeni Klasör, Sıralama (Ad / Boyut / Tarih), Liste/Izgara görünümü, Zip-Slip korumalı ZIP çıkarma ve geri yüklenebilir **Geri Dönüşüm Kutusu** (`.DizdarTrash/`).
- **Çift Dil Desteği (`TR` / `EN`):** Tek tıkla Türkçe ve İngilizce arasında geçiş yapabilir, tercihinizi kalıcı olarak saklayabilirsiniz.
- **Otomatik Güncelleme Kontrolü ve Kurulum:** Açılışta arka planda (veya *Hakkında → Güncellemeleri Kontrol Et* üzerinden) GitHub Releases sürüm kontrolü yapar; yeni sürüm bulunduğunda APK'yı doğrudan indirip kurulumu başlatır.

### Adım Adım Kurulum ve Kullanım Kılavuzu
1. **APK İndirme:** [GitHub Releases](https://github.com/edizdar/DizdarDosya/releases/latest) sayfasından `DizdarDosya-v1.0.0.apk` dosyasını indirin.
2. **Cihaza Kurulum:** APK dosyasını USB bellek, `adb install` veya mevcut bir dosya yöneticisi ile Android TV / Android cihazınıza kurun.
3. **Tüm Dosyalara Erişim İzni:** Uygulamayı ilk açtığınızda üst çubuktaki **⚠ Tüm Dosya İznini Aç** butonuna basarak dosya erişim iznini etkinleştirin (uygulamaya döndüğünüzde içerik otomatik yenilenir).
4. **Kumanda (D-pad) Kısayolları:**
   - **Yön Tuşları + OK:** Klasör ve dosyalar arasında gezinin ve açın.
   - **Menü Tuşu (`KEYCODE_MENU`) veya `⋮` Butonu:** Seçili dosya için Bağlam Menüsünü (Çıkar, Paylaş, Kopyala, Kes, Yeniden Adlandır, Çöpe Taşı, Kalıcı Sil) açın.
   - **Geri Tuşu:** Önceki klasöre veya görünüme döner.
   - **Resim Görüntüleyicide Sol / Sağ:** Önceki / sonraki resme geçer.
5. **Bilgisayardan TV'ye Dosya Gönderme:** Ana sayfadan **Uzaktan Yönetim** kartına girin, **Web Transferi Başlat** veya **FTP Sunucusunu Başlat** butonuna basın ve ekranda görünen adresi bilgisayarınızın tarayıcısına veya dosya gezginine yazın.
6. **Dil ve Güncelleme:** Sağ üstteki `TR | EN` butonu ile dili değiştirebilir, `ℹ Hakkında` menüsünden sürüm bilgisine ve güncelleme kontrolüne ulaşabilirsiniz.

### Kaynak Koddan Derleme
```bash
git clone https://github.com/edizdar/DizdarDosya.git
cd DizdarDosya
./gradlew assembleDebug
```
Oluşturulan APK `app/build/outputs/apk/debug/DizdarDosya-v1.0.0.apk` konumunda yer alır.

---

<a id="english"></a>
## English

**Dizdar Dosya** is an ultra-lightweight, **zero-extra-library**, D-pad-first, and fully responsive file manager built for Android TV, Google TV, Android Box, tablets, and phones.

### Key Features
- **Responsive & D-pad-First UI:** 6-column TV dashboard that fits on a single 1080p screen without scrolling (automatically adapts to 4/3 columns on tablets and phones), paired with a persistent left navigation sidebar on wide screens.
- **Internal & External USB Storage:** Automatically detects internal storage and connected USB/external drives with real-time space summaries.
- **Smart Categories & Storage Analysis:** Dedicated views for All APKs, Downloads, Images, Videos (including `.m3u` / `.m3u8`), Music, Documents, Archives (ZIP/RAR/7Z), plus a full Storage Analysis dashboard with category breakdown and largest files.
- **Real Media Thumbnails & Built-in Image Viewer:** Low-memory LRU-cached image & video thumbnails in both Grid and List views, and a full-screen image viewer with D-pad Left/Right navigation.
- **Wi-Fi / LAN Web Transfer (`http://TV-IP:8080`):** Stream multipart file uploads directly to disk (OOM-safe, up to 4 GB) and download files from any PC or phone browser with a responsive TR/EN web UI.
- **Passive FTP Server (`ftp://TV-IP:2121`):** Built-in anonymous passive FTP server compatible with Windows Explorer, FileZilla, and mobile FTP clients.
- **Bluetooth & Cloud Drives:** Built-in Bluetooth status & paired devices panel, Android system share integration, and quick access to Google Drive, OneDrive, Dropbox, and Yandex Disk.
- **Full File Operations:** Multi-select, Copy/Cut/Paste, Rename, New Folder, Sorting (Name / Size / Date), List/Grid toggle, Zip-Slip protected ZIP extraction, and a restorable **Recycle Bin** (`.DizdarTrash/`).
- **Bilingual Support (`TR` / `EN`):** Switch seamlessly between Turkish and English at any time; your preference is persisted automatically.
- **Update Notification & Self-Update:** Non-blocking startup update check (and manual *About → Check for Updates*) via GitHub Releases API, with one-click APK download & install support.

### Step-by-Step Installation & Usage Guide
1. **Download APK:** Download `DizdarDosya-v1.0.0.apk` from [GitHub Releases](https://github.com/edizdar/DizdarDosya/releases/latest).
2. **Install on Device:** Sideload the APK onto your Android TV / Android device via USB drive, `adb install`, or a file manager.
3. **Grant Storage Permission:** On first launch, select **⚠ Grant All Files Access** in the top bar and allow access (the app refreshes automatically when you return).
4. **Remote Control (D-pad) Tips:**
   - **Arrows + OK:** Navigate and open folders/files.
   - **Menu Key (`KEYCODE_MENU`) or `⋮` Button:** Open the file context menu (Extract ZIP, Share, Copy, Cut, Rename, Move to Recycle Bin, Delete Permanently).
   - **Back Key:** Navigates up the history stack.
   - **Left / Right in Image Viewer:** Switch between previous and next images.
5. **Transfer Files from PC/Phone to TV:** Open **Remote Manage**, start **Web Transfer** or **FTP Server**, and open the displayed URL in your browser or FTP client.
6. **Language & Updates:** Use the `TR | EN` button in the top bar to switch languages, and open `ℹ About` to view version info or check for updates.

### Building from Source
```bash
git clone https://github.com/edizdar/DizdarDosya.git
cd DizdarDosya
./gradlew assembleDebug
```
The compiled APK will be output to `app/build/outputs/apk/debug/DizdarDosya-v1.0.0.apk`.

---

## Geliştirici & Lisans / Developer & License
- **Geliştirici / Developer:** **Erol Dizdar**
- **Web Sitesi / Website:** [https://www.eroldizdar.tr](https://www.eroldizdar.tr)
- **Sürüm / Version:** `v1.0.0`
- **Lisans / License:** [MIT License](LICENSE)
