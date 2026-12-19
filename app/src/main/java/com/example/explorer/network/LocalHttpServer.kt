package com.example.explorer.network

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors

class LocalHttpServer(
    private val port: Int = 8080,
    private val rootDir: File
) {
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()
    @Volatile private var isRunning = false

    fun start() {
        if (isRunning) return
        serverSocket = ServerSocket(port)
        isRunning = true
        executor.execute {
            while (isRunning) {
                try {
                    val client = serverSocket?.accept() ?: break
                    executor.execute { handleClient(client) }
                } catch (_: Exception) {
                    if (!isRunning) break
                }
            }
        }
    }

    fun stop() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        executor.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2 || parts[0] != "GET") return

                val rawUri = parts[1].substringBefore("?")
                val decodedUri = URLDecoder.decode(rawUri, "UTF-8")
                val targetFile = File(rootDir, decodedUri.removePrefix("/"))

                val out = BufferedOutputStream(client.getOutputStream())

                if (!targetFile.canonicalPath.startsWith(rootDir.canonicalPath)) {
                    sendTextResponse(out, "403 Forbidden", "Brak dostępu")
                    return
                }
                if (!targetFile.exists()) {
                    sendTextResponse(out, "404 Not Found", "Plik nie istnieje")
                    return
                }

                if (targetFile.isDirectory) {
                    val html = buildDirectoryHtml(targetFile, decodedUri)
                    val bytes = html.toByteArray(Charsets.UTF_8)
                    val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                    out.write(header.toByteArray(Charsets.UTF_8))
                    out.write(bytes)
                    out.flush()
                } else {
                    val fileLen = targetFile.length()
                    val encodedName = URLEncoder.encode(targetFile.name, "UTF-8").replace("+", "%20")
                    val header = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=\"$encodedName\"\r\nContent-Length: $fileLen\r\nConnection: close\r\n\r\n"
                    out.write(header.toByteArray(Charsets.UTF_8))
                    BufferedInputStream(FileInputStream(targetFile), 64 * 1024).use { input ->
                        input.copyTo(out, 64 * 1024)
                    }
                    out.flush()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun sendTextResponse(out: BufferedOutputStream, status: String, message: String) {
        val bytes = message.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun buildDirectoryHtml(dir: File, currentUri: String): String {
        val sb = StringBuilder("<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>")
        sb.append("<style>body{font-family:sans-serif;background:#121212;color:#eee;padding:16px}a{color:#64B5F6;display:block;padding:10px 0;border-bottom:1px solid #333;text-decoration:none}</style></head><body>")
        sb.append("<h3>$currentUri</h3>")
        if (currentUri != "/") {
            val parent = currentUri.trimEnd('/').substringBeforeLast('/', "/").let { if (it.isEmpty()) "/" else it }
            sb.append("<a href='$parent'>📁 .. (Wstecz)</a>")
        }
        val files = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        for (f in files) {
            val encoded = URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
            val link = if (currentUri.endsWith("/")) "$currentUri$encoded" else "$currentUri/$encoded"
            sb.append("<a href='$link'>${if (f.isDirectory) "📁" else "📄"} ${f.name}</a>")
        }
        sb.append("</body></html>")
        return sb.toString()
    }
}
