package com.example.server

import android.content.Context
import android.util.Log
import com.example.data.DownloadDatabase
import kotlinx.coroutines.runBlocking
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.regex.Pattern

class LocalMediaServer(private val context: Context) {
    private val TAG = "Slate-MediaServer"
    private var serverSocket: ServerSocket? = null
    private var serverThread: Thread? = null
    @Volatile private var isRunning = false

    fun start() {
        if (isRunning) return
        try {
            serverSocket = ServerSocket(0)
            isRunning = true
            val port = serverSocket?.localPort ?: 0
            Log.d(TAG, "LocalMediaServer started on port $port")

            serverThread = Thread({
                while (isRunning) {
                    try {
                        val client = serverSocket?.accept() ?: break
                        Thread({ handleClient(client) }).start()
                    } catch (e: SocketException) {
                        break
                    } catch (e: Exception) {
                        Log.e(TAG, "Error accepting client", e)
                    }
                }
            }, "Slate-LocalMediaServer").apply { start() }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start LocalMediaServer", e)
        }
    }

    fun stop() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing server socket", e)
        }
        serverThread = null
    }

    fun getPort(): Int {
        return serverSocket?.localPort ?: 8080
    }

    private fun handleClient(socket: Socket) {
        try {
            val input = BufferedReader(InputStreamReader(socket.getInputStream()))
            val rawOutput = socket.getOutputStream()
            val requestLine = input.readLine() ?: return

            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1]

            val headers = mutableMapOf<String, String>()
            var line: String? = input.readLine()
            while (!line.isNullOrEmpty()) {
                val colonIdx = line.indexOf(':')
                if (colonIdx > 0) {
                    val key = line.substring(0, colonIdx).trim().lowercase()
                    val value = line.substring(colonIdx + 1).trim()
                    headers[key] = value
                }
                line = input.readLine()
            }

            if (method.equals("OPTIONS", ignoreCase = true)) {
                sendCorsHeaders(rawOutput)
                return
            }

            when {
                path.startsWith("/video/") -> serveVideo(path.removePrefix("/video/"), headers, rawOutput)
                path.startsWith("/video?") -> {
                    val id = path.substringAfter("id=").substringBefore("&")
                    serveVideo(id, headers, rawOutput)
                }
                path.startsWith("/sub/") -> serveSubtitle(path.removePrefix("/sub/"), rawOutput)
                path.startsWith("/sub?") -> {
                    val id = path.substringAfter("id=").substringBefore("&")
                    serveSubtitle(id, rawOutput)
                }
                path.startsWith("/marker/") || path.startsWith("/marker?") -> {
                    val id = if (path.startsWith("/marker/")) path.removePrefix("/marker/") else path.substringAfter("id=").substringBefore("&")
                    serveMarker(id, rawOutput)
                }
                else -> sendNotFound(rawOutput)
            }
        } catch (e: Exception) {
            // Socket closed or stream finished
        } finally {
            try { socket.close() } catch (ignored: Exception) {}
        }
    }

    private fun findMediaFile(id: String): File? {
        val cleanId = id.removePrefix("local_")
        val db = DownloadDatabase.getInstance(context)
        val download = runBlocking {
            db.downloadDao().getById(cleanId) ?: db.downloadDao().getById(id)
        }

        if (download?.localPath != null) {
            val file = File(download.localPath)
            if (file.exists() && file.isFile && file.length() > 0L) return file
        }

        for (dir in com.example.service.DownloadPipeline.getCandidateDownloadDirs(context)) {
            val matched = findFileRecursively(dir, cleanId)
            if (matched != null) return matched
        }
        return null
    }

    private fun findFileRecursively(dir: File, targetNamePart: String): File? {
        val files = dir.listFiles() ?: return null
        for (f in files) {
            if (f.isDirectory) {
                val found = findFileRecursively(f, targetNamePart)
                if (found != null) return found
            } else if (f.name.contains(targetNamePart, ignoreCase = true) && !f.name.endsWith(".part") && !f.name.endsWith(".json") && !f.name.endsWith(".vtt") && !f.name.endsWith(".srt") && !f.name.endsWith(".jpg") && !f.name.endsWith(".png")) {
                return f
            }
        }
        return null
    }

    private fun serveVideo(id: String, headers: Map<String, String>, output: OutputStream) {
        val file = findMediaFile(id)
        if (file == null || !file.exists()) {
            sendNotFound(output)
            return
        }

        val fileLength = file.length()
        val rangeHeader = headers["range"]
        val mimeType = getMimeType(file.name)

        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val rangeVal = rangeHeader.substring(6).trim()
            val dashIdx = rangeVal.indexOf('-')
            var start: Long = 0
            var end: Long = fileLength - 1

            if (dashIdx != -1) {
                val startStr = rangeVal.substring(0, dashIdx).trim()
                val endStr = rangeVal.substring(dashIdx + 1).trim()
                if (startStr.isNotEmpty()) start = startStr.toLongOrNull() ?: 0
                if (endStr.isNotEmpty()) end = endStr.toLongOrNull() ?: (fileLength - 1)
            }

            if (start > end || start >= fileLength) {
                val header = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$fileLength\r\n\r\n"
                output.write(header.toByteArray())
                output.flush()
                return
            }

            val contentLength = end - start + 1
            val header = StringBuilder().apply {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Type: $mimeType\r\n")
                append("Content-Range: bytes $start-$end/$fileLength\r\n")
                append("Content-Length: $contentLength\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: keep-alive\r\n")
                append("\r\n")
            }.toString()

            output.write(header.toByteArray())
            output.flush()

            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(64 * 1024)
                var bytesRemaining = contentLength
                while (bytesRemaining > 0) {
                    val toRead = minOf(buffer.size.toLong(), bytesRemaining).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    bytesRemaining -= read
                }
                output.flush()
            }
        } else {
            val header = StringBuilder().apply {
                append("HTTP/1.1 200 OK\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Type: $mimeType\r\n")
                append("Content-Length: $fileLength\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: keep-alive\r\n")
                append("\r\n")
            }.toString()

            output.write(header.toByteArray())
            output.flush()

            FileInputStream(file).use { fis ->
                val buffer = ByteArray(64 * 1024)
                var read: Int
                while (fis.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
    }

    private fun serveSubtitle(id: String, output: OutputStream) {
        val cleanId = id.removePrefix("local_")
        val videoFile = findMediaFile(cleanId)
        val vttFile = videoFile?.let { File(it.parentFile, "${it.nameWithoutExtension}.vtt") }
        val srtFile = videoFile?.let { File(it.parentFile, "${it.nameWithoutExtension}.srt") }

        var vttContent: String? = null
        if (vttFile != null && vttFile.exists()) {
            vttContent = vttFile.readText()
        } else if (srtFile != null && srtFile.exists()) {
            vttContent = convertSrtToVtt(srtFile.readText())
        }

        if (vttContent != null) {
            val bytes = vttContent.toByteArray(Charsets.UTF_8)
            val header = "HTTP/1.1 200 OK\r\nContent-Type: text/vtt; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nAccess-Control-Allow-Origin: *\r\n\r\n"
            output.write(header.toByteArray())
            output.write(bytes)
            output.flush()
        } else {
            sendNotFound(output)
        }
    }

    private fun serveMarker(id: String, output: OutputStream) {
        val cleanId = id.removePrefix("local_")
        val videoFile = findMediaFile(cleanId)
        val markerFile = videoFile?.let { File(it.parentFile, ".${it.nameWithoutExtension}.markers.json") }
            ?: videoFile?.let { File(it.parentFile, "${it.nameWithoutExtension}.markers.json") }

        if (markerFile != null && markerFile.exists()) {
            val bytes = markerFile.readBytes()
            val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nAccess-Control-Allow-Origin: *\r\n\r\n"
            output.write(header.toByteArray())
            output.write(bytes)
            output.flush()
        } else {
            val empty = "{}"
            val bytes = empty.toByteArray()
            val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nAccess-Control-Allow-Origin: *\r\n\r\n"
            output.write(header.toByteArray())
            output.write(bytes)
            output.flush()
        }
    }

    private fun convertSrtToVtt(srt: String): String {
        val srtRegex = Pattern.compile("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})")
        val matcher = srtRegex.matcher(srt)
        val sb = StringBuffer("WEBVTT\n\n")
        while (matcher.find()) {
            matcher.appendReplacement(sb, "${matcher.group(1)}.${matcher.group(2)}")
        }
        matcher.appendTail(sb)
        return sb.toString()
    }

    private fun getMimeType(fileName: String): String {
        return when {
            fileName.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
            fileName.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
            fileName.endsWith(".webm", ignoreCase = true) -> "video/webm"
            fileName.endsWith(".ts", ignoreCase = true) -> "video/mp2t"
            fileName.endsWith(".mov", ignoreCase = true) -> "video/quicktime"
            fileName.endsWith(".m4v", ignoreCase = true) -> "video/x-m4v"
            else -> "video/mp4"
        }
    }

    private fun sendCorsHeaders(output: OutputStream) {
        val header = "HTTP/1.1 204 No Content\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\nAccess-Control-Allow-Headers: Range, Content-Type\r\n\r\n"
        output.write(header.toByteArray())
        output.flush()
    }

    private fun sendNotFound(output: OutputStream) {
        val header = "HTTP/1.1 404 Not Found\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: 0\r\n\r\n"
        output.write(header.toByteArray())
        output.flush()
    }
}
