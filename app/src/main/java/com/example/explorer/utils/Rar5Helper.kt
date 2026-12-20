package com.example.explorer.utils

import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

object Rar5Helper {

    fun listEntries(
        archiveFile: File,
        onEntry: (path: String, isDirectory: Boolean, size: Long, lastModified: Long) -> Unit
    ) {
        var randomAccessFile: RandomAccessFile? = null
        var inArchive: IInArchive? = null
        try {
            randomAccessFile = RandomAccessFile(archiveFile, "r")
            inArchive = SevenZip.openInArchive(null, RandomAccessFileInStream(randomAccessFile))
            val simpleInArchive = inArchive.simpleInterface

            for (item in simpleInArchive.archiveItems) {
                val path = item.path ?: continue
                onEntry(
                    path,
                    item.isFolder,
                    item.size ?: 0L,
                    item.lastWriteTime?.time ?: 0L
                )
            }
        } finally {
            try { inArchive?.close() } catch (_: Exception) {}
            try { randomAccessFile?.close() } catch (_: Exception) {}
        }
    }

    fun extractAll(
        archiveFile: File,
        resolveTargetFile: (entryPath: String) -> File
    ) {
        var randomAccessFile: RandomAccessFile? = null
        var inArchive: IInArchive? = null
        try {
            randomAccessFile = RandomAccessFile(archiveFile, "r")
            inArchive = SevenZip.openInArchive(null, RandomAccessFileInStream(randomAccessFile))
            val simpleInArchive = inArchive.simpleInterface

            for (item in simpleInArchive.archiveItems) {
                val path = item.path ?: continue
                val targetFile = resolveTargetFile(path)

                if (item.isFolder) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(targetFile), 64 * 1024).use { bos ->
                        val result = item.extractSlow { data ->
                            bos.write(data)
                            data.size
                        }
                        if (result != ExtractOperationResult.OK) {
                            throw Exception("Błąd wypakowywania pliku $path: $result")
                        }
                    }
                }
            }
        } finally {
            try { inArchive?.close() } catch (_: Exception) {}
            try { randomAccessFile?.close() } catch (_: Exception) {}
        }
    }
    fun extractSingle(
        archiveFile: File,
        targetEntryPath: String,
        outputFile: File
    ): Boolean {
        var randomAccessFile: RandomAccessFile? = null
        var inArchive: IInArchive? = null
        val normalizedTarget = targetEntryPath.replace('\\', '/').trim('/')

        return try {
            randomAccessFile = RandomAccessFile(archiveFile, "r")
            inArchive = SevenZip.openInArchive(null, RandomAccessFileInStream(randomAccessFile))
            val simpleInArchive = inArchive.simpleInterface

            val matchedItem = simpleInArchive.archiveItems.firstOrNull { item ->
                !item.isFolder && (item.path?.replace('\\', '/')?.trim('/') == normalizedTarget)
            } ?: return false

            outputFile.parentFile?.mkdirs()
            BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { bos ->
                val result = matchedItem.extractSlow { data ->
                    bos.write(data)
                    data.size
                }
                result == ExtractOperationResult.OK
            }
        } catch (_: Exception) {
            false
        } finally {
            try { inArchive?.close() } catch (_: Exception) {}
            try { randomAccessFile?.close() } catch (_: Exception) {}
        }
    }
}
