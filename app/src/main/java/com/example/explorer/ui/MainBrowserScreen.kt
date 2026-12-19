package com.example.explorer.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.explorer.data.FileItem
import com.example.explorer.repository.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClipboardData(val sourcePaths: List<String>, val mode: ClipboardMode)
enum class ClipboardMode { COPY, CUT }
enum class SortType { NAME, SIZE, DATE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBrowserScreen(
    rootPath: String,
    repository: FileRepository,
    onVideoClick: (Uri) -> Unit
) {
    val context = LocalContext.current
    val pathStack = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf(*it.toTypedArray()) }
        )
    ) { mutableStateListOf<String>() }
    val currentPath = pathStack.lastOrNull() ?: rootPath

    var rawFileItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var refreshTrigger by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var clipboard by remember { mutableStateOf<ClipboardData?>(null) }

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var isGridView by rememberSaveable { mutableStateOf(false) }
    var showHiddenFiles by rememberSaveable { mutableStateOf(false) }
    var sortType by rememberSaveable { mutableStateOf(SortType.NAME) }
    var showSortMenu by rememberSaveable { mutableStateOf(false) }
    var showNewFolderDialog by rememberSaveable { mutableStateOf(false) }
    var newFolderName by rememberSaveable { mutableStateOf("") }
    var showNewFileDialog by rememberSaveable { mutableStateOf(false) }
    var newFileName by rememberSaveable { mutableStateOf("") }

    val selectedPaths = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf(*it.toTypedArray()) }
        )
    ) { mutableStateListOf<String>() }
    val isSelectionMode = selectedPaths.isNotEmpty()
    var showBatchDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showZipDialog by rememberSaveable { mutableStateOf(false) }
    var newZipName by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(currentPath, searchQuery, refreshTrigger, showHiddenFiles) {
        isLoading = true
        errorMessage = null
        try {
            if (searchQuery.trim().isNotEmpty()) {
                kotlinx.coroutines.delay(500)
            }
            val result = withContext(Dispatchers.IO) {
                if (searchQuery.trim().isEmpty()) {
                    repository.getFiles(currentPath, showHiddenFiles)
                } else {
                    searchRecursive(File(rootPath), searchQuery, showHiddenFiles, coroutineContext)
                }
            }
            rawFileItems = result
        } catch (e: kotlinx.coroutines.CancellationException) {
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Błąd odczytu"
        } finally {
            isLoading = false
        }
    }

    val fileItems = remember(rawFileItems, sortType) {
        when (sortType) {
            SortType.NAME -> rawFileItems.sortedWith(compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase() })
            SortType.SIZE -> rawFileItems.sortedWith(compareBy<FileItem> { !it.isDirectory }.thenByDescending { it.size })
            SortType.DATE -> rawFileItems.sortedWith(compareBy<FileItem> { !it.isDirectory }.thenByDescending { it.lastModified })
        }
    }

    BackHandler(enabled = pathStack.isNotEmpty() || isSearching || isSelectionMode) {
        when {
            isSelectionMode -> selectedPaths.clear()
            isSearching -> { isSearching = false; searchQuery = "" }
            else -> {
                selectedPaths.clear()
                pathStack.removeLast()
            }
        }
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
            if (isSelectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    title = {
                        Text(
                            text = "${selectedPaths.size}/${fileItems.size}",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { selectedPaths.clear() }) {
                            Icon(Icons.Default.Close, contentDescription = "Anuluj")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            if (selectedPaths.size == fileItems.size) {
                                selectedPaths.clear()
                            } else {
                                selectedPaths.clear()
                                selectedPaths.addAll(fileItems.map { "$currentPath/${it.name}" })
                            }
                        }) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Zaznacz wszystko")
                        }

                        IconButton(onClick = {
                            val allPaths = fileItems.map { "$currentPath/${it.name}" }
                            val inverted = allPaths.filter { !selectedPaths.contains(it) }
                            selectedPaths.clear()
                            selectedPaths.addAll(inverted)
                        }) {
                            InvertSelectionIcon(tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        if (isSearching) {
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Szukaj...") },
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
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
                                                selectedPaths.clear()
                                                if (fullPath == rootPath) pathStack.clear()
                                                else {
                                                    val targetIndex = pathStack.indexOf(fullPath)
                                                    if (targetIndex != -1) {
                                                        while (pathStack.size > targetIndex + 1) pathStack.removeLast()
                                                    }
                                                }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 2.dp)
                                    )
                                    if (!isLast) {
                                        Text(
                                            text = " > ",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        if (pathStack.isNotEmpty() || isSearching) {
                            IconButton(onClick = {
                                if (isSearching) {
                                    isSearching = false; searchQuery = ""
                                } else {
                                    selectedPaths.clear(); pathStack.removeLast()
                                }
                            }) { Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz") }
                        }
                    },
                    actions = {
                        if (isSearching) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Wyczyść")
                            }
                        } else {
                            IconButton(onClick = { isSearching = true }) {
                                Icon(Icons.Default.Search, contentDescription = "Szukaj")
                            }

                            IconButton(onClick = { isGridView = !isGridView }) {
                                ViewModeIcon(isGridView = isGridView, tint = MaterialTheme.colorScheme.onSurface)
                            }

                            Box {
                                IconButton(onClick = { showSortMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Więcej")
                                }
                                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Nowy folder") },
                                        onClick = { newFolderName = ""; showNewFolderDialog = true; showSortMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Nowy plik") },
                                        onClick = { newFileName = "nowy_plik.txt"; showNewFileDialog = true; showSortMenu = false }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Sortuj: Nazwa") },
                                        onClick = { sortType = SortType.NAME; showSortMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sortuj: Rozmiar") },
                                        onClick = { sortType = SortType.SIZE; showSortMenu = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sortuj: Data") },
                                        onClick = { sortType = SortType.DATE; showSortMenu = false }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(if (showHiddenFiles) "Ukryj pliki z kropką" else "Pokaż ukryte pliki") },
                                        onClick = { showHiddenFiles = !showHiddenFiles; showSortMenu = false }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (isSelectionMode) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            clipboard = ClipboardData(selectedPaths.toList(), ClipboardMode.COPY)
                            selectedPaths.clear()
                        },
                        icon = { CopyVectorIcon(tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        label = { Text("Kopiuj") }
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            clipboard = ClipboardData(selectedPaths.toList(), ClipboardMode.CUT)
                            selectedPaths.clear()
                        },
                        icon = { CutVectorIcon(tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        label = { Text("Wytnij") }
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            newZipName = if (selectedPaths.size == 1) {
                                File(selectedPaths.first()).nameWithoutExtension + ".zip"
                            } else {
                                "Archiwum.zip"
                            }
                            showZipDialog = true
                        },
                        icon = { ZipVectorIcon(tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        label = { Text("ZIP") }
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { showBatchDeleteDialog = true },
                        icon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Usuń",
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        label = { Text("Usuń", color = MaterialTheme.colorScheme.error) }
                    )
                }
            }
        },
        floatingActionButton = {
            clipboard?.let { data ->
                ExtendedFloatingActionButton(
                    text = {
                        val countText = if (data.sourcePaths.size > 1) " (${data.sourcePaths.size})" else ""
                        Text(if (data.mode == ClipboardMode.COPY) "Wklej$countText" else "Przenieś$countText")
                    },
                    icon = { Icon(Icons.Default.Check, contentDescription = "Wklej") },
                    onClick = {
                        scope.launch {
                            isLoading = true
                            withContext(Dispatchers.IO) {
                                try {
                                    for (path in data.sourcePaths) {
                                        val sourceFile = File(path)
                                        val targetFile = File(currentPath, sourceFile.name)
                                        if (sourceFile.exists() && sourceFile.absolutePath != targetFile.absolutePath) {
                                            if (data.mode == ClipboardMode.COPY) {
                                                sourceFile.copyRecursively(targetFile, overwrite = true)
                                            } else {
                                                val moved = sourceFile.renameTo(targetFile)
                                                if (!moved) {
                                                    sourceFile.copyRecursively(targetFile, overwrite = true)
                                                    sourceFile.deleteRecursively()
                                                }
                                            }
                                        }
                                    }
                                    clipboard = null
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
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
        var zipFileNameToUnzip by rememberSaveable { mutableStateOf<String?>(null) }
        var textFilePathToEdit by rememberSaveable { mutableStateOf<String?>(null) }
        var pdfFilePathToView by rememberSaveable { mutableStateOf<String?>(null) }
        var imageFilePathToView by rememberSaveable { mutableStateOf<String?>(null) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding(), bottom = paddingValues.calculateBottomPadding())
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (errorMessage != null) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error)
                    }
                } else if (fileItems.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isSearching) "Nie znaleziono plików" else "Ten folder jest pusty",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    FileListView(
                        fileItems = fileItems,
                        currentPath = currentPath,
                        isGridView = isGridView,
                        repository = repository,
                        selectedPaths = selectedPaths,
                        onToggleSelection = { fullPath ->
                            if (selectedPaths.contains(fullPath)) selectedPaths.remove(fullPath)
                            else selectedPaths.add(fullPath)
                        },
                        onRefresh = { refreshTrigger++ },
                        onClipboardAction = { source, mode -> clipboard = ClipboardData(listOf(source), mode) },
                        onZipSingle = { fullPath ->
                            selectedPaths.clear()
                            selectedPaths.add(fullPath)
                            newZipName = File(fullPath).nameWithoutExtension + ".zip"
                            showZipDialog = true
                        },
                        onUnzipSingle = { item -> zipFileNameToUnzip = item.name },
                        onItemClick = { item ->
                            val fullPath = if (isSearching && item.uri.path != null) {
                                item.uri.path!!
                            } else {
                                "$currentPath/${item.name}"
                            }
                            if (isSearching) {
                                isSearching = false; searchQuery = ""
                            }
                            val ext = item.name.substringAfterLast('.', "").lowercase()
                            when {
                                item.isDirectory -> {
                                    selectedPaths.clear()
                                    pathStack.add(fullPath)
                                }
                                ext == "zip" -> zipFileNameToUnzip = item.name
                                ext == "pdf" -> pdfFilePathToView = fullPath
                                isImageFile(item.name) -> imageFilePathToView = fullPath
                                isTextFile(item.name) -> textFilePathToEdit = fullPath
                                isMediaFile(item.name) -> onVideoClick(item.uri)
                                else -> openFileWith(context, File(fullPath))
                            }
                        }
                    )
                }

                if (showBatchDeleteDialog) {
                    AlertDialog(
                        onDismissRequest = { showBatchDeleteDialog = false },
                        title = { Text("Usuń zaznaczone") },
                        text = { Text("Czy na pewno chcesz trwale usunąć zaznaczone elementy (${selectedPaths.size})?") },
                        confirmButton = {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                onClick = {
                                    val toDelete = selectedPaths.toList()
                                    selectedPaths.clear()
                                    showBatchDeleteDialog = false
                                    scope.launch {
                                        isLoading = true
                                        for (path in toDelete) repository.deleteFile(path)
                                        refreshTrigger++
                                        isLoading = false
                                    }
                                }
                            ) { Text("Usuń") }
                        },
                        dismissButton = { TextButton(onClick = { showBatchDeleteDialog = false }) { Text("Anuluj") } }
                    )
                }
                if (showZipDialog) {
                    AlertDialog(
                        onDismissRequest = { showZipDialog = false },
                        title = { Text("Spakuj do ZIP") },
                        text = {
                            TextField(
                                value = newZipName,
                                onValueChange = { newZipName = it },
                                placeholder = { Text("Nazwa archiwum (.zip)") },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                if (newZipName.isNotBlank()) {
                                    val finalName = if (newZipName.endsWith(".zip", ignoreCase = true)) newZipName else "$newZipName.zip"
                                    val filesToZip = selectedPaths.map { File(it) }
                                    selectedPaths.clear()
                                    showZipDialog = false
                                    scope.launch {
                                        isLoading = true
                                        withContext(Dispatchers.IO) {
                                            try {
                                                val targetZip = File(currentPath, finalName)
                                                com.example.explorer.utils.CompressionUtils.zipFiles(filesToZip, targetZip)
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                            }
                                        }
                                        refreshTrigger++
                                        isLoading = false
                                    }
                                }
                            }) { Text("Spakuj") }
                        },
                        dismissButton = { TextButton(onClick = { showZipDialog = false }) { Text("Anuluj") } }
                    )
                }

                zipFileNameToUnzip?.let { zipName ->
                    AlertDialog(
                        onDismissRequest = { zipFileNameToUnzip = null },
                        title = { Text("Rozpakuj archiwum") },
                        text = { Text("Czy chcesz rozpakować plik '$zipName' w tym folderze?") },
                        confirmButton = {
                            Button(onClick = {
                                zipFileNameToUnzip = null
                                scope.launch {
                                    isLoading = true
                                    withContext(Dispatchers.IO) {
                                        try {
                                            val zipFile = File("$currentPath/$zipName")
                                            val targetDir = File(currentPath, zipName.substringBeforeLast('.'))
                                            if (!targetDir.exists()) targetDir.mkdirs()
                                            com.example.explorer.utils.CompressionUtils.unzipFile(zipFile, targetDir)
                                        } catch (e: Exception) {
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(
                                                    context,
                                                    "Błąd rozpakowywania: ${e.localizedMessage}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    }
                                    refreshTrigger++
                                    isLoading = false
                                }
                            }) { Text("Rozpakuj") }
                        },
                        dismissButton = { TextButton(onClick = { zipFileNameToUnzip = null }) { Text("Anuluj") } }
                    )
                }

                imageFilePathToView?.let { path ->
                    val folderImages = remember(fileItems, currentPath) {
                        fileItems.filter { !it.isDirectory && isImageFile(it.name) }
                            .map { it.uri.path?.let { p -> File(p) } ?: File("$currentPath/${it.name}") }
                    }
                    ImageViewerDialog(
                        initialFile = File(path),
                        imageFiles = folderImages,
                        onDismiss = { imageFilePathToView = null }
                    )
                }

                pdfFilePathToView?.let { path ->
                    PdfViewerDialog(file = File(path), onDismiss = { pdfFilePathToView = null })
                }

                textFilePathToEdit?.let { path ->
                    TextEditorDialog(
                        file = File(path),
                        onDismiss = { textFilePathToEdit = null },
                        onSaved = { refreshTrigger++ }
                    )
                }

                if (showNewFolderDialog) {
                    AlertDialog(
                        onDismissRequest = { showNewFolderDialog = false },
                        title = { Text("Nowy folder") },
                        text = {
                            TextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                placeholder = { Text("Nazwa folderu") },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                if (newFolderName.isNotBlank()) {
                                    scope.launch {
                                        repository.createFolder(currentPath, newFolderName)
                                        refreshTrigger++
                                        showNewFolderDialog = false
                                    }
                                }
                            }) { Text("Utwórz") }
                        },
                        dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Anuluj") } }
                    )
                }

                if (showNewFileDialog) {
                    AlertDialog(
                        onDismissRequest = { showNewFileDialog = false },
                        title = { Text("Nowy plik") },
                        text = {
                            TextField(
                                value = newFileName,
                                onValueChange = { newFileName = it },
                                placeholder = { Text("Nazwa pliku (np. notatka.txt)") },
                                singleLine = true
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                if (newFileName.isNotBlank()) {
                                    val finalName = if (newFileName.contains(".")) newFileName.trim() else "${newFileName.trim()}.txt"
                                    scope.launch {
                                        val created = repository.createFile(currentPath, finalName)
                                        refreshTrigger++
                                        showNewFileDialog = false
                                        if (created && isTextFile(finalName)) {
                                            textFilePathToEdit = "$currentPath/$finalName"
                                        }
                                    }
                                }
                            }) { Text("Utwórz") }
                        },
                        dismissButton = { TextButton(onClick = { showNewFileDialog = false }) { Text("Anuluj") } }
                    )
                }
            }
        }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListView(
    fileItems: List<FileItem>,
    currentPath: String,
    isGridView: Boolean,
    repository: FileRepository,
    selectedPaths: List<String>,
    onToggleSelection: (String) -> Unit,
    onRefresh: () -> Unit,
    onClipboardAction: (String, ClipboardMode) -> Unit,
    onZipSingle: (String) -> Unit,
    onUnzipSingle: (FileItem) -> Unit,
    onItemClick: (FileItem) -> Unit
) {
    val context = LocalContext.current
    var selectedItemNameForMenu by rememberSaveable { mutableStateOf<String?>(null) }
    var itemNameForProperties by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var newNameText by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(fileItems) { item ->
                    val fullPath = "$currentPath/${item.name}"
                    val isSelected = selectedPaths.contains(fullPath)
                    val isImage = isImageFile(item.name)

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onItemClick(item) },
                                onLongClick = { selectedItemNameForMenu = item.name; newNameText = item.name }
                            )
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isImage) {
                                    FileItemThumbnail(item = item, currentPath = currentPath, iconSize = 105.dp, isFullCard = true)
                                } else {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    FileItemThumbnail(item = item, currentPath = currentPath, iconSize = 52.dp)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { onToggleSelection(fullPath) },
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(fileItems) { item ->
                    val fullPath = "$currentPath/${item.name}"
                    val isSelected = selectedPaths.contains(fullPath)
                    val dateText = remember(item.lastModified) {
                        if (item.lastModified > 0L) dateFormat.format(Date(item.lastModified)) else ""
                    }
                    val subtitleText = if (item.isDirectory) "${item.childCount} elem." else formatFileSize(item.size)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                            .combinedClickable(
                                onClick = { onItemClick(item) },
                                onLongClick = { selectedItemNameForMenu = item.name; newNameText = item.name }
                            )
                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FileItemThumbnail(item = item, currentPath = currentPath, iconSize = 38.dp)

                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (dateText.isNotEmpty()) {
                                    Text(
                                        text = dateText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))
                        Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection(fullPath) })
                    }
                }
            }
        }

        selectedItemNameForMenu?.let { itemName ->
            val fullPath = "$currentPath/$itemName"
            val fileObj = File(fullPath)
            val isZip = itemName.substringAfterLast('.', "").lowercase() == "zip"

            AlertDialog(
                onDismissRequest = { selectedItemNameForMenu = null },
                title = { Text(text = itemName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (!fileObj.isDirectory) {
                            MenuOptionItem(text = "Otwórz za pomocą") {
                                openFileWith(context, fileObj)
                                selectedItemNameForMenu = null
                            }
                            MenuOptionItem(text = "Otwórz w nowym oknie") {
                                openInNewWindow(context, fileObj)
                                selectedItemNameForMenu = null
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        }
                        MenuOptionItem(text = "Kopiuj") {
                            onClipboardAction(fullPath, ClipboardMode.COPY)
                            selectedItemNameForMenu = null
                        }
                        MenuOptionItem(text = "Wytnij") {
                            onClipboardAction(fullPath, ClipboardMode.CUT)
                            selectedItemNameForMenu = null
                        }
                        if (isZip && !fileObj.isDirectory) {
                            MenuOptionItem(text = "Rozpakuj") {
                                onUnzipSingle(FileItem(name = itemName, uri = Uri.fromFile(fileObj), isDirectory = false))
                                selectedItemNameForMenu = null
                            }
                        } else {
                            MenuOptionItem(text = "Spakuj do ZIP") {
                                onZipSingle(fullPath)
                                selectedItemNameForMenu = null
                            }
                        }
                        MenuOptionItem(text = "Zmień nazwę") { showRenameDialog = true }
                        MenuOptionItem(text = "Właściwości") {
                            itemNameForProperties = itemName
                            selectedItemNameForMenu = null
                        }
                        MenuOptionItem(text = "Usuń", isDestructive = true) { showDeleteDialog = true }
                    }
                },
                confirmButton = { TextButton(onClick = { selectedItemNameForMenu = null }) { Text("Anuluj") } }
            )
        }

        if (showDeleteDialog && selectedItemNameForMenu != null) {
            val targetName = selectedItemNameForMenu!!
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false; selectedItemNameForMenu = null },
                title = { Text("Potwierdź usunięcie") },
                text = { Text("Czy na pewno chcesz usunąć $targetName?") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            scope.launch {
                                repository.deleteFile("$currentPath/$targetName")
                                onRefresh(); showDeleteDialog = false; selectedItemNameForMenu = null
                            }
                        }
                    ) { Text("Usuń") }
                },
                dismissButton = { TextButton(onClick = { showDeleteDialog = false; selectedItemNameForMenu = null }) { Text("Anuluj") } }
            )
        }

        if (showRenameDialog && selectedItemNameForMenu != null) {
            val targetName = selectedItemNameForMenu!!
            AlertDialog(
                onDismissRequest = { showRenameDialog = false; selectedItemNameForMenu = null },
                title = { Text("Zmień nazwę") },
                text = { TextField(value = newNameText, onValueChange = { newNameText = it }, singleLine = true) },
                confirmButton = {
                    Button(onClick = {
                        scope.launch {
                            repository.renameFile("$currentPath/$targetName", newNameText)
                            onRefresh(); showRenameDialog = false; selectedItemNameForMenu = null
                        }
                    }) { Text("Zapisz") }
                },
                dismissButton = { TextButton(onClick = { showRenameDialog = false; selectedItemNameForMenu = null }) { Text("Anuluj") } }
            )
        }

        itemNameForProperties?.let { propName ->
            FilePropertiesDialog(file = File("$currentPath/$propName"), onDismiss = { itemNameForProperties = null })
        }
    }
}

