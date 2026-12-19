package com.example.explorer.utils

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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
            extractStream(zipFile, targetDir, targetCanonicalPath, Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            extractStream(zipFile, targetDir, targetCanonicalPath, Charset.forName("CP852"))
        }
    }

    private fun extractStream(
        zipFile: File,
        targetDir: File,
        targetCanonicalPath: String,
        charset: Charset
    ) {
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile)), charset).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(8192)

            while (entry != null) {
                val normalizedName = entry.name.replace('\\', '/')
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
                    BufferedOutputStream(FileOutputStream(newFile)).use { fos ->
                        var len: Int
                        while (zis.read(buffer).also { len = it } > 0) {
                            fos.write(buffer, 0, len)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
