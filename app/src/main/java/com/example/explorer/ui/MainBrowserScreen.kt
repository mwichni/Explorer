package com.example.explorer.ui

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Struktury danych dla obsługi Schowka (Kopiuj / Wytnij)
data class ClipboardData(
    val sourcePath: String,
    val mode: ClipboardMode
)
enum class ClipboardMode { COPY, CUT }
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
    
    var refreshTrigger by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    // Stan globalnego schowka w aplikacji
    var clipboard by remember { mutableStateOf<ClipboardData?>(null) }

    LaunchedEffect(currentPath, refreshTrigger) {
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

    BackHandler(enabled = pathStack.isNotEmpty()) {
        pathStack.removeLast()
    }

    val breadcrumbSegments = remember(currentPath, rootPath) {
        val segments = mutableListOf<Pair<String, String>>()
        segments.add(Pair("Pamięć wewnętrzna", rootPath))
        
        if (currentPath != rootPath) {
            val relativePath = currentPath.removePrefix(rootPath).trim('/')
            if (relativePath.isNotEmpty()) {
                val parts = relativePath.split("/")
                var accumulatedPath = rootPath
                for (part in parts) {
                    accumulatedPath = "$accumulatedPath/$part"
                    segments.add(Pair(part, accumulatedPath))
                }
            }
        }
        segments
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Start
                    ) {
                        items(breadcrumbSegments.size) { index ->
                            val (name, fullPath) = breadcrumbSegments[index]
                            val isLast = index == breadcrumbSegments.size - 1

                            Text(
                                text = name,
                                style = if (isLast) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable(!isLast) {
                                        if (fullPath == rootPath) {
                                            pathStack.clear()
                                        } else {
                                            val targetIndex = pathStack.indexOf(fullPath)
                                            if (targetIndex != -1) {
                                                while (pathStack.size > targetIndex + 1) {
                                                    pathStack.removeLast()
                                                }
                                            }
                                        }
                                    }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                            )

                            if (!isLast) {
                                Text(
                                    text = " > ",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    if (pathStack.isNotEmpty()) {
                        IconButton(onClick = { pathStack.removeLast() }) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            clipboard?.let { data ->
                ExtendedFloatingActionButton(
                    text = { Text(if (data.mode == ClipboardMode.COPY) "Wklej kopię" else "Przenieś tutaj") },
                    icon = { Icon(Icons.Default.Check, contentDescription = "Wklej") },
                    onClick = {
                        scope.launch {
                            isLoading = true
                            if (data.mode == ClipboardMode.COPY) {
                                repository.copyFile(data.sourcePath, currentPath)
                            } else {
                                val res = repository.moveFile(data.sourcePath, currentPath)
                                if (res) clipboard = null
                            }
                            refreshTrigger++
                            isLoading = false
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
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
                    currentPath = currentPath,
                    repository = repository,
                    onRefresh = { refreshTrigger++ },
                    onClipboardAction = { source, mode ->
                        clipboard = ClipboardData(source, mode)
                    },
                    onItemClick = { item ->
                        if (item.isDirectory) {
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListView(
    fileItems: List<FileItem>,
    currentPath: String,
    repository: FileRepository,
    onRefresh: () -> Unit,
    onClipboardAction: (String, ClipboardMode) -> Unit,
    onItemClick: (FileItem) -> Unit
) {
    var selectedItemForMenu by remember { mutableStateOf<FileItem?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var newNameText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(fileItems) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onItemClick(item) },
                            onLongClick = {
                                selectedItemForMenu = item
                                newNameText = item.name
                            }
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ext = item.name.substringAfterLast('.', "").lowercase()
                    val icon = when {
                        item.isDirectory -> when (item.name.lowercase()) {
                            "download" -> Icons.Default.ArrowDropDown
                            "dcim", "pictures" -> Icons.Default.Share
                            "music", "audiobooks" -> Icons.Default.List
                            "movies", "documents" -> Icons.Default.Menu
                            else -> Icons.Default.Home
                        }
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

        selectedItemForMenu?.let { item ->
            AlertDialog(
                onDismissRequest = { selectedItemForMenu = null },
                title = { Text(text = item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = { Text("Zarządzaj plikiem lub folderem. Wybierz operację.") },
                confirmButton = {
                    TextButton(onClick = { selectedItemForMenu = null }) { Text("Anuluj") }
                },
                dismissButton = {
                    Column {
                        Row {
                            TextButton(onClick = { 
                                onClipboardAction("$currentPath/${item.name}", ClipboardMode.COPY)
                                selectedItemForMenu = null
                            }) { Text("Kopiuj") }
                            
                            TextButton(onClick = { 
                                onClipboardAction("$currentPath/${item.name}", ClipboardMode.CUT)
                                selectedItemForMenu = null
                            }) { Text("Wytnij") }
                        }
                        Row {
                            TextButton(onClick = { showRenameDialog = true }) { Text("Zmień nazwę") }
                            TextButton(onClick = { showDeleteDialog = true }) { 
                                Text("Usuń", color = MaterialTheme.colorScheme.error) 
                            }
                        }
                    }
                }
            )
        }

        if (showDeleteDialog && selectedItemForMenu != null) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false; selectedItemForMenu = null },
                title = { Text("Potwierdź usunięcie") },
                text = { Text("Czy na pewno chcesz trwale usunąć ${selectedItemForMenu!!.name}?") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            scope.launch {
                                val fullPath = "$currentPath/${selectedItemForMenu!!.name}"
                                repository.deleteFile(fullPath)
                                onRefresh()
                                showDeleteDialog = false
                                selectedItemForMenu = null
                            }
                        }
                    ) { Text("Usuń") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false; selectedItemForMenu = null }) { Text("Anuluj") }
                }
            )
        }

        if (showRenameDialog && selectedItemForMenu != null) {
            AlertDialog(
                onDismissRequest = { showRenameDialog = false; selectedItemForMenu = null },
                title = { Text("Zmień nazwę") },
                text = {
                    TextField(
                        value = newNameText,
                        onValueChange = { newNameText = it },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        scope.launch {
                            val fullPath = "$currentPath/${selectedItemForMenu!!.name}"
                            repository.renameFile(fullPath, newNameText)
                            onRefresh()
                            showRenameDialog = false
                            selectedItemForMenu = null
                        }
                    }) { Text("Zapisz") }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false; selectedItemForMenu = null }) { Text("Anuluj") }
                }
            )
        }
    }
}
fun formatFileSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format("%.2f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}

@Composable
fun VideoPlayerScreen(fileUri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current

    val mediaItem = remember(fileUri) {
        if (fileUri.scheme == "file") {
            MediaItem.fromUri(Uri.parse(fileUri.path))
        } else {
            MediaItem.fromUri(fileUri)
        }
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(mediaItem)
            prepare()
            playWhenReady = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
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
                .align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.4f), shape = CircleShape)
        ) {
            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Zamknij", tint = Color.White)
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
