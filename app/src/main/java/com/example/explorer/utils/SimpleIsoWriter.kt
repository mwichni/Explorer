package com.example.explorer.utils

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

object SimpleIsoWriter {

    private const val SECTOR_SIZE = 2048

    private class IsoNode(
        val name: String,
        val file: File?,
        val isDir: Boolean,
        val children: MutableList<IsoNode> = mutableListOf(),
        var startSector: Int = 0,
        var dataSize: Int = 0
    )

    fun createIso(sources: List<File>, outputIso: File) {
        val root = IsoNode("", null, isDir = true)
        for (src in sources) {
            if (src.exists()) {
                root.children.add(buildTree(src))
            }
        }

        val allDirs = mutableListOf<IsoNode>()
        val allFiles = mutableListOf<IsoNode>()
        collectNodes(root, allDirs, allFiles)

        // Sektory 0..15: pusty obszar systemowy, 16: Primary Volume Descriptor, 17: Terminator
        var nextSector = 18

        // Przydzielamy sektory dla każdego katalogu
        for (dir in allDirs) {
            dir.startSector = nextSector
            val dirBytes = serializeDirectory(dir, dir)
            dir.dataSize = dirBytes.size
            nextSector += (dirBytes.size + SECTOR_SIZE - 1) / SECTOR_SIZE
        }

        // Przydzielamy sektory dla plików
        for (fNode in allFiles) {
            fNode.startSector = nextSector
            val len = fNode.file?.length()?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0
            fNode.dataSize = len
            nextSector += if (len == 0) 1 else (len + SECTOR_SIZE - 1) / SECTOR_SIZE
        }

        val totalSectors = nextSector

        RandomAccessFile(outputIso, "rw").use { raf ->
            raf.setLength(totalSectors.toLong() * SECTOR_SIZE)

            // Sektor 16: Primary Volume Descriptor (PVD)
            val pvd = ByteBuffer.allocate(SECTOR_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            pvd.put(0, 1.toByte()) // Type = 1 (Primary)
            pvd.position(1)
            pvd.put("CD001".toByteArray(StandardCharsets.US_ASCII))
            pvd.put(6, 1.toByte()) // Version = 1
            putAsciiPadded(pvd, 40, 32, outputIso.nameWithoutExtension.uppercase())
            putBothEndian32(pvd, 80, totalSectors)
            putBothEndian16(pvd, 120, 1) // Volume Set Size
            putBothEndian16(pvd, 124, 1) // Volume Sequence Number
            putBothEndian16(pvd, 128, SECTOR_SIZE) // Logical Block Size

            // Root Directory Record w PVD (offset 156, 34 bajty)
            val rootRec = buildDirRecord(byteArrayOf(0x00), root.startSector, root.dataSize, isDir = true)
            pvd.position(156)
            pvd.put(rootRec)

            raf.seek(16L * SECTOR_SIZE)
            raf.write(pvd.array())

            // Sektor 17: Volume Descriptor Set Terminator
            val term = ByteArray(SECTOR_SIZE)
            term[0] = 255.toByte()
            "CD001".toByteArray(StandardCharsets.US_ASCII).copyInto(term, 1)
            term[6] = 1
            raf.seek(17L * SECTOR_SIZE)
            raf.write(term)

            // Zapis katalogów
            for (dir in allDirs) {
                val parent = findParent(root, dir) ?: root
                val bytes = serializeDirectory(dir, parent)
                raf.seek(dir.startSector.toLong() * SECTOR_SIZE)
                raf.write(bytes)
            }

            // Zapis zawartości plików
            val buf = ByteArray(64 * 1024)
            for (fNode in allFiles) {
                val srcFile = fNode.file ?: continue
                raf.seek(fNode.startSector.toLong() * SECTOR_SIZE)
                BufferedInputStream(FileInputStream(srcFile)).use { bis ->
                    var read: Int
                    while (bis.read(buf).also { read = it } != -1) {
                        raf.write(buf, 0, read)
                    }
                }
            }
        }
    }

    private fun buildTree(file: File): IsoNode {
        val cleanName = sanitizeIsoName(file.name, file.isDirectory)
        return if (file.isDirectory) {
            val children = file.listFiles()?.map { buildTree(it) }?.toMutableList() ?: mutableListOf()
            IsoNode(cleanName, file, isDir = true, children = children)
        } else {
            IsoNode(cleanName, file, isDir = false)
        }
    }

    private fun collectNodes(node: IsoNode, dirs: MutableList<IsoNode>, files: MutableList<IsoNode>) {
        if (node.isDir) {
            dirs.add(node)
            node.children.forEach { collectNodes(it, dirs, files) }
        } else {
            files.add(node)
        }
    }

    private fun findParent(current: IsoNode, target: IsoNode): IsoNode? {
        if (target in current.children) return current
        for (child in current.children) {
            if (child.isDir) {
                val found = findParent(child, target)
                if (found != null) return found
            }
        }
        return null
    }

    private fun serializeDirectory(dir: IsoNode, parent: IsoNode): ByteArray {
        val records = mutableListOf<ByteArray>()
        records.add(buildDirRecord(byteArrayOf(0x00), dir.startSector, dir.dataSize, isDir = true))
        records.add(buildDirRecord(byteArrayOf(0x01), parent.startSector, parent.dataSize, isDir = true))

        for (child in dir.children) {
            val idStr = if (child.isDir) child.name else "${child.name};1"
            val idBytes = idStr.toByteArray(StandardCharsets.US_ASCII)
            records.add(buildDirRecord(idBytes, child.startSector, child.dataSize, isDir = child.isDir))
        }

        val totalRaw = records.sumOf { it.size }
        val paddedSize = ((totalRaw + SECTOR_SIZE - 1) / SECTOR_SIZE) * SECTOR_SIZE
        val out = ByteArray(paddedSize)
        var pos = 0
        for (rec in records) {
            if ((pos % SECTOR_SIZE) + rec.size > SECTOR_SIZE) {
                pos = ((pos / SECTOR_SIZE) + 1) * SECTOR_SIZE
            }
            if (pos + rec.size <= out.size) {
                rec.copyInto(out, pos)
                pos += rec.size
            }
        }
        return out
    }

    private fun buildDirRecord(fileId: ByteArray, sector: Int, size: Int, isDir: Boolean): ByteArray {
        val pad = if (fileId.size % 2 == 0) 1 else 0
        val recLen = 33 + fileId.size + pad
        val bb = ByteBuffer.allocate(recLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.put(0, recLen.toByte())
        putBothEndian32(bb, 2, sector)
        putBothEndian32(bb, 10, size)
        bb.put(25, (if (isDir) 0x02 else 0x00).toByte())
        putBothEndian16(bb, 28, 1)
        bb.put(32, fileId.size.toByte())
        bb.position(33)
        bb.put(fileId)
        return bb.array()
    }

    private fun sanitizeIsoName(raw: String, isDir: Boolean): String {
        val upper = raw.uppercase(java.util.Locale.US).replace(Regex("[^A-Z0-9_.]"), "_")
        return if (isDir) {
            upper.replace(".", "_").take(31).ifEmpty { "DIR" }
        } else {
            val dot = upper.lastIndexOf('.')
            if (dot > 0) {
                val base = upper.substring(0, dot).replace(".", "_").take(24).ifEmpty { "FILE" }
                val ext = upper.substring(dot + 1).replace(".", "").take(6)
                "$base.$ext"
            } else {
                upper.replace(".", "_").take(30).ifEmpty { "FILE" }
            }
        }
    }

    private fun putBothEndian16(bb: ByteBuffer, offset: Int, value: Int) {
        bb.putShort(offset, value.toShort())
        bb.putShort(offset + 2, java.lang.Short.reverseBytes(value.toShort()))
    }

    private fun putBothEndian32(bb: ByteBuffer, offset: Int, value: Int) {
        bb.putInt(offset, value)
        bb.putInt(offset + 4, Integer.reverseBytes(value))
    }

    private fun putAsciiPadded(bb: ByteBuffer, offset: Int, length: Int, text: String) {
        val clean = text.replace(Regex("[^A-Z0-9_ ]"), "_").padEnd(length, ' ').take(length)
        bb.position(offset)
        bb.put(clean.toByteArray(StandardCharsets.US_ASCII))
    }
}
