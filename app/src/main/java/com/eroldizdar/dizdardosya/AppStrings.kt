package com.eroldizdar.dizdardosya

import android.content.Context
import java.util.Locale

enum class AppLang(val code: String) {
    TR("TR"),
    EN("EN")
}

object LanguagePrefs {
    private const val PREFS_NAME = "dizdar_dosya_prefs"
    private const val KEY_LANG = "app_lang"

    fun load(context: Context): AppLang {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANG, null)
        return when (saved) {
            "TR" -> AppLang.TR
            "EN" -> AppLang.EN
            else -> if (Locale.getDefault().language.equals("tr", ignoreCase = true)) AppLang.TR else AppLang.EN
        }
    }

    fun save(context: Context, lang: AppLang) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, lang.code)
            .apply()
    }
}

object AppPrefs {
    private const val PREFS_NAME = "dizdar_dosya_prefs"
    private const val KEY_SHOW_HIDDEN = "show_hidden_files"
    private const val KEY_FAVORITES = "favorite_paths"

    fun loadShowHidden(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_HIDDEN, false)
    }

    fun saveShowHidden(context: Context, show: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_HIDDEN, show)
            .apply()
    }

    fun loadFavorites(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVORITES, "")
            .orEmpty()
        return raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
    }

    fun saveFavorites(context: Context, paths: List<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVORITES, paths.distinct().joinToString("\n"))
            .apply()
    }
}

class AppStrings(val lang: AppLang) {
    private fun s(tr: String, en: String): String = if (lang == AppLang.TR) tr else en

    val appTitle get() = "DİZDAR DOSYA"
    val internalStorage get() = s("Dahili Depolama", "Internal Storage")
    val externalUsbPrefix get() = s("USB / Harici", "USB / External")
    val allApks get() = s("Tüm APK'lar", "All APKs")
    val downloads get() = s("İndirilenler", "Downloads")
    val cloudDrive get() = s("Bulut Sürücü", "Cloud Drive")
    val remoteManage get() = s("Uzaktan Yönetim", "Remote Manage")
    val analysis get() = s("Analiz", "Analysis")
    val analysisSubtitle get() = s("Kategori & Boyut", "Category & Size")
    val images get() = s("Resimler", "Images")
    val videos get() = s("Videolar", "Videos")
    val music get() = s("Müzik", "Music")
    val documents get() = s("Belgeler", "Documents")
    val archives get() = s("Sıkıştırılmış", "Archives")
    val archivesFull get() = s("Sıkıştırılmış (ZIP)", "Archives (ZIP)")
    val otherFiles get() = s("Diğer Dosyalar", "Other Files")
    val bluetooth get() = "Bluetooth"
    val bluetoothSubtitle get() = s("Al & Gönder", "Receive & Send")
    val recycleBin get() = s("Geri Dönüşüm", "Recycle Bin")
    val recycleBinSubtitle get() = s("Çöp Kutusu", "Trash")

    val grantAllFilesPermission get() = s("⚠ Tüm Dosya İznini Aç", "⚠ Grant All Files Access")
    val close get() = s("✕ Kapat", "✕ Close")
    val about get() = s("ℹ Hakkında", "ℹ About")
    val home get() = s("⌂ Ana Sayfa", "⌂ Home")
    val back get() = s("← Geri", "← Back")
    val refresh get() = s("↻ Yenile", "↻ Refresh")
    val storageSection get() = s("DEPOLAMA", "STORAGE")
    val categoriesSection get() = s("KATEGORİLER", "CATEGORIES")
    val toolsSection get() = s("ARAÇLAR", "TOOLS")

    val sortName get() = s("Ad", "Name")
    val sortSize get() = s("Boyut", "Size")
    val sortDate get() = s("Tarih", "Date")

