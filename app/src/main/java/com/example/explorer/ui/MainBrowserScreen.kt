package com.example.explorer.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.explorer.data.FileItem
import com.example.explorer.utils.CompressionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainBrowserScreen(
    rootPath: String,
    currentPath: String,
    canGoBack: Boolean,
    onNavigateTo: (String) -> Unit,
    onGoBack: () -> Unit,
    onOpenFile: (File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootDir = remember(rootPath) { File(rootPath) }
    val currentDir = remember(currentPath) { File(currentPath) }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy", Locale("pl", "PL")) }

    var fileList by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    var isGridView by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf("NAME_ASC") }
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var isCutOperation by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf<Boolean?>(null) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var propertiesTarget by remember { mutableStateOf<File?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentPath, showHidden, sortBy, searchQuery, refreshTrigger) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val rawFiles = currentDir.listFiles() ?: emptyArray()
            rawFiles
                .filter { file ->
                    (showHidden || !file.name.startsWith(".")) &&
                        (searchQuery.isBlank() || file.name.contains(searchQuery, ignoreCase = true))
                }
                .map { file ->
                    val count = if (file.isDirectory) {
                        file.listFiles()?.count { showHidden || !it.name.startsWith(".") } ?: 0
                    } else 0
                    FileItem(
                        name = file.name,
                        uri = Uri.fromFile(file),
                        isDirectory = file.isDirectory,
                        size = if (file.isDirectory) 0L else file.length(),
                        lastModified = file.lastModified(),
                        childCount = count
                    )
                }
                .sortedWith(
                    compareBy<FileItem> { !it.isDirectory }.then(
                        when (sortBy) {
                            "NAME_DESC" -> compareByDescending { it.name.lowercase() }
                            "SIZE_DESC" -> compareByDescending { it.size }
                            "DATE_DESC" -> compareByDescending { it.lastModified }
                            else -> compareBy { it.name.lowercase() }
                        }
                    )
                )
        }
        fileList = loaded
        isLoading = false
    }

    BackHandler(enabled = isSearching || selectedPaths.isNotEmpty() || canGoBack) {
        when {
            isSearching -> {
                isSearching = false
                searchQuery = ""
            }
            selectedPaths.isNotEmpty() -> {
                selectedPaths = emptySet()
            }
            canGoBack -> {
                onGoBack()
            }
        }
    }
    Scaffold(
        topBar = {
            when {
                selectedPaths.isNotEmpty() -> {
                    SelectionActionBar(
                        selectedCount = selectedPaths.size,
                        onClearSelection = { selectedPaths = emptySet() },
                        onSelectAll = { selectedPaths = fileList.mapNotNull { it.uri.path }.toSet() },
                        onCopySelected = {
                            clipboardFiles = selectedPaths.map { File(it) }
                            isCutOperation = false
                            selectedPaths = emptySet()
                            Toast.makeText(context, "Skopiowano (${clipboardFiles.size})", Toast.LENGTH_SHORT).show()
                        },
                        onCutSelected = {
                            clipboardFiles = selectedPaths.map { File(it) }
                            isCutOperation = true
                            selectedPaths = emptySet()
                            Toast.makeText(context, "Wycięto (${clipboardFiles.size})", Toast.LENGTH_SHORT).show()
                        },
                        onDeleteSelected = { showDeleteConfirm = true },
                        onCompressSelected = { showCompressDialog = true },
                        onRenameSingle = {
                            selectedPaths.firstOrNull()?.let { renameTarget = File(it) }
                            selectedPaths = emptySet()
                        },
                        onPropertiesSingle = {
                            selectedPaths.firstOrNull()?.let { propertiesTarget = File(it) }
                            selectedPaths = emptySet()
                        }
                    )
                }
                isSearching -> {
                    SearchCompactBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onCloseSearch = {
                            isSearching = false
                            searchQuery = ""
                        }
                    )
                }
                else -> {
                    CompactFolderBar(
                        currentDir = currentDir,
                        rootDir = rootDir,
                        isGridView = isGridView,
                        showHidden = showHidden,
                        onNavigateTo = { dir ->
                            selectedPaths = emptySet()
                            onNavigateTo(dir.absolutePath)
                        },
                        onStartSearch = { isSearching = true },
                        onToggleView = { isGridView = !isGridView },
                        onToggleHidden = { showHidden = !showHidden },
                        onSortSelected = { sortBy = it },
                        onCreateFolder = { showCreateDialog = true },
                        onCreateFile = { showCreateDialog = false }
                    )
                }
            }
        },
        bottomBar = {
            if (clipboardFiles.isNotEmpty()) {
                Surface(tonalElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${if (isCutOperation) "Przenieś" else "Wklej"}: ${clipboardFiles.size} elem.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { clipboardFiles = emptyList() }) {
                                Text("Anuluj")
                            }
                            Button(onClick = {
                                scope.launch(Dispatchers.IO) {
                                    var errors = 0
                                    clipboardFiles.forEach { src ->
                                        val dest = File(currentDir, src.name)
                                        if (dest.canonicalPath.startsWith(src.canonicalPath)) {
                                            errors++
                                        } else {
                                            val ok = if (isCutOperation) {
                                                src.renameTo(dest) || (src.copyRecursively(dest, overwrite = true) && src.deleteRecursively())
                                            } else {
                                                src.copyRecursively(dest, overwrite = true)
                                            }
                                            if (!ok) errors++
                                        }
                                    }
                                    withContext(Dispatchers.Main) {
                                        clipboardFiles = emptyList()
                                        refreshTrigger++
                                        Toast.makeText(context, if (errors == 0) "Gotowe" else "Błędy: $errors", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) {
                                Text("Wklej tutaj")
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }

            if (!isLoading && fileList.isEmpty()) {
                Text(
                    text = "Katalog jest pusty",
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp)
                ) {
                    items(fileList, key = { it.uri.toString() }) { item ->
                        val itemPath = item.uri.path ?: ""
                        val isSelected = itemPath in selectedPaths
                        Card(
                            modifier = Modifier
                                .padding(4.dp)
                                .combinedClickable(
                                    onClick = {
                                        if (selectedPaths.isNotEmpty()) {
                                            selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                        } else if (item.isDirectory) {
                                            onNavigateTo(itemPath)
                                        } else {
                                            onOpenFile(File(itemPath))
                                        }
                                    },
                                    onLongClick = {
                                        selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                    }
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (item.isDirectory) {
                                    YellowFolderIcon(modifier = Modifier.size(40.dp))
                                } else {
                                    GenericFileIcon(modifier = Modifier.size(40.dp))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(fileList, key = { it.uri.toString() }) { item ->
                        val itemPath = item.uri.path ?: ""
                        val isSelected = itemPath in selectedPaths
                        val dateText = remember(item.lastModified) { dateFormat.format(Date(item.lastModified)) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (selectedPaths.isNotEmpty()) {
                                            selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                        } else if (item.isDirectory) {
                                            onNavigateTo(itemPath)
                                        } else {
                                            onOpenFile(File(itemPath))
                                        }
                                    },
                                    onLongClick = {
                                        selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.isDirectory) {
                                YellowFolderIcon(modifier = Modifier.size(38.dp))
                            } else {
                                GenericFileIcon(modifier = Modifier.size(38.dp))
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (item.isDirectory) "${item.childCount} elem." else formatFileSize(item.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(Modifier.width(8.dp))

                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    selectedPaths = if (checked) selectedPaths + itemPath else selectedPaths - itemPath
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    showCreateDialog?.let { isDir ->
        CreateNewDialog(
            isDirectory = isDir,
            onDismiss = { showCreateDialog = null },
            onConfirm = { name ->
                val target = File(currentDir, name)
                val created = if (isDir) target.mkdirs() else target.createNewFile()
                showCreateDialog = null
                if (created) refreshTrigger++
                else Toast.makeText(context, "Nie udało się utworzyć", Toast.LENGTH_SHORT).show()
            }
        )
    }

    renameTarget?.let { file ->
        RenameDialog(
            currentName = file.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                val dest = File(file.parentFile, newName)
                val ok = file.renameTo(dest)
                renameTarget = null
                if (ok) refreshTrigger++
                else Toast.makeText(context, "Błąd zmiany nazwy", Toast.LENGTH_SHORT).show()
            }
        )
    }

    propertiesTarget?.let { file ->
        FilePropertiesDialog(
            file = file,
            onDismiss = { propertiesTarget = null }
        )
    }

    if (showDeleteConfirm) {
        DeleteConfirmDialog(
            count = selectedPaths.size,
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                val toDelete = selectedPaths.map { File(it) }
                showDeleteConfirm = false
                selectedPaths = emptySet()
                scope.launch(Dispatchers.IO) {
                    toDelete.forEach { it.deleteRecursively() }
                    withContext(Dispatchers.Main) {
                        refreshTrigger++
                        Toast.makeText(context, "Usunięto", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showCompressDialog) {
        val defaultName = if (selectedPaths.size == 1) File(selectedPaths.first()).nameWithoutExtension else "Archiwum"
        CompressZipDialog(
            defaultArchiveName = defaultName,
            onDismiss = { showCompressDialog = false },
            onConfirm = { zipName ->
                val filesToZip = selectedPaths.map { File(it) }
                val destZip = File(currentDir, zipName)
                showCompressDialog = false
                selectedPaths = emptySet()
                scope.launch(Dispatchers.IO) {
                    CompressionUtils.zipFiles(filesToZip, destZip)
                    withContext(Dispatchers.Main) {
                        refreshTrigger++
                        Toast.makeText(context, "Utworzono $zipName", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun YellowFolderIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tabPath = Path().apply {
            moveTo(w * 0.08f, h * 0.24f)
            lineTo(w * 0.08f, h * 0.16f)
            lineTo(w * 0.42f, h * 0.16f)
            lineTo(w * 0.50f, h * 0.24f)
            close()
        }
        drawPath(tabPath, Color(0xFFFFB300))
        drawRoundRect(
            color = Color(0xFFFFCA28),
            topLeft = Offset(w * 0.08f, h * 0.24f),
            size = Size(w * 0.84f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
    }
}

@Composable
private fun GenericFileIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = Color(0xFF90CAF9),
            topLeft = Offset(w * 0.18f, h * 0.10f),
            size = Size(w * 0.64f, h * 0.80f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        drawLine(Color(0xFF1565C0), Offset(w * 0.30f, h * 0.36f), Offset(w * 0.70f, h * 0.36f), strokeWidth = 3f)
        drawLine(Color(0xFF1565C0), Offset(w * 0.30f, h * 0.52f), Offset(w * 0.70f, h * 0.52f), strokeWidth = 3f)
        drawLine(Color(0xFF1565C0), Offset(w * 0.30f, h * 0.68f), Offset(w * 0.55f, h * 0.68f), strokeWidth = 3f)
    }
}
