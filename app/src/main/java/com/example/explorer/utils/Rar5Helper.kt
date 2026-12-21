package com.example.explorer.utils

import kotlinx.coroutines.CancellationException
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

object Rar5Helper {

    private fun openArchive(raf: RandomAccessFile, password: String?): IInArchive {
        return if (!password.isNullOrEmpty()) {
            SevenZip.openInArchive(null, RandomAccessFileInStream(raf), password)
        } else {
            SevenZip.openInArchive(null, RandomAccessFileInStream(raf))
        }
    }

    fun listEntries(
        archiveFile: File,
        password: String? = null,
        onEntry: (path: String, isDirectory: Boolean, size: Long, lastModified: Long) -> Unit
    ) {
        var randomAccessFile: RandomAccessFile? = null
        var inArchive: IInArchive? = null
        try {
            randomAccessFile = RandomAccessFile(archiveFile, "r")
            inArchive = openArchive(randomAccessFile, password)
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
        password: String? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: ((currentFile: String, bytesDone: Long, totalBytes: Long) -> Unit)? = null,
        resolveTargetFile: (entryPath: String) -> File
    ) {
        var randomAccessFile: RandomAccessFile? = null
        var inArchive: IInArchive? = null
        try {
            randomAccessFile = RandomAccessFile(archiveFile, "r")
            inArchive = openArchive(randomAccessFile, password)
            val simpleInArchive = inArchive.simpleInterface
            val items = simpleInArchive.archiveItems

            val totalBytes = items.sumOf { if (it.isFolder) 0L else (it.size ?: 0L) }
            var bytesDone = 0L
            var lastReportedBytes = 0L

            for (item in items) {
                if (isCancelled()) throw CancellationException("Anulowano rozpakowywanie")
                val path = item.path ?: continue
                val displayName = path.replace('\\', '/').substringAfterLast('/')
                val targetFile = resolveTargetFile(path)

                if (item.isFolder) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    onProgress?.invoke(displayName, bytesDone, totalBytes)

                    BufferedOutputStream(FileOutputStream(targetFile), 64 * 1024).use { bos ->
                        val result = item.extractSlow { data ->
                            if (isCancelled()) throw CancellationException("Anulowano rozpakowywanie")
                            bos.write(data)
                            bytesDone += data.size
                            if (bytesDone - lastReportedBytes >= 65536L) {
                                lastReportedBytes = bytesDone
                                onProgress?.invoke(displayName, bytesDone, totalBytes)
                            }
                            data.size
                        }
                        if (result != ExtractOperationResult.OK) {
                            throw Exception("Błąd wypakowywania pliku $path (złe hasło lub uszkodzony plik): $result")
                        }
                    }
                    onProgress?.invoke(displayName, bytesDone, totalBytes)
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
        outputFile: File,
        password: String? = null,
        isCancelled: () -> Boolean = { false },
        onChunkWritten: ((bytesAdded: Long) -> Unit)? = null
    ): Boolean {
        var randomAccessFile: RandomAccessFile? = null
        var inArchive: IInArchive? = null
        val normalizedTarget = targetEntryPath.replace('\\', '/').trim('/')

        return try {
            randomAccessFile = RandomAccessFile(archiveFile, "r")
            inArchive = openArchive(randomAccessFile, password)
            val simpleInArchive = inArchive.simpleInterface

            val matchedItem = simpleInArchive.archiveItems.firstOrNull { item ->
                !item.isFolder && (item.path?.replace('\\', '/')?.trim('/') == normalizedTarget)
            } ?: return false

            outputFile.parentFile?.mkdirs()
            BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024).use { bos ->
                val result = matchedItem.extractSlow { data ->
                    if (isCancelled()) throw CancellationException("Anulowano")
                    bos.write(data)
                    onChunkWritten?.invoke(data.size.toLong())
                    data.size
                }
                result == ExtractOperationResult.OK
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            false
        } finally {
            try { inArchive?.close() } catch (_: Exception) {}
            try { randomAccessFile?.close() } catch (_: Exception) {}
        }
    }
}
