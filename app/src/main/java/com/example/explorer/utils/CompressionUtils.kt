package com.example.explorer.utils

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ArchiveEntryItem(
    val name: String,
    val isDirectory: Boolean,
    val size: Long
)

object CompressionUtils {

    private const val BUFFER_SIZE = 64 * 1024
    fun isArchiveFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in setOf("zip", "rar", "7z", "tar", "gz")
    }

    fun unzipFile(zipFile: File, destDir: File) {
        unzipAll(zipFile, destDir)
    }

    fun zipFiles(sources: List<File>, destinationZip: File) {
        destinationZip.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destinationZip), BUFFER_SIZE)).use { zos ->
            for (source in sources) {
                if (source.exists()) {
                    addFileToZip(source, source.name, zos)
                }
            }
        }
    }

    private fun addFileToZip(file: File, entryName: String, zos: ZipOutputStream) {
        if (file.isDirectory) {
            val dirEntryName = if (entryName.endsWith("/")) entryName else "$entryName/"
            zos.putNextEntry(ZipEntry(dirEntryName))
            zos.closeEntry()

            val children = file.listFiles() ?: emptyArray()
            for (child in children) {
                addFileToZip(child, "$dirEntryName${child.name}", zos)
            }
        } else {
            val entry = ZipEntry(entryName).apply {
                time = file.lastModified()
                size = file.length()
            }
            zos.putNextEntry(entry)
            BufferedInputStream(FileInputStream(file), BUFFER_SIZE).use { bis ->
                bis.copyTo(zos, BUFFER_SIZE)
            }
            zos.closeEntry()
        }
    }

    fun listZipEntries(zipFile: File): List<ArchiveEntryItem> {
        return try {
            readZipEntriesWithCharset(zipFile, StandardCharsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            readZipEntriesWithCharset(zipFile, Charset.forName("CP852"))
        }
    }

    private fun readZipEntriesWithCharset(zipFile: File, charset: Charset): List<ArchiveEntryItem> {
        val list = mutableListOf<ArchiveEntryItem>()
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), BUFFER_SIZE), charset).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                list.add(
                    ArchiveEntryItem(
                        name = entry.name,
                        isDirectory = entry.isDirectory,
                        size = entry.size.coerceAtLeast(0L)
                    )
                )
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return list
    }

    fun unzipAll(zipFile: File, destDir: File) {
        try {
            unzipWithCharset(zipFile, destDir, StandardCharsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            unzipWithCharset(zipFile, destDir, Charset.forName("CP852"))
        }
    }

    private fun unzipWithCharset(zipFile: File, destDir: File, charset: Charset) {
        destDir.mkdirs()
        val canonicalDestPath = destDir.canonicalPath + File.separator

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), BUFFER_SIZE), charset).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                // Zabezpieczenie przed atakiem Zip Slip
                if (!outFile.canonicalPath.startsWith(canonicalDestPath)) {
                    throw SecurityException("Wykryto niebezpieczną ścieżkę w archiwum: ${entry.name}")
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(outFile), BUFFER_SIZE).use { bos ->
                        zis.copyTo(bos, BUFFER_SIZE)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    fun extractSingleZipEntry(zipFile: File, targetEntryName: String, cacheDir: File): File? {
        return try {
            extractSingleWithCharset(zipFile, targetEntryName, cacheDir, StandardCharsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            extractSingleWithCharset(zipFile, targetEntryName, cacheDir, Charset.forName("CP852"))
        }
    }

    private fun extractSingleWithCharset(
        zipFile: File,
        targetEntryName: String,
        cacheDir: File,
        charset: Charset
    ): File? {
        cacheDir.mkdirs()
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), BUFFER_SIZE), charset).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == targetEntryName) {
                    val safeName = File(entry.name).name
                    val tempFile = File(cacheDir, safeName)
                    BufferedOutputStream(FileOutputStream(tempFile), BUFFER_SIZE).use { bos ->
                        zis.copyTo(bos, BUFFER_SIZE)
                    }
                    return tempFile
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return null
    }
}