    val analysisTitle get() = s("DEPOLAMA ANALİZİ", "STORAGE ANALYSIS")
    val analyzingStorage get() = s("Depolama ve kategoriler analiz ediliyor...", "Analyzing storage and categories...")
    val usedLabel get() = s("Dolu", "Used")
    val freeLabel get() = s("Boş", "Free")
    val fileUnit get() = s("dosya", "files")
    val categoryBreakdown get() = s("KATEGORİ DAĞILIMI", "CATEGORY BREAKDOWN")
    val largestFilesTitle get() = s("EN BÜYÜK DOSYALAR", "LARGEST FILES")
    val noLargeFiles get() = s("Büyük dosya bulunamadı.", "No large files found.")
    val largestFilesCategory get() = s("Depolama Analizi (En Büyük Dosyalar)", "Storage Analysis (Largest Files)")

    val btTitle get() = s("BLUETOOTH DOSYA TRANSFERİ", "BLUETOOTH FILE TRANSFER")
    val btDeviceStatus get() = s("📶 Cihaz Durumu", "📶 Device Status")
    val btStatusLabel get() = s("Durum", "Status")
    val btNoHardware get() = s("Bluetooth donanımı yok", "No Bluetooth hardware")
    val btOn get() = s("Açık", "On")
    val btOff get() = s("Kapalı", "Off")
    val btDeviceName get() = s("Cihaz Adı", "Device Name")
    val btPermissionNeeded get() = s("İzin gerekli", "Permission required")
    val btVisibility get() = s("Görünürlük", "Visibility")
    val btDiscoverableOn get() = s("Görünür (Almaya hazır)", "Discoverable (Ready)")
    val btDiscoverableStd get() = s("Standart", "Standard")
    val btNote get() = s(
        "Not: Bazı Android TV kutuları Bluetooth ile dosya almayı (OPP) kısıtlar. Telefonunuz hata verirse Wi-Fi / FTP transferini kullanabilirsiniz.",
        "Note: Some Android TV boxes restrict Bluetooth OPP file receiving. If your phone reports an error, use Wi-Fi / FTP transfer instead."
    )
    val btMakeDiscoverable get() = s("📡 Görünür Yap (300 sn)", "📡 Make Discoverable (300s)")
    val btIncomingFiles get() = s("📥 Gelen Bluetooth Dosyaları", "📥 Incoming Bluetooth Files")
    val btSendFiles get() = s("📤 Bu Cihazdan Dosya Gönder", "📤 Send Files from This Device")
    val btSendToast get() = s("Göndermek istediğiniz dosyaları seçip 'Paylaş' butonuna basın.", "Select files to send and press 'Share'.")
    val btFastWifiTransfer get() = s("📡 Wi-Fi / FTP ile Hızlı Transfer", "📡 Fast Wi-Fi / FTP Transfer")
    val btSystemSettings get() = s("⚙ Sistem Bluetooth Ayarları", "⚙ System Bluetooth Settings")
    val btPairedDevices get() = s("🔗 Eşleştirilmiş Cihazlar", "🔗 Paired Devices")
    val btGrantPermission get() = s("Bluetooth İznini Ver", "Grant Bluetooth Permission")
    val btNoPairedDevices get() = s(
        "Eşleştirilmiş Bluetooth cihazı yok.\nYeni cihaz eklemek için Sistem Bluetooth Ayarlarını açabilirsiniz.",
        "No paired Bluetooth devices.\nOpen System Bluetooth Settings to pair a new device."
    )
    val btUnknownDevice get() = s("Bilinmeyen Cihaz", "Unknown Device")
    fun btDiscoverableToast(sec: Int) = s(
        "Cihaz $sec saniye boyunca Bluetooth ile görünür.",
        "Device is discoverable via Bluetooth for $sec seconds."
    )
    val btDiscoverableUnsupported get() = s(
        "Bu TV cihazında Bluetooth görünürlük isteği desteklenmiyor.",
        "Bluetooth discoverable request is not supported on this device."
    )
    val btSettingsFailed get() = s("Sistem Bluetooth ayarları açılamadı.", "Could not open System Bluetooth settings.")

