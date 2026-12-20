package com.example.explorer.utils

import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

object Rar5Helper {

    fun listEntries(
        archiveFile: File,
        addFn: (rawName: String, isDir: Boolean, size: Long, compressed: Long) -> Unit
    ) {
        RandomAccessFile(archiveFile, "r").use { raf ->
            SevenZip.openInArchive(null, RandomAccessFileInStream(raf)).use { inArchive ->
                val count = inArchive.numberOfItems
                for (i in 0 until count) {
                    val path = inArchive.getStringProperty(i, PropID.PATH).orEmpty()
                    if (path.isBlank()) continue
                    val isDir = (inArchive.getProperty(i, PropID.IS_FOLDER) as? Boolean) ?: false
                    val size = (inArchive.getProperty(i, PropID.SIZE) as? Long) ?: 0L
                    val packed = (inArchive.getProperty(i, PropID.PACKED_SIZE) as? Long) ?: size
                    addFn(path, isDir, size, packed)
                }
            }
        }
    }

    fun extractAll(archiveFile: File, safeTarget: (String) -> File) {
        RandomAccessFile(archiveFile, "r").use { raf ->
            SevenZip.openInArchive(null, RandomAccessFileInStream(raf)).use { inArchive ->
                val indices = IntArray(inArchive.numberOfItems) { it }
                inArchive.extract(indices, false, MultiExtractCallback(inArchive, safeTarget))
            }
        }
    }

    fun extractSingle(archiveFile: File, entryFullPath: String, outFile: File): Boolean {
        RandomAccessFile(archiveFile, "r").use { raf ->
            SevenZip.openInArchive(null, RandomAccessFileInStream(raf)).use { inArchive ->
                val count = inArchive.numberOfItems
                for (i in 0 until count) {
                    val rawPath = inArchive.getStringProperty(i, PropID.PATH).orEmpty()
                    val normalized = rawPath.replace('\\', '/').trim('/')
                    val isDir = (inArchive.getProperty(i, PropID.IS_FOLDER) as? Boolean) ?: false
                    if (!isDir && normalized == entryFullPath) {
                        inArchive.extract(
                            intArrayOf(i),
                            false,
                            SingleFileExtractCallback(outFile)
                        )
                        return outFile.exists()
                    }
                }
            }
        }
        return false
    }

    private class MultiExtractCallback(
        private val inArchive: IInArchive,
        private val safeTarget: (String) -> File
    ) : IArchiveExtractCallback {

        private var currentStream: BufferedOutputStream? = null

        override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? {
            closeCurrent()
            if (extractAskMode != ExtractAskMode.EXTRACT) return null
            val path = inArchive.getStringProperty(index, PropID.PATH).orEmpty()
            if (path.isBlank()) return null
            val isDir = (inArchive.getProperty(index, PropID.IS_FOLDER) as? Boolean) ?: false
            val target = safeTarget(path)
            if (isDir) {
                target.mkdirs()
                return null
            }
            target.parentFile?.mkdirs()
            val bos = BufferedOutputStream(FileOutputStream(target))
            currentStream = bos
            return ISequentialOutStream { data ->
                bos.write(data)
                data.size
            }
        }

        override fun prepareOperation(extractAskMode: ExtractAskMode) {}

        override fun setOperationResult(extractOperationResult: ExtractOperationResult) {
            closeCurrent()
        }

        override fun setTotal(total: Long) {}
        override fun setCompleted(completeValue: Long) {}

        private fun closeCurrent() {
            try {
                currentStream?.flush()
                currentStream?.close()
            } catch (_: Exception) {
            } finally {
                currentStream = null
            }
        }
    }

    private class SingleFileExtractCallback(
        private val outFile: File
    ) : IArchiveExtractCallback {

        private var currentStream: BufferedOutputStream? = null

        override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? {
            closeCurrent()
            if (extractAskMode != ExtractAskMode.EXTRACT) return null
            outFile.parentFile?.mkdirs()
            val bos = BufferedOutputStream(FileOutputStream(outFile))
            currentStream = bos
            return ISequentialOutStream { data ->
                bos.write(data)
                data.size
            }
        }

        override fun prepareOperation(extractAskMode: ExtractAskMode) {}

        override fun setOperationResult(extractOperationResult: ExtractOperationResult) {
            closeCurrent()
        }

        override fun setTotal(total: Long) {}
        override fun setCompleted(completeValue: Long) {}

        private fun closeCurrent() {
            try {
                currentStream?.flush()
                currentStream?.close()
            } catch (_: Exception) {
            } finally {
                currentStream = null
            }
        }
    }
}
