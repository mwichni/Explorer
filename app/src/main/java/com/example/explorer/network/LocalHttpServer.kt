package com.example.explorer.network

import fi.iki.elonen.NanoHTTPD
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLDecoder
import java.net.URLEncoder

class LocalHttpServer(
    port: Int = 8080,
    private val rootDir: File
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        return try {
            val rawUri = session.uri ?: "/"
            val decodedUri = URLDecoder.decode(rawUri, "UTF-8")
            val requestedFile = File(rootDir, decodedUri.removePrefix("/"))

            // Zabezpieczenie przed wyjściem poza katalog główny (Directory Traversal)
            val canonicalRoot = rootDir.canonicalPath
            val canonicalTarget = requestedFile.canonicalPath
            if (!canonicalTarget.startsWith(canonicalRoot)) {
                return newFixedLengthResponse(
                    Response.Status.FORBIDDEN,
                    MIME_PLAINTEXT,
                    "403 Forbidden: Brak dostępu"
                )
            }

            if (!requestedFile.exists()) {
                return newFixedLengthResponse(
                    Response.Status.NOT_FOUND,
                    MIME_PLAINTEXT,
                    "404 Not Found: Plik nie istnieje"
                )
            }

            if (requestedFile.isDirectory) {
                return generateDirectoryListing(requestedFile, decodedUri)
            }

            serveFileWithRangeSupport(session, requestedFile)
        } catch (e: Exception) {
            newFixedLengthResponse(
                Response.Status.INTERNAL_ERROR,
                MIME_PLAINTEXT,
                "500 Internal Server Error: ${e.message}"
            )
        }
    }

    private fun serveFileWithRangeSupport(session: IHTTPSession, file: File): Response {
        val mimeType = getMimeTypeForFile(file.name)
        val fileLen = file.length()
        val rangeHeader = session.headers["range"]

        return if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val parts = rangeHeader.removePrefix("bytes=").split("-")
            val start = parts.getOrNull(0)?.toLongOrNull() ?: 0L
            val end = parts.getOrNull(1)?.toLongOrNull() ?: (fileLen - 1)
            val contentLength = (end - start + 1).coerceAtLeast(0L)

            val fis = FileInputStream(file)
            fis.skip(start)
            val bis = BufferedInputStream(fis, 64 * 1024)

            newFixedLengthResponse(Response.Status.PARTIAL_CONTENT, mimeType, bis, contentLength).apply {
                addHeader("Content-Range", "bytes $start-$end/$fileLen")
                addHeader("Accept-Ranges", "bytes")
            }
        } else {
            val bis = BufferedInputStream(FileInputStream(file), 64 * 1024)
            newFixedLengthResponse(Response.Status.OK, mimeType, bis, fileLen).apply {
                addHeader("Accept-Ranges", "bytes")
            }
        }
    }

    private fun generateDirectoryListing(dir: File, currentUri: String): Response {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
        sb.append("<meta name='viewport' content='width=device-width, initial-scale=1'>")
        sb.append("<title>Explorer - $currentUri</title>")
        sb.append("<style>body{font-family:sans-serif;padding:16px;background:#121212;color:#eee;}")
        sb.append("a{color:#64B5F6;text-decoration:none;display:block;padding:10px 0;border-bottom:1px solid #333;}")
        sb.append("a:hover{background:#1E1E1E;}</style></head><body>")
        sb.append("<h3>Katalog: $currentUri</h3>")

        if (currentUri != "/") {
            val parentUri = currentUri.trimEnd('/').substringBeforeLast('/', "/")
                .let { if (it.isEmpty()) "/" else it }
            sb.append("<a href='$parentUri'>📁 .. (Wstecz)</a>")
        }

        val files = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
        for (file in files) {
            val encodedName = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
            val link = if (currentUri.endsWith("/")) "$currentUri$encodedName" else "$currentUri/$encodedName"
            val icon = if (file.isDirectory) "📁" else "📄"
            sb.append("<a href='$link'>$icon ${file.name}</a>")
        }

        sb.append("</body></html>")
        return newFixedLengthResponse(Response.Status.OK, "text/html", sb.toString())
    }
}
