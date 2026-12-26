<div align="center">
  <img src="docs/logo.svg" alt="Dizdar Dosya Logo" width="112" height="112" />
  <h1>Dizdar Dosya</h1>
  <p>
    <strong>v1.1.0</strong> &bull;
    Android TV, Google TV, Android Box, Tablet &amp; Telefonlar İçin Ultra Hafif Dosya Yöneticisi<br />
    <em>Ultra-Lightweight File Manager for Android TV, Google TV, Android Box, Tablets &amp; Phones</em>
  </p>
  <p>
    <a href="https://github.com/edizdar/DizdarDosya/releases/latest">
      <img src="https://img.shields.io/badge/version-v1.1.0-00E5FF?style=for-the-badge" alt="Version v1.1.0" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/license-MIT-10B981?style=for-the-badge" alt="MIT License" />
    </a>
    <a href="https://github.com/edizdar/DizdarDosya/wiki">
      <img src="https://img.shields.io/badge/docs-Wiki-8B5CF6?style=for-the-badge" alt="GitHub Wiki" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge" alt="Kotlin & Jetpack Compose" />
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge" alt="Android 7.0+" />
  </p>
  <p>
    <a href="#türkçe">Türkçe</a> &bull;
    <a href="#english">English</a> &bull;
    <a href="https://github.com/edizdar/DizdarDosya/wiki">Wiki (TR/EN)</a>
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

**Dizdar Dosya**, Android TV, Google TV, Android Box, tablet, katlanabilir ekran ve telefonlar için geliştirilmiş; **sıfır ekstra üçüncü parti kütüphane** kullanan, hem dokunmatik hem kumanda (D-pad) odaklı, hızlı ve tamamen responsive bir dosya yöneticisidir.