fun openFileWith(context: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Otwórz za pomocą")
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(context, "Brak aplikacji do otwarcia tego pliku", Toast.LENGTH_SHORT).show()
    }
}

fun openInNewWindow(context: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
            addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Nie można otworzyć w nowym oknie", Toast.LENGTH_SHORT).show()
    }
}

private val thumbnailCache = android.util.LruCache<String, Bitmap>(40 * 1024 * 1024)
private val thumbnailSemaphore = kotlinx.coroutines.sync.Semaphore(4)

@Composable
fun FileItemThumbnail(
    item: FileItem,
    currentPath: String,
    iconSize: androidx.compose.ui.unit.Dp,
    isFullCard: Boolean = false
) {
    val isImage = isImageFile(item.name)

    if (isImage) {
        val fullPath = "$currentPath/${item.name}"
        val cacheKey = "${fullPath}_$isFullCard"
        var bitmap by remember(cacheKey) { mutableStateOf<Bitmap?>(thumbnailCache.get(cacheKey)) }

        LaunchedEffect(cacheKey) {
            if (bitmap == null) {
                withContext(Dispatchers.IO) {
                    thumbnailSemaphore.acquire()
                    try {
                        val cached = thumbnailCache.get(cacheKey)
                        if (cached != null) {
                            bitmap = cached
                            return@withContext
                        }

                        val imgFile = File(fullPath)
                        if (imgFile.exists()) {
                            val targetPx = if (isFullCard) 360 else 140
                            val decoded: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                val source = ImageDecoder.createSource(imgFile)
                                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                                    val w = info.size.width
                                    val h = info.size.height
                                    if (w > 0 && h > 0) {
                                        val scale = targetPx.toFloat() / maxOf(w, h).toFloat()
                                        if (scale < 1f) {
                                            decoder.setTargetSize(
                                                (w * scale).toInt().coerceAtLeast(1),
                                                (h * scale).toInt().coerceAtLeast(1)
                                            )
                                        }
                                    }
                                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                }
                            } else {
                                val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                android.graphics.BitmapFactory.decodeFile(imgFile.absolutePath, options)
                                var sampleSize = 1
                                while (options.outHeight / sampleSize > targetPx * 2 || options.outWidth / sampleSize > targetPx * 2) {
                                    sampleSize *= 2
                                }
                                options.inSampleSize = sampleSize
                                options.inJustDecodeBounds = false
                                android.graphics.BitmapFactory.decodeFile(imgFile.absolutePath, options)
                            }

                            if (decoded != null) {
                                if (decoded.byteCount < 4 * 1024 * 1024) {
                                    thumbnailCache.put(cacheKey, decoded)
                                }
                                bitmap = decoded
                            }
                        }
                    } catch (e: OutOfMemoryError) {
                        thumbnailCache.evictAll()
                        System.gc()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                        thumbnailSemaphore.release()
                    }
                }
            }
        }

        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = if (isFullCard) {
                    Modifier.fillMaxWidth().height(105.dp)
                } else {
                    Modifier.size(iconSize).clip(RoundedCornerShape(6.dp))
                }
            )
        } else {
            FileVectorIcon(fileName = item.name, modifier = Modifier.size(iconSize))
        }
    } else if (item.isDirectory) {
        FolderVectorIcon(modifier = Modifier.size(iconSize))
    } else {
        FileVectorIcon(fileName = item.name, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun ViewModeIcon(isGridView: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        if (isGridView) {
            val barH = h * 0.18f
            drawRoundRect(tint, Offset(0f, h * 0.12f), Size(w, barH), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(0f, h * 0.41f), Size(w, barH), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(0f, h * 0.70f), Size(w, barH), CornerRadius(4f, 4f))
        } else {
            val boxSize = w * 0.42f
            val gap = w * 0.16f
            drawRoundRect(tint, Offset(0f, 0f), Size(boxSize, boxSize), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(boxSize + gap, 0f), Size(boxSize, boxSize), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(0f, boxSize + gap), Size(boxSize, boxSize), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(boxSize + gap, boxSize + gap), Size(boxSize, boxSize), CornerRadius(4f, 4f))
        }
    }
}

@Composable
fun InvertSelectionIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawRect(tint, Offset(w * 0.15f, h * 0.15f), Size(w * 0.70f, h * 0.70f), style = Stroke(width = 3.5f))
        drawRect(tint, Offset(w * 0.32f, h * 0.32f), Size(w * 0.36f, h * 0.36f))
    }
}
@Composable
fun CopyVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawRect(tint, Offset(w * 0.15f, h * 0.12f), Size(w * 0.52f, h * 0.62f), style = Stroke(width = 3.5f))
        drawRect(tint, Offset(w * 0.33f, h * 0.26f), Size(w * 0.52f, h * 0.62f), style = Stroke(width = 3.5f))
    }
}

