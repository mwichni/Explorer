package com.example.explorer.ui

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBrowserScreen(
    rootPath: String,
    repository: FileRepository,
    onVideoClick: (Uri) -> Unit
) {
    val pathStack = remember { mutableStateListOf<String>() }
    val currentPath = pathStack.lastOrNull() ?: rootPath

    var fileItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Ładowanie plików przy każdej zmianie ścieżki
    LaunchedEffect(currentPath) {
        isLoading = true
        errorMessage = null
        try {
            val result = withContext(Dispatchers.IO) {
                repository.getFiles(currentPath)
            }
            fileItems = result
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Błąd odczytu katalogu"
        } finally {
            isLoading = false
        }
    }

    // Obsługa systemowego przycisku Wstecz
    BackHandler(enabled = pathStack.isNotEmpty()) {
        pathStack.removeLast()
    }

    // Dynamiczny i czytelny pasek ścieżki (breadcrumbs) jak w Cx Explorer
    val breadcrumbTitle = remember(currentPath, rootPath) {
        if (currentPath == rootPath) {
            "Pamięć wewnętrzna"
        } else {
            val relativePath = currentPath.removePrefix(rootPath).trim('/')
            "Pamięć > " + relativePath.replace("/", " > ")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = breadcrumbTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (pathStack.isNotEmpty()) {
                        IconButton(onClick = { pathStack.removeLast() }) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding()
                )
        ) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (errorMessage != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Błąd",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error)
                }
            } else if (fileItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Ten folder jest pusty", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                FileListView(
                    fileItems = fileItems,
                    onItemClick = { item ->
                        if (item.isDirectory) {
                            // POPRAWKA: Stabilne łączenie ciągów tekstowych zamiast błędu parsera URI
                            val separator = if (currentPath.endsWith("/")) "" else "/"
                            val nextPath = "$currentPath$separator${item.name}"
                            pathStack.add(nextPath)
                        } else {
                            if (isMediaFile(item.name)) {
                                onVideoClick(item.uri)
                            }
                        }
                    }
                )
            }
        }
    }
}
@Composable
fun FileListView(
    fileItems: List<FileItem>,
    onItemClick: (FileItem) -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(fileItems) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(item) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Rozbudowane przypisywanie ikon na podstawie rozszerzeń plików
                val ext = item.name.substringAfterLast('.', "").lowercase()
                val icon = when {
                    item.isDirectory -> Icons.Default.Home
                    isMediaFile(item.name) -> Icons.Default.PlayArrow
                    ext in listOf("zip", "rar", "7z", "tar", "gz") -> Icons.Default.Build
                    ext in listOf("jpg", "jpeg", "png", "webp", "gif") -> Icons.Default.ThumbUp
                    ext in listOf("pdf", "doc", "docx", "txt", "xlsx", "epub") -> Icons.Default.Menu
                    else -> Icons.Default.Info
                }

                val iconColor = if (item.isDirectory) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.secondary
                }

                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(32.dp)
                )
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.isDirectory && item.size > 0L) {
                        Text(
                            text = formatFileSize(item.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

fun formatFileSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format("%.2f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}

// ==========================================
// KOD ODTWARZACZA WIDEO (DOKLEJONY NA KONIEC)
// ==========================================

@Composable
fun VideoPlayerScreen(fileUri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current

    val mediaItem = remember(fileUri) {
        if (fileUri.scheme == "file") {
            androidx.media3.common.MediaItem.fromUri(Uri.parse(fileUri.path))
        } else {
            androidx.media3.common.MediaItem.fromUri(fileUri)
        }
    }

    val exoPlayer = remember {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(mediaItem)
            prepare()
            playWhenReady = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black)
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { ctx ->
                androidx.media3.ui.PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        IconButton(
            onClick = { onDismiss() },
            modifier = Modifier
                .padding(16.dp)
                .align(androidx.compose.ui.Alignment.TopStart)
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f), shape = androidx.compose.foundation.shape.CircleShape)
        ) {
            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Zamknij", tint = androidx.compose.ui.graphics.Color.White)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }
}

fun isVideoFile(fileName: String): Boolean {
    val ext = MimeTypeMap.getFileExtensionFromUrl(fileName) ?: fileName.substringAfterLast('.', "")
    val videoExtensions = setOf("mp4", "mkv", "mov", "webm", "3gp")
    return videoExtensions.contains(ext.lowercase())
}

fun isAudioFile(fileName: String): Boolean {
    val ext = MimeTypeMap.getFileExtensionFromUrl(fileName) ?: fileName.substringAfterLast('.', "")
    val audioExtensions = setOf("mp3", "wav", "m4a", "aac", "ogg")
    return audioExtensions.contains(ext.lowercase())
}

fun isMediaFile(fileName: String): Boolean {
    return isVideoFile(fileName) || isAudioFile(fileName)
}
