package com.example.explorer.ui

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(repository: FileRepository) {
    val rootPath = repository.getRootDirectory()
    var currentMode by remember { mutableStateOf("DASHBOARD") }
    var currentPath by remember { mutableStateOf(rootPath) }
    var files by remember { mutableStateOf(emptyList<FileItem>()) }
    var activeMediaFile by remember { mutableStateOf<FileItem?>(null) }

    LaunchedEffect(currentPath, currentMode) {
        if (currentMode == "BROWSER") {
            files = repository.listFiles(currentPath)
        }
    }

    BackHandler(enabled = currentMode == "BROWSER" || activeMediaFile != null) {
        if (activeMediaFile != null) {
            activeMediaFile = null
        } else {
            val parentFile = File(currentPath).parentFile
            if (parentFile != null && parentFile.absolutePath.startsWith(rootPath) && currentPath != rootPath) {
                currentPath = parentFile.absolutePath
            } else {
                currentMode = "DASHBOARD"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (currentMode == "DASHBOARD") "Cx Explorer" else currentPath.split("/").last().ifEmpty { "Pamięć" },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    if (currentMode == "BROWSER" || activeMediaFile != null) {
                        IconButton(onClick = {
                            if (activeMediaFile != null) {
                                activeMediaFile = null
                            } else {
                                val parentFile = File(currentPath).parentFile
                                if (parentFile != null && parentFile.absolutePath.startsWith(rootPath) && currentPath != rootPath) {
                                    currentPath = parentFile.absolutePath
                                } else {
                                    currentMode = "DASHBOARD"
                                }
                            }
                        }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (activeMediaFile != null) {
                MediaPlayerView(file = activeMediaFile!!)
            } else if (currentMode == "DASHBOARD") {
                CxDashboard(
                    onStorageClick = {
                        currentPath = rootPath
                        currentMode = "BROWSER"
                    },
                    onCategoryClick = { category ->
                        currentPath = when (category) {
                            "Pobrane" -> "$rootPath/Download"
                            "Muzyka" -> "$rootPath/Music"
                            "Filmy" -> "$rootPath/Movies"
                            else -> rootPath
                        }
                        currentMode = "BROWSER"
                    }
                )
            } else {
                Column {
                    BreadcrumbsRow(currentPath, rootPath) { clickedPath -> currentPath = clickedPath }
                    if (files.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(text = "Folder jest pusty", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(files) { file ->
                                CxFileRow(file) {
                                    if (file.isDirectory) {
                                        currentPath = file.path
                                    } else {
                                        val ext = file.extension.lowercase()
                                        if (ext in listOf("mp4", "mkv", "mp3", "wav", "m4a")) {
                                            activeMediaFile = file
                                        }
                                    }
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
fun CxDashboard(onStorageClick: () -> Unit, onCategoryClick: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().height(110.dp).clickable { onStorageClick() },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(modifier = Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(text = "Główna pamięć", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(text = "Przeglądaj wszystkie pliki", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Kategorie", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
        Spacer(modifier = Modifier.height(12.dp))

        val categories = listOf(
            Triple("Pobrane", Icons.Default.Build, Color(0xFF29B6F6)),
            Triple("Muzyka", Icons.Default.Refresh, Color(0xFF66BB6A)),
            Triple("Filmy", Icons.Default.PlayArrow, Color(0xFFAB47BC))
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(categories) { (name, icon, color) ->
                Card(
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onCategoryClick(name) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = color)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun BreadcrumbsRow(currentPath: String, rootPath: String, onPathClick: (String) -> Unit) {
    val relativePath = currentPath.replace(rootPath, "Pamięć")
    Row(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Gray)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = relativePath.replace("/", " > "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
@Composable
fun CxFileRow(file: FileItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isVideo = file.extension.lowercase() in listOf("mp4", "mkv")
        val isAudio = file.extension.lowercase() in listOf("mp3", "wav", "m4a")

        val (icon, iconColor) = when {
            file.isDirectory -> Pair(Icons.Default.Home, Color(0xFFFFCA28))
            isVideo -> Pair(Icons.Default.PlayArrow, Color(0xFF42A5F5))
            isAudio -> Pair(Icons.Default.Refresh, Color(0xFF66BB6A))
            else -> Pair(Icons.Default.Build, Color.Gray)
        }

        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(32.dp), tint = iconColor)
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = file.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = if (file.isDirectory) "Folder" else "${file.size / 1024} KB",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
fun MediaPlayerView(file: FileItem) {
    val isVideo = file.extension.lowercase() in listOf("mp4", "mkv")
    Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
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
            modifier = Modifier.fillMaxSize()
        )
        if (!isVideo) {
            Text(text = "🎵 Odtwarzanie: ${file.name}", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
        }
    }
}
