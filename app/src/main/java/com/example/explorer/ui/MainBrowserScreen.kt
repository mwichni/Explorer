package com.example.explorer.ui

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBrowserScreen(
    rootUri: Uri,
    repository: FileRepository,
    onVideoClick: (Uri) -> Unit,
    onChangeFolderClick: () -> Unit
) {
    val directoryStack = remember { mutableStateListOf<Uri>() }
    val currentDirectoryUri = directoryStack.lastOrNull()

    var fileItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(rootUri, currentDirectoryUri) {
        isLoading = true
        errorMessage = null
        try {
            fileItems = repository.getFiles(rootUri, currentDirectoryUri)
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Błąd odczytu katalogu"
        } finally {
            isLoading = false
        }
    }

    BackHandler(enabled = directoryStack.isNotEmpty()) {
        directoryStack.removeLast()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (directoryStack.isEmpty()) "Główny katalog" else "Podkatalog",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (directoryStack.isNotEmpty()) {
                        IconButton(onClick = { directoryStack.removeLast() }) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { onChangeFolderClick() }) {
                        Icon(imageVector = Icons.Default.Build, contentDescription = "Zmień folder")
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
            when {
                isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                errorMessage != null -> {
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
                }
                fileItems.isEmpty() -> {
                    Text(
                        text = "Folder jest pusty",
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    FileListView(
                        fileItems = fileItems,
                        onItemClick = { item ->
                            if (item.isDirectory) {
                                directoryStack.add(item.uri)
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
                val icon = when {
                    item.isDirectory -> Icons.Default.Home
                    isMediaFile(item.name) -> Icons.Default.PlayArrow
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

@Composable
fun VideoPlayerScreen(fileUri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val libVLC = remember { LibVLC(context, arrayListOf("-vvv")) }
    val mediaPlayer = remember { MediaPlayer(libVLC) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).apply {
                    mediaPlayer.attachViews(this, null, true, false)
                    try {
                        context.contentResolver.openFileDescriptor(fileUri, "r")?.use { pfd ->
                            val media = Media(libVLC, pfd.fileDescriptor)
                            mediaPlayer.media = media
                            media.release()
                            mediaPlayer.play()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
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
            mediaPlayer.stop()
            mediaPlayer.detachViews()
            mediaPlayer.release()
            libVLC.release()
        }
    }
}

fun isVideoFile(fileName: String): Boolean {
    val ext = MimeTypeMap.getFileExtensionFromUrl(fileName) ?: fileName.substringAfterLast('.', "")
    val videoExtensions = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp")
    return videoExtensions.contains(ext.lowercase())
}

fun isAudioFile(fileName: String): Boolean {
    val ext = MimeTypeMap.getFileExtensionFromUrl(fileName) ?: fileName.substringAfterLast('.', "")
    val audioExtensions = setOf("mp3", "wav", "flac", "ogg", "m4a", "aac", "wma")
    return audioExtensions.contains(ext.lowercase())
}

fun isMediaFile(fileName: String): Boolean {
    return isVideoFile(fileName) || isAudioFile(fileName)
}
package com.example.explorer.ui

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBrowserScreen(
    rootUri: Uri,
    repository: FileRepository,
    onVideoClick: (Uri) -> Unit,
    onChangeFolderClick: () -> Unit
) {
    val directoryStack = remember { mutableStateListOf<Uri>() }
    val currentDirectoryUri = directoryStack.lastOrNull()

    var fileItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(rootUri, currentDirectoryUri) {
        isLoading = true
        errorMessage = null
        try {
            fileItems = repository.getFiles(rootUri, currentDirectoryUri)
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Błąd odczytu katalogu"
        } finally {
            isLoading = false
        }
    }

    BackHandler(enabled = directoryStack.isNotEmpty()) {
        directoryStack.removeLast()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (directoryStack.isEmpty()) "Główny katalog" else "Podkatalog",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (directoryStack.isNotEmpty()) {
                        IconButton(onClick = { directoryStack.removeLast() }) {
                            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Wstecz")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { onChangeFolderClick() }) {
                        Icon(imageVector = Icons.Default.Build, contentDescription = "Zmień folder")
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
            when {
                isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                errorMessage != null -> {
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
                }
                fileItems.isEmpty() -> {
                    Text(
                        text = "Folder jest pusty",
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    FileListView(
                        fileItems = fileItems,
                        onItemClick = { item ->
                            if (item.isDirectory) {
                                directoryStack.add(item.uri)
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
                val icon = when {
                    item.isDirectory -> Icons.Default.Home
                    isMediaFile(item.name) -> Icons.Default.PlayArrow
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

@Composable
fun VideoPlayerScreen(fileUri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val libVLC = remember { LibVLC(context, arrayListOf("-vvv")) }
    val mediaPlayer = remember { MediaPlayer(libVLC) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).apply {
                    mediaPlayer.attachViews(this, null, true, false)
                    try {
                        context.contentResolver.openFileDescriptor(fileUri, "r")?.use { pfd ->
                            val media = Media(libVLC, pfd.fileDescriptor)
                            mediaPlayer.media = media
                            media.release()
                            mediaPlayer.play()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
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
            mediaPlayer.stop()
            mediaPlayer.detachViews()
            mediaPlayer.release()
            libVLC.release()
        }
    }
}

fun isVideoFile(fileName: String): Boolean {
    val ext = MimeTypeMap.getFileExtensionFromUrl(fileName) ?: fileName.substringAfterLast('.', "")
    val videoExtensions = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp")
    return videoExtensions.contains(ext.lowercase())
}

fun isAudioFile(fileName: String): Boolean {
    val ext = MimeTypeMap.getFileExtensionFromUrl(fileName) ?: fileName.substringAfterLast('.', "")
    val audioExtensions = setOf("mp3", "wav", "flac", "ogg", "m4a", "aac", "wma")
    return audioExtensions.contains(ext.lowercase())
}

fun isMediaFile(fileName: String): Boolean {
    return isVideoFile(fileName) || isAudioFile(fileName)
}
