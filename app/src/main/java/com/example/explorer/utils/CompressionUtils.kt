package com.example.explorer.utils

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ZipEntryInfo(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long
)

object CompressionUtils {

    fun zipFiles(sourceFiles: List<File>, zipFile: File) {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile)), Charsets.UTF_8).use { zos ->
            for (file in sourceFiles) {
                if (file.exists()) {
                    addFileToZip(file, file.name, zos)
                }
            }
        }
    }

    private fun addFileToZip(file: File, entryName: String, zos: ZipOutputStream) {
        if (file.isDirectory) {
            val children = file.listFiles()
            if (children.isNullOrEmpty()) {
                zos.putNextEntry(ZipEntry("$entryName/"))
                zos.closeEntry()
            } else {
                for (child in children) {
                    addFileToZip(child, "$entryName/${child.name}", zos)
                }
            }
        } else {
            BufferedInputStream(FileInputStream(file)).use { fis ->
                val buffer = ByteArray(8192)
                var len: Int
                zos.putNextEntry(ZipEntry(entryName))
                while (fis.read(buffer).also { len = it } > 0) {
                    zos.write(buffer, 0, len)
                }
                zos.closeEntry()
            }
        }
    }

    fun unzipFile(zipFile: File, targetDir: File) {
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val targetCanonicalPath = targetDir.canonicalPath

        try {
            extractWithZipFile(zipFile, targetDir, targetCanonicalPath, Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            extractWithZipFile(zipFile, targetDir, targetCanonicalPath, Charset.forName("CP852"))
        }
    }

    private fun extractWithZipFile(
        zipFile: File,
        targetDir: File,
        targetCanonicalPath: String,
        charset: Charset
    ) {
        ZipFile(zipFile, charset).use { zip ->
            val entries = zip.entries()
            val buffer = ByteArray(8192)

            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val normalizedName = entry.name.replace('\\', '/')
                if (normalizedName.isBlank()) continue

                val newFile = File(targetDir, normalizedName)

                if (!newFile.canonicalPath.startsWith(targetCanonicalPath + File.separator) &&
                    newFile.canonicalPath != targetCanonicalPath
                ) {
                    throw SecurityException("Niebezpieczna ścieżka w archiwum ZIP: ${entry.name}")
                }

                if (entry.isDirectory || normalizedName.endsWith("/")) {
                    newFile.mkdirs()
                } else {
                    newFile.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        BufferedOutputStream(FileOutputStream(newFile)).use { output ->
                            var len: Int
                            while (input.read(buffer).also { len = it } > 0) {
                                output.write(buffer, 0, len)
                            }
                        }
                    }
                }
            }
        }
    }
        fun listZipEntries(zipFile: File): List<ZipEntryInfo> {
        val result = mutableListOf<ZipEntryInfo>()
        val charset = try {
            ZipFile(zipFile, Charsets.UTF_8).use { zip ->
                collectEntries(zip, result)
            }
            return result
        } catch (_: IllegalArgumentException) {
            Charset.forName("CP852")
        }
        ZipFile(zipFile, charset).use { zip ->
            collectEntries(zip, result)
        }
        return result
    }

    private fun collectEntries(zip: ZipFile, out: MutableList<ZipEntryInfo>) {
        val seenPaths = mutableSetOf<String>()
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            val normalized = entry.name.replace('\\', '/').trim('/')
            if (normalized.isBlank()) continue

            // Dodaj brakujące foldery pośrednie, jeśli ZIP nie ma dla nich osobnych wpisów
            val parts = normalized.split("/")
            var currentPrefix = ""
            for (i in 0 until parts.size - 1) {
                currentPrefix = if (currentPrefix.isEmpty()) parts[i] else "$currentPrefix/${parts[i]}"
                if (seenPaths.add(currentPrefix)) {
                    out.add(
                        ZipEntryInfo(
                            name = parts[i],
                            fullPath = currentPrefix,
                            isDirectory = true,
                            size = 0L,
                            compressedSize = 0L
                        )
                    )
                }
            }

            if (seenPaths.add(normalized)) {
                out.add(
                    ZipEntryInfo(
                        name = parts.last(),
                        fullPath = normalized,
                        isDirectory = entry.isDirectory || entry.name.endsWith("/"),
                        size = entry.size.coerceAtLeast(0L),
                        compressedSize = entry.compressedSize.coerceAtLeast(0L)
                    )
                )
            }
        }
    }

    fun extractSingleEntry(zipFile: File, entryFullPath: String, targetDir: File): File {
        if (!targetDir.exists()) targetDir.mkdirs()
        val targetCanonical = targetDir.canonicalPath
        val cleanTargetName = entryFullPath.substringAfterLast('/')
        val outFile = File(targetDir, cleanTargetName)

        if (!outFile.canonicalPath.startsWith(targetCanonical + File.separator)) {
            throw SecurityException("Niebezpieczna ścieżka ZIP")
        }

        ZipFile(zipFile, Charsets.UTF_8).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val normalized = entry.name.replace('\\', '/').trim('/')
                if (normalized == entryFullPath && !entry.isDirectory) {
                    zip.getInputStream(entry).use { input ->
                        BufferedOutputStream(FileOutputStream(outFile)).use { output ->
                            input.copyTo(output)
                        }
                    }
                    return outFile
                }
            }
        }
        throw Exception("Nie znaleziono pliku w archiwum")
    }

}
