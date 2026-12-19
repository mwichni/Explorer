package com.example.explorer.ui

import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.explorer.data.FileItem
import com.example.explorer.utils.CompressionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainBrowserScreen(
    onOpenNetwork: (File) -> Unit,
    onOpenFile: (File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootDir = remember { Environment.getExternalStorageDirectory() }

    var currentDir by remember { mutableStateOf(rootDir) }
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

    LaunchedEffect(currentDir, showHidden, sortBy, searchQuery, refreshTrigger) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val rawFiles = currentDir.listFiles() ?: emptyArray()
            rawFiles
                .filter { file ->
                    (showHidden || !file.name.startsWith(".")) &&
                        (searchQuery.isBlank() || file.name.contains(searchQuery, ignoreCase = true))
                }
                .map { file ->
                    FileItem(
                        name = file.name,
                        uri = Uri.fromFile(file),
                        isDirectory = file.isDirectory,
                        size = if (file.isDirectory) 0L else file.length(),
                        lastModified = file.lastModified()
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

    BackHandler(enabled = isSearching || selectedPaths.isNotEmpty() || currentDir.absolutePath != rootDir.absolutePath) {
        when {
            isSearching -> {
                isSearching = false
                searchQuery = ""
            }
            selectedPaths.isNotEmpty() -> {
                selectedPaths = emptySet()
            }
            currentDir.parentFile != null && currentDir.absolutePath != rootDir.absolutePath -> {
                currentDir = currentDir.parentFile!!
            }
        }
    }
    Scaffold(
        topBar = {
            Column {
                when {
                    selectedPaths.isNotEmpty() -> {
                        SelectionTopBar(
                            selectedCount = selectedPaths.size,
                            onClearSelection = { selectedPaths = emptySet() },
                            onSelectAll = { selectedPaths = fileList.mapNotNull { it.uri.path }.toSet() },
                            onCopySelected = {
                                clipboardFiles = selectedPaths.map { File(it) }
                                isCutOperation = false
                                selectedPaths = emptySet()
                                Toast.makeText(context, "Skopiowano do schowka (${clipboardFiles.size})", Toast.LENGTH_SHORT).show()
                            },
                            onCutSelected = {
                                clipboardFiles = selectedPaths.map { File(it) }
                                isCutOperation = true
                                selectedPaths = emptySet()
                                Toast.makeText(context, "Wycięto do schowka (${clipboardFiles.size})", Toast.LENGTH_SHORT).show()
                            },
                            onDeleteSelected = { showDeleteConfirm = true },
                            onCompressSelected = { showCompressDialog = true }
                        )
                    }
                    isSearching -> {
                        SearchTopBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onCloseSearch = {
                                isSearching = false
                                searchQuery = ""
                            }
                        )
                    }
                    else -> {
                        StandardBrowserTopBar(
                            currentDirName = if (currentDir == rootDir) "Pamięć wewnętrzna" else currentDir.name,
                            canNavigateUp = currentDir.absolutePath != rootDir.absolutePath,
                            isGridView = isGridView,
                            showHidden = showHidden,
                            onNavigateUp = { currentDir.parentFile?.let { currentDir = it } },
                            onToggleView = { isGridView = !isGridView },
                            onStartSearch = { isSearching = true },
                            onOpenNetwork = { onOpenNetwork(currentDir) },
                            onToggleHidden = { showHidden = !showHidden },
                            onSortSelected = { sortBy = it },
                            onCreateFolder = { showCreateDialog = true },
                            onCreateFile = { showCreateDialog = false }
                        )
                    }
                }
                BreadcrumbBar(
                    currentDir = currentDir,
                    rootDir = rootDir,
                    onNavigateTo = {
                        selectedPaths = emptySet()
                        currentDir = it
                    }
                )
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
                                        val msg = if (errors == 0) "Gotowe" else "Zakończono z błędami ($errors)"
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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
                                            currentDir = File(itemPath)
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
                                Icon(
                                    imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = if (item.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                        var itemMenu by remember { mutableStateOf(false) }

                        ListItem(
                            headlineContent = {
                                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                if (!item.isDirectory) {
                                    Text(formatFileSize(item.size))
                                }
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle
                                    else if (item.isDirectory) Icons.Default.Folder
                                    else Icons.Default.InsertDriveFile,
                                    contentDescription = null,
                                    tint = if (isSelected || item.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingContent = {
                                Box {
                                    IconButton(onClick = { itemMenu = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Opcje")
                                    }
                                    DropdownMenu(expanded = itemMenu, onDismissRequest = { itemMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Zmień nazwę") },
                                            onClick = {
                                                itemMenu = false
                                                renameTarget = File(itemPath)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Właściwości") },
                                            onClick = {
                                                itemMenu = false
                                                propertiesTarget = File(itemPath)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Usuń", color = MaterialTheme.colorScheme.error) },
                                            onClick = {
                                                itemMenu = false
                                                selectedPaths = setOf(itemPath)
                                                showDeleteConfirm = true
                                            }
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    if (selectedPaths.isNotEmpty()) {
                                        selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                    } else if (item.isDirectory) {
                                        currentDir = File(itemPath)
                                    } else {
                                        onOpenFile(File(itemPath))
                                    }
                                },
                                onLongClick = {
                                    selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                }
                            )
                        )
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
                if (created) {
                    refreshTrigger++
                } else {
                    Toast.makeText(context, "Nie udało się utworzyć", Toast.LENGTH_SHORT).show()
                }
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
                if (ok) {
                    refreshTrigger++
                } else {
                    Toast.makeText(context, "Błąd zmiany nazwy", Toast.LENGTH_SHORT).show()
                }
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
        val defaultName = if (selectedPaths.size == 1) {
            File(selectedPaths.first()).nameWithoutExtension
        } else {
            "Archiwum"
        }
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
