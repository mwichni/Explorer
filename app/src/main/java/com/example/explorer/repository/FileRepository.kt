package com.example.explorer.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class FileRepository(private val context: Context) {

    /**
     * Pobiera zawartość katalogu wskazanego przez rootUri lub dowolny podkatalog (currentDirUri).
     * Działa w pełni asynchronicznie na wątku IO.
     */
    suspend fun getFiles(rootUri: Uri, currentDirUri: Uri? = null): List<FileItem> = withContext(Dispatchers.IO) {
        val fileList = mutableListOf<FileItem>()
        val resolver = context.contentResolver

        // Jeśli currentDirUri nie zostało podane, czytamy główny katalog (root)
        val targetUri = currentDirUri ?: rootUri
        
        try {
            // Ustalamy dokument ID dla wybranego podfolderu
            val documentId = if (currentDirUri != null) {
                DocumentsContract.getDocumentId(targetUri)
            } else {
                DocumentsContract.getTreeDocumentId(rootUri)
            }

            // Budujemy URI wskazujące na dzieci (zawartość) tego katalogu
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, documentId)

            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )

            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idIndex)
                    val name = cursor.getString(nameIndex) ?: "Nieznany plik"
                    val mimeType = cursor.getString(mimeIndex)
                    val size = if (!cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else 0L

                    val isDir = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
                    // Tworzymy unikalne, poprawne URI dla pliku/folderu potomnego
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(rootUri, childId)

                    fileList.add(
                        FileItem(
                            name = name,
                            uri = childUri,
                            isDirectory = isDir,
                            size = size
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw IOException("Nie udało się odczytać zawartości katalogu przez SAF", e)
        }

        // Sortowanie: najpierw katalogi alfabetycznie, potem pliki alfabetycznie
        return@withContext fileList.sortedWith(
            compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }
}
