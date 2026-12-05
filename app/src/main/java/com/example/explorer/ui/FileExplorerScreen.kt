package com.example.explorer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(repository: FileRepository) {
    var currentPath by remember { mutableStateOf(repository.getRootDirectory()) }
    var files by remember { mutableStateOf(emptyList<FileItem>()) }

    // Wywołuje się bezpiecznie za każdym razem, gdy zmieni się currentPath
    LaunchedEffect(currentPath) {
        files = repository.listFiles(currentPath)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentPath.split("/").last().ifEmpty { "/" }) },
                navigationIcon = {
                    IconButton(onClick = { /* Implement Back logic */ }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                }
            )
        }
    ) { paddingValues ->
        if (files.isEmpty()) {
            // Bezpieczny widok w razie pustego folderu lub braku dostępu
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "Brak plików lub brak dostępu")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                items(files) { file ->
                    FileRow(file) {
                        if (file.isDirectory) {
                            currentPath = file.path
                        } else {
                            // Handle file click (Open image, video, etc.)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FileRow(file: FileItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (file.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
            contentDescription = null,
            tint = if (file.isDirectory) Color(0xFFFFCA28) else Color.Gray // Przyjemniejszy żółty dla folderu
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = file.name, style = MaterialTheme.typography.bodyLarge)
            if (!file.isDirectory) {
                Text(
                    text = "${file.size / 1024} KB",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
