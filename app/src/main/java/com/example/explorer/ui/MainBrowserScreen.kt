package com.example.explorer.ui

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Bezpieczne i wydajne kopiowanie plików strumieniem Javy dopasowane do darmowych maszyn GitHub
suspend fun copyFileAndDirectory(source: File, destination: File): Unit {
    withContext(Dispatchers.IO) {
        if (source.isDirectory) {
            if (!destination.exists()) {
                destination.mkdirs()
            }
            source.listFiles()?.forEach { child -> 
                copyFileAndDirectory(child, File(destination, child.name)) 
            }
        } else {
            FileInputStream(source).use { input ->
                FileOutputStream(destination).use { output ->
                    input.channel.transferTo(0, input.channel.size(), output.channel)
                }
            }
        }
    }
}


val FolderIcon: ImageVector get() = ImageVector.Builder(name = "Folder", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply { path(fill = SolidColor(Color.White)) { moveTo(2f, 6f); lineTo(2f, 18f); lineTo(22f, 18f); lineTo(22f, 8f); lineTo(12f, 8f); lineTo(10f, 6f); close() } }.build()
val FileIcon: ImageVector get() = ImageVector.Builder(name = "File", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply { path(fill = SolidColor(Color.White)) { moveTo(6f, 2f); lineTo(6f, 22f); lineTo(18f, 22f); lineTo(18f, 7f); lineTo(13f, 2f); close() } }.build()

@Composable
fun CxDashboard(onStorageClick: () -> Unit, onCategoryClick: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(modifier = Modifier.fillMaxWidth().height(100.dp).clickable { onStorageClick() }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Row(modifier = Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(FolderIcon, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(16.dp))
                Column { Text("Główna pamięć", style = MaterialTheme.typography.titleMedium); Text("Przeglądaj wszystkie pliki", style = MaterialTheme.typography.bodySmall) }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("Kategorie", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(12.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(listOf("Download", "Music", "Movies")) { cat ->
                Card(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onCategoryClick(cat) }) {
                    Column(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(FileIcon, null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(cat, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CxFileRow(file: FileItem, onCopy: () -> Unit, onCut: () -> Unit, onDelete: () -> Unit, onClick: () -> Unit) {
    var exp by remember { mutableStateOf(false) }
    Box {
        Row(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { onClick() }, onLongClick = { exp = true }).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val isVid = file.extension.lowercase() in listOf("mp4", "mkv")
            val isAud = file.extension.lowercase() in listOf("mp3", "wav", "m4a")
            val ic = if (file.isDirectory) FolderIcon else FileIcon
            val col = when { file.isDirectory -> Color(0xFFFFCA28); isVid -> Color(0xFF42A5F5); isAud -> Color(0xFF66BB6A); else -> Color(0xFF90A4AE) }
            Icon(ic, null, modifier = Modifier.size(36.dp), tint = col)
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (file.isDirectory) "${File(file.path).listFiles()?.size ?: 0} el." else "${file.size / 1024} KB", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Text(SimpleDateFormat("d MMM yyyy", Locale("pl")).format(Date(file.lastModified)), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
        }
        DropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
            DropdownMenuItem(text = { Text("Kopiuj") }, onClick = { exp = false; onCopy() })
            DropdownMenuItem(text = { Text("Wytnij") }, onClick = { exp = false; onCut() })
            DropdownMenuItem(text = { Text("Usuń", color = Color.Red) }, onClick = { exp = false; onDelete() })
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen(repository: FileRepository) {
    val rootPath: String = repository.getRootDirectory()
    var currentMode by remember { mutableStateOf("DASHBOARD") }
    var currentPath by remember { mutableStateOf(rootPath) }
    
    // Jawnie podany typ danych dla listy plików (List<FileItem>)
    var files: List<FileItem> by remember { mutableStateOf(emptyList<FileItem>()) }
    
    var activeMediaFile by remember { mutableStateOf<FileItem?>(null) }
    var clipboardMode by remember { mutableStateOf<String?>(null) }
    var clipboardFile by remember { mutableStateOf<FileItem?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()

    // Liniowy LaunchedEffect bez jakichkolwiek niejednoznaczności typów
    LaunchedEffect(currentPath, currentMode, refreshTrigger) {
        if (currentMode == "BROWSER") {
            files = repository.listFiles(currentPath)
        } else {
            files = emptyList()
        }
    }

    BackHandler(enabled = currentMode == "BROWSER" || activeMediaFile != null) {
        if (activeMediaFile != null) activeMediaFile = null
        else if (currentPath != rootPath) {
            val parent = File(currentPath).parentFile
            if (parent != null && parent.absolutePath.startsWith(rootPath)) currentPath = parent.absolutePath
        } else currentMode = "DASHBOARD"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (currentMode == "DASHBOARD") "Explorer" else currentPath.split("/").last().ifEmpty { "Pamięć" }) },
                navigationIcon = {
                    if (currentMode == "BROWSER" || activeMediaFile != null) {
                        IconButton(onClick = {
                            if (activeMediaFile != null) activeMediaFile = null
                            else {
                                val parent = File(currentPath).parentFile
                                if (parent != null && parent.absolutePath.startsWith(rootPath) && currentPath != rootPath) currentPath = parent.absolutePath
                                else currentMode = "DASHBOARD"
                            }
                        }) { Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            )
        },
        bottomBar = {
            if (clipboardMode != null && clipboardFile != null && currentMode == "BROWSER") {
                BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Plik w schowku: ${clipboardFile!!.name}", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row {
                            Button(onClick = { clipboardMode = null; clipboardFile = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Anuluj") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = {
                                coroutineScope.launch {
                                    val src = File(clipboardFile!!.path)
                                    val dst = File(currentPath, src.name)
                                    if (src.exists() && src.absolutePath != dst.absolutePath) {
                                        if (clipboardMode == "COPY") copyFileAndDirectory(src, dst)
                                        else if (clipboardMode == "CUT") { copyFileAndDirectory(src, dst); src.deleteRecursively() }
                                    }
                                    clipboardMode = null; clipboardFile = null; refreshTrigger++
                                }
                            }) { Text("Wklej") }
                        }
                    }
                }
            }
        }
    ) { pv ->
        Box(modifier = Modifier.fillMaxSize().padding(pv).background(MaterialTheme.colorScheme.background)) {
            if (activeMediaFile != null) MediaPlayerView(activeMediaFile!!)
            else if (currentMode == "DASHBOARD") {
                CxDashboard(onStorageClick = { currentPath = rootPath; currentMode = "BROWSER" }, onCategoryClick = { currentPath = "$rootPath/$it"; currentMode = "BROWSER" })
            } else {
                Column {
                    Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(0.5f)).padding(16.dp)) {
                        Text("Ścieżka: " + currentPath.replace(rootPath, "Pamięć").replace("/", " > "), style = MaterialTheme.typography.bodySmall)
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(files) { file ->
                            CxFileRow(file, { clipboardMode = "COPY"; clipboardFile = file }, { clipboardMode = "CUT"; clipboardFile = file }, { coroutineScope.launch { withContext(Dispatchers.IO) { File(file.path).deleteRecursively() }; refreshTrigger++ } }) {
                                if (file.isDirectory) currentPath = file.path
                                else if (file.extension.lowercase() in listOf("mp4", "mkv", "mp3", "wav", "m4a")) activeMediaFile = file
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaPlayerView(file: FileItem) {
    val isVid = file.extension.lowercase() in listOf("mp4", "mkv")
    Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(factory = { VideoView(it).apply { setVideoURI(Uri.fromFile(File(file.path))); setOnPreparedListener { start() }; setMediaController(android.widget.MediaController(it).apply { setAnchorView(this@apply) }) } }, modifier = Modifier.fillMaxSize())
        if (!isVid) Text("🎵 Odtwarzanie audio: ${file.name}", color = Color.White)
    }
}

// Wersja finalna