@Composable
fun CutVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.2f, h * 0.2f), Offset(w * 0.8f, h * 0.8f), strokeWidth = 4f)
        drawLine(tint, Offset(w * 0.8f, h * 0.2f), Offset(w * 0.2f, h * 0.8f), strokeWidth = 4f)
        drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.25f, h * 0.75f))
        drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.75f, h * 0.75f))
    }
}

@Composable
fun ZipVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(tint, Offset(w * 0.18f, h * 0.12f), Size(w * 0.64f, h * 0.76f), CornerRadius(4f, 4f), style = Stroke(width = 3.5f))
        drawLine(tint, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.85f), strokeWidth = 4f)
    }
}

@Composable
fun MenuOptionItem(text: String, isDestructive: Boolean = false, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
    )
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
    val mediaItem = remember(fileUri) { MediaItem.fromUri(if (fileUri.scheme == "file") Uri.parse(fileUri.path) else fileUri) }
    val exoPlayer = remember { ExoPlayer.Builder(context).build().apply { setMediaItem(mediaItem); prepare(); playWhenReady = true } }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = true } }, modifier = Modifier.fillMaxSize())
        IconButton(onClick = { onDismiss() }, modifier = Modifier.padding(16.dp).align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.4f), shape = CircleShape)) {
            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Zamknij", tint = Color.White)
        }
    }
    DisposableEffect(Unit) { onDispose { exoPlayer.release() } }
}