    val remoteTitle get() = s("UZAKTAN YÖNETİM (WEB & FTP TRANSFER)", "REMOTE MANAGEMENT (WEB & FTP)")
    val webTransferTitle get() = s("📡 Wi-Fi / LAN Web Transfer", "📡 Wi-Fi / LAN Web Transfer")
    val webTransferDesc get() = s(
        "Bilgisayar veya telefon tarayıcısından tek tıkla dosya yükleyin ve indirin.",
        "Upload and download files in one click from any PC or phone browser."
    )
    val webServerPrompt get() = s("Tarayıcıya bu adresi yazın:", "Open this URL in your browser:")
    val stopBtn get() = s("Durdur", "Stop")
    val startWebBtn get() = s("Web Transferi Başlat", "Start Web Transfer")
    val webStartFailed get() = s("Web sunucu başlatılamadı (port meşgul).", "Could not start Web server (port busy).")

    val ftpTitle get() = s("📂 FTP Sunucusu", "📂 FTP Server")
    val ftpDesc get() = s(
        "Windows Gezgini, FileZilla veya mobil FTP uygulamalarıyla tam erişim.",
        "Full access via Windows Explorer, FileZilla, or mobile FTP clients."
    )
    val ftpPrompt get() = s("FTP Adresi (Şifresiz / Anonim):", "FTP Address (Anonymous / No Password):")
    val stopFtpBtn get() = s("FTP Sunucuyu Durdur", "Stop FTP Server")
    val startFtpBtn get() = s("FTP Sunucusunu Başlat", "Start FTP Server")
    val ftpStartFailed get() = s("FTP sunucu başlatılamadı (port meşgul).", "Could not start FTP server (port busy).")

    val trashTitle get() = s("GERİ DÖNÜŞÜM KUTUSU", "RECYCLE BIN")
    val emptyTrashBtn get() = s("🗑 Çöpü Boşalt", "🗑 Empty Trash")
    val trashEmptyMsg get() = s("Geri dönüşüm kutusu boş.", "Recycle bin is empty.")
    val unknownOldPath get() = s("Eski konum bilinmiyor", "Original location unknown")
    val restoreBtn get() = s("↩ Geri Yükle", "↩ Restore")
    val deletePermBtn get() = s("Kalıcı Sil", "Delete Permanently")
    fun permDeletedCount(n: Int) = s("$n öğe kalıcı olarak silindi.", "$n item(s) permanently deleted.")
    fun restoredMsg(name: String) = s("Geri yüklendi: $name", "Restored: $name")
    val restoreFailed get() = s("Geri yüklenemedi.", "Could not restore.")

    fun selectedCount(n: Int) = s("$n seçili", "$n selected")
    val clearSel get() = s("Temizle", "Clear")
    val selectAll get() = s("Tümü", "All")
    val copyBtn get() = s("📋 Kopyala", "📋 Copy")
    val cutBtn get() = s("✂ Kes", "✂ Cut")
    val shareBtn get() = s("📤 Paylaş", "📤 Share")
    val moveToTrashBtn get() = s("🗑 Çöpe Taşı", "🗑 Move to Trash")
    fun pasteBtn(n: Int) = s("📋 Yapıştır ($n)", "📋 Paste ($n)")
    val selectBtn get() = s("☑ Seç", "☑ Select")
    val listView get() = s("☰ Liste", "☰ List")
    val gridView get() = s("⊞ Izgara", "⊞ Grid")
    val newFolderBtn get() = s("+ Klasör", "+ Folder")
    val scanningFiles get() = s("Dosyalar taranıyor...", "Scanning files...")
    val noCategoryFiles get() = s("Cihazda bu kategoride dosya bulunamadı.", "No files found in this category.")
    val emptyFolder get() = s("Bu klasör boş.", "This folder is empty.")
    val folderLabel get() = s("Klasör", "Folder")

