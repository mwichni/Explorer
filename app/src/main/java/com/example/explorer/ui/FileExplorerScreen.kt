package com.example.explorer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(repository: FileRepository) {
    val rootPath = repository.getRootDirectory()
    var currentPath by remember { mutableStateOf(rootPath) }
    var files by remember { mutableStateOf(emptyList<FileItem>()) }
    var activeMediaFile by remember { mutableStateOf<FileItem?>(null) }

    // Ładowanie plików przy zmianie ścieżki
    LaunchedEffect(currentPath) {
        files = repository.listFiles(currentPath)
    }

    // Inteligentna obsługa przycisku Wstecz na telefonie
    BackHandler(enabled = currentPath != rootPath || activeMediaFile != null) {
        if (activeMediaFile != null) {
            activeMediaFile = null
        } else {
            val parentFile = File(currentPath).parentFile
            if (parentFile != null && parentFile.absolutePath.startsWith(rootPath)) {
                currentPath = parentFile.absolutePath
            } else {
                currentPath = rootPath
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    // Wyświetlanie aktualnej ścieżki względnej dla wygody użytkownika
                    val displayPath = currentPath.replace(rootPath, "Pamięć główna")
                    Text(text = displayPath, style = MaterialTheme.typography.titleMedium) 
                },
                navigationIcon = {
                    if (currentPath != rootPath || activeMediaFile != null) {
                        IconButton(onClick = {
                            if (activeMediaFile != null) {
                                activeMediaFile = null
                            } else {
                                val parentFile = File(currentPath).parentFile
                                if (parentFile != null) currentPath = parentFile.absolutePath
                            }
                        }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz")
                        }
                    } else {
                        IconButton(onClick = { /* Menu */ }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (activeMediaFile != null) {
                // Ekran odtwarzacza multimediów
                MediaPlayerView(file = activeMediaFile!!)
            } else if (files.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Ten folder jest pusty lub brak dostępu")
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(files) { file ->
                        FileRow(file) {
                            if (file.isDirectory) {
                                currentPath = file.path
                            } else {
                                val ext = file.extension.lowercase()
                                if (ext in listOf("mp4", "mkv", "3gp", "mp3", "wav", "ogg", "m4a")) {
                                    activeMediaFile = file
                                } else {
                                    // Obsługa otwierania innych typów plików przez intencje systemowe
                                }
                            }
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isVideo = file.extension.lowercase() in listOf("mp4", "mkv", "3gp")
        val isAudio = file.extension.lowercase() in listOf("mp3", "wav", "ogg", "m4a")

        Icon(
            imageVector = Icons.Default.Home,
            contentDescription = null,
            tint = when {
                file.isDirectory -> Color(0xFFFFCA28) // Żółty dla folderów
                isVideo -> Color(0xFF42A5F5)        // Niebieski dla wideo
                isAudio -> Color(0xFF66BB6A)        // Zielony dla muzyki
                else -> Color.Gray
            }
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = file.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (file.isDirectory) "Folder" else "${file.size / 1024} KB",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )
        }
    }
}

@Composable
fun MediaPlayerView(file: FileItem) {
    val context = LocalContext.current
    val isVideo = file.extension.lowercase() in listOf("mp4", "mkv", "3gp")

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (isVideo) {
            // Natywny odtwarzacz wideo
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(File(file.path)))
                        setOnPreparedListener { start() }
                        val controller = android.widget.MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                    }
                },
                modifier = Modifier.fillMaxWidth().aspectRatio(16/9f)
            )
        } else {
            // Interfejs odtwarzania audio
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "Odtwarzanie dźwięku", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = file.name, style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                Spacer(modifier = Modifier.height(24.dp))
                
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.fromFile(File(file.path)))
                            setOnPreparedListener { start() }
                            val controller = android.widget.MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                        }
                    },
                    modifier = Modifier.fillMaxSize() // Ukryty miniaturowy odtwarzacz dla samego dźwięku
                )
                Text(text = "Użyj panelu sterowania na dole, aby przewijać", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