fun isImageFile(name: String): Boolean = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic").contains(name.substringAfterLast('.', "").lowercase())
fun isVideoFile(name: String): Boolean = setOf("mp4", "mkv", "mov", "webm").contains(name.substringAfterLast('.', "").lowercase())
fun isAudioFile(name: String): Boolean = setOf("mp3", "wav", "m4a", "aac", "ogg").contains(name.substringAfterLast('.', "").lowercase())
fun isMediaFile(name: String): Boolean = isVideoFile(name) || isAudioFile(name)

fun isTextFile(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in setOf("txt", "md", "json", "xml", "kt", "java", "py", "js", "html", "css", "csv", "log", "ini", "cfg")
}

fun searchRecursive(
    rootDir: File,
    query: String,
    showHidden: Boolean,
    coroutineContext: kotlin.coroutines.CoroutineContext
): List<FileItem> {
    val resultList = mutableListOf<FileItem>()
    if (query.trim().isEmpty()) return resultList
    val isActive = coroutineContext[kotlinx.coroutines.Job]?.isActive ?: true
    if (!isActive) return resultList
    val files = rootDir.listFiles() ?: return resultList
    for (file in files) {
        if (!showHidden && file.name.startsWith(".")) continue
        if (file.name.contains(query, ignoreCase = true)) {
            resultList.add(
                FileItem(
                    name = file.name,
                    uri = Uri.fromFile(file),
                    isDirectory = file.isDirectory,
                    size = if (!file.isDirectory) file.length() else 0L,
                    lastModified = file.lastModified()
                )
            )
        }
        if (file.isDirectory) {
            resultList.addAll(searchRecursive(file, query, showHidden, coroutineContext))
        }
    }
    return resultList
}