    fun copiedCount(n: Int) = s("$n öğe kopyalandı.", "$n item(s) copied.")
    fun cutCount(n: Int) = s("$n öğe kesildi.", "$n item(s) cut.")
    fun trashedCount(n: Int) = s("$n öğe geri dönüşüme taşındı.", "$n item(s) moved to trash.")
    fun pastedCount(n: Int) = s("$n öğe yapıştırıldı.", "$n item(s) pasted.")
    val noAppForFile get() = s("Bu dosyayı açacak uygulama bulunamadı.", "No app found to open this file.")
    val selectFileToShare get() = s("Paylaşmak için en az bir dosya seçin.", "Select at least one file to share.")
    val shareChooserTitle get() = s("Paylaş (Bluetooth / Uygulama)", "Share (Bluetooth / App)")
    fun shareFailed(err: String?) = s("Sistem paylaşımı açılamadı: ${err ?: ""}", "Could not open system share: ${err ?: ""}")

    val imageLoadError get() = s("Resim yüklenemedi veya dosya bozuk.", "Could not load image or file is corrupted.")
    fun imageNavHint(idx: Int, total: Int) = s(
        "${idx + 1} / $total  •  Sol/Sağ ile geçiş",
        "${idx + 1} / $total  •  Left/Right to navigate"
    )
    val prevBtn get() = s("◀ Önceki", "◀ Prev")
    val nextBtn get() = s("Sonraki ▶", "Next ▶")
    val openExternalBtn get() = s("↗ Harici Aç", "↗ Open External")

    val unzipHere get() = s("🗜 Buraya Çıkar (Unzip)", "🗜 Extract Here (Unzip)")
    fun extractedMsg(name: String) = s("Çıkarıldı: $name", "Extracted: $name")
    fun zipErrorMsg(err: String?) = s("ZIP hatası: ${err ?: ""}", "ZIP error: ${err ?: ""}")
    val shareContextBtn get() = s("📤 Paylaş (Bluetooth / Uygulama)", "📤 Share (Bluetooth / App)")
    val cutMoveBtn get() = s("✂ Kes (Taşı)", "✂ Cut (Move)")
    val renameBtn get() = s("✏ Yeniden Adlandır", "✏ Rename")
    val moveToTrashContextBtn get() = s("🗑 Geri Dönüşüme Taşı", "🗑 Move to Recycle Bin")
    val permDeleteContextBtn get() = s("⚠ Kalıcı Sil", "⚠ Delete Permanently")
    val cancelBtn get() = s("İptal", "Cancel")
    val saveBtn get() = s("Kaydet", "Save")
    fun copiedSingle(name: String) = s("Kopyalandı: $name", "Copied: $name")
    fun cutSingle(name: String) = s("Kesildi: $name", "Cut: $name")
    val movedToTrashOk get() = s("Geri dönüşüm kutusuna taşındı.", "Moved to recycle bin.")
    val moveFailed get() = s("Taşınamadı.", "Could not move.")
    val permDeletedOk get() = s("Kalıcı olarak silindi.", "Permanently deleted.")
    val deleteFailed get() = s("Silinemedi.", "Could not delete.")

    val newFolderTitle get() = s("Yeni Klasör Oluştur", "Create New Folder")
    val folderNameHint get() = s("Klasör adı...", "Folder name...")
    val folderCreated get() = s("Klasör oluşturuldu.", "Folder created.")
    val folderCreateFailed get() = s("Oluşturulamadı.", "Could not create folder.")
    val invalidFolderName get() = s("Geçersiz klasör adı.", "Invalid folder name.")
    val renameTitle get() = s("Yeniden Adlandır", "Rename")
    val newNameHint get() = s("Yeni ad...", "New name...")
    val renamedOk get() = s("Ad değiştirildi.", "Renamed successfully.")
    val renameFailed get() = s("Değiştirilemedi.", "Could not rename.")
    val invalidFileName get() = s("Geçersiz dosya adı.", "Invalid file name.")