Detaylı kullanım rehberi ve belgeler için **[GitHub Wiki](https://github.com/edizdar/DizdarDosya/wiki)** sayfasını ziyaret edebilirsiniz.

### Öne Çıkan Özellikler
- **Tüm Ekran Boyutlarına Tam Uyumlu Arayüz:** `enableEdgeToEdge` + `safeDrawingPadding()` ile çentik, durum çubuğu, gezinme çubuğu ve klavye çakışması olmaz. `GridCells.Adaptive` ile telefonlarda kompakt düzen + `☰` açılır menü (drawer), geniş tablet ve TV ekranlarında sabit sol navigasyon menüsü sunar.
- **Depolama & Harici USB Desteği:** Dahili depolama ile bağlı tüm USB / harici diskleri otomatik algılar ve doluluk çubukları/özetleri gösterir.
- **Akıllı Kategoriler & Depolama Analizi:** Tüm APK'lar, İndirilenler, Resimler, Videolar (`.m3u` / `.m3u8` dahil), Müzik, Belgeler, Sıkıştırılmış (ZIP/RAR/7Z) kategorileri; disk doluluk grafiği, kategori bazlı dağılım ve en büyük dosyalar listesi.
- **Arama, Breadcrumb & Favoriler:** Canlı dosya arama ve alt klasörlerde arama, tıklanabilir üst klasör yolu (breadcrumb) ve klasörleri Ana Sayfa ile menüye sabitleme (**Favoriler**).
- **Gerçek Resim & Video Önizlemeleri + Dokunmatik Resim Görüntüleyici:** Düşük bellekli LRU önbellekli küçük resimler; tam ekran görüntüleyicide pinch-to-zoom (`1x–4x`), çift dokunmayla yakınlaştırma, kaydırarak geçiş ve TV D-pad Sol/Sağ desteği.
- **Dahili Metin / Kod Görüntüleyici:** `.txt`, `.log`, `.json`, `.xml`, `.md`, `.csv`, `.ini`, `.m3u`, `.m3u8`, `.yml` gibi metin dosyalarını 512 KB güvenli önizleme ve **Tümünü Kopyala** desteğiyle açar.
- **Wi-Fi / LAN Web Transfer (`http://TV-IP:8080`):** Ekstra uygulama gerekmeden bilgisayar veya telefon tarayıcısından doğrudan diske akışlı (OOM-korumalı, 4 GB'a kadar) dosya yükleme ve indirme. TR/EN çift dilli responsive web arayüzü ve tek tıkla adres kopyalama.
- **Pasif FTP Sunucusu (`ftp://TV-IP:2121`):** Windows Gezgini, FileZilla ve mobil FTP istemcileriyle uyumlu dahili anonim FTP sunucusu ve adres kopyalama.
- **Bluetooth & Bulut Sürücüler:** Dahili Bluetooth durum/eşleştirme paneli, sistem paylaşım desteği ve Google Drive, OneDrive, Dropbox, Yandex Disk hızlı erişimi.
- **Gelişmiş Dosya İşlemleri:** Çoklu seçim, dokunmatik uzun basma / `⋮` bağlam menüsü, Kopyala/Kes/Yapıştır, Yeniden Adlandır, Yeni Klasör, Sıralama (Ad / Boyut / Tarih + `↑`/`↓` yön), Gizli Dosyaları Göster/Gizle, **ZIP Oluşturma**, Zip-Slip korumalı **ZIP Çıkarma**, **Özellikler Diyaloğu** (boyut, dosya/klasör sayısı, tarih, izinler, yol kopyalama), silme onay diyalogları ve geri yüklenebilir **Geri Dönüşüm Kutusu** (`.DizdarTrash/`).
- **Çift Dil Desteği (`TR` / `EN`):** Tek tıkla Türkçe ve İngilizce arasında geçiş yapabilir, tercihinizi kalıcı olarak saklayabilirsiniz.
- **Otomatik Güncelleme Kontrolü ve Kurulum:** Açılışta arka planda (veya *Hakkında → Güncellemeleri Kontrol Et* üzerinden) GitHub Releases sürüm kontrolü yapar; yeni sürüm bulunduğunda APK'yı doğrudan indirip kurulumu başlatır.

### Adım Adım Kurulum ve Kullanım Kılavuzu
1. **APK İndirme:** [GitHub Releases](https://github.com/edizdar/DizdarDosya/releases/latest) sayfasından `DizdarDosya-v1.1.0.apk` dosyasını indirin.
2. **Cihaza Kurulum:** APK dosyasını telefonunuza doğrudan kurun veya Android TV / Box cihazına USB bellek, `adb install` ya da mevcut bir dosya yöneticisi ile yükleyin.
3. **Tüm Dosyalara Erişim İzni:** Uygulamayı ilk açtığınızda **⚠ Tüm Dosya İznini Aç** butonuna basarak dosya erişim iznini etkinleştirin (uygulamaya döndüğünüzde içerik otomatik yenilenir).
4. **Dokunmatik & Kumanda (D-pad) Kontrolleri:**
   - **Dokunma / OK:** Klasör ve dosyaları açar.
   - **Uzun Basma / Menü Tuşu (`KEYCODE_MENU`) / `⋮` Butonu:** Bağlam Menüsünü (Çıkar, ZIP Oluştur, Özellikler, Favorilere Ekle/Çıkar, Metin Olarak Aç, Paylaş, Kopyala, Kes, Yeniden Adlandır, Çöpe Taşı, Kalıcı Sil) açar.
   - **Geri Tuşu:** Önceki klasöre veya görünüme döner.
   - **Resim Görüntüleyici:** Telefonda iki parmakla yakınlaştırın, çift dokunun veya sola/sağa kaydırın; TV kumandasında Sol/Sağ tuşlarını kullanın.
5. **Bilgisayardan Cihaza Dosya Gönderme:** **Uzaktan Yönetim** ekranından **Web Transferi Başlat** veya **FTP Sunucusunu Başlat** butonuna basın, adresi tek tıkla kopyalayın veya tarayıcınıza/FTP istemcinize yazın.
6. **Dil ve Güncelleme:** `TR | EN` butonu ile dili değiştirebilir, `ℹ Hakkında` menüsünden sürüm bilgisine ve güncelleme kontrolüne ulaşabilirsiniz.

### Kaynak Koddan Derleme
```bash
git clone https://github.com/edizdar/DizdarDosya.git
cd DizdarDosya
./gradlew assembleDebug
```
Oluşturulan APK `app/build/outputs/apk/debug/DizdarDosya-v1.1.0.apk` konumunda yer alır.

---

<a id="english"></a>
## English

**Dizdar Dosya** is an ultra-lightweight, **zero-extra-library**, touch & D-pad-friendly, and fully responsive file manager built for Android TV, Google TV, Android Box, tablets, foldables, and phones.

For detailed guides and documentation, visit the **[GitHub Wiki](https://github.com/edizdar/DizdarDosya/wiki)**.

### Key Features
- **Full All-Screen-Size Responsiveness:** `enableEdgeToEdge` + `safeDrawingPadding()` prevents overlaps with notches, status bars, gesture bars, and soft keyboards. `GridCells.Adaptive` adapts cleanly across phones, foldables, tablets, and TVs with a `☰` navigation drawer on compact screens and a persistent sidebar on wide screens.
- **Internal & External USB Storage:** Automatically detects internal storage and connected USB/external drives with real-time space bars and summaries.
- **Smart Categories & Storage Analysis:** Dedicated views for All APKs, Downloads, Images, Videos (including `.m3u` / `.m3u8`), Music, Documents, Archives (ZIP/RAR/7Z), plus a Storage Analysis view with category breakdown and largest files.
- **Search, Breadcrumbs & Favorites:** Live filtering and recursive subfolder search, clickable parent-folder breadcrumbs, and pinned **Favorites** on the dashboard and menu.
- **Real Media Thumbnails & Touch Image Viewer:** Low-memory LRU-cached image & video thumbnails; full-screen viewer with pinch-to-zoom (`1x–4x`), double-tap zoom, swipe navigation, and TV D-pad Left/Right support.
- **Built-in Text / Code Viewer:** Read `.txt`, `.log`, `.json`, `.xml`, `.md`, `.csv`, `.ini`, `.m3u`, `.m3u8`, `.yml`, and more with a safe 512 KB monospace preview and **Copy All**.
- **Wi-Fi / LAN Web Transfer (`http://TV-IP:8080`):** Stream multipart file uploads directly to disk (OOM-safe, up to 4 GB) and download files from any PC or phone browser with a responsive TR/EN web UI and one-tap URL copy.
- **Passive FTP Server (`ftp://TV-IP:2121`):** Built-in anonymous passive FTP server compatible with Windows Explorer, FileZilla, and mobile FTP clients, with one-tap URL copy.
- **Bluetooth & Cloud Drives:** Built-in Bluetooth status & paired devices panel, Android system share integration, and quick access to Google Drive, OneDrive, Dropbox, and Yandex Disk.
- **Full File Operations:** Multi-select, touch long-press / `⋮` context menu, Copy/Cut/Paste, Rename, New Folder, Sorting (Name / Size / Date + `↑`/`↓` direction), Hidden Files toggle, **ZIP Creation**, Zip-Slip protected **ZIP Extraction**, **Properties Dialog** (size, item counts, modified date, permissions, copy path), permanent delete confirmations, and a restorable **Recycle Bin** (`.DizdarTrash/`).
- **Bilingual Support (`TR` / `EN`):** Switch seamlessly between Turkish and English at any time; your preference is persisted automatically.
- **Update Notification & Self-Update:** Non-blocking startup update check (and manual *About → Check for Updates*) via GitHub Releases API, with one-click APK download & install support.

### Step-by-Step Installation & Usage Guide
1. **Download APK:** Download `DizdarDosya-v1.1.0.apk` from [GitHub Releases](https://github.com/edizdar/DizdarDosya/releases/latest).
2. **Install on Device:** Install directly on your phone/tablet, or sideload onto your Android TV / Box via USB drive, `adb install`, or a file manager.
3. **Grant Storage Permission:** On first launch, tap **⚠ Grant All Files Access** and allow access (the app refreshes automatically when you return).
4. **Touch & Remote Control (D-pad) Tips:**
   - **Tap / OK:** Open folders and files.
   - **Long-Press / Menu Key (`KEYCODE_MENU`) / `⋮` Button:** Open the context menu (Extract ZIP, Create ZIP, Properties, Pin/Unpin Favorite, Open as Text, Share, Copy, Cut, Rename, Move to Recycle Bin, Delete Permanently).
   - **Back Key:** Navigate up the history stack.
   - **Image Viewer:** Pinch to zoom, double-tap, or swipe left/right on touchscreens; use Left/Right keys on TV remotes.
5. **Transfer Files from PC/Phone:** Open **Remote Manage**, start **Web Transfer** or **FTP Server**, copy the displayed URL or open it in your browser/FTP client.
6. **Language & Updates:** Use the `TR | EN` button to switch languages, and open `ℹ About` for version info and update checks.

### Building from Source
```bash
git clone https://github.com/edizdar/DizdarDosya.git
cd DizdarDosya
./gradlew assembleDebug
```
The compiled APK will be output to `app/build/outputs/apk/debug/DizdarDosya-v1.1.0.apk`.

---

## Geliştirici & Lisans / Developer & License
- **Geliştirici / Developer:** **Erol Dizdar**
- **Web Sitesi / Website:** [https://www.eroldizdar.tr](https://www.eroldizdar.tr)
- **Dokümantasyon / Wiki:** [https://github.com/edizdar/DizdarDosya/wiki](https://github.com/edizdar/DizdarDosya/wiki)
- **Sürüm / Version:** `v1.1.0`
- **Lisans / License:** [MIT License](LICENSE)
