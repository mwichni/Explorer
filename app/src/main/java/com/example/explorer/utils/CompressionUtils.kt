package com.example.explorer.utils

import de.tu_darmstadt.informatik.rbg.hatlak.eltorito.impl.ElToritoConfig
import de.tu_darmstadt.informatik.rbg.hatlak.iso9660.ISO9660Directory
import de.tu_darmstadt.informatik.rbg.hatlak.iso9660.ISO9660File
import de.tu_darmstadt.informatik.rbg.hatlak.iso9660.ISO9660RootDirectory
import de.tu_darmstadt.informatik.rbg.hatlak.iso9660.impl.CreateISO
import de.tu_darmstadt.informatik.rbg.hatlak.iso9660.impl.ISO9660Config
import de.tu_darmstadt.informatik.rbg.hatlak.iso9660.impl.ISOImageFileHandler
import de.tu_darmstadt.informatik.rbg.hatlak.joliet.impl.JolietConfig
import de.tu_darmstadt.informatik.rbg.hatlak.rockridge.impl.RockRidgeConfig
import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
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

enum class ArchiveFormat(val label: String, val extension: String) {
    ZIP("ZIP", ".zip"),
    SEVEN_Z("7Z", ".7z"),
    TAR_GZ("TAR.GZ", ".tar.gz"),
    ISO("ISO", ".iso")
}

object CompressionUtils {

    private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "iso")

    fun isArchiveFile(fileName: String): Boolean {
        val lower = fileName.trim().lowercase()
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) return true
        val ext = lower.substringAfterLast('.', "")
        return ext in ARCHIVE_EXTENSIONS
    }

    fun createArchive(
        sources: List<File>,
        destinationFile: File,
        format: ArchiveFormat = ArchiveFormat.ZIP,
        password: String? = null
    ) {
        if (destinationFile.exists()) destinationFile.delete()

        when (format) {
            ArchiveFormat.ZIP -> zipFiles(sources, destinationFile, password)
            ArchiveFormat.SEVEN_Z -> create7zArchive(sources, destinationFile)
            ArchiveFormat.TAR_GZ -> createTarGzArchive(sources, destinationFile)
            ArchiveFormat.ISO -> createIsoArchive(sources, destinationFile)
        }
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

    private fun create7zArchive(sources: List<File>, destination7z: File) {
        SevenZOutputFile(destination7z).use { sevenZOut ->
            sevenZOut.setContentCompression(SevenZMethod.LZMA2)
            for (source in sources) {
                if (source.exists()) {
                    addFileTo7z(sevenZOut, source, source.name)
                }
            }
        }
    }

    private fun addFileTo7z(sevenZOut: SevenZOutputFile, file: File, entryName: String) {
        val entry = sevenZOut.createArchiveEntry(file, entryName)
        sevenZOut.putArchiveEntry(entry)
        if (file.isDirectory) {
            sevenZOut.closeArchiveEntry()
            file.listFiles()?.forEach { child ->
                addFileTo7z(sevenZOut, child, "$entryName/${child.name}")
            }
        } else {
            FileInputStream(file).use { fis ->
                BufferedInputStream(fis).use { bis ->
                    val buf = ByteArray(32 * 1024)
                    var len: Int
                    while (bis.read(buf).also { len = it } > 0) {
                        sevenZOut.write(buf, 0, len)
                    }
                }
            }
            sevenZOut.closeArchiveEntry()
        }
    }

    private fun createTarGzArchive(sources: List<File>, destinationTarGz: File) {
        FileOutputStream(destinationTarGz).use { fos ->
            BufferedOutputStream(fos).use { bos ->
                GzipCompressorOutputStream(bos).use { gzos ->
                    TarArchiveOutputStream(gzos).apply {
                        setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                        setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                    }.use { tarOut ->
                        for (source in sources) {
                            if (source.exists()) {
                                addFileToTar(tarOut, source, source.name)
                            }
                        }
                        tarOut.finish()
                    }
                }
            }
        }
    }

    private fun addFileToTar(tarOut: TarArchiveOutputStream, file: File, entryName: String) {
        val normalizedName = if (file.isDirectory && !entryName.endsWith("/")) "$entryName/" else entryName
        val entry = TarArchiveEntry(file, normalizedName)
        tarOut.putArchiveEntry(entry)
        if (file.isDirectory) {
            tarOut.closeArchiveEntry()
            file.listFiles()?.forEach { child ->
                addFileToTar(tarOut, child, "$normalizedName${child.name}")
            }
        } else {
            FileInputStream(file).use { fis ->
                BufferedInputStream(fis).use { bis ->
                    bis.copyTo(tarOut, bufferSize = 32 * 1024)
                }
            }
            tarOut.closeArchiveEntry()
        }
    }

    private fun createIsoArchive(sources: List<File>, destinationIso: File) {
        val root = ISO9660RootDirectory()
        for (source in sources) {
            if (source.exists()) {
                addFileToIso(root, source)
            }
        }
        val iso9660Config = ISO9660Config().apply {
            isPadEnd = true
            volumeID = destinationIso.nameWithoutExtension.uppercase().take(32).ifEmpty { "ARCHIVE" }
        }
        val jolietConfig = JolietConfig().apply {
            volumeID = destinationIso.nameWithoutExtension.take(16).ifEmpty { "ARCHIVE" }
        }
        val handler = ISOImageFileHandler(destinationIso)
        val createIso = CreateISO(handler, root)
        createIso.process(iso9660Config, null as RockRidgeConfig?, jolietConfig, null as ElToritoConfig?)
    }

    private fun addFileToIso(parentDir: ISO9660Directory, file: File) {
        if (file.isDirectory) {
            val subDir = parentDir.addDirectory(file.name)
            file.listFiles()?.forEach { child ->
                addFileToIso(subDir, child)
            }
        } else {
            parentDir.addFile(ISO9660File(file))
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
