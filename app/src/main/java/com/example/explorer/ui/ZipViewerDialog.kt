package com.example.explorer.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.explorer.utils.ArchiveEntryItem
import com.example.explorer.utils.CompressionUtils
import com.example.explorer.utils.Rar5Helper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ZipViewerDialog(
    file: File,
    onDismiss: () -> Unit,
    onExtracted: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isSevenZipSupported = remember(file) {
        file.extension.lowercase() in setOf("rar", "7z", "tar", "gz", "iso")
    }
    val previewCacheDir = remember { File(context.cacheDir, "archive_preview") }

    var allEntries by remember { mutableStateOf<List<ArchiveEntryItem>>(emptyList()) }
    var currentInnerDir by remember { mutableStateOf("") } // np. "" dla głównego, "app/src" dla podfolderu
    var isFullScreen by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isExtracting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var innerPdfFile by remember { mutableStateOf<File?>(null) }
    var innerImageFile by remember { mutableStateOf<File?>(null) }
    var innerTextFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                previewCacheDir.deleteRecursively()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(file) {
        isLoading = true
        errorMsg = null
        withContext(Dispatchers.IO) {
            try {
                val loaded = mutableListOf<ArchiveEntryItem>()
                if (isSevenZipSupported) {
                    Rar5Helper.listEntries(file) { rawName, isDir, size, _ ->
                        loaded.add(
                            ArchiveEntryItem(
                                name = rawName.replace('\\', '/').trim('/'),
                                isDirectory = isDir,
                                size = size
                            )
                        )
                    }
                } else {
                    CompressionUtils.listZipEntries(file).forEach { item ->
                        loaded.add(
                            item.copy(name = item.name.replace('\\', '/').trim('/'))
                        )
                    }
                }
                allEntries = loaded
            } catch (e: Exception) {
                errorMsg = "Nie można odczytać archiwum: ${e.localizedMessage}"
            }
        }
        isLoading = false
    }

    // Budowanie widocznej listy elementów dla bieżącego podfolderu (currentInnerDir)
    val visibleItems = remember(allEntries, currentInnerDir) {
        val prefix = if (currentInnerDir.isEmpty()) "" else "$currentInnerDir/"
        val folders = linkedMapOf<String, ArchiveEntryItem>()
        val files = mutableListOf<ArchiveEntryItem>()

        for (entry in allEntries) {
            if (entry.name.isEmpty() || !entry.name.startsWith(prefix)) continue
            val remainder = entry.name.removePrefix(prefix)
            if (remainder.isEmpty()) continue

            val slashIdx = remainder.indexOf('/')
            if (slashIdx != -1) {
                val subFolderName = remainder.substring(0, slashIdx)
                val subFolderFullPath = "$prefix$subFolderName"
                folders.putIfAbsent(
                    subFolderFullPath,
                    ArchiveEntryItem(name = subFolderFullPath, isDirectory = true, size = 0L)
                )
            } else if (entry.isDirectory) {
                folders.putIfAbsent(entry.name, entry)
            } else {
                files.add(entry)
            }
        }
        (folders.values + files).sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }

    fun openInnerEntry(entry: ArchiveEntryItem) {
        if (entry.isDirectory) {
            currentInnerDir = entry.name
            return
        }
        if (isExtracting) return
        isExtracting = true
        scope.launch {
            val extracted = withContext(Dispatchers.IO) {
                val safeName = File(entry.name).name
                val outFile = File(previewCacheDir, safeName)
                if (isSevenZipSupported) {
                    val ok = Rar5Helper.extractSingle(file, entry.name, outFile)
                    if (ok) outFile else null
                } else {
                    CompressionUtils.extractSingleZipEntry(file, entry.name, previewCacheDir)
                }
            }
            isExtracting = false
            if (extracted != null && extracted.exists()) {
                val ext = extracted.extension.lowercase()
                when {
                    ext == "pdf" -> innerPdfFile = extracted
                    isImageFile(extracted.name) -> innerImageFile = extracted
                    isTextFile(extracted.name) || ext.isEmpty() -> innerTextFile = extracted
                    else -> openFileWith(context, extracted)
                }
            } else {
                Toast.makeText(context, "Nie udało się otworzyć pliku", Toast.LENGTH_SHORT).show()
            }
        }
    }
     Dialog(
        onDismissRequest = { if (!isExtracting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = !isFullScreen)
    ) {
        Surface(
            shape = if (isFullScreen) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = if (isFullScreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = 560.dp)
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Górny pasek okna archiwum
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subTitle = if (currentInnerDir.isEmpty()) {
                            "Główny katalog (${visibleItems.size} elem.)"
                        } else {
                            "/$currentInnerDir (${visibleItems.size} elem.)"
                        }
                        Text(
                            text = subTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Przycisk powiększenia na pełny ekran
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = LocalContentColor.current)
                    }

                    // Przycisk otwarcia w nowym oknie systemowym
                    IconButton(onClick = { openInNewWindow(context, file); onDismiss() }) {
                        OpenNewWindowIcon(tint = LocalContentColor.current)
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()

                // Środek: lista folderów i plików wewnątrz archiwum
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> CircularProgressIndicator()
                        errorMsg != null -> {
                            Text(
                                text = errorMsg!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        visibleItems.isEmpty() && currentInnerDir.isEmpty() -> {
                            Text(
                                text = "Archiwum jest puste",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (isExtracting) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    // Wiersz powrotu do katalogu nadrzędnego wewnątrz archiwum
                                    if (currentInnerDir.isNotEmpty()) {
                                        item(key = ".._parent") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        currentInnerDir = currentInnerDir.substringBeforeLast('/', "")
                                                    }
                                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FolderVectorIcon(modifier = Modifier.size(32.dp))
                                                Spacer(Modifier.width(12.dp))
                                                Text(
                                                    text = ".. (Katalog nadrzędny)",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }

                                    items(visibleItems, key = { it.name }) { entry ->
                                        val displayName = entry.name.substringAfterLast('/')
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(enabled = !isExtracting) {
                                                    openInnerEntry(entry)
                                                }
                                                .padding(vertical = 8.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (entry.isDirectory) {
                                                FolderVectorIcon(modifier = Modifier.size(32.dp))
                                            } else {
                                                FileVectorIcon(fileName = displayName, modifier = Modifier.size(32.dp))
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!entry.isDirectory) {
                                                    Text(
                                                        text = formatFileSize(entry.size),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = !isLoading && !isExtracting && errorMsg == null && allEntries.isNotEmpty(),
                        onClick = {
                            isExtracting = true
                            val destFolder = File(file.parentFile, file.nameWithoutExtension)
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    try {
                                        if (isSevenZipSupported) {
                                            destFolder.mkdirs()
                                            val canonicalDest = destFolder.canonicalPath + File.separator
                                            Rar5Helper.extractAll(file) { rawEntryPath ->
                                                val clean = rawEntryPath.replace('\\', '/').trimStart('/')
                                                val target = File(destFolder, clean)
                                                if (!target.canonicalPath.startsWith(canonicalDest)) {
                                                    throw SecurityException("Niebezpieczna ścieżka (Zip Slip): $clean")
                                                }
                                                target
                                            }
                                        } else {
                                            CompressionUtils.unzipAll(file, destFolder)
                                        }
                                        Result.success(Unit)
                                    } catch (e: Exception) {
                                        Result.failure(e)
                                    }
                                }
                                isExtracting = false
                                result.onSuccess {
                                    Toast.makeText(context, "Wypakowano do: ${destFolder.name}", Toast.LENGTH_SHORT).show()
                                    onExtracted()
                                    onDismiss()
                                }.onFailure { err ->
                                    Toast.makeText(context, "Błąd: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) {
                        Text("Wypakuj wszystko")
                    }

                    TextButton(
                        enabled = !isExtracting,
                        onClick = onDismiss
                    ) {
                        Text("Zamknij")
                    }
                }
            }
        }
    }

    innerPdfFile?.let { pdf ->
        PdfViewerDialog(file = pdf, onDismiss = { innerPdfFile = null })
    }
    innerImageFile?.let { img ->
        ImageViewerDialog(initialFile = img, onDismiss = { innerImageFile = null })
    }
    innerTextFile?.let { txt ->
        TextEditorDialog(file = txt, onDismiss = { innerTextFile = null })
    }
}
