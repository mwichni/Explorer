package com.example.explorer.repository

import android.os.Environment
import android.os.StatFs
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class FileRepository {

    // Pobiera ścieżkę do głównej pamięci telefonu (/storage/emulated/0)
    fun getRootPath(): String {
        return Environment.getExternalStorageDirectory().absolutePath
    }

    // Pobiera informacje o pamięci (całkowita i wolna przestrzeń w bajtach) - funkcja przydatna do kokpitu jak w Cx Explorer
    fun getStorageInfo(): Pair<Long, Long> {
        val path = Environment.getExternalStorageDirectory()
        val stat = StatFs(path.path)
        val blockSize = stat.blockSizeLong
        val totalBlocks = stat.blockCountLong
        val availableBlocks = stat.availableBlocksLong
        
        return Pair(totalBlocks * blockSize, availableBlocks * blockSize)
    }

    suspend fun getFiles(currentPath: String): List<FileItem> = withContext(Dispatchers.IO) {
        val fileList = mutableListOf<FileItem>()
        val currentDir = File(currentPath)
        
        try {
            val files = currentDir.listFiles()
            if (files != null) {
                for (file in files) {
                    // Ukryte pliki systemowe (zaczynające się od kropki) pomijamy, jak w standardowym widoku Cx Explorer
                    if (file.name.startsWith(".")) continue

                    fileList.add(
                        FileItem(
                            name = file.name,
                            // Pozostawiamy tymczasowo mapowanie, ale w UI/VideoPlayer będziemy przekazywać ścieżkę tekstową 
                            // lub URL z LocalHttpServer, aby uniknąć FileUriExposedException
                            uri = android.net.Uri.fromFile(file), 
                            isDirectory = file.isDirectory,
                            size = if (!file.isDirectory) file.length() else 0L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Sortowanie: foldery na górze (priorytet), potem pliki alfabetycznie (bez względu na wielkość liter)
        return@withContext fileList.sortedWith(
            compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }
        // Fizyczne usuwanie pliku lub całego folderu wraz z zawartością
    suspend fun deleteFile(path: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val file = File(path)
            if (file.exists()) {
                file.deleteRecursively() // Bezpieczne usuwanie plików i podfolderów
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // Zmiana nazwy pliku lub folderu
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
