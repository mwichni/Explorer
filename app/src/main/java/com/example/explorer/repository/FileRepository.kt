package com.example.explorer.repository

import android.content.Context
import android.os.Environment
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class FileRepository(private val context: Context) {

    suspend fun listFiles(path: String): List<FileItem> = withContext(Dispatchers.IO) {
        val directory = File(path)
        if (!directory.exists() || !directory.isDirectory) {
            return@withContext emptyList()
        }

        directory.listFiles()?.map { file ->
            FileItem(
                name = file.name,
                path = file.absolutePath,
                isDirectory = file.isDirectory,
                size = file.length(),
                lastModified = file.lastModified(),
                extension = file.extension
            )
        } ?: emptyList()
    }

    fun getRootDirectory(): String {
        return Environment.getExternalStorageDirectory().absolutePath
    }
}
