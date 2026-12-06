package com.example.explorer.repository

import android.os.Environment
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class FileRepository {

    // Pobiera ścieżkę do głównej pamięci telefonu (/storage/emulated/0)
    fun getRootPath(): String {
        return Environment.getExternalStorageDirectory().absolutePath
    }

    suspend fun getFiles(currentPath: String): List<FileItem> = withContext(Dispatchers.IO) {
        val fileList = mutableListOf<FileItem>()
        val currentDir = File(currentPath)
        
        try {
            val files = currentDir.listFiles()
            if (files != null) {
                for (file in files) {
                    fileList.add(
                        FileItem(
                            name = file.name,
                            // Mapujemy tradycyjną ścieżkę na Uri wymagane przez Compose i odtwarzacz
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

        // Sortowanie: foldery na górze, potem pliki alfabetycznie
        return@withContext fileList.sortedWith(
            compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }
}
