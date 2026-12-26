package com.eroldizdar.dizdardosya

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import android.util.LruCache
import android.util.Size
import android.view.KeyEvent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

class TvFileManagerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            DizdarDosyaTheme {
                TvFileManagerScreen(onClose = { finishAndRemoveTask() })
            }
        }
    }
}

private enum class ClipboardMode { COPY, CUT }
private enum class FileSortMode { NAME, SIZE, DATE }
private enum class FileManagerView { DASHBOARD, BROWSER, TRASH, REMOTE, BLUETOOTH, ANALYSIS }

private enum class QuickCategory(val extensions: Set<String>) {
    IMAGES(setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")),
    VIDEOS(setOf("mp4", "mkv", "avi", "webm", "mov", "m3u8", "m3u", "ts", "flv")),
    MUSIC(setOf("mp3", "wav", "flac", "aac", "ogg", "m4a")),
    DOCUMENTS(setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml")),
    ARCHIVES(setOf("zip", "rar", "7z", "tar", "gz")),
    APKS(setOf("apk")),
    ANALYSIS(emptySet());

    fun localizedLabel(strings: AppStrings): String = when (this) {
        IMAGES -> strings.images
        VIDEOS -> strings.videos
        MUSIC -> strings.music
        DOCUMENTS -> strings.documents
        ARCHIVES -> strings.archivesFull
        APKS -> strings.allApks
        ANALYSIS -> strings.largestFilesCategory
    }
}

private fun FileSortMode.localizedLabel(strings: AppStrings): String = when (this) {
    FileSortMode.NAME -> strings.sortName
    FileSortMode.SIZE -> strings.sortSize
    FileSortMode.DATE -> strings.sortDate
}

private data class NavState(
    val view: FileManagerView,
    val category: QuickCategory?,
    val dir: File,
    val isGrid: Boolean
)

private data class DashboardTile(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val icon: String,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
private fun TvFileManagerScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var appLang by remember { mutableStateOf(LanguagePrefs.load(context)) }
    val strings = remember(appLang) { AppStrings(appLang) }
    val appLangRef = rememberUpdatedState(appLang)

    fun switchLanguage(newLang: AppLang) {
        appLang = newLang
        LanguagePrefs.save(context, newLang)
    }

    val internalRoot = remember { Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0") }
    var activeView by remember { mutableStateOf(FileManagerView.DASHBOARD) }
    var currentDir by remember { mutableStateOf(internalRoot) }
    var activeCategory by remember { mutableStateOf<QuickCategory?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var trashEntries by remember { mutableStateOf<List<TrashEntry>>(emptyList()) }
    var analysisReport by remember { mutableStateOf<StorageAnalysisReport?>(null) }
    var isScanning by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortMode by remember { mutableStateOf(FileSortMode.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var showHiddenFiles by remember { mutableStateOf(AppPrefs.loadShowHidden(context)) }
    var favorites by remember { mutableStateOf(AppPrefs.loadFavorites(context)) }
    var isGridView by remember { mutableStateOf(false) }

    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchRecursive by remember { mutableStateOf(false) }

    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMode by remember { mutableStateOf<ClipboardMode?>(null) }
    var selectedFileForMenu by remember { mutableStateOf<File?>(null) }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renamingFile by remember { mutableStateOf<File?>(null) }
    var propertiesTarget by remember { mutableStateOf<File?>(null) }
    var zipTargetFiles by remember { mutableStateOf<List<File>?>(null) }
    var confirmPermDeleteFile by remember { mutableStateOf<File?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var showNavDrawer by remember { mutableStateOf(false) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var previewImageFile by remember { mutableStateOf<File?>(null) }
    var textPreviewFile by remember { mutableStateOf<File?>(null) }

    fun copyToClipboard(label: String, text: String, toastMessage: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun toggleFavorite(dir: File) {
        val path = dir.absolutePath
        val exists = favorites.contains(path)
        favorites = if (exists) favorites - path else favorites + path
        AppPrefs.saveFavorites(context, favorites)
        Toast.makeText(
            context,
            if (exists) strings.unpinnedFavoriteMsg else strings.pinnedFavoriteMsg,
            Toast.LENGTH_SHORT
        ).show()
    }

    fun toggleHiddenFiles() {
        showHiddenFiles = !showHiddenFiles
        AppPrefs.saveShowHidden(context, showHiddenFiles)
    }

    var availableUpdate by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }

    var wifiServerUrl by remember { mutableStateOf<String?>(null) }
    var ftpServerUrl by remember { mutableStateOf<String?>(null) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val wifiServer = remember {
        LocalWifiFileServer(
            getCurrentDir = { currentDir },
            onFilesChanged = { mainHandler.post { refreshTrigger++ } },
            getAllowedRoots = { StorageRootsHelper.getStorageRoots().map { File(it.second) } },
            getLanguageCode = { appLangRef.value.code }
        )
    }
    val ftpServer = remember {
        LocalFtpServer(
            rootDir = internalRoot,
            onFilesChanged = { mainHandler.post { refreshTrigger++ } }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            wifiServer.stop()
            ftpServer.stop()
        }
    }

    // Non-blocking startup update check (silently ignores offline/unreachable)
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { UpdateChecker.checkLatestRelease() }
        if (result is UpdateCheckResult.Available) {
            availableUpdate = result.info
        }
    }

    fun checkForUpdatesManually() {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        Toast.makeText(context, strings.checkingUpdates, Toast.LENGTH_SHORT).show()
        scope.launch {
            val result = withContext(Dispatchers.IO) { UpdateChecker.checkLatestRelease() }
            isCheckingUpdate = false
            when (result) {
                is UpdateCheckResult.Available -> {
                    availableUpdate = result.info
                    showAboutDialog = false
                    showUpdateDialog = true
                }
                UpdateCheckResult.UpToDate -> {
                    Toast.makeText(context, strings.upToDateMsg, Toast.LENGTH_SHORT).show()
                }
                UpdateCheckResult.Error -> {
                    Toast.makeText(context, strings.updateCheckFailed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTrigger++ }

    val bluetoothDiscoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        refreshTrigger++
        if (result.resultCode > 0) {
            Toast.makeText(context, strings.btDiscoverableToast(result.resultCode), Toast.LENGTH_LONG).show()
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTrigger++ }

    val hasStoragePermission = remember(refreshTrigger) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !hasStoragePermission) {
            legacyPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    val storageRoots = remember(refreshTrigger, appLang) {
        StorageRootsHelper.getStorageRoots(
            internalLabel = strings.internalStorage,
            externalPrefix = strings.externalUsbPrefix
        )
    }
    val storageSummaries = remember(storageRoots, refreshTrigger) {
        storageRoots.associate { (_, path) -> path to FileOperationsHelper.getStorageSummary(path) }
    }
    val internalSummary = storageSummaries[internalRoot.absolutePath].orEmpty()
    val internalUsageFraction = remember(internalRoot, refreshTrigger) {
        runCatching {
            val st = StatFs(internalRoot.absolutePath)
            val total = st.blockCountLong * st.blockSizeLong
            val avail = st.availableBlocksLong * st.blockSizeLong
            if (total > 0L) ((total - avail).toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        }.getOrDefault(0f)
    }

    LaunchedEffect(activeView, currentDir, activeCategory, sortMode, sortAscending, showHiddenFiles, searchQuery, searchRecursive, refreshTrigger) {
        when (activeView) {
            FileManagerView.ANALYSIS -> {
                isScanning = true
                analysisReport = withContext(Dispatchers.IO) {
                    val roots = storageRoots.map { File(it.second) }
                    FileOperationsHelper.analyzeStorage(roots)
                }
                isScanning = false
            }
            FileManagerView.TRASH -> {
                trashEntries = withContext(Dispatchers.IO) { FileOperationsHelper.listTrash() }
            }
            FileManagerView.BROWSER -> {
                val cat = activeCategory
                val query = searchQuery.trim()
                if (cat != null) {
                    isScanning = true
                    entries = withContext(Dispatchers.IO) {
                        val roots = storageRoots.map { File(it.second) }
                        val found = if (cat == QuickCategory.ANALYSIS) {
                            FileOperationsHelper.findLargestFiles(roots)
                        } else {
                            FileOperationsHelper.scanStorageByExtensions(roots, cat.extensions)
                        }
                        if (query.isNotEmpty()) {
                            found.filter { it.name.contains(query, ignoreCase = true) }
                        } else {
                            found
                        }
                    }
                    isScanning = false
                } else if (searchRecursive && query.isNotEmpty()) {
                    isScanning = true
                    entries = withContext(Dispatchers.IO) {
                        FileOperationsHelper.searchFiles(currentDir, query, includeHidden = showHiddenFiles)
                    }
                    isScanning = false
                } else {
                    isScanning = false
                    entries = withContext(Dispatchers.IO) {
                        val raw = try {
                            (currentDir.listFiles() ?: emptyArray()).filter {
                                (showHiddenFiles || !it.name.startsWith(".")) &&
                                    (query.isEmpty() || it.name.contains(query, ignoreCase = true))
                            }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        val comparator = when (sortMode) {
                            FileSortMode.NAME -> if (sortAscending) {
                                compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }
                            } else {
                                compareByDescending<File> { it.isDirectory }.thenByDescending { it.name.lowercase() }
                            }
                            FileSortMode.SIZE -> if (sortAscending) {
                                compareByDescending<File> { it.isDirectory }.thenBy { it.length() }
                            } else {
                                compareByDescending<File> { it.isDirectory }.thenByDescending { it.length() }
                            }
                            FileSortMode.DATE -> if (sortAscending) {
                                compareByDescending<File> { it.isDirectory }.thenBy { it.lastModified() }
                            } else {
                                compareByDescending<File> { it.isDirectory }.thenByDescending { it.lastModified() }
                            }
                        }
                        raw.sortedWith(comparator)
                    }
                }
            }
            else -> {}
        }
    }

    val navStack = remember { mutableStateListOf<NavState>() }

    fun navigateTo(
        view: FileManagerView,
        category: QuickCategory? = null,
        dir: File = currentDir,
        grid: Boolean = isGridView
    ) {
        val sameDestination = activeView == view &&
            activeCategory == category &&
            currentDir.absolutePath == dir.absolutePath &&
            isGridView == grid
        if (!sameDestination) {
            navStack.add(NavState(activeView, activeCategory, currentDir, isGridView))
            if (navStack.size > 30) navStack.removeAt(0)
        }
        isSelectionMode = false
        selectedPaths = emptySet()
        showNavDrawer = false
        isSearchOpen = false
        searchQuery = ""
        searchRecursive = false
        activeView = view
        activeCategory = category
        currentDir = dir
        isGridView = grid
    }

    fun goHomeDashboard() {
        navStack.clear()
        isSelectionMode = false
        selectedPaths = emptySet()
        showNavDrawer = false
        isSearchOpen = false
        searchQuery = ""
        searchRecursive = false
        activeCategory = null
        activeView = FileManagerView.DASHBOARD
    }

    fun navigateBack() {
        when {
            previewImageFile != null -> previewImageFile = null
            textPreviewFile != null -> textPreviewFile = null
            confirmPermDeleteFile != null -> confirmPermDeleteFile = null
            confirmEmptyTrash -> confirmEmptyTrash = false
            zipTargetFiles != null -> zipTargetFiles = null
            propertiesTarget != null -> propertiesTarget = null
            selectedFileForMenu != null -> selectedFileForMenu = null
            showNavDrawer -> showNavDrawer = false
            showNewFolderDialog -> showNewFolderDialog = false
            renamingFile != null -> renamingFile = null
            showCloudDialog -> showCloudDialog = false
            showAboutDialog -> showAboutDialog = false
            showUpdateDialog -> showUpdateDialog = false
            isSelectionMode -> {
                isSelectionMode = false
                selectedPaths = emptySet()
            }
            isSearchOpen -> {
                isSearchOpen = false
                searchQuery = ""
                searchRecursive = false
            }
            navStack.isNotEmpty() -> {
                val prev = navStack.removeAt(navStack.lastIndex)
                activeView = prev.view
                activeCategory = prev.category
                currentDir = prev.dir
                isGridView = prev.isGrid
            }
            activeView != FileManagerView.DASHBOARD -> goHomeDashboard()
            else -> onClose()
        }
    }

    BackHandler(enabled = true) {
        navigateBack()
    }

    fun openFile(file: File, forceExternal: Boolean = false) {
        val ext = file.extension.lowercase()
        if (ext == "zip") {
            selectedFileForMenu = file
            return
        }
        if (!forceExternal && ext in IMAGE_EXTENSIONS) {
            previewImageFile = file
            return
        }
        if (!forceExternal && ext in TEXT_PREVIEW_EXTENSIONS) {
            textPreviewFile = file
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "mp4", "mkv", "avi", "webm", "m3u8", "m3u", "ts" -> "video/*"
                "mp3", "wav", "flac", "aac", "ogg" -> "audio/*"
                "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "image/*"
                "pdf" -> "application/pdf"
                "txt", "log", "json", "xml" -> "text/plain"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, strings.noAppForFile, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFilesViaSystem(files: List<File>) {
        val validFiles = files.filter { it.isFile && it.exists() }
        if (validFiles.isEmpty()) {
            Toast.makeText(context, strings.selectFileToShare, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uris = ArrayList<Uri>(validFiles.map {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
            })
            val intent = if (uris.size == 1) {
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(validFiles.first().extension.lowercase()) ?: "*/*"
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, strings.shareChooserTitle))
        } catch (e: Exception) {
            Toast.makeText(context, strings.shareFailed(e.localizedMessage), Toast.LENGTH_SHORT).show()
        }
    }

    fun requestBluetoothDiscoverable() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needed = listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
                .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
            if (needed.isNotEmpty()) {
                bluetoothPermissionLauncher.launch(needed.toTypedArray())
                return
            }
        }
        try {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            }
            bluetoothDiscoverableLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, strings.btDiscoverableUnsupported, Toast.LENGTH_LONG).show()
        }
    }

    fun openSystemBluetoothSettings() {
        val intents = listOf(
            Intent().apply { setClassName("com.android.tv.settings", "com.android.tv.settings.accessories.AddAccessoryActivity") },
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {}
        }
        Toast.makeText(context, strings.btSettingsFailed, Toast.LENGTH_SHORT).show()
    }

    fun pasteClipboard() {
        if (clipboardFiles.isEmpty()) return
        val mode = clipboardMode ?: return
        val filesToPaste = clipboardFiles.toList()
        scope.launch(Dispatchers.IO) {
            var count = 0
            for (src in filesToPaste) {
                try {
                    val dest = File(currentDir, src.name)
                    val srcCanon = src.canonicalPath
                    val destCanon = dest.canonicalPath
                    if (srcCanon == destCanon || destCanon.startsWith(srcCanon + File.separator)) {
                        continue
                    }
                    val copied = if (src.isDirectory) {
                        src.copyRecursively(dest, overwrite = true)
                    } else {
                        src.copyTo(dest, overwrite = true)
                        dest.exists()
                    }
                    if (copied) {
                        if (mode == ClipboardMode.CUT) src.deleteRecursively()
                        count++
                    }
                } catch (_: Exception) {}
            }
            withContext(Dispatchers.Main) {
                if (mode == ClipboardMode.CUT) {
                    clipboardFiles = emptyList()
                    clipboardMode = null
                }
                refreshTrigger++
                Toast.makeText(context, strings.pastedCount(count), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun toggleSelect(file: File) {
        val p = file.absolutePath
        selectedPaths = if (selectedPaths.contains(p)) selectedPaths - p else selectedPaths + p
    }

    val favoriteDirs = remember(favorites) {
        favorites.map { File(it) }.filter { it.exists() && it.isDirectory }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1024), Color(0xFF050814))))
            .safeDrawingPadding()
    ) {
        val isCompact = maxWidth < 600.dp
        val isWideScreen = maxWidth >= 840.dp
        val contentPaddingH = if (isWideScreen) 24.dp else if (isCompact) 12.dp else 16.dp
        val dashboardTileMin = when {
            isWideScreen -> 132.dp
            isCompact -> 96.dp
            else -> 112.dp
        }
        val browserGridMin = when {
            isWideScreen -> 168.dp
            isCompact -> 132.dp
            else -> 148.dp
        }

        fun openAllFilesPermissionSettings() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = "package:${context.packageName}".toUri()
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
            } else {
                legacyPermissionLauncher.launch(
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                )
            }
        }

        @Composable
        fun NavigationMenuContent(modifier: Modifier = Modifier) {
            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = modifier
            ) {
                item {
                    FileActionButton(
                        text = strings.home,
                        modifier = Modifier.fillMaxWidth(),
                        highlight = activeView == FileManagerView.DASHBOARD,
                        centerContent = false,
                        onClick = { goHomeDashboard() }
                    )
                }
                item {
                    Text(
                        text = strings.storageSection,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                    )
                }
                items(storageRoots.size) { i ->
                    val (label, path) = storageRoots[i]
                    val isActive = activeView == FileManagerView.BROWSER && activeCategory == null && currentDir.absolutePath == path
                    FileActionButton(
                        text = "💾 $label",
                        modifier = Modifier.fillMaxWidth(),
                        highlight = isActive,
                        centerContent = false,
                        onClick = { navigateTo(FileManagerView.BROWSER, category = null, dir = File(path)) }
                    )
                }
                if (favoriteDirs.isNotEmpty()) {
                    item {
                        Text(
                            text = strings.favoritesSection,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(favoriteDirs.size) { i ->
                        val favDir = favoriteDirs[i]
                        val isActive = activeView == FileManagerView.BROWSER && activeCategory == null && currentDir.absolutePath == favDir.absolutePath
                        FileActionButton(
                            text = "⭐ ${favDir.name.ifBlank { favDir.absolutePath }}",
                            modifier = Modifier.fillMaxWidth(),
                            highlight = isActive,
                            centerContent = false,
                            onClick = { navigateTo(FileManagerView.BROWSER, category = null, dir = favDir) }
                        )
                    }
                }
                item {
                    Text(
                        text = strings.categoriesSection,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                    )
                }
                val sideCategories = listOf(
                    "🖼 ${strings.images}" to QuickCategory.IMAGES,
                    "🎬 ${strings.videos}" to QuickCategory.VIDEOS,
                    "🎵 ${strings.music}" to QuickCategory.MUSIC,
                    "📄 ${strings.documents}" to QuickCategory.DOCUMENTS,
                    "🗜 ${strings.archives}" to QuickCategory.ARCHIVES,
                    "📦 ${strings.allApks}" to QuickCategory.APKS
                )
                items(sideCategories.size) { i ->
                    val (label, cat) = sideCategories[i]
                    val isActive = activeView == FileManagerView.BROWSER && activeCategory == cat
                    FileActionButton(
                        text = label,
                        modifier = Modifier.fillMaxWidth(),
                        highlight = isActive,
                        centerContent = false,
                        onClick = {
                            navigateTo(
                                FileManagerView.BROWSER,
                                category = cat,
                                grid = if (cat == QuickCategory.IMAGES) true else isGridView
                            )
                        }
                    )
                }
                item {
                    FileActionButton(
                        text = "📊 ${strings.analysis}",
                        modifier = Modifier.fillMaxWidth(),
                        highlight = activeView == FileManagerView.ANALYSIS,
                        centerContent = false,
                        onClick = { navigateTo(FileManagerView.ANALYSIS) }
                    )
                }
                item {
                    val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: internalRoot
                    val isActive = activeView == FileManagerView.BROWSER && activeCategory == null && currentDir.absolutePath == dl.absolutePath
                    FileActionButton(
                        text = "⬇ ${strings.downloads}",
                        modifier = Modifier.fillMaxWidth(),
                        highlight = isActive,
                        centerContent = false,
                        onClick = {
                            if (!dl.exists()) dl.mkdirs()
                            navigateTo(FileManagerView.BROWSER, category = null, dir = dl)
                        }
                    )
                }
                item {
                    Text(
                        text = strings.toolsSection,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                    )
                }
                item {
                    FileActionButton(
                        text = "📡 Web & FTP",
                        modifier = Modifier.fillMaxWidth(),
                        highlight = activeView == FileManagerView.REMOTE,
                        centerContent = false,
                        onClick = { navigateTo(FileManagerView.REMOTE) }
                    )
                }
                item {
                    FileActionButton(
                        text = "📶 ${strings.bluetooth}",
                        modifier = Modifier.fillMaxWidth(),
                        highlight = activeView == FileManagerView.BLUETOOTH,
                        centerContent = false,
                        onClick = { navigateTo(FileManagerView.BLUETOOTH) }
                    )
                }
                item {
                    FileActionButton(
                        text = "☁ ${strings.cloudDrive}",
                        modifier = Modifier.fillMaxWidth(),
                        centerContent = false,
                        onClick = {
                            showNavDrawer = false
                            showCloudDialog = true
                        }
                    )
                }
                item {
                    FileActionButton(
                        text = "🗑 ${strings.recycleBin}",
                        modifier = Modifier.fillMaxWidth(),
                        highlight = activeView == FileManagerView.TRASH,
                        centerContent = false,
                        onClick = { navigateTo(FileManagerView.TRASH) }
                    )
                }
                item {
                    FileActionButton(
                        text = strings.about,
                        modifier = Modifier.fillMaxWidth(),
                        centerContent = false,
                        onClick = {
                            showNavDrawer = false
                            showAboutDialog = true
                        }
                    )
                }
            }
        }

        if (activeView == FileManagerView.DASHBOARD) {
            val firstTileFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                delay(120)
                try { firstTileFocus.requestFocus() } catch (_: Exception) {}
            }

            val tiles = buildList {
                storageRoots.forEach { (label, path) ->
                    val summary = storageSummaries[path].orEmpty()
                    add(DashboardTile("root_$path", label, summary, "💾", Color(0xFFFF5252)) {
                        navigateTo(FileManagerView.BROWSER, category = null, dir = File(path))
                    })
                }
                add(DashboardTile("apks", strings.allApks, "", "📦", Color(0xFFFF9100)) {
                    navigateTo(FileManagerView.BROWSER, category = QuickCategory.APKS)
                })
                add(DashboardTile("downloads", strings.downloads, "", "⬇", Color(0xFF40C4FF)) {
                    val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: internalRoot
                    if (!dl.exists()) dl.mkdirs()
                    navigateTo(FileManagerView.BROWSER, category = null, dir = dl)
                })
                add(DashboardTile("cloud", strings.cloudDrive, "Drive / OneDrive", "☁", Color(0xFF2979FF)) {
                    showCloudDialog = true
                })
                add(DashboardTile("remote", strings.remoteManage, "Web & FTP", "📡", Color(0xFFAB47BC)) {
                    navigateTo(FileManagerView.REMOTE)
                })
                add(DashboardTile("analysis", strings.analysis, strings.analysisSubtitle, "📊", Color(0xFF00E676)) {
                    navigateTo(FileManagerView.ANALYSIS)
                })
                add(DashboardTile("images", strings.images, "", "🖼", Color(0xFFFFAB40)) {
                    navigateTo(FileManagerView.BROWSER, category = QuickCategory.IMAGES, grid = true)
                })
                add(DashboardTile("videos", strings.videos, "", "🎬", Color(0xFF29B6F6)) {
                    navigateTo(FileManagerView.BROWSER, category = QuickCategory.VIDEOS)
                })
                add(DashboardTile("music", strings.music, "", "🎵", Color(0xFFCE93D8)) {
                    navigateTo(FileManagerView.BROWSER, category = QuickCategory.MUSIC)
                })
                add(DashboardTile("docs", strings.documents, "", "📄", Color(0xFFEF5350)) {
                    navigateTo(FileManagerView.BROWSER, category = QuickCategory.DOCUMENTS)
                })
                add(DashboardTile("zip", strings.archives, "ZIP / RAR / 7Z", "🗜", Color(0xFF42A5F5)) {
                    navigateTo(FileManagerView.BROWSER, category = QuickCategory.ARCHIVES)
                })
                add(DashboardTile("bluetooth", strings.bluetooth, strings.bluetoothSubtitle, "📶", Color(0xFF448AFF)) {
                    navigateTo(FileManagerView.BLUETOOTH)
                })
                add(DashboardTile("trash", strings.recycleBin, strings.recycleBinSubtitle, "🗑", Color(0xFF90A4AE)) {
                    navigateTo(FileManagerView.TRASH)
                })
                favoriteDirs.forEach { favDir ->
                    add(
                        DashboardTile(
                            id = "fav_${favDir.absolutePath}",
                            title = favDir.name.ifBlank { favDir.absolutePath },
                            subtitle = strings.favoritesSection,
                            icon = "⭐",
                            accent = Color(0xFFFFD54F)
                        ) {
                            navigateTo(FileManagerView.BROWSER, category = null, dir = favDir)
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = contentPaddingH, vertical = 10.dp)
            ) {
                // Dashboard Header (Adaptive for Phone / Tablet / TV)
                if (isWideScreen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher),
                                contentDescription = strings.appTitle,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = strings.appTitle,
                                        color = AccentCyan,
                                        fontWeight = FontWeight.Black,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (internalSummary.isNotBlank()) {
                                    Text(
                                        text = "${strings.internalStorage}: $internalSummary",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (availableUpdate != null) {
                                FileActionButton(text = strings.updateBadge, highlight = true, onClick = { showUpdateDialog = true })
                            }
                            if (!hasStoragePermission) {
                                FileActionButton(text = strings.grantAllFilesPermission, highlight = true, onClick = { openAllFilesPermissionSettings() })
                            }
                            FileActionButton(
                                text = if (appLang == AppLang.TR) "TR | EN" else "EN | TR",
                                onClick = { switchLanguage(if (appLang == AppLang.TR) AppLang.EN else AppLang.TR) }
                            )
                            FileActionButton(text = strings.about, onClick = { showAboutDialog = true })
                            FileActionButton(text = strings.close, onClick = onClose)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_launcher),
                                    contentDescription = strings.appTitle,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = strings.appTitle,
                                        color = AccentCyan,
                                        fontWeight = FontWeight.Black,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                FileActionButton(
                                    text = if (appLang == AppLang.TR) "TR | EN" else "EN | TR",
                                    onClick = { switchLanguage(if (appLang == AppLang.TR) AppLang.EN else AppLang.TR) }
                                )
                                FileActionButton(text = "ℹ", onClick = { showAboutDialog = true })
                            }
                        }

                        if (internalSummary.isNotBlank()) {
                            Surface(
                                onClick = { navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot) },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF121A30),
                                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "💾 ${strings.internalStorage}",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = internalSummary,
                                            color = AccentCyan,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0x28FFFFFF))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(internalUsageFraction)
                                                .background(if (internalUsageFraction > 0.85f) Color(0xFFFF5252) else AccentCyan)
                                        )
                                    }
                                }
                            }
                        }

                        if (!hasStoragePermission) {
                            FileActionButton(
                                text = strings.grantAllFilesPermission,
                                highlight = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { openAllFilesPermissionSettings() }
                            )
                        }
                        if (availableUpdate != null) {
                            FileActionButton(
                                text = "${strings.updateBadge} (${availableUpdate?.latestVersion.orEmpty()})",
                                highlight = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { showUpdateDialog = true }
                            )
                        }
                    }
                }

