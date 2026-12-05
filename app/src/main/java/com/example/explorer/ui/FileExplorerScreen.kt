package com.example.explorer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(repository: FileRepository) {
    val scope = rememberCoroutineScope()
    // Zamiast: repository.getRootDirectory()
    var currentPath by remember { mutableStateOf("/storage/emulated/0") } 
    var files by remember { mutableStateOf(emptyList<FileItem>()) }
    var scaffoldState by remember { mutableStateOf(ScaffoldState()) } // Note: ScaffoldState is Material 2, using Material 3 approach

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

@Composable
fun FileRow(file: FileItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Zamień dotychczasowy blok ikon na ten:
        Icon(
            imageVector = if (file.isDirectory) Icons.Default.Home else Icons.Default.Edit,
            contentDescription = null,
            tint = if (file.isDirectory) Color(0xFFFFCA28) else Color.Gray
        )

        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = file.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (file.isDirectory) "" else "${file.size / 1024} KB",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

// Dummy ScaffoldState for compilation purposes in the snippet
class ScaffoldState