    val cloudTitle get() = s("BULUT DEPOLAMA", "CLOUD STORAGE")
    val cloudDesc get() = s(
        "Kurulu uygulama varsa doğrudan açılır; yoksa ekstra SDK/sunucu yükü olmadan yerleşik tarayıcıyla güvenli oturum açılır.",
        "Opens the installed app directly; otherwise signs in safely via your browser without extra SDK overhead."
    )
    val cloudAppSuffix get() = s(" (Uygulama)", " (App)")
    val cloudWebSuffix get() = s(" (Web)", " (Web)")
    val noBrowserFound get() = s("Web bağlantısını açacak tarayıcı bulunamadı.", "No browser found to open the web link.")
    val closePlain get() = s("Kapat", "Close")

    // About & Updates
    val aboutTitle get() = s("HAKKINDA", "ABOUT")
    val aboutDesc get() = s(
        "Android TV, Google TV, Android Box ve Android cihazlar için ultra hafif, sıfır ekstra kütüphaneli dosya yöneticisi.",
        "Ultra-lightweight, zero-extra-library file manager for Android TV, Google TV, Android Box, and Android devices."
    )
    val versionLabel get() = s("Sürüm", "Version")
    val developerLabel get() = s("Geliştirici", "Developer")
    val websiteLabel get() = s("Web Sitesi", "Website")
    val licenseLabel get() = s("Lisans", "License")
    val languageLabel get() = s("Dil", "Language")
    val checkUpdatesBtn get() = s("🔄 Güncellemeleri Kontrol Et", "🔄 Check for Updates")
    val checkingUpdates get() = s("Güncellemeler kontrol ediliyor...", "Checking for updates...")
    val upToDateMsg get() = s("Uygulamanız güncel!", "Your app is up to date!")
    val updateCheckFailed get() = s("Güncelleme kontrol edilemedi (çevrimdışı veya sunucu erişilemiyor).", "Could not check for updates (offline or unreachable).")
    val updateAvailableTitle get() = s("YENİ GÜNCELLEME MEVCUT", "NEW UPDATE AVAILABLE")
    val updateBadge get() = s("⬆ Güncelleme", "⬆ Update")
    val downloadAndInstallBtn get() = s("⬇ İndir ve Kur (APK)", "⬇ Download & Install (APK)")
    val openReleasePageBtn get() = s("🌐 GitHub Sürüm Sayfasını Aç", "🌐 Open GitHub Release Page")
    val downloadingUpdate get() = s("Güncelleme indiriliyor...", "Downloading update...")
    val updateDownloadFailed get() = s("APK indirilemedi. GitHub sayfasından indirebilirsiniz.", "Could not download APK. You can download it from GitHub.")
    val laterBtn get() = s("Daha Sonra", "Later")

    // Navigation & Responsive UI
    val menuBtn get() = s("☰ Menü", "☰ Menu")
    val navMenuTitle get() = s("MENÜ", "MENU")
    val copyUrlBtn get() = s("📋 Kopyala", "📋 Copy")
    val urlCopiedMsg get() = s("Adres panoya kopyalandı.", "URL copied to clipboard.")

    // Search, Sort & Hidden Files
    val searchBtn get() = s("🔍 Ara", "🔍 Search")
    val searchPlaceholder get() = s("Dosya veya klasör ara...", "Search files or folders...")
    val searchSubfolders get() = s("Alt Klasörler", "Subfolders")
    val searchNoResults get() = s("Aramayla eşleşen dosya bulunamadı.", "No files match your search.")
    val sortAsc get() = "↑"
    val sortDesc get() = "↓"
    val hiddenOn get() = s("👁 Gizli: Açık", "👁 Hidden: On")
    val hiddenOff get() = s("👁 Gizli: Kapalı", "👁 Hidden: Off")

