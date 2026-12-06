package com.eroldizdar.dizdardosya

import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Lightweight zero-dependency FTP server (Passive mode) for Windows Explorer, FileZilla, and mobile FTP clients.
 * Runs ONLY while the user enables FTP Server inside Dizdar Dosya.
 */
class LocalFtpServer(
    private val rootDir: File,
    private val onFilesChanged: () -> Unit
) {
    private var controlServer: ServerSocket? = null
    private var executor: ExecutorService? = null
    @Volatile
    private var running = false

    var port: Int = 2121
        private set

    fun start(): String? {
        if (running) return "ftp://${LocalWifiFileServer.getLocalIp()}:$port"
        for (p in listOf(2121, 2122, 2221)) {
            try {
                controlServer = ServerSocket(p)
                port = p
                running = true
                val pool = Executors.newCachedThreadPool()
                executor = pool
                pool.execute { acceptLoop() }
                return "ftp://${LocalWifiFileServer.getLocalIp()}:$port"
            } catch (_: Exception) {}
        }
        return null
    }

    fun stop() {
        running = false
        try { controlServer?.close() } catch (_: Exception) {}
        controlServer = null
        try { executor?.shutdownNow() } catch (_: Exception) {}
        executor = null
    }

    private fun acceptLoop() {
        while (running) {
            try {
                val client = controlServer?.accept() ?: break
                executor?.execute { handleSession(client) }
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handleSession(socket: Socket) {
        var pasvServer: ServerSocket? = null
        var currentDir = rootDir
        var renameFrom: File? = null

        socket.use { sock ->
            try {
                sock.soTimeout = 60_000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                val writer = PrintWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8), true)

                fun send(msg: String) {
                    writer.print("$msg\r\n")
                    writer.flush()
                }

                send("220 Dizdar Dosya FTP Server Ready")

                while (running) {
                    val line = reader.readLine() ?: break
                    val spaceIdx = line.indexOf(' ')
                    val cmd = (if (spaceIdx > 0) line.substring(0, spaceIdx) else line).uppercase(Locale.US)
                    val arg = if (spaceIdx > 0) line.substring(spaceIdx + 1).trim() else ""

                    when (cmd) {
                        "USER" -> send("331 User ok, send password (any)")
                        "PASS" -> send("230 Login successful")
                        "SYST" -> send("215 UNIX Type: L8")
                        "FEAT" -> send("211-Features:\r\n UTF8\r\n SIZE\r\n PASV\r\n211 End")
                        "OPTS" -> send("200 OK")
                        "TYPE" -> send("200 Type set")
                        "NOOP" -> send("200 OK")
                        "PWD", "XPWD" -> {
                            val rel = toVirtualPath(currentDir)
                            send("257 \"$rel\" is current directory")
                        }
                        "CWD" -> {
                            val target = resolvePath(currentDir, arg)
                            if (target.exists() && target.isDirectory) {
                                currentDir = target
                                send("250 Directory changed")
                            } else {
                                send("550 Directory not found")
                            }
                        }
                        "CDUP" -> {
                            val parent = currentDir.parentFile
                            if (parent != null && isInsideRoot(parent)) {
                                currentDir = parent
                            }
                            send("250 OK")
                        }
                        "PASV" -> {
                            try { pasvServer?.close() } catch (_: Exception) {}
                            val created = ServerSocket(0)
                            pasvServer = created
                            val p = created.localPort
                            val ipParts = LocalWifiFileServer.getLocalIp().split(".")
                            if (ipParts.size == 4) {
                                val p1 = p / 256
                                val p2 = p % 256
                                send("227 Entering Passive Mode (${ipParts[0]},${ipParts[1]},${ipParts[2]},${ipParts[3]},$p1,$p2)")
                            } else {
                                send("425 Can't open passive connection")
                            }
                        }
                        "LIST", "NLST" -> {
                            val ps = pasvServer
                            if (ps == null) {
                                send("425 Use PASV first")
                            } else {
                                send("150 Opening data connection")
                                try {
                                    ps.soTimeout = 15_000
                                    ps.accept().use { dataSock ->
                                        val out = PrintWriter(OutputStreamWriter(dataSock.getOutputStream(), Charsets.UTF_8), true)
                                        val targetDir = if (arg.isNotBlank() && !arg.startsWith("-")) resolvePath(currentDir, arg) else currentDir
                                        val list = (targetDir.listFiles() ?: emptyArray())
                                            .filter { !it.name.startsWith(".") }
                                            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                                        val dateFmt = SimpleDateFormat("MMM dd HH:mm", Locale.US)
                                        for (f in list) {
                                            if (cmd == "NLST") {
                                                out.print("${f.name}\r\n")
                                            } else {
                                                val perms = if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                                                val size = if (f.isDirectory) 0L else f.length()
                                                val dt = dateFmt.format(Date(f.lastModified()))
                                                out.print("$perms 1 owner group $size $dt ${f.name}\r\n")
                                            }
                                        }
                                        out.flush()
                                    }
                                    send("226 Transfer complete")
                                } catch (_: Exception) {
                                    send("426 Connection closed")
                                } finally {
                                    try { ps.close() } catch (_: Exception) {}
                                    pasvServer = null
                                }
                            }
                        }
                        "SIZE" -> {
                            val target = resolvePath(currentDir, arg)
                            if (target.exists() && target.isFile) send("213 ${target.length()}") else send("550 Not found")
                        }
                        "RETR" -> {
                            val ps = pasvServer
                            if (ps == null) {
                                send("425 Use PASV first")
                            } else if (arg.isBlank()) {
                                send("501 Missing file name")
                            } else {
                                val target = resolvePath(currentDir, arg)
                                if (!target.exists() || !target.isFile) {
                                    send("550 File not found")
                                } else {
                                    send("150 Sending ${target.name}")
                                    try {
                                        ps.soTimeout = 15_000
                                        ps.accept().use { dataSock ->
                                            FileInputStream(target).use { fis ->
                                                val out = dataSock.getOutputStream()
                                                val buf = ByteArray(16 * 1024)
                                                var r: Int
                                                while (fis.read(buf).also { r = it } != -1) out.write(buf, 0, r)
                                                out.flush()
                                            }
                                        }
                                        send("226 Transfer complete")
                                    } catch (_: Exception) {
                                        send("426 Transfer aborted")
                                    } finally {
                                        try { ps.close() } catch (_: Exception) {}
                                        pasvServer = null
                                    }
                                }
                            }
                        }
                        "STOR" -> {
                            val ps = pasvServer
                            if (ps == null) {
                                send("425 Use PASV first")
                            } else if (arg.isBlank()) {
                                send("501 Missing file name")
                            } else {
                                val target = resolvePath(currentDir, arg)
                                if (isRoot(target) || target.isDirectory) {
                                    send("550 Invalid target")
                                } else {
                                    send("150 Receiving ${target.name}")
                                    try {
                                        ps.soTimeout = 15_000
                                        ps.accept().use { dataSock ->
                                            target.parentFile?.mkdirs()
                                            FileOutputStream(target).use { fos ->
                                                val inp = dataSock.getInputStream()
                                                val buf = ByteArray(16 * 1024)
                                                var r: Int
                                                while (inp.read(buf).also { r = it } != -1) fos.write(buf, 0, r)
                                                fos.flush()
                                            }
                                        }
                                        onFilesChanged()
                                        send("226 Upload complete")
                                    } catch (_: Exception) {
                                        send("426 Upload failed")
                                    } finally {
                                        try { ps.close() } catch (_: Exception) {}
                                        pasvServer = null
                                    }
                                }
                            }
                        }
                        "MKD", "XMKD" -> {
                            val target = if (arg.isNotBlank()) resolvePath(currentDir, arg) else rootDir
                            if (arg.isNotBlank() && !isRoot(target) && target.mkdirs()) {
                                onFilesChanged()
                                send("257 \"${toVirtualPath(target)}\" created")
                            } else {
                                send("550 Could not create directory")
                            }
                        }
                        "DELE", "RMD", "XRMD" -> {
                            val target = if (arg.isNotBlank()) resolvePath(currentDir, arg) else rootDir
                            if (arg.isNotBlank() && !isRoot(target) && target.exists() && target.deleteRecursively()) {
                                onFilesChanged()
                                send("250 Deleted")
                            } else {
                                send("550 Delete failed")
                            }
                        }
                        "RNFR" -> {
                            val target = if (arg.isNotBlank()) resolvePath(currentDir, arg) else rootDir
                            if (arg.isNotBlank() && !isRoot(target) && target.exists()) {
                                renameFrom = target
                                send("350 Ready for RNTO")
                            } else {
                                send("550 Not found")
                            }
                        }
                        "RNTO" -> {
                            val src = renameFrom
                            renameFrom = null
                            val dest = if (arg.isNotBlank()) resolvePath(currentDir, arg) else rootDir
                            if (arg.isNotBlank() && src != null && !isRoot(dest) && src.renameTo(dest)) {
                                onFilesChanged()
                                send("250 Renamed")
                            } else {
                                send("550 Rename failed")
                            }
                        }
                        "QUIT" -> {
                            send("221 Goodbye")
                            break
                        }
                        else -> send("502 Command not implemented")
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { pasvServer?.close() } catch (_: Exception) {}
            }
        }
    }

    private fun isRoot(file: File): Boolean {
        val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val fileCanon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return fileCanon == rootCanon
    }

    private fun isInsideRoot(file: File): Boolean {
        val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val fileCanon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return fileCanon == rootCanon || fileCanon.startsWith(rootCanon + File.separator)
    }

    private fun toVirtualPath(dir: File): String {
        val rootPath = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val curPath = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        return if (curPath == rootPath) {
            "/"
        } else if (curPath.startsWith(rootPath + File.separator)) {
            curPath.removePrefix(rootPath).ifBlank { "/" }
        } else "/"
    }

    private fun resolvePath(currentDir: File, arg: String): File {
        val clean = arg.trim()
        val candidate = runCatching {
            if (clean.startsWith("/")) {
                File(rootDir, clean.removePrefix("/"))
            } else {
                File(currentDir, clean)
            }.canonicalFile
        }.getOrDefault(rootDir)
        return if (isInsideRoot(candidate)) candidate else rootDir
    }
}
