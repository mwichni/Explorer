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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
                        text = if (currentMode == "DASHBOARD") "Explorer" else currentPath.split("/").last().ifEmpty { "Główna pamięć" },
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
// Wektory rysujące prawdziwy kształt folderu i pliku z zakładką
val FolderIcon: ImageVector
    get() = ImageVector.Builder(name = "Folder", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = androidx.compose.ui.graphics.vector.SolidColor(Color.Unspecified)) {
            moveTo(10f, 4f)
            lineTo(4f, 4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            lineTo(20f, 20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            lineTo(22f, 8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            lineTo(12f, 6f)
            lineTo(10f, 4f)
            close()
        }
    }.build()

val FileIcon: ImageVector
    get() = ImageVector.Builder(name = "File", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = androidx.compose.ui.graphics.vector.SolidColor(Color.Unspecified)) {
            moveTo(14f, 2f)
            lineTo(6f, 2f)
            curveTo(4.9f, 2f, 4f, 2.9f, 4f, 4f)
            lineTo(4f, 20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
            lineTo(18f, 22f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
            lineTo(20f, 8f)
            lineTo(14f, 2f)
            close()
            moveTo(13f, 9f)
            lineTo(13f, 3.5f)
            lineTo(18.5f, 9f)
            lineTo(13f, 9f)
            close()
        }
    }.build()

@Composable
fun CxDashboard(onStorageClick: () -> Unit, onCategoryClick: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().height(110.dp).clickable { onStorageClick() },
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(modifier = Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(FolderIcon, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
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
            Triple("Pobrane", FileIcon, Color(0xFF29B6F6)),
            Triple("Muzyka", FileIcon, Color(0xFF66BB6A)),
            Triple("Filmy", FileIcon, Color(0xFFAB47BC))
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
        Icon(FolderIcon, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Gray)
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isVideo = file.extension.lowercase() in listOf("mp4", "mkv")
        val isAudio = file.extension.lowercase() in listOf("mp3", "wav", "m4a")

        // Dobieranie kształtu i koloru ikony
        val (icon, iconColor) = when {
            file.isDirectory -> Pair(FolderIcon, Color(0xFFFFCA28)) // Klasyczny żółty folder Cx Explorer
            isVideo -> Pair(FileIcon, Color(0xFF42A5F5))         // Niebieski dla wideo
            isAudio -> Pair(FileIcon, Color(0xFF66BB6A))         // Zielony dla audio
            else -> Pair(FileIcon, Color(0xFF90A4AE))            // Szary dla dokumentów
        }

        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = iconColor)
        Spacer(modifier = Modifier.width(16.dp))
        
        // Układ tekstu identyczny jak w Cx Explorerze
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name, 
                style = MaterialTheme.typography.bodyLarge, 
                color = MaterialTheme.colorScheme.onBackground, 
                maxLines = 1, 
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Wyświetlanie informacji o zawartości / rozmiarze
                if (file.isDirectory) {
                    val subFiles = File(file.path).listFiles()
                    val count = subFiles?.size ?: 0
                    Text(
                        text = if (count == 1) "1 item" else "$count items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                } else {
                    Text(
                        text = "${file.size / 1024} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                }
                
                // Formatowanie i wyświetlanie daty po prawej stronie
                val sdf = SimpleDateFormat("d MMM yyyy", Locale("pl"))
                val dateStr = sdf.format(Date(file.lastModified))
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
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