    // ZIP Compression
    val compressZipBtn get() = s("🗜 ZIP Oluştur", "🗜 Create ZIP")
    val zipShortBtn get() = s("🗜 ZIP", "🗜 ZIP")
    val zipNameTitle get() = s("ZIP Arşivi Oluştur", "Create ZIP Archive")
    val zipNameHint get() = s("Arşiv adı...", "Archive name...")
    fun zipCreatedMsg(name: String) = s("ZIP oluşturuldu: $name", "ZIP created: $name")
    fun zipCreateFailed(err: String?) = s("ZIP oluşturulamadı: ${err ?: ""}", "Could not create ZIP: ${err ?: ""}")

    // Properties Dialog
    val propertiesBtn get() = s("ℹ Özellikler", "ℹ Properties")
    val propertiesTitle get() = s("ÖZELLİKLER", "PROPERTIES")
    val propName get() = s("Ad", "Name")
    val propPath get() = s("Konum", "Path")
    val propType get() = s("Tür", "Type")
    val propSize get() = s("Boyut", "Size")
    fun propContents(files: Int, folders: Int) = s("$files dosya, $folders klasör", "$files files, $folders folders")
    val propContentsLabel get() = s("İçerik", "Contents")
    val propModified get() = s("Değiştirilme", "Modified")
    val propPermissions get() = s("İzinler", "Permissions")
    val copyPathBtn get() = s("📋 Yolu Kopyala", "📋 Copy Path")
    val pathCopiedMsg get() = s("Yol panoya kopyalandı.", "Path copied to clipboard.")
    val typeFolder get() = s("Klasör", "Folder")
    val typeFile get() = s("Dosya", "File")

    // Text Viewer
    val openTextViewerBtn get() = s("📄 Metin Olarak Aç", "📄 Open as Text")
    val textTruncatedNote get() = s(
        "Dosya büyük olduğu için ilk 512 KB gösteriliyor.",
        "Showing first 512 KB because the file is large."
    )
    val copyAllBtn get() = s("📋 Tümünü Kopyala", "📋 Copy All")
    val copiedToClipboard get() = s("Panoya kopyalandı.", "Copied to clipboard.")
    val textLoadError get() = s("Dosya metin olarak okunamadı.", "Could not read file as text.")

    // Favorites
    val favoritesSection get() = s("FAVORİLER", "FAVORITES")
    val pinFavoriteBtn get() = s("⭐ Favorilere Ekle", "⭐ Pin to Favorites")
    val unpinFavoriteBtn get() = s("☆ Favorilerden Çıkar", "☆ Remove Favorite")
    val pinnedFavoriteMsg get() = s("Favorilere eklendi.", "Pinned to favorites.")
    val unpinnedFavoriteMsg get() = s("Favorilerden çıkarıldı.", "Removed from favorites.")

    // Confirmations
    val confirmDeleteTitle get() = s("KALICI SİLME ONAYI", "CONFIRM PERMANENT DELETE")
    fun confirmPermDeleteMsg(name: String) = s(
        "\"$name\" kalıcı olarak silinecek ve geri alınamayacak. Devam edilsin mi?",
        "\"$name\" will be permanently deleted and cannot be undone. Continue?"
    )
    fun confirmEmptyTrashMsg(count: Int) = s(
        "Geri dönüşüm kutusundaki $count öğe kalıcı olarak silinecek. Devam edilsin mi?",
        "$count item(s) in the recycle bin will be permanently deleted. Continue?"
    )
    val confirmDeleteBtn get() = s("Kalıcı Sil", "Delete")

    // Image Viewer
    val zoomResetBtn get() = "1x"
    fun imageSwipeHint(idx: Int, total: Int) = s(
        "${idx + 1} / $total  •  Kaydır veya Sol/Sağ",
        "${idx + 1} / $total  •  Swipe or Left/Right"
    )

    fun categoryLabel(id: String): String = when (id) {
        "images" -> images
        "videos" -> videos
        "music" -> music
        "docs" -> documents
        "zip" -> archives
        "apks" -> allApks
        else -> otherFiles
    }
}
