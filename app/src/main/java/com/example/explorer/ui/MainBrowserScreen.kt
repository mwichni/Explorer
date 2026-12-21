package com.example.explorer.ui

import android.net.Uri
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

    var isGridView by rememberSaveable { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf("NAME_ASC") }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isRecursiveSearch by rememberSaveable { mutableStateOf(false) }

    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var isCutOperation by remember { mutableStateOf(false) }

    var showCreateDialog by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var renameTargetPath by rememberSaveable { mutableStateOf<String?>(null) }
    var propertiesTargetPath by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showCompressDialog by rememberSaveable { mutableStateOf(false) }
    var imageFilePathToView by rememberSaveable { mutableStateOf<String?>(null) }
    var archiveFilePathToView by rememberSaveable { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var videoFilePathToPlay by rememberSaveable { mutableStateOf<String?>(null) }

    val savedTabEntries = rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val openDocTabs = remember {
        mutableStateListOf<DocumentTab>().apply {
            savedTabEntries.value.forEach { entry ->
                val isPdf = entry.startsWith("P|")
                val path = entry.substringAfter("|")
                val f = File(path)
                if (f.exists()) add(DocumentTab(file = f, isPdf = isPdf))
            }
        }
    }
    LaunchedEffect(openDocTabs.size) {
        savedTabEntries.value = openDocTabs.map { "${if (it.isPdf) "P" else "T"}|${it.file.absolutePath}" }
    }

    var activeDocTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var isDocTabsVisible by rememberSaveable { mutableStateOf(false) }
    fun openDocumentInTab(file: File, isPdf: Boolean) {
        val existingIdx = openDocTabs.indexOfFirst { it.file.absolutePath == file.absolutePath }
        if (existingIdx != -1) {
            activeDocTabIndex = existingIdx
        } else {
            openDocTabs.add(DocumentTab(file = file, isPdf = isPdf))
            activeDocTabIndex = openDocTabs.lastIndex
        }
        isDocTabsVisible = true
    }

    fun handleFileClick(file: File) {
        val ext = file.name.trim().substringAfterLast('.', "").lowercase()
        when {
            ext == "pdf" -> openDocumentInTab(file, isPdf = true)
            CompressionUtils.isArchiveFile(file.name.trim()) -> archiveFilePathToView = file.absolutePath
            isImageFile(file.name) -> imageFilePathToView = file.absolutePath
            isTextFile(file.name) || ext.isEmpty() -> openDocumentInTab(file, isPdf = false)
            isVideoFile(file.name) -> videoFilePathToPlay = file.absolutePath
            else -> onOpenFile(file)
        }
    }

    LaunchedEffect(currentPath, showHidden, sortBy, searchQuery, isRecursiveSearch, refreshTrigger) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val sourceFiles: Sequence<File> = if (isSearching && isRecursiveSearch && searchQuery.isNotBlank()) {
                currentDir.walkTopDown()
                    .onEnter { dir ->
                        dir == currentDir || (showHidden || !dir.name.startsWith("."))
                    }
                    .drop(1)
                    .filter { file ->
                        (showHidden || !file.name.startsWith(".")) &&
                            file.name.contains(searchQuery, ignoreCase = true)
                    }
                    .take(300)
            } else {
                val rawFiles = currentDir.listFiles() ?: emptyArray()
                rawFiles.asSequence().filter { file ->
                    (showHidden || !file.name.startsWith(".")) &&
                        (searchQuery.isBlank() || file.name.contains(searchQuery, ignoreCase = true))
                }
            }

            sourceFiles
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
                .toList()
                .sortedWith(
                    compareBy<FileItem> { !it.isDirectory }.then(
                        when (sortBy) {
                            "NAME_DESC" -> compareByDescending { it.name.lowercase() }
                            "DATE_DESC" -> compareByDescending { it.lastModified }
                            "DATE_ASC" -> compareBy { it.lastModified }
                            "SIZE_DESC" -> compareByDescending { it.size }
                            "SIZE_ASC" -> compareBy { it.size }
                            "TYPE_ASC" -> compareBy<FileItem> { it.name.substringAfterLast('.', "").lowercase() }
                                .thenBy { it.name.lowercase() }
                            "TYPE_DESC" -> compareByDescending<FileItem> { it.name.substringAfterLast('.', "").lowercase() }
                                .thenByDescending { it.name.lowercase() }
                            else -> compareBy { it.name.lowercase() }
                        }
                    )
                )
        }
        fileList = loaded
        isLoading = false
    }


    BackHandler(enabled = imageFilePathToView == null && (isSearching || selectedPaths.isNotEmpty() || canGoBack)) {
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
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                    if (isSearching) {
                    SearchCompactBar(
                        query = searchQuery,
                        isRecursive = isRecursiveSearch,
                        onQueryChange = { searchQuery = it },
                        onToggleRecursive = { isRecursiveSearch = !isRecursiveSearch },
                        onCloseSearch = {
                            isSearching = false
                            searchQuery = ""
                        }
                    )
                } else {
                    CompactFolderBar(
                        currentDir = currentDir,
                        rootDir = rootDir,
                        isGridView = isGridView,
                        showHidden = showHidden,
                        currentSortBy = sortBy,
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
            },
            bottomBar = {
                Column {
                    if (openDocTabs.isNotEmpty() && !isDocTabsVisible) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            tonalElevation = 3.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "📑 Otwarte karty (${openDocTabs.size})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { openDocTabs.clear() }) {
                                        Text("Zamknij")
                                    }
                                    Button(
                                        onClick = { isDocTabsVisible = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("Pokaż")
                                    }
                                }
                            }
                        }
                    }
                    if (selectedPaths.isNotEmpty()) {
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
                                selectedPaths.firstOrNull()?.let { renameTargetPath = it }
                                selectedPaths = emptySet()
                            },
                            onPropertiesSingle = {
                                selectedPaths.firstOrNull()?.let { propertiesTargetPath = it }
                                selectedPaths = emptySet()
                            },
                      onOpenNewWindowSingle = {
                                selectedPaths.firstOrNull()?.let { openInNewWindow(context, File(it)) }
                                selectedPaths = emptySet()
                            },
                            onCreateShortcutSingle = {
                                selectedPaths.firstOrNull()?.let { path ->
                                    com.example.explorer.utils.ShortcutHelper.pinShortcutToHomeScreen(context, File(path))
                                }
                                selectedPaths = emptySet()
                            }

                        )
                    }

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
                                                handleFileClick(File(itemPath))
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
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .padding(top = 24.dp, bottom = 10.dp, start = 8.dp, end = 8.dp)
                                            .fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        FileThumbnailOrIcon(
                                            file = File(itemPath),
                                            isDirectory = item.isDirectory,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedPaths = if (checked) selectedPaths + itemPath else selectedPaths - itemPath
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(32.dp)
                                            .padding(2.dp)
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
                                                handleFileClick(File(itemPath))
                                            }
                                        },
                                        onLongClick = {
                                            selectedPaths = if (isSelected) selectedPaths - itemPath else selectedPaths + itemPath
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FileThumbnailOrIcon(
                                    file = File(itemPath),
                                    isDirectory = item.isDirectory,
                                    modifier = Modifier.size(38.dp)
                                )

                                Spacer(Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                                                        val relativeSubDir = remember(itemPath, currentPath, isSearching, isRecursiveSearch) {
                                        if (isSearching && isRecursiveSearch && itemPath.startsWith(currentPath)) {
                                            val rel = itemPath.removePrefix(currentPath).trimStart('/')
                                            rel.substringBeforeLast('/', "")
                                        } else ""
                                    }
                                    val baseInfo = if (item.isDirectory) "${item.childCount} elem." else formatFileSize(item.size)
                                    val subtitleText = if (relativeSubDir.isNotEmpty()) "$baseInfo • /$relativeSubDir" else baseInfo

                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

        renameTargetPath?.let { path ->
            val file = File(path)
            RenameDialog(
                currentName = file.name,
                onDismiss = { renameTargetPath = null },
                onConfirm = { newName ->
                    val dest = File(file.parentFile, newName)
                    val ok = file.renameTo(dest)
                    renameTargetPath = null
                    if (ok) refreshTrigger++
                    else Toast.makeText(context, "Błąd zmiany nazwy", Toast.LENGTH_SHORT).show()
                }
            )
        }

        propertiesTargetPath?.let { path ->
            FilePropertiesDialog(
                file = File(path),
                onDismiss = { propertiesTargetPath = null }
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
                onConfirm = { archiveFileName, selectedFormat, zipPassword ->
                    val filesToPack = selectedPaths.map { File(it) }
                    val destArchive = File(currentDir, archiveFileName)
                    showCompressDialog = false
                    selectedPaths = emptySet()
                    scope.launch(Dispatchers.IO) {
                        try {
                            CompressionUtils.createArchive(
                                sources = filesToPack,
                                destinationFile = destArchive,
                                format = selectedFormat,
                                password = zipPassword
                            )
                            withContext(Dispatchers.Main) {
                                refreshTrigger++
                                Toast.makeText(context, "Utworzono $archiveFileName", Toast.LENGTH_SHORT).show()
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Błąd kompresji: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            )
        }

        if (isDocTabsVisible && openDocTabs.isNotEmpty()) {
            DocumentTabsDialog(
                tabs = openDocTabs,
                activeIndex = activeDocTabIndex,
                onSelectTab = { activeDocTabIndex = it },
                onCloseTab = { indexToClose ->
                    if (indexToClose in openDocTabs.indices) {
                        openDocTabs.removeAt(indexToClose)
                        if (openDocTabs.isEmpty()) {
                            isDocTabsVisible = false
                        } else {
                            activeDocTabIndex = activeDocTabIndex.coerceAtMost(openDocTabs.lastIndex)
                        }
                    }
                },
                onMinimize = { isDocTabsVisible = false },
                onSaved = { refreshTrigger++ }
            )
        }

        imageFilePathToView?.let { path ->
            val folderImages = remember(fileList) {
                fileList
                    .filter { !it.isDirectory && isImageFile(it.name) }
                    .mapNotNull { it.uri.path?.let { p -> File(p) } }
            }
            ImageViewerDialog(
                initialFile = File(path),
                imageFiles = folderImages,
                onDismiss = { imageFilePathToView = null }
            )
        }

        archiveFilePathToView?.let { path ->
            ZipViewerDialog(
                file = File(path),
                onDismiss = { archiveFilePathToView = null },
                onExtracted = { refreshTrigger++ }
            )
        }
        videoFilePathToPlay?.let { path ->
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { videoFilePathToPlay = null },
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        VideoPlayerScreen(
            fileUri = Uri.fromFile(File(path)),
            onDismiss = { videoFilePathToPlay = null }
            )
        }
    }

    }
}
