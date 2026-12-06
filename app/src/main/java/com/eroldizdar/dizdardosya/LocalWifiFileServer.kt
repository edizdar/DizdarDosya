package com.eroldizdar.dizdardosya

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Ultra-lightweight zero-dependency HTTP file server for PC / Phone <-> TV file transfer over Wi-Fi/LAN.
 * Streams multipart uploads directly to disk to avoid OOM on large files.
 * Runs ONLY while the user enables Wi-Fi Sharing inside Dizdar Dosya.
 */
class LocalWifiFileServer(
    private val getCurrentDir: () -> File,
    private val onFilesChanged: () -> Unit,
    private val getAllowedRoots: () -> List<File> = { listOf(getCurrentDir()) },
    private val getLanguageCode: () -> String = { "TR" }
) {
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    @Volatile
    private var running = false

    var port: Int = 8080
        private set

    fun start(): String? {
        if (running) return "http://${getLocalIp()}:$port"
        val portsToTry = listOf(8080, 8081, 8088, 9090)
        for (p in portsToTry) {
            try {
                serverSocket = ServerSocket(p)
                port = p
                running = true
                val pool = Executors.newCachedThreadPool()
                executor = pool
                pool.execute { acceptLoop() }
                return "http://${getLocalIp()}:$port"
            } catch (_: Exception) {
                // Try next port
            }
        }
        return null
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try { executor?.shutdownNow() } catch (_: Exception) {}
        executor = null
    }

    private fun isAllowedPath(candidate: File): Boolean {
        val canon = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
        val roots = getAllowedRoots().mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        return roots.any { root -> canon == root || canon.startsWith(root + File.separator) }
    }

    private fun acceptLoop() {
        while (running) {
            try {
                val client = serverSocket?.accept() ?: break
                executor?.execute { handleClient(client) }
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            try {
                sock.soTimeout = 60_000
                val input = BufferedInputStream(sock.getInputStream())
                val output = sock.getOutputStream()

                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val rawTarget = parts[1]

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase(Locale.US)] = line.substring(idx + 1).trim()
                    }
                }

                when {
                    method == "POST" && rawTarget.startsWith("/upload") -> {
                        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                        val contentType = headers["content-type"] ?: ""
                        val boundary = contentType.substringAfter("boundary=", "").trim().removeSurrounding("\"")
                        val dirParam = extractQueryParam(rawTarget, "dir")
                        val candidateDir = if (!dirParam.isNullOrBlank()) File(dirParam) else getCurrentDir()
                        val targetDir = if (candidateDir.exists() && candidateDir.isDirectory && isAllowedPath(candidateDir)) {
                            candidateDir
                        } else {
                            getCurrentDir()
                        }
                        val ok = if (boundary.isNotBlank() && contentLength > 0L) {
                            handleStreamingMultipartUpload(input, boundary, contentLength, targetDir)
                        } else {
                            false
                        }
                        if (ok) onFilesChanged()
                        val encDir = URLEncoder.encode(targetDir.absolutePath, "UTF-8")
                        sendRedirect(output, "/?dir=$encDir")
                    }
                    method == "GET" && rawTarget.startsWith("/download") -> {
                        val filePath = extractQueryParam(rawTarget, "path")
                        val file = filePath?.let { File(it) }
                        if (file != null && file.exists() && file.isFile && isAllowedPath(file)) {
                            sendFileDownload(output, file)
                        } else {
                            sendHtml(output, "404 Not Found", "<h3>Dosya bulunamadı</h3>")
                        }
                    }
                    method == "GET" -> {
                        val dirParam = extractQueryParam(rawTarget, "dir")
                        val langParam = extractQueryParam(rawTarget, "lang")?.uppercase(Locale.US)
                        val lang = if (langParam == "EN" || langParam == "TR") langParam else getLanguageCode()
                        val candidate = if (!dirParam.isNullOrBlank()) File(dirParam) else getCurrentDir()
                        val safeDir = if (candidate.exists() && candidate.isDirectory && isAllowedPath(candidate)) {
                            candidate
                        } else {
                            getCurrentDir()
                        }
                        sendHtml(output, "200 OK", buildHtmlPage(safeDir, lang))
                    }
                    else -> sendHtml(output, "405 Method Not Allowed", "<h3>Desteklenmeyen istek</h3>")
                }
            } catch (_: Exception) {
                // Ignore transient client disconnect
            }
        }
    }

    /**
     * Streams multipart upload directly to disk (16 KB chunks) so large videos/APKs never cause OOM.
     */
    private fun handleStreamingMultipartUpload(
        input: BufferedInputStream,
        boundary: String,
        contentLength: Long,
        targetDir: File
    ): Boolean {
        return try {
            val maxBytes = 4L * 1024L * 1024L * 1024L // 4 GB streaming cap
            if (contentLength <= 0L || contentLength > maxBytes) return false

            // Read multipart part headers (bounded to 16 KB, O(N) sliding window)
            val headerBuf = ByteArrayOutputStream()
            var bytesReadTotal = 0L
            var headerFound = false
            val maxHeaderBytes = 16 * 1024
            var b0 = -1; var b1 = -1; var b2 = -1; var b3 = -1

            while (bytesReadTotal < contentLength && headerBuf.size() < maxHeaderBytes) {
                val b = input.read()
                if (b == -1) break
                headerBuf.write(b)
                bytesReadTotal++
                b0 = b1; b1 = b2; b2 = b3; b3 = b
                if (b0 == 13 && b1 == 10 && b2 == 13 && b3 == 10) {
                    headerFound = true
                    break
                }
            }
            if (!headerFound) return false

            val partHeader = headerBuf.toString("UTF-8")
            val fileNameMatch = Regex("""filename="([^"]+)"""").find(partHeader)
            val rawName = fileNameMatch?.groupValues?.getOrNull(1)?.substringAfterLast('/')?.substringAfterLast('\\')
                ?: "upload_${System.currentTimeMillis()}"
            val safeName = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "upload.bin" }

            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = File(targetDir, safeName)

            val remainingBody = contentLength - bytesReadTotal
            val buf = ByteArray(16 * 1024)
            var left = remainingBody
            FileOutputStream(outFile).use { fos ->
                while (left > 0) {
                    val toRead = minOf(buf.size.toLong(), left).toInt()
                    val r = input.read(buf, 0, toRead)
                    if (r <= 0) break
                    fos.write(buf, 0, r)
                    left -= r
                }
                fos.flush()
            }
            if (left > 0) {
                runCatching { outFile.delete() }
                return false
            }

            // Trim trailing "\r\n--<boundary>..." from the tail of the written file
            val endBoundary = "\r\n--$boundary".toByteArray(Charsets.ISO_8859_1)
            val fileLen = outFile.length()
            val tailWindow = minOf(fileLen, (endBoundary.size + 128).toLong()).toInt()
            if (tailWindow > 0) {
                RandomAccessFile(outFile, "rw").use { raf ->
                    val startOffset = fileLen - tailWindow
                    raf.seek(startOffset)
                    val tailBytes = ByteArray(tailWindow)
                    raf.readFully(tailBytes)
                    val boundaryPos = indexOfBytes(tailBytes, endBoundary, 0)
                    if (boundaryPos >= 0) {
                        raf.setLength(startOffset + boundaryPos)
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        outer@ for (i in fromIndex..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun buildHtmlPage(dir: File, lang: String): String {
        val isEn = lang.equals("EN", ignoreCase = true)
        val entries = (dir.listFiles() ?: emptyArray())
            .filter { !it.name.startsWith(".") }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })

        val encCurrentDir = URLEncoder.encode(dir.absolutePath, "UTF-8")
        val langQuery = if (isEn) "&lang=EN" else "&lang=TR"
        val rows = StringBuilder()
        val parent = dir.parentFile
        if (parent != null && parent.canRead() && isAllowedPath(parent)) {
            val encParent = URLEncoder.encode(parent.absolutePath, "UTF-8")
            val parentLabel = if (isEn) ".. (Parent Folder)" else ".. (Üst Klasör)"
            rows.append("<tr><td><a href='/?dir=$encParent$langQuery'>📁 $parentLabel</a></td><td>-</td><td></td></tr>")
        }
        val folderText = if (isEn) "Folder" else "Klasör"
        val downloadText = if (isEn) "Download" else "İndir"
        for (f in entries) {
            val encPath = URLEncoder.encode(f.absolutePath, "UTF-8")
            val escapedName = escapeHtml(f.name)
            if (f.isDirectory) {
                rows.append("<tr><td><a href='/?dir=$encPath$langQuery'>📁 $escapedName</a></td><td>$folderText</td><td></td></tr>")
            } else {
                val sizeStr = formatBytes(f.length())
                rows.append("<tr><td>📄 $escapedName</td><td>$sizeStr</td><td><a class='btn' href='/download?path=$encPath'>$downloadText</a></td></tr>")
            }
        }

        val currentPathEsc = escapeHtml(dir.absolutePath)
        val titleText = if (isEn) "Dizdar Dosya — Wi-Fi Transfer" else "Dizdar Dosya — Wi-Fi Transfer"
        val pathLabel = if (isEn) "Location" else "Konum"
        val uploadBtn = if (isEn) "Upload to TV" else "TV'ye Gönder (Yükle)"
        val colName = if (isEn) "Name" else "Ad"
        val colSize = if (isEn) "Size" else "Boyut"
        val colAction = if (isEn) "Action" else "İşlem"
        val trClass = if (!isEn) "lang-btn active" else "lang-btn"
        val enClass = if (isEn) "lang-btn active" else "lang-btn"
        val ver = BuildConfig.VERSION_NAME
        return """
            <!DOCTYPE html>
            <html lang="${if (isEn) "en" else "tr"}">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>$titleText</title>
              <style>
                *{box-sizing:border-box;}
                body{font-family:system-ui,-apple-system,sans-serif;background:#070B14;color:#F8FAFC;margin:0;padding:16px;}
                .wrap{max-width:920px;margin:0 auto;}
                .top{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;margin-bottom:8px;}
                h1{color:#00E5FF;margin:0;font-size:1.35rem;}
                .langs{display:flex;gap:6px;}
                .lang-btn{padding:5px 10px;border-radius:6px;border:1px solid #1E293B;color:#94A3B8;text-decoration:none;font-weight:700;font-size:12px;}
                .lang-btn.active{background:#00E5FF;color:#05070A;border-color:#00E5FF;}
                .path{color:#94A3B8;font-size:13px;margin-bottom:14px;word-break:break-all;}
                .card{background:#0F172A;border:1px solid #1E293B;border-radius:12px;padding:14px;margin-bottom:14px;overflow-x:auto;}
                form{display:flex;flex-wrap:wrap;gap:10px;align-items:center;}
                input[type=file]{color:#E2E8F0;max-width:100%;}
                button,.btn{background:#00E5FF;color:#05070A;border:none;border-radius:8px;padding:8px 14px;font-weight:700;cursor:pointer;text-decoration:none;display:inline-block;font-size:13px;}
                table{width:100%;border-collapse:collapse;}
                td,th{text-align:left;padding:10px 8px;border-bottom:1px solid #1E293B;word-break:break-word;}
                a{color:#E2E8F0;text-decoration:none;}
                a:hover{color:#00E5FF;}
                footer{text-align:center;color:#64748B;font-size:12px;margin-top:16px;}
                footer a{color:#00E5FF;}
              </style>
            </head>
            <body>
              <div class="wrap">
                <div class="top">
                  <h1>$titleText</h1>
                  <div class="langs">
                    <a class="$trClass" href="/?dir=$encCurrentDir&lang=TR">TR</a>
                    <a class="$enClass" href="/?dir=$encCurrentDir&lang=EN">EN</a>
                  </div>
                </div>
                <div class="path">$pathLabel: $currentPathEsc</div>
                <div class="card">
                  <form method="POST" action="/upload?dir=$encCurrentDir" enctype="multipart/form-data">
                    <input type="file" name="file" required />
                    <button type="submit">$uploadBtn</button>
                  </form>
                </div>
                <div class="card">
                  <table>
                    <tr><th>$colName</th><th>$colSize</th><th>$colAction</th></tr>
                    $rows
                  </table>
                </div>
                <footer>Dizdar Dosya v$ver &bull; Erol Dizdar &bull; <a href="https://www.eroldizdar.tr" target="_blank">eroldizdar.tr</a></footer>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun sendHtml(output: OutputStream, status: String, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun sendRedirect(output: OutputStream, location: String) {
        val header = "HTTP/1.1 303 See Other\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun sendFileDownload(output: OutputStream, file: File) {
        val encodedName = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "Content-Disposition: attachment; filename=\"$encodedName\"\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var r: Int
            while (fis.read(buf).also { r = it } != -1) {
                output.write(buf, 0, r)
            }
        }
        output.flush()
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString("UTF-8")
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            out.write(b)
            prev = b
        }
    }

    private fun extractQueryParam(rawTarget: String, key: String): String? {
        val query = rawTarget.substringAfter('?', "")
        if (query.isBlank()) return null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq) == key) {
                return runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrNull()
            }
        }
        return null
    }

    companion object {
        fun getLocalIp(): String {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
                var fallbackIp: String? = null
                for (ni in interfaces) {
                    if (!ni.isUp || ni.isLoopback) continue
                    val name = ni.name.lowercase(Locale.US)
                    val isPreferred = name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("en")
                    for (addr in ni.inetAddresses) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val host = addr.hostAddress ?: continue
                            if (isPreferred && addr.isSiteLocalAddress) return host
                            if (fallbackIp == null || addr.isSiteLocalAddress) fallbackIp = host
                        }
                    }
                }
                fallbackIp ?: "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}
