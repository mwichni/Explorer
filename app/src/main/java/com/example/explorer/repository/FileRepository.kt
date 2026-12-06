package com.example.explorer.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.explorer.data.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class FileRepository(private val context: Context) {

    suspend fun getFiles(rootUri: Uri, currentDirUri: Uri? = null): List<FileItem> = withContext(Dispatchers.IO) {
        val fileList = mutableListOf<FileItem>()
        val resolver = context.contentResolver
        val targetUri = currentDirUri ?: rootUri
        
        try {
            val documentId = if (currentDirUri != null) {
                DocumentsContract.getDocumentId(targetUri)
            } else {
                DocumentsContract.getTreeDocumentId(rootUri)
            }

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
            // Zwracamy pustą listę zamiast crashować lub zawieszać aplikację
            return@withContext emptyList<FileItem>()
        }

        return@withContext fileList.sortedWith(
            compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
        )
    }
}