                // Responsive Dashboard Grid (adapts to every phone, foldable, tablet, and TV width)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = dashboardTileMin),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(tiles.size, key = { tiles[it].id }) { idx ->
                        val tile = tiles[idx]
                        var isFocused by remember { mutableStateOf(false) }
                        val mod = if (idx == 0) Modifier.focusRequester(firstTileFocus) else Modifier

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                onClick = tile.onClick,
                                modifier = mod
                                    .size(if (isWideScreen) 76.dp else 68.dp)
                                    .onFocusChanged { isFocused = it.isFocused },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isFocused) tile.accent.copy(alpha = 0.30f) else Color(0xFF141C33),
                                border = BorderStroke(
                                    width = if (isFocused) 2.5.dp else 1.dp,
                                    color = if (isFocused) Color.White else tile.accent.copy(alpha = 0.40f)
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text(text = tile.icon, fontSize = if (isWideScreen) 38.sp else 32.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = tile.title,
                                color = if (isFocused) AccentCyan else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isCompact) 11.5.sp else 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            if (tile.subtitle.isNotBlank()) {
                                Text(
                                    text = tile.subtitle,
                                    color = TextSecondary,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Subtle Developer Attribution Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clickable { showAboutDialog = true },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Dizdar Dosya v${BuildConfig.VERSION_NAME}  •  Erol Dizdar  •  eroldizdar.tr",
                        color = TextSecondary.copy(alpha = 0.75f),
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                // Persistent Left Sidebar on wide screens (TV / Large Tablet / Landscape Tablet)
                if (isWideScreen) {
                    Surface(
                        color = Color(0xE0070B18),
                        border = BorderStroke(1.dp, Color(0x18FFFFFF)),
                        modifier = Modifier.width(204.dp).fillMaxHeight()
                    ) {
                        NavigationMenuContent(modifier = Modifier.fillMaxSize())
                    }
                }

                // Right Main Content Area
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeView) {
                        FileManagerView.DASHBOARD -> {}

                        FileManagerView.ANALYSIS -> {
                            val report = analysisReport
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(if (isWideScreen) 20.dp else 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        if (!isWideScreen) {
                                            FileActionButton(text = "☰", onClick = { showNavDrawer = true })
                                        }
                                        Text(
                                            strings.analysisTitle,
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Black,
                                            style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FileActionButton(text = if (isCompact) "↻" else strings.refresh, onClick = { refreshTrigger++ })
                                        FileActionButton(text = if (isCompact) "⌂" else strings.home, highlight = true, onClick = { goHomeDashboard() })
                                    }
                                }

                                if (isScanning || report == null) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = AccentCyan)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(strings.analyzingStorage, color = TextSecondary)
                                        }
                                    }
                                } else {
                                    val usedFraction = if (report.totalBytes > 0L) (report.usedBytes.toFloat() / report.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                                    val usedPct = (usedFraction * 100).toInt()
                                    val catColors = mapOf(
                                        "images" to Color(0xFFFFAB40),
                                        "videos" to Color(0xFF29B6F6),
                                        "music" to Color(0xFFCE93D8),
                                        "docs" to Color(0xFFEF5350),
                                        "zip" to Color(0xFF42A5F5),
                                        "apks" to Color(0xFFFF9100),
                                        "other" to Color(0xFF90A4AE)
                                    )

                                    @Composable
                                    fun SummaryCard() {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0xFF121A30),
                                            border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (isCompact) {
                                                    Text(
                                                        text = "${strings.usedLabel}: ${LocalWifiFileServer.formatBytes(report.usedBytes)} / ${LocalWifiFileServer.formatBytes(report.totalBytes)} ($usedPct%)",
                                                        color = TextPrimary,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    Text(
                                                        text = "${strings.freeLabel}: ${LocalWifiFileServer.formatBytes(report.freeBytes)}  •  ${report.scannedFilesCount} ${strings.fileUnit}",
                                                        color = AccentCyan,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                } else {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text(
                                                            text = "${strings.usedLabel}: ${LocalWifiFileServer.formatBytes(report.usedBytes)} / ${LocalWifiFileServer.formatBytes(report.totalBytes)} ($usedPct%)",
                                                            color = TextPrimary,
                                                            fontWeight = FontWeight.Bold,
                                                            style = MaterialTheme.typography.bodyMedium
                                                        )
                                                        Text(
                                                            text = "${strings.freeLabel}: ${LocalWifiFileServer.formatBytes(report.freeBytes)}  •  ${report.scannedFilesCount} ${strings.fileUnit}",
                                                            color = AccentCyan,
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(8.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0x28FFFFFF))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth(usedFraction)
                                                            .background(if (usedPct > 85) Color(0xFFFF5252) else AccentCyan)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    @Composable
                                    fun CategoryItemCard(cat: StorageCategoryStat) {
                                        val frac = if (report.scannedTotalBytes > 0L) (cat.totalBytes.toFloat() / report.scannedTotalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                                        val accent = catColors[cat.id] ?: AccentCyan
                                        var isFocused by remember { mutableStateOf(false) }
                                        Surface(
                                            onClick = {
                                                val targetCat = when (cat.id) {
                                                    "images" -> QuickCategory.IMAGES
                                                    "videos" -> QuickCategory.VIDEOS
                                                    "music" -> QuickCategory.MUSIC
                                                    "docs" -> QuickCategory.DOCUMENTS
                                                    "zip" -> QuickCategory.ARCHIVES
                                                    "apks" -> QuickCategory.APKS
                                                    else -> null
                                                }
                                                if (targetCat != null) {
                                                    navigateTo(
                                                        FileManagerView.BROWSER,
                                                        category = targetCat,
                                                        grid = if (targetCat == QuickCategory.IMAGES) true else isGridView
                                                    )
                                                } else {
                                                    navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot)
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().onFocusChanged { isFocused = it.isFocused },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isFocused) CardBgFocused else SearchBarBg,
                                            border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) AccentCyan else Color(0x18FFFFFF))
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Text("${cat.icon} ${strings.categoryLabel(cat.id)}", color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                                    Text("${cat.fileCount} ${strings.fileUnit}  •  ${LocalWifiFileServer.formatBytes(cat.totalBytes)}", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(4.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(Color(0x22FFFFFF))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxHeight()
                                                            .fillMaxWidth(frac)
                                                            .background(accent)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    @Composable
                                    fun LargestFileItemCard(f: File) {
                                        var isFocused by remember { mutableStateOf(false) }
                                        Surface(
                                            onClick = { openFile(f) },
                                            modifier = Modifier.fillMaxWidth().onFocusChanged { isFocused = it.isFocused },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isFocused) CardBgFocused else SearchBarBg,
                                            border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) AccentCyan else Color(0x18FFFFFF))
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Text(fileEmoji(f), fontSize = 16.sp)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(f.name, color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(f.parentFile?.name ?: "", color = TextSecondary, fontSize = 10.sp, maxLines = 1)
                                                    }
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(LocalWifiFileServer.formatBytes(f.length()), color = Color(0xFFFFAB40), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                    FileActionButton(text = "⋮", onClick = { selectedFileForMenu = f })
                                                }
                                            }
                                        }
                                    }

                                    if (isWideScreen) {
                                        SummaryCard()
                                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                                            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(strings.categoryBreakdown, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                                                    items(report.categories.size) { idx -> CategoryItemCard(report.categories[idx]) }
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("${strings.largestFilesTitle} (${report.largestFiles.size})", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                if (report.largestFiles.isEmpty()) {
                                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                        Text(strings.noLargeFiles, color = TextSecondary)
                                                    }
                                                } else {
                                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                                                        items(report.largestFiles.size, key = { report.largestFiles[it].absolutePath }) { idx -> LargestFileItemCard(report.largestFiles[idx]) }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        LazyColumn(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth().weight(1f)
                                        ) {
                                            item { SummaryCard() }
                                            item {
                                                Text(strings.categoryBreakdown, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                                            }
                                            items(report.categories.size) { idx -> CategoryItemCard(report.categories[idx]) }
                                            item {
                                                Text("${strings.largestFilesTitle} (${report.largestFiles.size})", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                                            }
                                            if (report.largestFiles.isEmpty()) {
                                                item {
                                                    Text(strings.noLargeFiles, color = TextSecondary, modifier = Modifier.padding(vertical = 12.dp))
                                                }
                                            } else {
                                                items(report.largestFiles.size, key = { report.largestFiles[it].absolutePath }) { idx ->
                                                    LargestFileItemCard(report.largestFiles[idx])
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        FileManagerView.BLUETOOTH -> {
                            @Suppress("DEPRECATION")
                            val btAdapter = remember(refreshTrigger) { runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull() }
                            val hasBtConnect = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                            val hasBtScan = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                            val btEnabled = remember(btAdapter, refreshTrigger) { runCatching { btAdapter?.isEnabled == true }.getOrDefault(false) }
                            val btName = remember(btAdapter, hasBtConnect, refreshTrigger, appLang) {
                                if (!hasBtConnect) strings.btPermissionNeeded
                                else runCatching { btAdapter?.name ?: "Android TV" }.getOrDefault("Android TV")
                            }
                            val btDiscoverable = remember(btAdapter, hasBtScan, refreshTrigger) {
                                if (!hasBtScan) false
                                else runCatching { btAdapter?.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE }.getOrDefault(false)
                            }
                            val bondedDevices = remember(btAdapter, hasBtConnect, refreshTrigger, appLang) {
                                if (!hasBtConnect || btAdapter == null) emptyList()
                                else runCatching {
                                    btAdapter.bondedDevices.map { dev ->
                                        (dev.name ?: strings.btUnknownDevice) to (dev.address ?: "")
                                    }
                                }.getOrDefault(emptyList())
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(if (isWideScreen) 20.dp else 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        if (!isWideScreen) {
                                            FileActionButton(text = "☰", onClick = { showNavDrawer = true })
                                        }
                                        Text(
                                            strings.btTitle,
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Black,
                                            style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FileActionButton(text = if (isCompact) "⌂" else strings.home, highlight = true, onClick = { goHomeDashboard() })
                                }

                                @Composable
                                fun BtStatusCard(cardModifier: Modifier) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF121A30),
                                        border = BorderStroke(1.dp, if (btEnabled) Color(0xFF448AFF) else Color(0x28FFFFFF)),
                                        modifier = cardModifier
                                    ) {
                                        val colMod = if (isWideScreen) {
                                            Modifier.padding(18.dp).verticalScroll(rememberScrollState())
                                        } else {
                                            Modifier.padding(16.dp)
                                        }
                                        Column(
                                            modifier = colMod,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(strings.btDeviceStatus, color = AccentCyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = buildString {
                                                    append("${strings.btStatusLabel}: ")
                                                    append(when {
                                                        btAdapter == null -> strings.btNoHardware
                                                        btEnabled -> strings.btOn
                                                        else -> strings.btOff
                                                    })
                                                    append("\n${strings.btDeviceName}: $btName")
                                                    append("\n${strings.btVisibility}: ")
                                                    append(if (btDiscoverable) strings.btDiscoverableOn else strings.btDiscoverableStd)
                                                },
                                                color = TextPrimary,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(text = strings.btNote, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            FileActionButton(text = strings.btMakeDiscoverable, modifier = Modifier.fillMaxWidth(), highlight = true, centerContent = false, onClick = { requestBluetoothDiscoverable() })
                                            FileActionButton(
                                                text = strings.btIncomingFiles,
                                                modifier = Modifier.fillMaxWidth(),
                                                centerContent = false,
                                                onClick = {
                                                    val candidates = listOf(
                                                        File(internalRoot, "bluetooth"),
                                                        File(internalRoot, "Download/bluetooth"),
                                                        File(internalRoot, "Bluetooth")
                                                    )
                                                    val dir = candidates.firstOrNull { it.exists() && it.isDirectory }
                                                        ?: File(internalRoot, "bluetooth").apply { mkdirs() }
                                                    navigateTo(FileManagerView.BROWSER, category = null, dir = dir)
                                                }
                                            )
                                            FileActionButton(
                                                text = strings.btSendFiles,
                                                modifier = Modifier.fillMaxWidth(),
                                                centerContent = false,
                                                onClick = {
                                                    navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot)
                                                    isSelectionMode = true
                                                    selectedPaths = emptySet()
                                                    Toast.makeText(context, strings.btSendToast, Toast.LENGTH_LONG).show()
                                                }
                                            )
                                            FileActionButton(text = strings.btFastWifiTransfer, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = { navigateTo(FileManagerView.REMOTE) })
                                            FileActionButton(text = strings.btSystemSettings, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = { openSystemBluetoothSettings() })
                                        }
                                    }
                                }

                                @Composable
                                fun BtPairedCard(cardModifier: Modifier) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF121A30),
                                        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                        modifier = cardModifier
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("${strings.btPairedDevices} (${bondedDevices.size})", color = Color(0xFF82B1FF), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                                FileActionButton(text = "↻", onClick = { refreshTrigger++ })
                                            }
                                            if (!hasBtConnect) {
                                                FileActionButton(
                                                    text = strings.btGrantPermission,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    highlight = true,
                                                    onClick = {
                                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                            bluetoothPermissionLauncher.launch(
                                                                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
                                                            )
                                                        }
                                                    }
                                                )
                                            } else if (bondedDevices.isEmpty()) {
                                                Text(strings.btNoPairedDevices, color = TextSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp))
                                            } else if (isWideScreen) {
                                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                                                    items(bondedDevices.size) { idx ->
                                                        val (name, addr) = bondedDevices[idx]
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = SearchBarBg,
                                                            border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Column(modifier = Modifier.padding(12.dp)) {
                                                                Text(name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                                if (addr.isNotBlank()) {
                                                                    Text(addr, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                    bondedDevices.forEach { (name, addr) ->
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = SearchBarBg,
                                                            border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Column(modifier = Modifier.padding(12.dp)) {
                                                                Text(name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                                if (addr.isNotBlank()) {
                                                                    Text(addr, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isWideScreen) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                                        BtStatusCard(Modifier.weight(1f).fillMaxHeight())
                                        BtPairedCard(Modifier.weight(1f).fillMaxHeight())
                                    }
                                } else {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                                    ) {
                                        BtStatusCard(Modifier.fillMaxWidth())
                                        BtPairedCard(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }

                        FileManagerView.REMOTE -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(if (isWideScreen) 20.dp else 12.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        if (!isWideScreen) {
                                            FileActionButton(text = "☰", onClick = { showNavDrawer = true })
                                        }
                                        Text(
                                            strings.remoteTitle,
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Black,
                                            style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FileActionButton(text = if (isCompact) "⌂" else strings.home, highlight = true, onClick = { goHomeDashboard() })
                                }

                                @Composable
                                fun WebTransferCard(cardModifier: Modifier) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF121A30),
                                        border = BorderStroke(1.dp, if (wifiServerUrl != null) AccentCyan else Color(0x28FFFFFF)),
                                        modifier = cardModifier
                                    ) {
                                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(strings.webTransferTitle, color = AccentCyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text(strings.webTransferDesc, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                            if (wifiServerUrl != null) {
                                                val url = wifiServerUrl.orEmpty()
                                                ServerBadge(
                                                    label = strings.webServerPrompt,
                                                    url = url,
                                                    copyLabel = strings.copyUrlBtn,
                                                    onCopy = { copyToClipboard("Web URL", url, strings.urlCopiedMsg) }
                                                )
                                            }
                                            FileActionButton(
                                                text = if (wifiServerUrl != null) strings.stopBtn else strings.startWebBtn,
                                                modifier = Modifier.fillMaxWidth(),
                                                highlight = true,
                                                onClick = {
                                                    if (wifiServerUrl != null) {
                                                        wifiServer.stop()
                                                        wifiServerUrl = null
                                                    } else {
                                                        val started = wifiServer.start()
                                                        wifiServerUrl = started
                                                        if (started == null) {
                                                            Toast.makeText(context, strings.webStartFailed, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                @Composable
                                fun FtpServerCard(cardModifier: Modifier) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF121A30),
                                        border = BorderStroke(1.dp, if (ftpServerUrl != null) AccentCyan else Color(0x28FFFFFF)),
                                        modifier = cardModifier
                                    ) {
                                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(strings.ftpTitle, color = Color(0xFFCE93D8), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text(strings.ftpDesc, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                            if (ftpServerUrl != null) {
                                                val url = ftpServerUrl.orEmpty()
                                                ServerBadge(
                                                    label = strings.ftpPrompt,
                                                    url = url,
                                                    copyLabel = strings.copyUrlBtn,
                                                    onCopy = { copyToClipboard("FTP URL", url, strings.urlCopiedMsg) }
                                                )
                                            }
                                            FileActionButton(
                                                text = if (ftpServerUrl != null) strings.stopFtpBtn else strings.startFtpBtn,
                                                modifier = Modifier.fillMaxWidth(),
                                                highlight = true,
                                                onClick = {
                                                    if (ftpServerUrl != null) {
                                                        ftpServer.stop()
                                                        ftpServerUrl = null
                                                    } else {
                                                        val started = ftpServer.start()
                                                        ftpServerUrl = started
                                                        if (started == null) {
                                                            Toast.makeText(context, strings.ftpStartFailed, Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                if (isWideScreen) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                                        WebTransferCard(Modifier.weight(1f))
                                        FtpServerCard(Modifier.weight(1f))
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                                        WebTransferCard(Modifier.fillMaxWidth())
                                        FtpServerCard(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }

                        FileManagerView.TRASH -> {
                            Column(modifier = Modifier.fillMaxSize().padding(if (isWideScreen) 18.dp else 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        if (!isWideScreen) {
                                            FileActionButton(text = "☰", onClick = { showNavDrawer = true })
                                        }
                                        FileActionButton(text = if (isCompact) "⌂" else strings.home, onClick = { goHomeDashboard() })
                                        Text(
                                            "${strings.trashTitle} (${trashEntries.size})",
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Black,
                                            style = if (isCompact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (trashEntries.isNotEmpty()) {
                                        FileActionButton(
                                            text = if (isCompact) "🗑" else strings.emptyTrashBtn,
                                            highlight = true,
                                            onClick = { confirmEmptyTrash = true }
                                        )
                                    }
                                }

                                if (trashEntries.isEmpty()) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(strings.trashEmptyMsg, color = TextSecondary)
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                                        items(trashEntries.size, key = { trashEntries[it].trashFile.absolutePath }) { idx ->
                                            val item = trashEntries[idx]
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = SearchBarBg,
                                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                if (isCompact) {
                                                    Column(
                                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Column {
                                                            Text(item.originalName, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            Text(item.originalPath.ifBlank { strings.unknownOldPath }, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                            FileActionButton(text = strings.restoreBtn, highlight = true, modifier = Modifier.weight(1f), onClick = {
                                                                scope.launch(Dispatchers.IO) {
                                                                    val ok = FileOperationsHelper.restoreFromTrash(item)
                                                                    withContext(Dispatchers.Main) {
                                                                        refreshTrigger++
                                                                        Toast.makeText(context, if (ok) strings.restoredMsg(item.originalName) else strings.restoreFailed, Toast.LENGTH_SHORT).show()
                                                                    }
                                                                }
                                                            })
                                                            FileActionButton(text = strings.deletePermBtn, modifier = Modifier.weight(1f), onClick = {
                                                                scope.launch(Dispatchers.IO) {
                                                                    FileOperationsHelper.deleteFromTrashPermanently(item)
                                                                    withContext(Dispatchers.Main) { refreshTrigger++ }
                                                                }
                                                            })
                                                        }
                                                    }
                                                } else {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(item.originalName, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            Text(item.originalPath.ifBlank { strings.unknownOldPath }, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            FileActionButton(text = strings.restoreBtn, highlight = true, onClick = {
                                                                scope.launch(Dispatchers.IO) {
                                                                    val ok = FileOperationsHelper.restoreFromTrash(item)
                                                                    withContext(Dispatchers.Main) {
                                                                        refreshTrigger++
                                                                        Toast.makeText(context, if (ok) strings.restoredMsg(item.originalName) else strings.restoreFailed, Toast.LENGTH_SHORT).show()
                                                                    }
                                                                }
                                                            })
                                                            FileActionButton(text = strings.deletePermBtn, onClick = {
                                                                scope.launch(Dispatchers.IO) {
                                                                    FileOperationsHelper.deleteFromTrashPermanently(item)
                                                                    withContext(Dispatchers.Main) { refreshTrigger++ }
                                                                }
                                                            })
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        @OptIn(ExperimentalFoundationApi::class)
                        FileManagerView.BROWSER -> {
                            Column(modifier = Modifier.fillMaxSize().padding(horizontal = if (isWideScreen) 18.dp else 10.dp, vertical = 10.dp)) {
                                // Browser Top Bar (Adaptive for Phone / Tablet / TV)
                                if (isSelectionMode) {
                                    val selectedFiles = entries.filter { selectedPaths.contains(it.absolutePath) }
                                    if (isWideScreen) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(strings.selectedCount(selectedFiles.size), color = AccentCyan, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                                            FileActionButton(
                                                text = if (selectedPaths.size == entries.size && entries.isNotEmpty()) strings.clearSel else strings.selectAll,
                                                onClick = {
                                                    selectedPaths = if (selectedPaths.size == entries.size) emptySet() else entries.map { it.absolutePath }.toSet()
                                                }
                                            )
                                            FileActionButton(text = strings.copyBtn, highlight = selectedFiles.isNotEmpty(), onClick = {
                                                if (selectedFiles.isNotEmpty()) {
                                                    clipboardFiles = selectedFiles
                                                    clipboardMode = ClipboardMode.COPY
                                                    isSelectionMode = false
                                                    selectedPaths = emptySet()
                                                    Toast.makeText(context, strings.copiedCount(selectedFiles.size), Toast.LENGTH_SHORT).show()
                                                }
                                            })
                                            FileActionButton(text = strings.cutBtn, onClick = {
                                                if (selectedFiles.isNotEmpty()) {
                                                    clipboardFiles = selectedFiles
                                                    clipboardMode = ClipboardMode.CUT
                                                    isSelectionMode = false
                                                    selectedPaths = emptySet()
                                                    Toast.makeText(context, strings.cutCount(selectedFiles.size), Toast.LENGTH_SHORT).show()
                                                }
                                            })
                                            FileActionButton(text = strings.zipShortBtn, onClick = {
                                                if (selectedFiles.isNotEmpty()) {
                                                    zipTargetFiles = selectedFiles
                                                }
                                            })
                                            FileActionButton(text = strings.shareBtn, onClick = { shareFilesViaSystem(selectedFiles) })
                                            FileActionButton(text = strings.moveToTrashBtn, onClick = {
                                                val targets = selectedFiles.toList()
                                                isSelectionMode = false
                                                selectedPaths = emptySet()
                                                scope.launch(Dispatchers.IO) {
                                                    var count = 0
                                                    targets.forEach { if (FileOperationsHelper.moveToTrash(it)) count++ }
                                                    withContext(Dispatchers.Main) {
                                                        refreshTrigger++
                                                        Toast.makeText(context, strings.trashedCount(count), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            })
                                            FileActionButton(text = "✕", onClick = {
                                                isSelectionMode = false
                                                selectedPaths = emptySet()
                                            })
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(strings.selectedCount(selectedFiles.size), color = AccentCyan, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                                                FileActionButton(
                                                    text = if (selectedPaths.size == entries.size && entries.isNotEmpty()) strings.clearSel else strings.selectAll,
                                                    onClick = {
                                                        selectedPaths = if (selectedPaths.size == entries.size) emptySet() else entries.map { it.absolutePath }.toSet()
                                                    }
                                                )
                                                FileActionButton(text = "✕", onClick = {
                                                    isSelectionMode = false
                                                    selectedPaths = emptySet()
                                                })
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                FileActionButton(text = strings.copyBtn, highlight = selectedFiles.isNotEmpty(), onClick = {
                                                    if (selectedFiles.isNotEmpty()) {
                                                        clipboardFiles = selectedFiles
                                                        clipboardMode = ClipboardMode.COPY
                                                        isSelectionMode = false
                                                        selectedPaths = emptySet()
                                                        Toast.makeText(context, strings.copiedCount(selectedFiles.size), Toast.LENGTH_SHORT).show()
                                                    }
                                                })
                                                FileActionButton(text = strings.cutBtn, onClick = {
                                                    if (selectedFiles.isNotEmpty()) {
                                                        clipboardFiles = selectedFiles
                                                        clipboardMode = ClipboardMode.CUT
                                                        isSelectionMode = false
                                                        selectedPaths = emptySet()
                                                        Toast.makeText(context, strings.cutCount(selectedFiles.size), Toast.LENGTH_SHORT).show()
                                                    }
                                                })
                                                FileActionButton(text = strings.zipShortBtn, onClick = {
                                                    if (selectedFiles.isNotEmpty()) {
                                                        zipTargetFiles = selectedFiles
                                                    }
                                                })
                                                FileActionButton(text = strings.shareBtn, onClick = { shareFilesViaSystem(selectedFiles) })
                                                FileActionButton(text = strings.moveToTrashBtn, onClick = {
                                                    val targets = selectedFiles.toList()
                                                    isSelectionMode = false
                                                    selectedPaths = emptySet()
                                                    scope.launch(Dispatchers.IO) {
                                                        var count = 0
                                                        targets.forEach { if (FileOperationsHelper.moveToTrash(it)) count++ }
                                                        withContext(Dispatchers.Main) {
                                                            refreshTrigger++
                                                            Toast.makeText(context, strings.trashedCount(count), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                })
                                            }
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (!isWideScreen) {
                                                FileActionButton(text = "☰", onClick = { showNavDrawer = true })
                                            }
                                            FileActionButton(text = if (isCompact) "⌂" else strings.home, highlight = true, onClick = { goHomeDashboard() })
                                            FileActionButton(text = if (isCompact) "←" else strings.back, onClick = { navigateBack() })
                                            Text(
                                                text = activeCategory?.localizedLabel(strings) ?: currentDir.name.ifBlank { currentDir.absolutePath },
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            FileActionButton(
                                                text = if (isCompact) "🔍" else strings.searchBtn,
                                                highlight = isSearchOpen,
                                                onClick = {
                                                    if (isSearchOpen) {
                                                        isSearchOpen = false
                                                        searchQuery = ""
                                                        searchRecursive = false
                                                    } else {
                                                        isSearchOpen = true
                                                    }
                                                }
                                            )
                                            FileActionButton(text = "↻", onClick = { refreshTrigger++ })
                                        }

                                        // Clickable Breadcrumb Bar
                                        if (activeCategory == null) {
                                            val rootMatch = storageRoots.firstOrNull { (_, p) ->
                                                currentDir.absolutePath == p || currentDir.absolutePath.startsWith("$p/")
                                            }
                                            val baseLabel = rootMatch?.first ?: "/"
                                            val basePath = rootMatch?.second ?: "/"
                                            val relParts = if (rootMatch != null) {
                                                currentDir.absolutePath.removePrefix(basePath).trim('/').split('/').filter { it.isNotBlank() }
                                            } else {
                                                currentDir.absolutePath.trim('/').split('/').filter { it.isNotBlank() }
                                            }
                                            val crumbs = buildList<Pair<String, File>> {
                                                add(baseLabel to File(basePath))
                                                var running = basePath.trimEnd('/')
                                                for (part in relParts) {
                                                    running = "$running/$part"
                                                    add(part to File(running))
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                crumbs.forEachIndexed { i, (label, targetDir) ->
                                                    val isLast = i == crumbs.lastIndex
                                                    if (i > 0) {
                                                        Text("›", color = TextSecondary, fontSize = 13.sp)
                                                    }
                                                    Surface(
                                                        onClick = {
                                                            if (!isLast) {
                                                                navigateTo(FileManagerView.BROWSER, category = null, dir = targetDir)
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = if (isLast) Color(0x2800E5FF) else Color(0x18FFFFFF),
                                                        border = BorderStroke(1.dp, if (isLast) AccentCyan else Color(0x18FFFFFF))
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            color = if (isLast) AccentCyan else TextPrimary,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Expandable Search Bar
                                        if (isSearchOpen) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = searchQuery,
                                                    onValueChange = { searchQuery = it },
                                                    placeholder = { Text(strings.searchPlaceholder, color = TextSecondary, fontSize = 13.sp) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = TextPrimary,
                                                        unfocusedTextColor = TextPrimary,
                                                        focusedBorderColor = AccentCyan,
                                                        unfocusedBorderColor = Color(0x33FFFFFF)
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (activeCategory == null) {
                                                    FileActionButton(
                                                        text = if (isCompact) "⋯" else strings.searchSubfolders,
                                                        highlight = searchRecursive,
                                                        onClick = { searchRecursive = !searchRecursive }
                                                    )
                                                }
                                                FileActionButton(
                                                    text = "✕",
                                                    onClick = {
                                                        if (searchQuery.isNotEmpty()) {
                                                            searchQuery = ""
                                                        } else {
                                                            isSearchOpen = false
                                                            searchRecursive = false
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        // Scrollable Browser Action Bar
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (clipboardFiles.isNotEmpty() && activeCategory == null) {
                                                FileActionButton(text = strings.pasteBtn(clipboardFiles.size), highlight = true, onClick = { pasteClipboard() })
                                            }
                                            FileActionButton(text = strings.selectBtn, onClick = {
                                                isSelectionMode = true
                                                selectedPaths = emptySet()
                                            })
                                            if (activeCategory == null) {
                                                FileActionButton(
                                                    text = "⇅ ${sortMode.localizedLabel(strings)}",
                                                    onClick = {
                                                        val modes = FileSortMode.entries
                                                        sortMode = modes[(modes.indexOf(sortMode) + 1) % modes.size]
                                                    }
                                                )
                                                FileActionButton(
                                                    text = if (sortAscending) strings.sortAsc else strings.sortDesc,
                                                    onClick = { sortAscending = !sortAscending }
                                                )
                                            }
                                            FileActionButton(text = if (isGridView) strings.listView else strings.gridView, onClick = { isGridView = !isGridView })
                                            if (activeCategory == null) {
                                                FileActionButton(text = strings.newFolderBtn, onClick = { showNewFolderDialog = true })
                                                FileActionButton(
                                                    text = if (showHiddenFiles) strings.hiddenOn else strings.hiddenOff,
                                                    highlight = showHiddenFiles,
                                                    onClick = { toggleHiddenFiles() }
                                                )
                                            }
                                        }
                                    }
                                }

                                // File List / Grid
                                if (isScanning) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = AccentCyan)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(strings.scanningFiles, color = TextSecondary)
                                        }
                                    }
                                } else if (entries.isEmpty()) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = when {
                                                searchQuery.isNotBlank() -> strings.searchNoResults
                                                activeCategory != null -> strings.noCategoryFiles
                                                else -> strings.emptyFolder
                                            },
                                            color = TextSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else if (isGridView) {
                                    LazyVerticalGrid(
                                        columns = GridCells.Adaptive(minSize = browserGridMin),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(entries.size, key = { entries[it].absolutePath }) { idx ->
                                            val file = entries[idx]
                                            val isSelected = selectedPaths.contains(file.absolutePath)
                                            var isFocused by remember { mutableStateOf(false) }
                                            val shape = RoundedCornerShape(12.dp)
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(shape)
                                                    .onFocusChanged { isFocused = it.isFocused }
                                                    .combinedClickable(
                                                        onClick = {
                                                            if (isSelectionMode) toggleSelect(file)
                                                            else if (file.isDirectory) { navigateTo(FileManagerView.BROWSER, category = null, dir = file) }
                                                            else openFile(file)
                                                        },
                                                        onLongClick = { selectedFileForMenu = file }
                                                    )
                                                    .onKeyEvent { ev ->
                                                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                                                            selectedFileForMenu = file
                                                            true
                                                        } else false
                                                    },
                                                shape = shape,
                                                color = when {
                                                    isSelected -> Color(0x3300E5FF)
                                                    isFocused -> CardBgFocused
                                                    else -> SearchBarBg
                                                },
                                                border = BorderStroke(if (isFocused || isSelected) 2.dp else 1.dp, if (isFocused || isSelected) AccentCyan else Color(0x18FFFFFF))
                                            ) {
                                                val isMediaThumb = isThumbnailSupported(file)
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    if (isMediaThumb) {
                                                        Column(modifier = Modifier.fillMaxSize()) {
                                                            FileThumbnailBox(
                                                                file = file,
                                                                emojiSize = 30.sp,
                                                                modifier = Modifier.fillMaxWidth().weight(1f)
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .background(Color(0xCC060913))
                                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                                            ) {
                                                                Text(
                                                                    text = file.name,
                                                                    color = if (isFocused) AccentCyan else TextPrimary,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontSize = 11.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    textAlign = TextAlign.Center,
                                                                    modifier = Modifier.fillMaxWidth()
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        Column(
                                                            modifier = Modifier.align(Alignment.Center).padding(8.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally
                                                        ) {
                                                            Text(fileEmoji(file), fontSize = 32.sp)
                                                            Spacer(modifier = Modifier.height(6.dp))
                                                            Text(
                                                                file.name,
                                                                color = if (isFocused) AccentCyan else TextPrimary,
                                                                fontWeight = FontWeight.Bold,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                    }
                                                    if (isSelectionMode) {
                                                        Text(
                                                            text = if (isSelected) "☑" else "☐",
                                                            color = if (isSelected) AccentCyan else Color.White,
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(6.dp)
                                                                .background(Color(0xAA000000), RoundedCornerShape(4.dp))
                                                                .padding(horizontal = 3.dp)
                                                        )
                                                    } else {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(4.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(Color(0x99060913))
                                                                .clickable { selectedFileForMenu = file }
                                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                                        ) {
                                                            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                                        items(entries.size, key = { entries[it].absolutePath }) { idx ->
                                            val file = entries[idx]
                                            val isSelected = selectedPaths.contains(file.absolutePath)
                                            var isFocused by remember { mutableStateOf(false) }
                                            val shape = RoundedCornerShape(10.dp)
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(shape)
                                                    .onFocusChanged { isFocused = it.isFocused }
                                                    .combinedClickable(
                                                        onClick = {
                                                            if (isSelectionMode) toggleSelect(file)
                                                            else if (file.isDirectory) { navigateTo(FileManagerView.BROWSER, category = null, dir = file) }
                                                            else openFile(file)
                                                        },
                                                        onLongClick = { selectedFileForMenu = file }
                                                    )
                                                    .onKeyEvent { ev ->
                                                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                                                            selectedFileForMenu = file
                                                            true
                                                        } else false
                                                    },
                                                shape = shape,
                                                color = when {
                                                    isSelected -> Color(0x3300E5FF)
                                                    isFocused -> CardBgFocused
                                                    else -> SearchBarBg
                                                },
                                                border = BorderStroke(if (isFocused || isSelected) 1.5.dp else 1.dp, if (isFocused || isSelected) AccentCyan else Color(0x18FFFFFF))
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                        if (isSelectionMode) {
                                                            Text(if (isSelected) "☑" else "☐", color = if (isSelected) AccentCyan else TextSecondary, fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
                                                        }
                                                        if (isThumbnailSupported(file)) {
                                                            FileThumbnailBox(
                                                                file = file,
                                                                emojiSize = 18.sp,
                                                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(6.dp))
                                                            )
                                                        } else {
                                                            Text(fileEmoji(file), fontSize = 18.sp)
                                                        }
                                                        Spacer(modifier = Modifier.width(12.dp))
                                                        Column {
                                                            Text(file.name, color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            if (activeCategory != null) {
                                                                Text(file.parentFile?.name ?: "", color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                            }
                                                        }
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                        Text(if (file.isDirectory) strings.folderLabel else LocalWifiFileServer.formatBytes(file.length()), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                                        if (!isSelectionMode) {
                                                            FileActionButton(text = "⋮", onClick = { selectedFileForMenu = file })
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Built-in Full-Screen Image Viewer Overlay (Touch Pinch/Zoom/Pan/Swipe + D-pad Left/Right)
        val currentPreview = previewImageFile
        if (currentPreview != null) {
            val imageList = remember(entries) {
                entries.filter { it.isFile && it.extension.lowercase() in IMAGE_EXTENSIONS }
            }
            val currentIdx = imageList.indexOfFirst { it.absolutePath == currentPreview.absolutePath }
            var bitmap by remember(currentPreview.absolutePath) { mutableStateOf<Bitmap?>(null) }
            var isLoadingBitmap by remember(currentPreview.absolutePath) { mutableStateOf(true) }
            var scale by remember(currentPreview.absolutePath) { mutableFloatStateOf(1f) }
            var offset by remember(currentPreview.absolutePath) { mutableStateOf(Offset.Zero) }
            val viewerFocus = remember { FocusRequester() }

            LaunchedEffect(currentPreview.absolutePath) {
                isLoadingBitmap = true
                bitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(currentPreview, 1920, 1080) }
                isLoadingBitmap = false
            }
            LaunchedEffect(Unit) {
                delay(60)
                runCatching { viewerFocus.requestFocus() }
            }

            fun showPrevImage() {
                if (imageList.size > 1 && currentIdx >= 0) {
                    previewImageFile = imageList[(currentIdx - 1 + imageList.size) % imageList.size]
                }
            }

            fun showNextImage() {
                if (imageList.size > 1 && currentIdx >= 0) {
                    previewImageFile = imageList[(currentIdx + 1) % imageList.size]
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF804060D))
                    .focusRequester(viewerFocus)
                    .focusable()
                    .onKeyEvent { ev ->
                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                            when (ev.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_RIGHT -> { showNextImage(); true }
                                KeyEvent.KEYCODE_DPAD_LEFT -> { showPrevImage(); true }
                                else -> false
                            }
                        } else false
                    }
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = currentPreview.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 60.dp, bottom = 74.dp, start = 12.dp, end = 12.dp)
                            .pointerInput(currentPreview.absolutePath) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.05f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            scale = 2.5f
                                        }
                                    }
                                )
                            }
                            .pointerInput(currentPreview.absolutePath) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = newScale
                                    offset = if (newScale > 1.01f) {
                                        Offset(
                                            x = (offset.x + pan.x).coerceIn(-600f * (newScale - 1f), 600f * (newScale - 1f)),
                                            y = (offset.y + pan.y).coerceIn(-600f * (newScale - 1f), 600f * (newScale - 1f))
                                        )
                                    } else {
                                        Offset.Zero
                                    }
                                }
                            }
                            .pointerInput(currentPreview.absolutePath, scale, imageList.size, currentIdx) {
                                if (scale <= 1.05f && imageList.size > 1) {
                                    var totalDrag = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { totalDrag = 0f },
                                        onDragEnd = {
                                            if (totalDrag < -110f) showNextImage()
                                            else if (totalDrag > 110f) showPrevImage()
                                        },
                                        onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount }
                                    )
                                }
                            }
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                } else if (isLoadingBitmap) {
                    CircularProgressIndicator(color = AccentCyan, modifier = Modifier.align(Alignment.Center))
                } else {
                    Text(text = strings.imageLoadError, color = TextSecondary, modifier = Modifier.align(Alignment.Center))
                }

                // Image Viewer Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color(0xCC060913))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = currentPreview.name,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val posText = if (currentIdx >= 0 && imageList.size > 1) {
                            strings.imageSwipeHint(currentIdx, imageList.size)
                        } else {
                            LocalWifiFileServer.formatBytes(currentPreview.length())
                        }
                        Text(text = posText, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    FileActionButton(text = "✕", highlight = true, onClick = { previewImageFile = null })
                }

                // Image Viewer Bottom Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xCC060913))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (imageList.size > 1 && currentIdx >= 0) {
                        FileActionButton(text = if (isCompact) "◀" else strings.prevBtn, onClick = { showPrevImage() })
                        FileActionButton(text = if (isCompact) "▶" else strings.nextBtn, onClick = { showNextImage() })
                    }
                    if (scale > 1.05f) {
                        FileActionButton(text = strings.zoomResetBtn, onClick = { scale = 1f; offset = Offset.Zero })
                    }
                    FileActionButton(text = if (isCompact) "📤" else strings.shareBtn, onClick = {
                        shareFilesViaSystem(listOf(currentPreview))
                    })
                    FileActionButton(text = if (isCompact) "↗" else strings.openExternalBtn, onClick = {
                        val target = currentPreview
                        previewImageFile = null
                        openFile(target, forceExternal = true)
                    })
                }
            }
        }

        // Built-in Text / Code Viewer Overlay
        val currentTextFile = textPreviewFile
        if (currentTextFile != null) {
            var content by remember(currentTextFile.absolutePath) { mutableStateOf("") }
            var truncated by remember(currentTextFile.absolutePath) { mutableStateOf(false) }
            var failed by remember(currentTextFile.absolutePath) { mutableStateOf(false) }
            var loading by remember(currentTextFile.absolutePath) { mutableStateOf(true) }

            LaunchedEffect(currentTextFile.absolutePath) {
                loading = true
                failed = false
                val res = withContext(Dispatchers.IO) { FileOperationsHelper.readTextPreview(currentTextFile) }
                res.fold(
                    onSuccess = { (txt, isCut) -> content = txt; truncated = isCut },
                    onFailure = { failed = true }
                )
                loading = false
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF8060A16))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xE60B1124))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(currentTextFile.name, color = AccentCyan, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(LocalWifiFileServer.formatBytes(currentTextFile.length()), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!loading && !failed) {
                            FileActionButton(text = if (isCompact) "📋" else strings.copyAllBtn, onClick = {
                                copyToClipboard(currentTextFile.name, content, strings.copiedToClipboard)
                            })
                        }
                        FileActionButton(text = if (isCompact) "↗" else strings.openExternalBtn, onClick = {
                            val target = currentTextFile
                            textPreviewFile = null
                            openFile(target, forceExternal = true)
                        })
                        FileActionButton(text = "✕", highlight = true, onClick = { textPreviewFile = null })
                    }
                }
                if (truncated) {
                    Text(
                        text = strings.textTruncatedNote,
                        color = Color(0xFFFFAB40),
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth().background(Color(0x28FFAB40)).padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                when {
                    loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentCyan)
                    }
                    failed -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(strings.textLoadError, color = TextSecondary)
                    }
                    else -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = content,
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        // Responsive Navigation Drawer Dialog (Phones & Small Tablets)
        if (showNavDrawer) {
            Dialog(
                onDismissRequest = { showNavDrawer = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF8080D1C),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.fillMaxWidth(0.88f).widthIn(max = 340.dp).fillMaxHeight(0.86f)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.navMenuTitle, color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                            FileActionButton(text = "✕", onClick = { showNavDrawer = false })
                        }
                        NavigationMenuContent(modifier = Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }

        // File Context Menu Dialog
        val menuFile = selectedFileForMenu
        if (menuFile != null) {
            val isPinned = menuFile.isDirectory && favorites.contains(menuFile.absolutePath)
            val isTextFile = menuFile.isFile && menuFile.extension.lowercase() in TEXT_PREVIEW_EXTENSIONS
            Dialog(
                onDismissRequest = { selectedFileForMenu = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 380.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(menuFile.name, color = AccentCyan, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (menuFile.extension.equals("zip", ignoreCase = true)) {
                            FileActionButton(text = strings.unzipHere, modifier = Modifier.fillMaxWidth(), highlight = true, centerContent = false, onClick = {
                                val targetParent = menuFile.parentFile ?: currentDir
                                selectedFileForMenu = null
                                scope.launch(Dispatchers.IO) {
                                    val res = FileOperationsHelper.unzipFile(menuFile, targetParent)
                                    withContext(Dispatchers.Main) {
                                        refreshTrigger++
                                        res.fold(
                                            onSuccess = { outDir -> Toast.makeText(context, strings.extractedMsg(outDir.name), Toast.LENGTH_LONG).show() },
                                            onFailure = { err -> Toast.makeText(context, strings.zipErrorMsg(err.localizedMessage), Toast.LENGTH_LONG).show() }
                                        )
                                    }
                                }
                            })
                        }
                        if (isTextFile) {
                            FileActionButton(text = strings.openTextViewerBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                                val target = menuFile
                                selectedFileForMenu = null
                                textPreviewFile = target
                            })
                        }
                        if (menuFile.isDirectory) {
                            FileActionButton(
                                text = if (isPinned) strings.unpinFavoriteBtn else strings.pinFavoriteBtn,
                                modifier = Modifier.fillMaxWidth(),
                                centerContent = false,
                                onClick = {
                                    val target = menuFile
                                    selectedFileForMenu = null
                                    toggleFavorite(target)
                                }
                            )
                        }
                        FileActionButton(text = strings.propertiesBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            val target = menuFile
                            selectedFileForMenu = null
                            propertiesTarget = target
                        })
                        FileActionButton(text = strings.compressZipBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            val target = menuFile
                            selectedFileForMenu = null
                            zipTargetFiles = listOf(target)
                        })
                        FileActionButton(text = strings.shareContextBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            selectedFileForMenu = null
                            shareFilesViaSystem(listOf(menuFile))
                        })
                        FileActionButton(text = strings.copyBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            clipboardFiles = listOf(menuFile)
                            clipboardMode = ClipboardMode.COPY
                            selectedFileForMenu = null
                            Toast.makeText(context, strings.copiedSingle(menuFile.name), Toast.LENGTH_SHORT).show()
                        })
                        FileActionButton(text = strings.cutMoveBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            clipboardFiles = listOf(menuFile)
                            clipboardMode = ClipboardMode.CUT
                            selectedFileForMenu = null
                            Toast.makeText(context, strings.cutSingle(menuFile.name), Toast.LENGTH_SHORT).show()
                        })
                        FileActionButton(text = strings.renameBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            renamingFile = menuFile
                            selectedFileForMenu = null
                        })
                        FileActionButton(text = strings.moveToTrashContextBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            val target = menuFile
                            selectedFileForMenu = null
                            scope.launch(Dispatchers.IO) {
                                val ok = FileOperationsHelper.moveToTrash(target)
                                withContext(Dispatchers.Main) {
                                    refreshTrigger++
                                    Toast.makeText(context, if (ok) strings.movedToTrashOk else strings.moveFailed, Toast.LENGTH_SHORT).show()
                                }
                            }
                        })
                        FileActionButton(text = strings.permDeleteContextBtn, modifier = Modifier.fillMaxWidth(), centerContent = false, onClick = {
                            val target = menuFile
                            selectedFileForMenu = null
                            confirmPermDeleteFile = target
                        })
                        FileActionButton(text = strings.cancelBtn, modifier = Modifier.fillMaxWidth(), onClick = { selectedFileForMenu = null })
                    }
                }
            }
        }

        // File / Folder Properties Dialog
        val propsFile = propertiesTarget
        if (propsFile != null) {
            var props by remember(propsFile.absolutePath) { mutableStateOf<FileProperties?>(null) }
            LaunchedEffect(propsFile.absolutePath) {
                props = withContext(Dispatchers.IO) { FileOperationsHelper.computeProperties(propsFile) }
            }
            Dialog(
                onDismissRequest = { propertiesTarget = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(strings.propertiesTitle, color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        val p = props
                        if (p == null) {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = AccentCyan)
                            }
                        } else {
                            val modDate = remember(p.lastModified) {
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(p.lastModified))
                            }
                            val perms = buildString {
                                append(if (p.canRead) "R" else "-")
                                append(if (p.canWrite) "W" else "-")
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SearchBarBg,
                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${strings.propName}: ${p.name}", color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.propType}: ${if (p.isDirectory) strings.typeFolder else strings.typeFile}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.propSize}: ${LocalWifiFileServer.formatBytes(p.sizeBytes)} (${p.sizeBytes} B)", color = AccentCyan, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    if (p.isDirectory) {
                                        Text("${strings.propContentsLabel}: ${strings.propContents(p.fileCount, p.folderCount)}", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("${strings.propModified}: $modDate", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.propPermissions}: $perms", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.propPath}: ${p.path}", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            FileActionButton(text = strings.copyPathBtn, modifier = Modifier.fillMaxWidth(), highlight = true, onClick = {
                                copyToClipboard(p.name, p.path, strings.pathCopiedMsg)
                            })
                        }
                        FileActionButton(text = strings.closePlain, modifier = Modifier.fillMaxWidth(), onClick = { propertiesTarget = null })
                    }
                }
            }
        }

        // ZIP Name Input Dialog
        val pendingZip = zipTargetFiles
        if (pendingZip != null && pendingZip.isNotEmpty()) {
            val defaultZipName = if (pendingZip.size == 1) {
                "${pendingZip.first().nameWithoutExtension.ifBlank { pendingZip.first().name }}.zip"
            } else {
                "DizdarArchive.zip"
            }
            SimpleTextInputDialog(
                title = strings.zipNameTitle,
                initialValue = defaultZipName,
                placeholder = strings.zipNameHint,
                saveText = strings.saveBtn,
                cancelText = strings.cancelBtn,
                onConfirm = { archiveName ->
                    val targets = pendingZip.toList()
                    val destDir = targets.first().parentFile ?: currentDir
                    zipTargetFiles = null
                    isSelectionMode = false
                    selectedPaths = emptySet()
                    scope.launch(Dispatchers.IO) {
                        val res = FileOperationsHelper.zipFiles(targets, destDir, archiveName)
                        withContext(Dispatchers.Main) {
                            refreshTrigger++
                            res.fold(
                                onSuccess = { zf -> Toast.makeText(context, strings.zipCreatedMsg(zf.name), Toast.LENGTH_LONG).show() },
                                onFailure = { err -> Toast.makeText(context, strings.zipCreateFailed(err.localizedMessage), Toast.LENGTH_LONG).show() }
                            )
                        }
                    }
                },
                onDismiss = { zipTargetFiles = null }
            )
        }

        // Permanent Delete Confirmation Dialog
        val deleteTarget = confirmPermDeleteFile
        if (deleteTarget != null) {
            Dialog(
                onDismissRequest = { confirmPermDeleteFile = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, Color(0xFFFF5252)),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 380.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(strings.confirmDeleteTitle, color = Color(0xFFFF5252), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        Text(strings.confirmPermDeleteMsg(deleteTarget.name), color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                FileActionButton(text = strings.confirmDeleteBtn, modifier = Modifier.fillMaxWidth(), highlight = true, onClick = {
                                    val target = deleteTarget
                                    confirmPermDeleteFile = null
                                    scope.launch(Dispatchers.IO) {
                                        val ok = runCatching { target.deleteRecursively() }.getOrDefault(false)
                                        withContext(Dispatchers.Main) {
                                            refreshTrigger++
                                            Toast.makeText(context, if (ok) strings.permDeletedOk else strings.deleteFailed, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                })
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                FileActionButton(text = strings.cancelBtn, modifier = Modifier.fillMaxWidth(), onClick = { confirmPermDeleteFile = null })
                            }
                        }
                    }
                }
            }
        }

        // Empty Trash Confirmation Dialog
        if (confirmEmptyTrash) {
            Dialog(
                onDismissRequest = { confirmEmptyTrash = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, Color(0xFFFF5252)),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 380.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(strings.confirmDeleteTitle, color = Color(0xFFFF5252), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        Text(strings.confirmEmptyTrashMsg(trashEntries.size), color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                FileActionButton(text = strings.confirmDeleteBtn, modifier = Modifier.fillMaxWidth(), highlight = true, onClick = {
                                    confirmEmptyTrash = false
                                    scope.launch(Dispatchers.IO) {
                                        val n = FileOperationsHelper.emptyTrash()
                                        withContext(Dispatchers.Main) {
                                            refreshTrigger++
                                            Toast.makeText(context, strings.permDeletedCount(n), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                })
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                FileActionButton(text = strings.cancelBtn, modifier = Modifier.fillMaxWidth(), onClick = { confirmEmptyTrash = false })
                            }
                        }
                    }
                }
            }
        }

        if (showNewFolderDialog) {
            SimpleTextInputDialog(
                title = strings.newFolderTitle,
                initialValue = "",
                placeholder = strings.folderNameHint,
                saveText = strings.saveBtn,
                cancelText = strings.cancelBtn,
                onConfirm = { name ->
                    val trimmed = name.trim()
                    val isValidName = trimmed.isNotBlank() && trimmed != "." && trimmed != ".." && !trimmed.contains('/') && !trimmed.contains('\\')
                    if (isValidName) {
                        val created = File(currentDir, trimmed).mkdirs()
                        refreshTrigger++
                        Toast.makeText(context, if (created) strings.folderCreated else strings.folderCreateFailed, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, strings.invalidFolderName, Toast.LENGTH_SHORT).show()
                    }
                    showNewFolderDialog = false
                },
                onDismiss = { showNewFolderDialog = false }
            )
        }

        val targetRename = renamingFile
        if (targetRename != null) {
            SimpleTextInputDialog(
                title = strings.renameTitle,
                initialValue = targetRename.name,
                placeholder = strings.newNameHint,
                saveText = strings.saveBtn,
                cancelText = strings.cancelBtn,
                onConfirm = { newName ->
                    val trimmed = newName.trim()
                    val isValidName = trimmed.isNotBlank() && trimmed != "." && trimmed != ".." && !trimmed.contains('/') && !trimmed.contains('\\')
                    if (isValidName && trimmed != targetRename.name) {
                        val ok = targetRename.renameTo(File(targetRename.parentFile, trimmed))
                        refreshTrigger++
                        Toast.makeText(context, if (ok) strings.renamedOk else strings.renameFailed, Toast.LENGTH_SHORT).show()
                    } else if (!isValidName) {
                        Toast.makeText(context, strings.invalidFileName, Toast.LENGTH_SHORT).show()
                    }
                    renamingFile = null
                },
                onDismiss = { renamingFile = null }
            )
        }

        if (showCloudDialog) {
            Dialog(
                onDismissRequest = { showCloudDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 380.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(strings.cloudTitle, color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        Text(text = strings.cloudDesc, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        listOf(
                            Triple("Google Drive", "com.google.android.apps.docs", "https://drive.google.com"),
                            Triple("Microsoft OneDrive", "com.microsoft.skydrive", "https://onedrive.live.com"),
                            Triple("Dropbox", "com.dropbox.android", "https://www.dropbox.com"),
                            Triple("Yandex Disk", "ru.yandex.disk", "https://disk.yandex.com")
                        ).forEach { (name, pkg, url) ->
                            val installedIntent = remember(pkg) { context.packageManager.getLaunchIntentForPackage(pkg) }
                            val suffix = if (installedIntent != null) strings.cloudAppSuffix else strings.cloudWebSuffix
                            FileActionButton(text = "☁ $name$suffix", modifier = Modifier.fillMaxWidth(), onClick = {
                                showCloudDialog = false
                                if (installedIntent != null) {
                                    runCatching { context.startActivity(installedIntent) }
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                    }.onFailure { Toast.makeText(context, strings.noBrowserFound, Toast.LENGTH_SHORT).show() }
                                }
                            })
                        }
                        FileActionButton(text = strings.closePlain, modifier = Modifier.fillMaxWidth(), onClick = { showCloudDialog = false })
                    }
                }
            }
        }

        // About / Hakkında Dialog (Developer credit, version, language switcher, update check)
        if (showAboutDialog) {
            Dialog(
                onDismissRequest = { showAboutDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher),
                                contentDescription = strings.appTitle,
                                modifier = Modifier.size(44.dp)
                            )
                            Column {
                                Text(strings.appTitle, color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                                Text("${strings.versionLabel}: v${BuildConfig.VERSION_NAME}", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Text(strings.aboutDesc, color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SearchBarBg,
                            border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${strings.developerLabel}: Erol Dizdar", color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                Text("${strings.websiteLabel}: https://www.eroldizdar.tr", color = AccentCyan, style = MaterialTheme.typography.labelSmall)
                                Text("${strings.licenseLabel}: MIT License", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${strings.languageLabel}:", color = TextSecondary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            FileActionButton(text = "TR", highlight = appLang == AppLang.TR, onClick = { switchLanguage(AppLang.TR) })
                            FileActionButton(text = "EN", highlight = appLang == AppLang.EN, onClick = { switchLanguage(AppLang.EN) })
                        }
                        FileActionButton(
                            text = if (isCheckingUpdate) strings.checkingUpdates else strings.checkUpdatesBtn,
                            modifier = Modifier.fillMaxWidth(),
                            highlight = true,
                            onClick = { checkForUpdatesManually() }
                        )
                        FileActionButton(
                            text = "🌐 eroldizdar.tr",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, "https://www.eroldizdar.tr".toUri()))
                                }.onFailure { Toast.makeText(context, strings.noBrowserFound, Toast.LENGTH_SHORT).show() }
                            }
                        )
                        FileActionButton(text = strings.closePlain, modifier = Modifier.fillMaxWidth(), onClick = { showAboutDialog = false })
                    }
                }
            }
        }

        // Update Available Dialog (Bilingual + Download & Install APK or GitHub Release)
        val updateInfo = availableUpdate
        if (showUpdateDialog && updateInfo != null) {
            Dialog(
                onDismissRequest = { if (!isDownloadingUpdate) showUpdateDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(strings.updateAvailableTitle, color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}  →  ${updateInfo.latestVersion}",
                            color = Color(0xFF00E676),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (updateInfo.releaseNotes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SearchBarBg,
                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = updateInfo.releaseNotes,
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        if (updateInfo.apkDownloadUrl != null) {
                            FileActionButton(
                                text = if (isDownloadingUpdate) strings.downloadingUpdate else strings.downloadAndInstallBtn,
                                modifier = Modifier.fillMaxWidth(),
                                highlight = true,
                                onClick = {
                                    if (!isDownloadingUpdate) {
                                        isDownloadingUpdate = true
                                        scope.launch {
                                            val ok = withContext(Dispatchers.IO) {
                                                UpdateChecker.downloadAndPromptInstall(context, updateInfo.apkDownloadUrl, updateInfo.latestVersion)
                                            }
                                            isDownloadingUpdate = false
                                            if (ok) {
                                                showUpdateDialog = false
                                            } else {
                                                Toast.makeText(context, strings.updateDownloadFailed, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        FileActionButton(
                            text = strings.openReleasePageBtn,
                            modifier = Modifier.fillMaxWidth(),
                            highlight = updateInfo.apkDownloadUrl == null,
                            onClick = {
                                showUpdateDialog = false
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, updateInfo.releasePageUrl.toUri()))
                                }.onFailure { Toast.makeText(context, strings.noBrowserFound, Toast.LENGTH_SHORT).show() }
                            }
                        )
                        FileActionButton(
                            text = strings.laterBtn,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { if (!isDownloadingUpdate) showUpdateDialog = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerBadge(
    label: String,
    url: String,
    copyLabel: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0x2800E5FF),
        border = BorderStroke(1.dp, AccentCyan),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(text = label, color = TextSecondary, fontSize = 11.sp)
                Text(text = url, color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FileActionButton(text = copyLabel, onClick = onCopy)
        }
    }
}

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val VIDEO_THUMB_EXTENSIONS = setOf("mp4", "mkv", "avi", "webm", "mov", "ts", "flv")
private val TEXT_PREVIEW_EXTENSIONS = setOf("txt", "log", "json", "xml", "md", "csv", "ini", "conf", "cfg", "m3u", "m3u8", "properties", "yml", "yaml")
private val thumbnailCache = LruCache<String, Bitmap>(80)

private fun isThumbnailSupported(file: File): Boolean {
    if (!file.isFile) return false
    val ext = file.extension.lowercase()
    return ext in IMAGE_EXTENSIONS || ext in VIDEO_THUMB_EXTENSIONS
}

@Suppress("DEPRECATION")
private fun loadFileThumbnail(file: File): Bitmap? {
    val key = "${file.absolutePath}_${file.lastModified()}"
    thumbnailCache.get(key)?.let { return it }
    val ext = file.extension.lowercase()
    val bmp = try {
        when {
            ext in IMAGE_EXTENSIONS -> decodeSampledBitmap(file, 260, 180)
            ext in VIDEO_THUMB_EXTENSIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ThumbnailUtils.createVideoThumbnail(file, Size(260, 180), null)
                } else {
                    ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Images.Thumbnails.MINI_KIND)
                }
            }
            else -> null
        }
    } catch (_: Throwable) {
        null
    }
    if (bmp != null) {
        thumbnailCache.put(key, bmp)
    }
    return bmp
}

@Composable
private fun FileThumbnailBox(
    file: File,
    emojiSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    val key = "${file.absolutePath}_${file.lastModified()}"
    var bitmap by remember(key) { mutableStateOf(thumbnailCache.get(key)) }

    LaunchedEffect(key) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { loadFileThumbnail(file) }
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF0C1222)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (file.extension.lowercase() in VIDEO_THUMB_EXTENSIONS) {
                Text(
                    text = "▶",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color(0x99000000), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        } else {
            Text(text = fileEmoji(file), fontSize = emojiSize)
        }
    }
}

private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        var inSampleSize = 1
        val (height, width) = options.outHeight to options.outWidth
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    } catch (_: Throwable) {
        null
    }
}

private fun fileEmoji(file: File): String = when {
    file.isDirectory -> "📁"
    file.extension.equals("apk", true) -> "📦"
    file.extension.lowercase() in setOf("mp4", "mkv", "avi", "m3u8", "m3u") -> "🎬"
    file.extension.lowercase() in IMAGE_EXTENSIONS -> "🖼"
    file.extension.lowercase() in setOf("mp3", "wav", "flac", "aac", "ogg") -> "🎵"
    file.extension.lowercase() in setOf("zip", "rar", "7z") -> "🗜"
    else -> "📄"
}

@Composable
private fun SimpleTextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    saveText: String,
    cancelText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.dp, AccentCyan),
            modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 380.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = title, color = AccentCyan, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    placeholder = { Text(placeholder, color = TextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = Color(0x33FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = saveText, modifier = Modifier.fillMaxWidth(), highlight = true, onClick = { onConfirm(value) })
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = cancelText, modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun FileActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    centerContent: Boolean = true
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 38.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = RoundedCornerShape(8.dp),
        color = when {
            isFocused -> AccentCyan
            highlight -> Color(0x2800E5FF)
            else -> SearchBarBg
        },
        border = BorderStroke(1.dp, if (isFocused || highlight) AccentCyan else Color(0x22FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = if (centerContent) Alignment.Center else Alignment.CenterStart
        ) {
            Text(
                text = text,
                color = if (isFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
