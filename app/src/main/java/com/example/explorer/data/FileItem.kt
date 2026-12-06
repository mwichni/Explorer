package com.example.explorer.data

import android.net.Uri

data class FileItem(
    val name: String,
    val uri: Uri,          // Zmiana z String path na Uri
    val isDirectory: Boolean,
    val size: Long = 0L
)
