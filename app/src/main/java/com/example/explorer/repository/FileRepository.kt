package com.example.explorer.repository

import android.net.Uri
import android.os.Environment
import android.os.StatFs
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class FileRepository {

    fun getRootPath(): String {
        return Environment.getExternalStorageDirectory().absolutePath
    }

    fun getStorageInfo(): Pair<Long, Long> {
        val path = Environment.getExternalStorageDirectory()
        val stat = StatFs(path.path)
        val blockSize = stat.blockSizeLong
        val totalBlocks = stat.blockCountLong
        val availableBlocks = stat.availableBlocksLong
        return Pair(totalBlocks * blockSize, availableBlocks * blockSize)
    }

    suspend fun getFiles(currentPath: String, showHidden: Boolean = false): List<FileItem> = withContext(Dispatchers.IO) {
        val fileList = mutableListOf<FileItem>()
        val currentDir = File(currentPath)

        try {
            val files = currentDir.listFiles()
            if (files != null) {
                for (file in files) {
                    if (!showHidden && file.name.startsWith(".")) continue

                    fileList.add(
                        FileItem(
                            name = file.name,
                            uri = Uri.fromFile(file),
                            isDirectory = file.isDirectory,
                            size = if (!file.isDirectory) file.length() else 0L,
                            lastModified = file.lastModified(),
                            childCount = if (file.isDirectory) {
                                file.listFiles()?.count { showHidden || !it.name.startsWith(".") } ?: 0
                            } else {
                                0
                            }
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return@withContext fileList
    }

    suspend fun createFolder(parentPath: String, folderName: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val newDir = File(parentPath, folderName.trim())
            if (!newDir.exists()) {
                newDir.mkdirs()
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun createFile(parentPath: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val newFile = File(parentPath, fileName.trim())
            if (!newFile.exists()) {
                newFile.createNewFile()
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun deleteFile(path: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val file = File(path)
            if (file.exists()) {
                file.deleteRecursively()
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun renameFile(currentPath: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val currentFile = File(currentPath)
            if (currentFile.exists()) {
                val parentDir = currentFile.parentFile
                val newFile = File(parentDir, newName)
                currentFile.renameTo(newFile)
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
