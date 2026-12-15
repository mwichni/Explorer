package com.example.explorer.data

import android.net.Uri

data class FileItem(
    val name: String,
    val uri: Uri,
    val isDirectory: Boolean,
    val size: Long = 0L,
    val lastModified: Long = 0L // Nowe pole na datę modyfikacji
)
