package com.example.explorer.repository

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class FileRepository(private val context: Context) {

    /**
     * Pobiera zawartość katalogu za pomocą bezpiecznej klasy DocumentFile.
     * Zapobiega to bezpośredniemu blokowaniu wątków przez zapytania do kursora systemowego.
     */
    suspend fun getFiles(rootUri: Uri, currentDirUri: Uri? = null): List<FileItem> = withContext(Dispatchers.IO) {
        val fileList = mutableListOf<FileItem>()
        
        try {
            // Ustalamy, czy czytamy katalog główny (root), czy podkatalog
            val targetUri = currentDirUri ?: rootUri
            
            // Pobieramy reprezentację katalogu jako obiekt DocumentFile
            val directory = DocumentFile.fromTreeUri(context, targetUri)
            
            if (directory != null && directory.isDirectory) {
                // Metoda listFiles() jest bezpieczna i w pełni zaimplementowana w SDK Androida
                val files = directory.listFiles()
                
                for (file in files) {
                    val name = file.name ?: "Nieznany plik"
                    val uri = file.uri
                    val isDir = file.isDirectory
                    val size = if (!isDir) file.length() else 0L
                    
                    fileList.add(
                        FileItem(
                            name = name,
                            uri = uri,
                            isDirectory = isDir,
                            size = size
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // Zwrócenie pustej listy zapobiega zawieszeniu interfejsu (ANR)
            return@withContext emptyList<FileItem>()
        }

        // Sortowanie: najpierw foldery, potem pliki alfabetycznie
        return@withContext fileList.sortedWith(
            compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }
}
