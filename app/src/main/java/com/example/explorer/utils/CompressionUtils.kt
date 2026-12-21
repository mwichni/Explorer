package com.example.explorer.utils

import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ArchiveEntryItem(
    val name: String,
    val isDirectory: Boolean,
    val size: Long
)

object CompressionUtils {

    private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "iso")

    fun isArchiveFile(fileName: String): Boolean {
        val ext = fileName.trim().substringAfterLast('.', "").lowercase()
        return ext in ARCHIVE_EXTENSIONS
    }

    fun zipFiles(sources: List<File>, destinationZip: File, password: String? = null) {
        if (!password.isNullOrEmpty()) {
            if (destinationZip.exists()) destinationZip.delete()
            val zipFile = net.lingala.zip4j.ZipFile(destinationZip, password.toCharArray())
            val params = ZipParameters().apply {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
            }
            for (source in sources) {
                if (!source.exists()) continue
                if (source.isDirectory) {
                    zipFile.addFolder(source, params)
                } else {
                    zipFile.addFile(source, params)
                }
            }
            return
        }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(destinationZip))).use { zos ->
            for (source in sources) {
                if (source.exists()) {
                    addFileToZip(zos, source, source.name)
                }
            }
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        if (file.isDirectory) {
            val dirName = if (entryName.endsWith("/")) entryName else "$entryName/"
            zos.putNextEntry(ZipEntry(dirName))
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                addFileToZip(zos, child, "$dirName${child.name}")
            }
        } else {
            FileInputStream(file).use { fis ->
                BufferedInputStream(fis).use { bis ->
                    zos.putNextEntry(ZipEntry(entryName))
                    bis.copyTo(zos, bufferSize = 32 * 1024)
                    zos.closeEntry()
                }
            }
        }
    }

    fun listZipEntries(zipFile: File): List<ArchiveEntryItem> {
        val entries = mutableListOf<ArchiveEntryItem>()
        ZipFile(zipFile).use { zf ->
            val enumEntries = zf.entries()
            while (enumEntries.hasMoreElements()) {
                val entry = enumEntries.nextElement()
                entries.add(
                    ArchiveEntryItem(
                        name = entry.name,
                        isDirectory = entry.isDirectory,
                        size = if (entry.size < 0) 0L else entry.size
                    )
                )
            }
        }
        return entries
    }
    
    fun unzipFile(zipFile: File, destinationDir: File) {
        unzipAll(zipFile, destinationDir)
    }

    fun unzipAll(
        zipFile: File,
        destinationDir: File,
        isCancelled: () -> Boolean = { false },
        onProgress: ((currentFile: String, bytesDone: Long, totalBytes: Long) -> Unit)? = null
    ) {
        if (!destinationDir.exists()) destinationDir.mkdirs()
        val canonicalDestDir = destinationDir.canonicalPath + File.separator

        val totalBytes = try {
            ZipFile(zipFile).use { zf ->
                zf.entries().asSequence().sumOf { if (it.isDirectory || it.size < 0) 0L else it.size }
            }
        } catch (_: Exception) {
            zipFile.length()
        }

        var bytesDone = 0L
        var lastReportedBytes = 0L
        val buffer = ByteArray(32 * 1024)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (isCancelled()) throw CancellationException("Anulowano rozpakowywanie")
                val targetFile = File(destinationDir, entry.name)
                if (!targetFile.canonicalPath.startsWith(canonicalDestDir)) {
                    throw SecurityException("Niebezpieczny wpis w archiwum: ${entry.name}")
                }
                val displayName = entry.name.replace('\\', '/').substringAfterLast('/')

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    onProgress?.invoke(displayName, bytesDone, totalBytes)
                    BufferedOutputStream(FileOutputStream(targetFile)).use { bos ->
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            if (isCancelled()) throw CancellationException("Anulowano rozpakowywanie")
                            bos.write(buffer, 0, read)
                            bytesDone += read
                            if (bytesDone - lastReportedBytes >= 65536L) {
                                lastReportedBytes = bytesDone
                                onProgress?.invoke(displayName, bytesDone, totalBytes)
                            }
                        }
                    }
                    onProgress?.invoke(displayName, bytesDone, totalBytes)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    fun extractSingleZipEntry(zipFile: File, entryName: String, cacheDir: File): File? {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val normalizedTarget = entryName.replace('\\', '/').trim('/')
        val safeFileName = File(normalizedTarget).name.ifEmpty { "preview_file" }
        val outFile = File(cacheDir, safeFileName)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.replace('\\', '/').trim('/') == normalizedTarget) {
                    BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                        zis.copyTo(bos, bufferSize = 32 * 1024)
                    }
                    zis.closeEntry()
                    return outFile
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return null
    }
}
