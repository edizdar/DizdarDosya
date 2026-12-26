package com.eroldizdar.dizdardosya

import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class FileProperties(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val fileCount: Int,
    val folderCount: Int,
    val lastModified: Long,
    val canRead: Boolean,
    val canWrite: Boolean
)

data class TrashEntry(
    val trashFile: File,
    val originalPath: String,
    val originalName: String
)

data class StorageCategoryStat(
    val id: String,
    val label: String,
    val icon: String,
    val fileCount: Int,
    val totalBytes: Long
)

data class StorageAnalysisReport(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val scannedFilesCount: Int,
    val scannedTotalBytes: Long,
    val categories: List<StorageCategoryStat>,
    val largestFiles: List<File>
)

object FileOperationsHelper {

    private fun getTrashDir(): File {
        val root = Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0")
        return File(root, ".DizdarTrash").apply { if (!exists()) mkdirs() }
    }

    private fun getTrashMetaFile(): File = File(getTrashDir(), ".meta.json")

    @Synchronized
    private fun loadTrashMeta(): JSONObject {
        val meta = getTrashMetaFile()
        return try {
            if (meta.exists()) JSONObject(meta.readText()) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }

    @Synchronized
    private fun saveTrashMeta(json: JSONObject) {
        try {
            getTrashMetaFile().writeText(json.toString())
        } catch (_: Exception) {}
    }

    @Synchronized
    fun moveToTrash(file: File): Boolean {
        return try {
            if (!file.exists()) return false
            val trashDir = getTrashDir()
            val fileCanon = file.canonicalPath
            val trashCanon = trashDir.canonicalPath
            if (fileCanon == trashCanon || fileCanon.startsWith(trashCanon + File.separator)) {
                return false
            }
            val uniqueName = "${System.currentTimeMillis()}_${file.name}"
            val dest = File(trashDir, uniqueName)
            val moved = if (file.renameTo(dest)) {
                true
            } else {
                val copied = if (file.isDirectory) {
                    file.copyRecursively(dest, overwrite = true)
                } else {
                    file.copyTo(dest, overwrite = true)
                    dest.exists() && dest.length() == file.length()
                }
                if (copied) {
                    file.deleteRecursively()
                } else {
                    dest.deleteRecursively()
                    false
                }
            }
            if (moved) {
                val meta = loadTrashMeta()
                meta.put(uniqueName, file.absolutePath)
                saveTrashMeta(meta)
            }
            moved
        } catch (_: Exception) {
            false
        }
    }

    fun listTrash(): List<TrashEntry> {
        val trashDir = getTrashDir()
        val meta = loadTrashMeta()
        return (trashDir.listFiles() ?: emptyArray())
            .filter { it.name != ".meta.json" }
            .sortedByDescending { it.lastModified() }
            .map { f ->
                val origPath = meta.optString(f.name, "")
                val origName = if (origPath.isNotBlank()) File(origPath).name else f.name.substringAfter('_', f.name)
                TrashEntry(trashFile = f, originalPath = origPath, originalName = origName)
            }
    }

    private fun resolveNonCollidingTarget(desired: File): File {
        if (!desired.exists()) return desired
        val parent = desired.parentFile ?: return desired
        val base = desired.nameWithoutExtension
        val ext = desired.extension
        for (i in 1..999) {
            val candidateName = if (ext.isNotBlank()) "$base ($i).$ext" else "$base ($i)"
            val candidate = File(parent, candidateName)
            if (!candidate.exists()) return candidate
        }
        return File(parent, "${System.currentTimeMillis()}_${desired.name}")
    }

    @Synchronized
    fun restoreFromTrash(entry: TrashEntry): Boolean {
        return try {
            if (!entry.trashFile.exists()) return false
            val desired = if (entry.originalPath.isNotBlank()) {
                File(entry.originalPath)
            } else {
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), entry.originalName)
            }
            desired.parentFile?.mkdirs()
            val target = resolveNonCollidingTarget(desired)
            val ok = if (entry.trashFile.renameTo(target)) {
                true
            } else {
                val copied = if (entry.trashFile.isDirectory) {
                    entry.trashFile.copyRecursively(target, overwrite = false)
                } else {
                    entry.trashFile.copyTo(target, overwrite = false)
                    target.exists() && target.length() == entry.trashFile.length()
                }
                if (copied) {
                    entry.trashFile.deleteRecursively()
                } else {
                    target.deleteRecursively()
                    false
                }
            }
            if (ok) {
                val meta = loadTrashMeta()
                meta.remove(entry.trashFile.name)
                saveTrashMeta(meta)
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun deleteFromTrashPermanently(entry: TrashEntry): Boolean {
        val ok = runCatching { !entry.trashFile.exists() || entry.trashFile.deleteRecursively() }.getOrDefault(false)
        if (ok) {
            val meta = loadTrashMeta()
            meta.remove(entry.trashFile.name)
            saveTrashMeta(meta)
        }
        return ok
    }

    @Synchronized
    fun emptyTrash(): Int {
        val items = listTrash()
        var count = 0
        for (item in items) {
            if (deleteFromTrashPermanently(item)) count++
        }
        return count
    }

    fun unzipFile(zipFile: File, destDir: File): Result<File> {
        return try {
            val outFolder = resolveNonCollidingTarget(File(destDir, zipFile.nameWithoutExtension)).apply { mkdirs() }
            val outFolderCanon = outFolder.canonicalPath
            val canonicalDest = outFolderCanon + File.separator
            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                val buf = ByteArray(16 * 1024)
                while (entry != null) {
                    val outFile = File(outFolder, entry.name)
                    val outCanon = outFile.canonicalPath
                    if (outCanon != outFolderCanon && !outCanon.startsWith(canonicalDest)) {
                        throw SecurityException("Invalid ZIP path: ${entry.name}")
                    }
                    if (outCanon == outFolderCanon) {
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var len: Int
                            while (zis.read(buf).also { len = it } > 0) {
                                fos.write(buf, 0, len)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            Result.success(outFolder)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun zipFiles(files: List<File>, destDir: File, archiveName: String): Result<File> {
        return try {
            val validSources = files.filter { it.exists() }
            if (validSources.isEmpty()) {
                return Result.failure(IllegalArgumentException("No files selected"))
            }
            val cleaned = archiveName.trim()
                .replace('/', '_')
                .replace('\\', '_')
                .replace("..", "_")
                .ifBlank { "archive" }
            val finalName = if (cleaned.lowercase(Locale.ROOT).endsWith(".zip")) cleaned else "$cleaned.zip"
            destDir.mkdirs()
            val outZip = resolveNonCollidingTarget(File(destDir, finalName))
            val outZipCanon = outZip.canonicalPath
            val buf = ByteArray(16 * 1024)

            ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                fun writeEntry(file: File, entryPath: String) {
                    val canon = runCatching { file.canonicalPath }.getOrNull() ?: return
                    if (canon == outZipCanon) return
                    if (file.isDirectory) {
                        val dirEntryName = if (entryPath.endsWith("/")) entryPath else "$entryPath/"
                        val children = file.listFiles() ?: emptyArray()
                        if (children.isEmpty()) {
                            zos.putNextEntry(ZipEntry(dirEntryName))
                            zos.closeEntry()
                        } else {
                            for (child in children) {
                                writeEntry(child, "$dirEntryName${child.name}")
                            }
                        }
                    } else if (file.isFile) {
                        zos.putNextEntry(ZipEntry(entryPath))
                        FileInputStream(file).use { fis ->
                            var len: Int
                            while (fis.read(buf).also { len = it } > 0) {
                                zos.write(buf, 0, len)
                            }
                        }
                        zos.closeEntry()
                    }
                }
                for (src in validSources) {
                    writeEntry(src, src.name)
                }
            }
            Result.success(outZip)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun searchFiles(
        rootDir: File,
        query: String,
        includeHidden: Boolean,
        maxDepth: Int = 6,
        limit: Int = 300
    ): List<File> {
        val needle = query.trim().lowercase(Locale.getDefault())
        if (needle.isEmpty()) return emptyList()
        val results = mutableListOf<File>()
        val visited = HashSet<String>()

        fun walk(dir: File, depth: Int) {
            if (depth > maxDepth || results.size >= limit || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (results.size >= limit) return
                val name = child.name
                if (name == ".DizdarTrash") continue
                if (!includeHidden && name.startsWith(".")) continue
                if (name.lowercase(Locale.getDefault()).contains(needle)) {
                    results.add(child)
                }
                if (child.isDirectory) {
                    walk(child, depth + 1)
                }
            }
        }
        walk(rootDir, 0)
        return results.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.getDefault()) })
    }

    fun computeProperties(file: File, maxDepth: Int = 10): FileProperties {
        if (!file.isDirectory) {
            return FileProperties(
                name = file.name,
                path = file.absolutePath,
                isDirectory = false,
                sizeBytes = file.length().coerceAtLeast(0L),
                fileCount = if (file.isFile) 1 else 0,
                folderCount = 0,
                lastModified = file.lastModified(),
                canRead = file.canRead(),
                canWrite = file.canWrite()
            )
        }
        var totalBytes = 0L
        var fileCount = 0
        var folderCount = 0
        val visited = HashSet<String>()

        fun walk(dir: File, depth: Int) {
            if (depth > maxDepth || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    folderCount++
                    walk(child, depth + 1)
                } else if (child.isFile) {
                    fileCount++
                    totalBytes += child.length().coerceAtLeast(0L)
                }
            }
        }
        walk(file, 0)
        return FileProperties(
            name = file.name,
            path = file.absolutePath,
            isDirectory = true,
            sizeBytes = totalBytes,
            fileCount = fileCount,
            folderCount = folderCount,
            lastModified = file.lastModified(),
            canRead = file.canRead(),
            canWrite = file.canWrite()
        )
    }

    fun readTextPreview(file: File, maxBytes: Int = 512 * 1024): Result<Pair<String, Boolean>> {
        return try {
            FileInputStream(file).use { fis ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var totalRead = 0
                var truncated = false
                while (true) {
                    val remaining = maxBytes - totalRead
                    if (remaining <= 0) {
                        val probe = fis.read()
                        if (probe != -1) truncated = true
                        break
                    }
                    val toRead = minOf(buf.size, remaining)
                    val len = fis.read(buf, 0, toRead)
                    if (len <= 0) break
                    out.write(buf, 0, len)
                    totalRead += len
                }
                Result.success(out.toString(Charsets.UTF_8.name()) to truncated)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getStorageSummary(path: String): String {
        return try {
            val stat = StatFs(path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val avail = stat.availableBlocksLong * stat.blockSizeLong
            val used = (total - avail).coerceAtLeast(0L)
            val gb = 1024.0 * 1024.0 * 1024.0
            String.format(Locale.getDefault(), "%.2f GB / %.2f GB", used / gb, total / gb)
        } catch (_: Exception) {
            ""
        }
    }

    fun scanStorageByExtensions(roots: List<File>, extensions: Set<String>, maxDepth: Int = 6): List<File> {
        val results = mutableListOf<File>()
        val visited = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > maxDepth || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile && extensions.contains(child.extension.lowercase())) {
                    results.add(child)
                    if (results.size >= 500) return
                }
            }
        }
        for (root in roots) {
            walk(root, 0)
            if (results.size >= 500) break
        }
        return results.sortedByDescending { it.lastModified() }
    }

    fun findLargestFiles(roots: List<File>, limit: Int = 80): List<File> {
        val all = mutableListOf<File>()
        val visited = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > 6 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile && child.length() > 1024L * 100L) {
                    all.add(child)
                    if (all.size >= 2000) {
                        all.sortByDescending { it.length() }
                        if (all.size > limit) all.subList(limit, all.size).clear()
                    }
                }
            }
        }
        roots.forEach { walk(it, 0) }
        return all.sortedByDescending { it.length() }.take(limit)
    }

    fun analyzeStorage(roots: List<File>, topLimit: Int = 25): StorageAnalysisReport {
        val imgExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        val vidExts = setOf("mp4", "mkv", "avi", "webm", "mov", "m3u8", "m3u", "ts", "flv")
        val musExts = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a")
        val docExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml")
        val zipExts = setOf("zip", "rar", "7z", "tar", "gz")
        val apkExts = setOf("apk")

        var imgC = 0; var imgB = 0L
        var vidC = 0; var vidB = 0L
        var musC = 0; var musB = 0L
        var docC = 0; var docB = 0L
        var zipC = 0; var zipB = 0L
        var apkC = 0; var apkB = 0L
        var othC = 0; var othB = 0L
        var totalCount = 0
        var totalScanned = 0L

        val largest = mutableListOf<File>()
        val visited = HashSet<String>()

        fun walk(dir: File, depth: Int) {
            if (depth > 6 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile) {
                    val len = child.length().coerceAtLeast(0L)
                    totalCount++
                    totalScanned += len
                    when (child.extension.lowercase()) {
                        in imgExts -> { imgC++; imgB += len }
                        in vidExts -> { vidC++; vidB += len }
                        in musExts -> { musC++; musB += len }
                        in docExts -> { docC++; docB += len }
                        in zipExts -> { zipC++; zipB += len }
                        in apkExts -> { apkC++; apkB += len }
                        else -> { othC++; othB += len }
                    }
                    if (len > 1024L * 100L) {
                        largest.add(child)
                        if (largest.size >= 1000) {
                            largest.sortByDescending { it.length() }
                            if (largest.size > topLimit) largest.subList(topLimit, largest.size).clear()
                        }
                    }
                }
            }
        }

        roots.forEach { walk(it, 0) }

        var diskTotal = 0L
        var diskFree = 0L
        val statVisited = HashSet<String>()
        for (r in roots) {
            val canon = runCatching { r.canonicalPath }.getOrNull() ?: continue
            if (!statVisited.add(canon)) continue
            try {
                val st = StatFs(canon)
                diskTotal += st.blockCountLong * st.blockSizeLong
                diskFree += st.availableBlocksLong * st.blockSizeLong
            } catch (_: Exception) {}
        }
        val diskUsed = (diskTotal - diskFree).coerceAtLeast(0L)

        val categories = listOf(
            StorageCategoryStat("images", "Resimler", "🖼", imgC, imgB),
            StorageCategoryStat("videos", "Videolar", "🎬", vidC, vidB),
            StorageCategoryStat("music", "Müzik", "🎵", musC, musB),
            StorageCategoryStat("docs", "Belgeler", "📄", docC, docB),
            StorageCategoryStat("zip", "Sıkıştırılmış", "🗜", zipC, zipB),
            StorageCategoryStat("apks", "APK'lar", "📦", apkC, apkB),
            StorageCategoryStat("other", "Diğer Dosyalar", "📁", othC, othB)
        )

        return StorageAnalysisReport(
            totalBytes = diskTotal,
            usedBytes = diskUsed,
            freeBytes = diskFree,
            scannedFilesCount = totalCount,
            scannedTotalBytes = totalScanned,
            categories = categories,
            largestFiles = largest.sortedByDescending { it.length() }.take(topLimit)
        )
    }
}
