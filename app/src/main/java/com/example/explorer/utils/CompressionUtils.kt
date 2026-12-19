package com.example.explorer.utils

import com.github.junrar.Archive
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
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

    val SUPPORTED_ARCHIVE_EXTENSIONS = setOf("zip", "7z", "tar", "gz", "tgz", "iso", "rar")

    fun isArchiveFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_ARCHIVE_EXTENSIONS
    }

    fun zipFiles(sourceFiles: List<File>, zipFile: File) {
        if (zipFile.extension.equals("7z", ignoreCase = true)) {
            create7zArchive(sourceFiles, zipFile)
            return
        }
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile)), Charsets.UTF_8).use { zos ->
            for (file in sourceFiles) {
                if (file.exists()) {
                    addFileToZip(file, file.name, zos)
                }
            }
        }
    }

    fun create7zArchive(sourceFiles: List<File>, sevenZFile: File) {
        SevenZOutputFile(sevenZFile).use { sevenZOut ->
            for (file in sourceFiles) {
                if (file.exists()) {
                    addFileTo7z(file, file.name, sevenZOut)
                }
            }
        }
    }

    private fun addFileTo7z(file: File, entryName: String, sevenZOut: SevenZOutputFile) {
        val entry = sevenZOut.createArchiveEntry(file, if (file.isDirectory) "$entryName/" else entryName)
        sevenZOut.putArchiveEntry(entry)
        if (file.isFile) {
            BufferedInputStream(FileInputStream(file)).use { fis ->
                val buffer = ByteArray(8192)
                var len: Int
                while (fis.read(buffer).also { len = it } > 0) {
                    sevenZOut.write(buffer, 0, len)
                }
            }
        }
        sevenZOut.closeArchiveEntry()
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                addFileTo7z(child, "$entryName/${child.name}", sevenZOut)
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
    fun listZipEntries(archiveFile: File): List<ZipEntryInfo> {
        val ext = archiveFile.extension.lowercase()
        val result = mutableListOf<ZipEntryInfo>()
        val seenPaths = mutableSetOf<String>()

        fun addPathWithParents(rawName: String, isDir: Boolean, size: Long, compressed: Long) {
            val normalized = rawName.replace('\\', '/').trim('/')
            if (normalized.isBlank()) return
            val parts = normalized.split("/")
            var prefix = ""
            for (i in 0 until parts.size - 1) {
                prefix = if (prefix.isEmpty()) parts[i] else "$prefix/${parts[i]}"
                if (seenPaths.add(prefix)) {
                    result.add(ZipEntryInfo(parts[i], prefix, true, 0L, 0L))
                }
            }
            if (seenPaths.add(normalized)) {
                result.add(ZipEntryInfo(parts.last(), normalized, isDir, size.coerceAtLeast(0L), compressed.coerceAtLeast(0L)))
            }
        }

        when {
            ext == "7z" -> {
                @Suppress("DEPRECATION")
                SevenZFile(archiveFile).use { sz ->
                    for (entry in sz.entries) {
                        val name = entry.name ?: continue
                        addPathWithParents(name, entry.isDirectory, entry.size, entry.size)
                    }
                }
            }
            ext == "rar" -> {
                try {
                    Archive(archiveFile).use { rar ->
                        if (rar.isEncrypted) {
                            throw Exception("Archiwum RAR jest zaszyfrowane hasłem")
                        }
                        for (fh in rar.fileHeaders) {
                            val rawName = fh.fileName.orEmpty()
                            if (rawName.isNotBlank()) {
                                addPathWithParents(rawName, fh.isDirectory, fh.fullUnpackSize, fh.fullPackSize)
                            }
                        }
                    }
                } catch (e: Exception) {
                    val msg = e.message?.takeIf { it.isNotBlank() }
                        ?: "Format RAR5 lub uszkodzony nagłówek (użyj 'Otwórz za pomocą')"
                    throw Exception(msg)
                }
            }
            ext == "tar" || ext == "tgz" || archiveFile.name.endsWith(".tar.gz", ignoreCase = true) -> {
                val baseStream: InputStream = BufferedInputStream(FileInputStream(archiveFile))
                val unGzipped = if (ext == "tgz" || archiveFile.name.endsWith(".tar.gz", ignoreCase = true)) {
                    GzipCompressorInputStream(baseStream)
                } else {
                    baseStream
                }
                TarArchiveInputStream(unGzipped).use { tis ->
                    var entry = tis.nextEntry
                    while (entry != null) {
                        addPathWithParents(entry.name, entry.isDirectory, entry.size, entry.size)
                        entry = tis.nextEntry
                    }
                }
            }
            ext == "gz" -> {
                val innerName = archiveFile.nameWithoutExtension.ifBlank { "plik" }
                addPathWithParents(innerName, false, archiveFile.length(), archiveFile.length())
            }
            ext == "iso" -> {
                listIsoEntries(archiveFile, ::addPathWithParents)
            }
            else -> {
                val charset = try {
                    ZipFile(archiveFile, Charsets.UTF_8).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            val e = entries.nextElement()
                            addPathWithParents(e.name, e.isDirectory || e.name.endsWith("/"), e.size, e.compressedSize)
                        }
                    }
                    return result
                } catch (_: IllegalArgumentException) {
                    Charset.forName("CP852")
                }
                ZipFile(archiveFile, charset).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val e = entries.nextElement()
                        addPathWithParents(e.name, e.isDirectory || e.name.endsWith("/"), e.size, e.compressedSize)
                    }
                }
            }
        }
        return result
    }
    fun unzipFile(archiveFile: File, targetDir: File) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val targetCanonical = targetDir.canonicalPath
        val ext = archiveFile.extension.lowercase()

        fun safeTarget(entryName: String): File {
            val normalized = entryName.replace('\\', '/').trim('/')
            val out = File(targetDir, normalized)
            if (!out.canonicalPath.startsWith(targetCanonical + File.separator) && out.canonicalPath != targetCanonical) {
                throw SecurityException("Niebezpieczna ścieżka w archiwum: $entryName")
            }
            return out
        }

        when {
            ext == "7z" -> {
                @Suppress("DEPRECATION")
                SevenZFile(archiveFile).use { sz ->
                    val buffer = ByteArray(8192)
                    var entry = sz.nextEntry
                    while (entry != null) {
                        if (!entry.name.isNullOrBlank()) {
                            val outFile = safeTarget(entry.name)
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                                    var len: Int
                                    while (sz.read(buffer).also { len = it } > 0) {
                                        out.write(buffer, 0, len)
                                    }
                                }
                            }
                        }
                        entry = sz.nextEntry
                    }
                }
            }
            ext == "rar" -> {
                Archive(archiveFile).use { rar ->
                    for (fh in rar.fileHeaders) {
                        val rawName = fh.fileName.orEmpty()
                        if (rawName.isBlank()) continue
                        val outFile = safeTarget(rawName)
                        if (fh.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                                rar.extractFile(fh, out)
                            }
                        }
                    }
                }
            }
            ext == "tar" || ext == "tgz" || archiveFile.name.endsWith(".tar.gz", ignoreCase = true) -> {
                val baseStream: InputStream = BufferedInputStream(FileInputStream(archiveFile))
                val unGzipped = if (ext == "tgz" || archiveFile.name.endsWith(".tar.gz", ignoreCase = true)) {
                    GzipCompressorInputStream(baseStream)
                } else {
                    baseStream
                }
                TarArchiveInputStream(unGzipped).use { tis ->
                    var entry = tis.nextEntry
                    while (entry != null) {
                        if (entry.name.isNotBlank()) {
                            val outFile = safeTarget(entry.name)
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                                    tis.copyTo(out)
                                }
                            }
                        }
                        entry = tis.nextEntry
                    }
                }
            }
            ext == "gz" -> {
                val innerName = archiveFile.nameWithoutExtension.ifBlank { "plik" }
                val outFile = safeTarget(innerName)
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                        gzis.copyTo(out)
                    }
                }
            }
            ext == "iso" -> {
                extractIsoAll(archiveFile, ::safeTarget)
            }
            else -> {
                try {
                    extractWithZipFile(archiveFile, targetDir, targetCanonical, Charsets.UTF_8)
                } catch (_: IllegalArgumentException) {
                    extractWithZipFile(archiveFile, targetDir, targetCanonical, Charset.forName("CP852"))
                }
            }
        }
    }

    fun extractSingleEntry(archiveFile: File, entryFullPath: String, targetDir: File): File {
        if (!targetDir.exists()) targetDir.mkdirs()
        val targetCanonical = targetDir.canonicalPath
        val cleanTargetName = entryFullPath.substringAfterLast('/')
        val outFile = File(targetDir, cleanTargetName)

        if (!outFile.canonicalPath.startsWith(targetCanonical + File.separator)) {
            throw SecurityException("Niebezpieczna ścieżka w archiwum")
        }

        val ext = archiveFile.extension.lowercase()
        when {
            ext == "7z" -> {
                @Suppress("DEPRECATION")
                SevenZFile(archiveFile).use { sz ->
                    val buffer = ByteArray(8192)
                    var entry = sz.nextEntry
                    while (entry != null) {
                        val normalized = entry.name.orEmpty().replace('\\', '/').trim('/')
                        if (normalized == entryFullPath && !entry.isDirectory) {
                            BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                                var len: Int
                                while (sz.read(buffer).also { len = it } > 0) {
                                    out.write(buffer, 0, len)
                                }
                            }
                            return outFile
                        }
                        entry = sz.nextEntry
                    }
                }
            }
            ext == "rar" -> {
                Archive(archiveFile).use { rar ->
                    for (fh in rar.fileHeaders) {
                        val normalized = fh.fileName.orEmpty().replace('\\', '/').trim('/')
                        if (normalized == entryFullPath && !fh.isDirectory) {
                            BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                                rar.extractFile(fh, out)
                            }
                            return outFile
                        }
                    }
                }
            }
            ext == "tar" || ext == "tgz" || archiveFile.name.endsWith(".tar.gz", ignoreCase = true) -> {
                val baseStream: InputStream = BufferedInputStream(FileInputStream(archiveFile))
                val unGzipped = if (ext == "tgz" || archiveFile.name.endsWith(".tar.gz", ignoreCase = true)) {
                    GzipCompressorInputStream(baseStream)
                } else {
                    baseStream
                }
                TarArchiveInputStream(unGzipped).use { tis ->
                    var entry = tis.nextEntry
                    while (entry != null) {
                        val normalized = entry.name.replace('\\', '/').trim('/')
                        if (normalized == entryFullPath && !entry.isDirectory) {
                            BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                                tis.copyTo(out)
                            }
                            return outFile
                        }
                        entry = tis.nextEntry
                    }
                }
            }
            ext == "gz" -> {
                GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gzis ->
                    BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                        gzis.copyTo(out)
                    }
                }
                return outFile
            }
            ext == "iso" -> {
                if (extractIsoSingle(archiveFile, entryFullPath, outFile)) {
                    return outFile
                }
            }
            else -> {
                ZipFile(archiveFile, Charsets.UTF_8).use { zip ->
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
            }
        }
        throw Exception("Nie znaleziono pliku w archiwum")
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

    private data class IsoRecord(val path: String, val isDir: Boolean, val lba: Long, val size: Long)

    private fun parseIsoRecords(isoFile: File): List<IsoRecord> {
        val records = mutableListOf<IsoRecord>()
        java.io.RandomAccessFile(isoFile, "r").use { raf ->
            if (raf.length() < 17 * 2048L) return records
            val sector = ByteArray(2048)
            var rootLba = -1L
            var rootSize = 0L

            for (secIdx in 16..32) {
                raf.seek(secIdx * 2048L)
                if (raf.read(sector) < 2048) break
                val type = sector[0].toInt() and 0xFF
                val id = String(sector, 1, 5, Charsets.US_ASCII)
                if (id != "CD001") break
                if (type == 255) break
                if (type == 1 || type == 2) {
                    rootLba = readLe32(sector, 156 + 2)
                    rootSize = readLe32(sector, 156 + 10)
                    if (type == 2) break
                }
            }
            if (rootLba < 0L || rootSize <= 0L) return records

            fun readDir(lba: Long, dirSize: Long, prefix: String, depth: Int) {
                if (depth > 25) return
                val buf = ByteArray(dirSize.toInt().coerceAtMost(2 * 1024 * 1024))
                raf.seek(lba * 2048L)
                raf.readFully(buf)
                var pos = 0
                while (pos < buf.size) {
                    val recLen = buf[pos].toInt() and 0xFF
                    if (recLen == 0) {
                        val nextSector = ((pos / 2048) + 1) * 2048
                        if (nextSector >= buf.size) break
                        pos = nextSector
                        continue
                    }
                    if (pos + recLen > buf.size) break
                    val childLba = readLe32(buf, pos + 2)
                    val childSize = readLe32(buf, pos + 10)
                    val flags = buf[pos + 25].toInt() and 0xFF
                    val isDir = (flags and 0x02) != 0
                    val nameLen = buf[pos + 32].toInt() and 0xFF
                    if (nameLen > 0 && pos + 33 + nameLen <= buf.size) {
                        val firstByte = buf[pos + 33].toInt() and 0xFF
                        if (!(nameLen == 1 && (firstByte == 0 || firstByte == 1))) {
                            val rawName = String(buf, pos + 33, nameLen, Charsets.ISO_8859_1)
                                .substringBefore(';')
                            if (rawName.isNotBlank()) {
                                val fullPath = if (prefix.isEmpty()) rawName else "$prefix/$rawName"
                                records.add(IsoRecord(fullPath, isDir, childLba, childSize))
                                if (isDir && childLba > 0 && childSize > 0) {
                                    readDir(childLba, childSize, fullPath, depth + 1)
                                }
                            }
                        }
                    }
                    pos += recLen
                }
            }
            readDir(rootLba, rootSize, "", 0)
        }
        return records
    }

    private fun readLe32(buf: ByteArray, offset: Int): Long {
        return (buf[offset].toLong() and 0xFF) or
            ((buf[offset + 1].toLong() and 0xFF) shl 8) or
            ((buf[offset + 2].toLong() and 0xFF) shl 16) or
            ((buf[offset + 3].toLong() and 0xFF) shl 24)
    }

    private fun listIsoEntries(isoFile: File, addFn: (String, Boolean, Long, Long) -> Unit) {
        for (rec in parseIsoRecords(isoFile)) {
            addFn(rec.path, rec.isDir, rec.size, rec.size)
        }
    }

    private fun extractIsoAll(isoFile: File, safeTarget: (String) -> File) {
        val records = parseIsoRecords(isoFile)
        java.io.RandomAccessFile(isoFile, "r").use { raf ->
            val buffer = ByteArray(8192)
            for (rec in records) {
                val outFile = safeTarget(rec.path)
                if (rec.isDir) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    raf.seek(rec.lba * 2048L)
                    BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                        var remaining = rec.size
                        while (remaining > 0) {
                            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                            val read = raf.read(buffer, 0, toRead)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                }
            }
        }
    }

    private fun extractIsoSingle(isoFile: File, entryFullPath: String, outFile: File): Boolean {
        val rec = parseIsoRecords(isoFile).firstOrNull { !it.isDir && it.path == entryFullPath } ?: return false
        java.io.RandomAccessFile(isoFile, "r").use { raf ->
            raf.seek(rec.lba * 2048L)
            val buffer = ByteArray(8192)
            BufferedOutputStream(FileOutputStream(outFile)).use { out ->
                var remaining = rec.size
                while (remaining > 0) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
        }
        return true
    }
}