@Composable
fun ImageViewerDialog(
    initialFile: File,
    imageFiles: List<File>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val images = remember(initialFile, imageFiles) {
        if (imageFiles.isNotEmpty()) imageFiles else listOf(initialFile)
    }
    var currentIndex by rememberSaveable(initialFile.absolutePath) {
        val idx = images.indexOfFirst { it.absolutePath == initialFile.absolutePath }
        mutableStateOf(if (idx >= 0) idx else 0)
    }
    val currentFile = images[currentIndex.coerceIn(0, images.lastIndex)]

    var bitmap by remember(currentFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember(currentFile.absolutePath) { mutableStateOf<String?>(null) }
    var isFullScreen by rememberSaveable { mutableStateOf(true) }
    var scale by remember(currentFile.absolutePath) { mutableStateOf(1f) }
    var offset by remember(currentFile.absolutePath) { mutableStateOf(Offset.Zero) }
    var dragAmountX by remember { mutableStateOf(0f) }

    val state = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + offsetChange else Offset.Zero
    }

    LaunchedEffect(currentFile.absolutePath) {
        bitmap = null
        errorMsg = null
        withContext(Dispatchers.IO) {
            try {
                val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(currentFile)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val maxDim = 2048
                        val w = info.size.width
                        val h = info.size.height
                        if (w > maxDim || h > maxDim) {
                            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                            decoder.setTargetSize((w * ratio).toInt(), (h * ratio).toInt())
                        }
                    }
                } else {
                    android.graphics.BitmapFactory.decodeFile(currentFile.absolutePath)
                }
                bitmap = decoded
            } catch (e: Exception) {
                errorMsg = "Błąd wczytywania zdjęcia: ${e.localizedMessage}"
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.75f),
            shape = if (isFullScreen) RectangleShape else RoundedCornerShape(24.dp),
            color = Color.Black
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Zamknij", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentFile.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (images.size > 1) {
                            Text(
                                text = "${currentIndex + 1} / ${images.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray
                            )
                        }
                    }
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = Color.White)
                    }
                    IconButton(onClick = { openInNewWindow(context, currentFile) }) {
                        OpenNewWindowIcon(tint = Color.White)
                    }
                    IconButton(onClick = { openFileWith(context, currentFile) }) {
                        Icon(Icons.Default.Share, contentDescription = "Otwórz za pomocą", tint = Color.White)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .transformable(state = state)
                        .pointerInput(currentIndex, images.size, scale) {
                            if (scale <= 1.05f && images.size > 1) {
                                detectHorizontalDragGestures(
                                    onDragStart = { dragAmountX = 0f },
                                    onHorizontalDrag = { _, dragAmount -> dragAmountX += dragAmount },
                                    onDragEnd = {
                                        if (dragAmountX < -80f && currentIndex < images.lastIndex) {
                                            currentIndex++
                                        } else if (dragAmountX > 80f && currentIndex > 0) {
                                            currentIndex--
                                        }
                                        dragAmountX = 0f
                                    }
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (errorMsg != null) {
                        Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error)
                    } else if (bitmap != null) {
                        Image(
                            bitmap = bitmap!!.asImageBitmap(),
                            contentDescription = currentFile.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }

                    if (images.size > 1) {
                        if (currentIndex > 0) {
                            IconButton(
                                onClick = { currentIndex-- },
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(8.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                            ) {
                                Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Poprzednie", tint = Color.White)
                            }
                        }
                        if (currentIndex < images.lastIndex) {
                            IconButton(
                                onClick = { currentIndex++ },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(8.dp)
                                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                            ) {
                                Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Następne", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun TextEditorDialog(file: File, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    var content by rememberSaveable(file.absolutePath) { mutableStateOf("Wczytywanie...") }
    var isLoaded by rememberSaveable(file.absolutePath) { mutableStateOf(false) }
    var isFullScreen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(file) {
        if (!isLoaded) {
            withContext(Dispatchers.IO) {
                try {
                    content = if (file.length() > 200 * 1024) {
                        file.readText().take(200 * 1024) + "\n\n... [Plik ucięty - powyżej 200 KB]"
                    } else {
                        file.readText()
                    }
                    isLoaded = true
                } catch (e: Exception) {
                    content = "Błąd odczytu pliku: ${e.localizedMessage}"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.75f),
            shape = if (isFullScreen) RectangleShape else RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { openInNewWindow(context, file) }) {
                        OpenNewWindowIcon(tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { openFileWith(context, file) }) {
                        Icon(Icons.Default.Share, contentDescription = "Otwórz za pomocą")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = content,
                    onValueChange = { if (isLoaded) content = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = isLoaded,
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    file.writeText(content)
                                    withContext(Dispatchers.Main) { onSaved(); onDismiss() }
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }
                    ) { Text("Zapisz") }
                }
            }
        }
    }
}
@Composable
fun PdfViewerDialog(file: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var currentPageIndex by rememberSaveable(file.absolutePath) { mutableStateOf(0) }
    var totalPages by remember { mutableStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isFullScreen by rememberSaveable { mutableStateOf(false) }

    var scale by remember(currentPageIndex) { mutableStateOf(1f) }
    var offset by remember(currentPageIndex) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + offsetChange else Offset.Zero
    }

    LaunchedEffect(file, currentPageIndex) {
        withContext(Dispatchers.IO) {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                totalPages = renderer.pageCount

                if (totalPages > 0) {
                    val safeIndex = currentPageIndex.coerceIn(0, totalPages - 1)
                    val page = renderer.openPage(safeIndex)
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    pageBitmap = bmp
                }
            } catch (e: Exception) {
                errorMsg = "Nie można otworzyć PDF: ${e.localizedMessage}"
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.80f),
            shape = if (isFullScreen) RectangleShape else RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (totalPages > 0) {
                            Text(
                                text = "Strona ${currentPageIndex + 1} z $totalPages",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (scale > 1.05f) {
                        TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                            Text("1:1")
                        }
                    }
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { openInNewWindow(context, file) }) {
                        OpenNewWindowIcon(tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { openFileWith(context, file) }) {
                        Icon(Icons.Default.Share, contentDescription = "Otwórz za pomocą")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.DarkGray)
                        .transformable(state = transformState),
                    contentAlignment = Alignment.Center
                ) {
                    if (errorMsg != null) {
                        Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                    } else if (pageBitmap != null) {
                        Image(
                            bitmap = pageBitmap!!.asImageBitmap(),
                            contentDescription = "Strona PDF",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        TextButton(
                            enabled = currentPageIndex > 0,
                            onClick = { currentPageIndex-- }
                        ) { Text("< Poprzednia") }

                        TextButton(
                            enabled = currentPageIndex < totalPages - 1,
                            onClick = { currentPageIndex++ }
                        ) { Text("Następna >") }
                    }
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
            }
        }
    }
}
@Composable
fun FullScreenToggleIcon(isFullScreen: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val len = w * 0.28f
        val stroke = 3.5f
        if (!isFullScreen) {
            drawLine(tint, Offset(0f, 0f), Offset(len, 0f), stroke)
            drawLine(tint, Offset(0f, 0f), Offset(0f, len), stroke)
            drawLine(tint, Offset(w, 0f), Offset(w - len, 0f), stroke)
            drawLine(tint, Offset(w, 0f), Offset(w, len), stroke)
            drawLine(tint, Offset(0f, h), Offset(len, h), stroke)
            drawLine(tint, Offset(0f, h), Offset(0f, h - len), stroke)
            drawLine(tint, Offset(w, h), Offset(w - len, h), stroke)
            drawLine(tint, Offset(w, h), Offset(w, h - len), stroke)
        } else {
            drawLine(tint, Offset(len, 0f), Offset(len, len), stroke)
            drawLine(tint, Offset(0f, len), Offset(len, len), stroke)
            drawLine(tint, Offset(w - len, 0f), Offset(w - len, len), stroke)
            drawLine(tint, Offset(w, len), Offset(w - len, len), stroke)
            drawLine(tint, Offset(len, h), Offset(len, h - len), stroke)
            drawLine(tint, Offset(0f, h - len), Offset(len, h - len), stroke)
            drawLine(tint, Offset(w - len, h), Offset(w - len, h - len), stroke)
            drawLine(tint, Offset(w, h - len), Offset(w - len, h - len), stroke)
        }
    }
}

@Composable
fun OpenNewWindowIcon(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 3.5f
        drawRect(tint, Offset(w * 0.1f, h * 0.25f), Size(w * 0.65f, h * 0.65f), style = Stroke(width = stroke))
        drawLine(tint, Offset(w * 0.45f, h * 0.55f), Offset(w * 0.9f, h * 0.1f), stroke)
        drawLine(tint, Offset(w * 0.6f, h * 0.1f), Offset(w * 0.9f, h * 0.1f), stroke)
        drawLine(tint, Offset(w * 0.9f, h * 0.1f), Offset(w * 0.9f, h * 0.4f), stroke)
    }
}

@Composable
fun FilePropertiesDialog(file: File, onDismiss: () -> Unit) {
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()) }
    val modifiedDate = remember(file) { dateFormat.format(Date(file.lastModified())) }
    val sizeText = remember(file) {
        if (file.isDirectory) {
            val count = file.listFiles()?.size ?: 0
            "Folder ($count elementów)"
        } else {
            "${formatFileSize(file.length())} (${file.length()} B)"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Właściwości") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Nazwa: ${file.name}", style = MaterialTheme.typography.bodyMedium)
                Text("Ścieżka: ${file.absolutePath}", style = MaterialTheme.typography.bodySmall)
                Text("Rozmiar: $sizeText", style = MaterialTheme.typography.bodyMedium)
                Text("Zmodyfikowano: $modifiedDate", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Uprawnienia: ${if (file.canRead()) "Odczyt " else ""}${if (file.canWrite()) "Zapis" else ""}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}
