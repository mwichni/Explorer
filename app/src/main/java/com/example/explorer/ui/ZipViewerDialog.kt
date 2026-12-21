package com.example.explorer.ui

import android.os.Environment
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.explorer.utils.ArchiveEntryItem
import com.example.explorer.utils.CompressionUtils
import com.example.explorer.utils.Rar5Helper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class ExtractionProgressState(
    val currentFile: String = "",
    val bytesDone: Long = 0L,
    val totalBytes: Long = 0L
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDone.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val percentInt: Int
        get() = (fraction * 100f).toInt().coerceIn(0, 100)
}

@Composable
fun ZipViewerDialog(
    file: File,
    onDismiss: () -> Unit,
    onExtracted: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val previewCacheDir = remember { File(context.cacheDir, "archive_preview_${System.currentTimeMillis()}") }

    val archiveStack = remember { mutableStateListOf(file) }
    val currentArchive = archiveStack.last()

    var archivePassword by remember(currentArchive) { mutableStateOf<String?>(null) }
    var forceSevenZip by remember(currentArchive) {
        mutableStateOf(currentArchive.extension.lowercase() in setOf("rar", "7z", "tar", "gz", "iso"))
    }
    var showPasswordDialog by remember(currentArchive) { mutableStateOf(false) }
    var passwordInput by remember(currentArchive) { mutableStateOf("") }

    var allEntries by remember(currentArchive) { mutableStateOf<List<ArchiveEntryItem>>(emptyList()) }
    var currentInnerDir by remember(currentArchive) { mutableStateOf("") }
    var isFullScreen by remember { mutableStateOf(false) }
    var isLoading by remember(currentArchive) { mutableStateOf(true) }
    var isExtracting by remember(currentArchive) { mutableStateOf(false) }
    var extractProgress by remember { mutableStateOf<ExtractionProgressState?>(null) }
    var extractionJob by remember { mutableStateOf<Job?>(null) }
    var errorMsg by remember(currentArchive) { mutableStateOf<String?>(null) }

    var innerPdfFile by remember { mutableStateOf<File?>(null) }
    var innerImageFile by remember { mutableStateOf<File?>(null) }
    var innerTextFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try { previewCacheDir.deleteRecursively() } catch (_: Exception) {}
        }
    }

    LaunchedEffect(currentArchive, archivePassword, forceSevenZip) {
        isLoading = true
        errorMsg = null
        withContext(Dispatchers.IO) {
            try {
                val loaded = mutableListOf<ArchiveEntryItem>()
                if (forceSevenZip || !archivePassword.isNullOrEmpty()) {
                    Rar5Helper.listEntries(currentArchive, password = archivePassword) { rawName, isDir, size, _ ->
                        loaded.add(ArchiveEntryItem(rawName.replace('\\', '/').trim('/'), isDir, size))
                    }
                } else {
                    try {
                        CompressionUtils.listZipEntries(currentArchive).forEach { item ->
                            loaded.add(item.copy(name = item.name.replace('\\', '/').trim('/')))
                        }
                    } catch (zipEx: Exception) {
                        val msg = zipEx.message?.lowercase() ?: ""
                        if (msg.contains("encrypted") || msg.contains("password")) {
                            forceSevenZip = true
                            showPasswordDialog = true
                            throw Exception("Archiwum jest chronione hasłem")
                        } else {
                            // Fallback do 7-Zip dla nietypowych archiwów ZIP
                            forceSevenZip = true
                            Rar5Helper.listEntries(currentArchive, password = archivePassword) { rawName, isDir, size, _ ->
                                loaded.add(ArchiveEntryItem(rawName.replace('\\', '/').trim('/'), isDir, size))
                            }
                        }
                    }
                }
                allEntries = loaded
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Błąd odczytu"
                if (msg.lowercase().contains("password") || msg.lowercase().contains("hasł")) {
                    showPasswordDialog = true
                }
                errorMsg = "Nie można odczytać archiwum: $msg"
            }
        }
        isLoading = false
    }

    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Archiwum zaszyfrowane") },
            text = {
                Column {
                    Text("Podaj hasło do pliku ${currentArchive.name}:", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Hasło") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    archivePassword = passwordInput
                    forceSevenZip = true
                    showPasswordDialog = false
                }) { Text("Odblokuj") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Anuluj") }
            }
        )
    }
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
                folders.putIfAbsent(subFolderFullPath, ArchiveEntryItem(subFolderFullPath, true, 0L))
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
                val subCache = File(previewCacheDir, "level_${archiveStack.size}")
                subCache.mkdirs()
                val safeName = File(entry.name).name
                val outFile = File(subCache, safeName)
                val use7z = forceSevenZip || !archivePassword.isNullOrEmpty()
                if (use7z) {
                    if (Rar5Helper.extractSingle(currentArchive, entry.name, outFile, password = archivePassword)) outFile else null
                } else {
                    try {
                        CompressionUtils.extractSingleZipEntry(currentArchive, entry.name, subCache)
                    } catch (e: Exception) {
                        val msg = e.message?.lowercase() ?: ""
                        if (msg.contains("encrypted") || msg.contains("password")) {
                            forceSevenZip = true
                            showPasswordDialog = true
                        }
                        null
                    }
                }
            }
            isExtracting = false
            if (extracted != null && extracted.exists()) {
                val cleanName = extracted.name.trim().lowercase()
                val ext = cleanName.substringAfterLast('.', "")
                when {
                    ext in setOf("zip", "rar", "7z", "tar", "gz", "iso") -> archiveStack.add(extracted)
                    ext == "pdf" -> innerPdfFile = extracted
                    isImageFile(cleanName) -> innerImageFile = extracted
                    isTextFile(cleanName) || ext.isEmpty() -> innerTextFile = extracted
                    else -> openFileWith(context, extracted)
                }
            } else if (!showPasswordDialog) {
                Toast.makeText(context, "Nie udało się wypakować: ${entry.name}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var selectedEntryNames by remember(currentArchive, currentInnerDir) { mutableStateOf<Set<String>>(emptySet()) }

    Dialog(
        onDismissRequest = { if (!isExtracting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = !isFullScreen)
    ) {
        Surface(
            shape = if (isFullScreen) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = 340.dp, max = 580.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = currentArchive.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val subTitle = if (currentInnerDir.isEmpty()) "Główny katalog (${visibleItems.size} elem.)" else "/$currentInnerDir (${visibleItems.size} elem.)"
                        Text(text = subTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = LocalContentColor.current)
                    }
                    IconButton(enabled = !isExtracting, onClick = { openInNewWindow(context, currentArchive); onDismiss() }) {
                        OpenNewWindowIcon(tint = LocalContentColor.current)
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()

                extractProgress?.let { prog ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Wypakowywanie: ${prog.currentFile.ifEmpty { "..." }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (prog.totalBytes > 0L) "${prog.percentInt}%" else "...",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            if (prog.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { prog.fraction },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${formatFileSize(prog.bytesDone)} / ${formatFileSize(prog.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        isLoading -> CircularProgressIndicator()
                        errorMsg != null -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                                Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { showPasswordDialog = true }) {
                                    Text("Wpisz hasło")
                                }
                            }
                        }
                        visibleItems.isEmpty() && currentInnerDir.isEmpty() -> Text(text = "Archiwum jest puste", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                if (currentInnerDir.isNotEmpty() || archiveStack.size > 1) {
                                    item(key = ".._parent") {
                                        val backLabel = if (currentInnerDir.isNotEmpty()) ".. (Katalog nadrzędny)" else ".. (Wróć do ${archiveStack[archiveStack.lastIndex - 1].name})"
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clickable(enabled = !isExtracting) {
                                                if (currentInnerDir.isNotEmpty()) currentInnerDir = currentInnerDir.substringBeforeLast('/', "")
                                                else if (archiveStack.size > 1) archiveStack.removeAt(archiveStack.lastIndex)
                                            }.padding(vertical = 10.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            FolderVectorIcon(modifier = Modifier.size(32.dp))
                                            Spacer(Modifier.width(12.dp))
                                            Text(text = backLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                items(visibleItems, key = { it.name }) { entry ->
                                    val displayName = entry.name.substringAfterLast('/')
                                    val isChecked = entry.name in selectedEntryNames

                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable(enabled = !isExtracting) {
                                            if (selectedEntryNames.isNotEmpty() && !entry.isDirectory) {
                                                selectedEntryNames = if (isChecked) selectedEntryNames - entry.name else selectedEntryNames + entry.name
                                            } else openInnerEntry(entry)
                                        }.padding(vertical = 4.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (entry.isDirectory) FolderVectorIcon(modifier = Modifier.size(32.dp))
                                        else FileVectorIcon(fileName = displayName, modifier = Modifier.size(32.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (!entry.isDirectory) Text(text = formatFileSize(entry.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Checkbox(
                                            checked = isChecked,
                                            enabled = !isExtracting,
                                            onCheckedChange = { checked ->
                                                selectedEntryNames = if (checked) selectedEntryNames + entry.name else selectedEntryNames - entry.name
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                var showExtractDestDialog by remember { mutableStateOf(false) }

                fun startExtractionTo(destFolder: File) {
                    val hasSelection = selectedEntryNames.isNotEmpty()
                    val selectionSnapshot = selectedEntryNames.toSet()
                    val use7z = forceSevenZip || !archivePassword.isNullOrEmpty()
                    isExtracting = true
                    extractProgress = ExtractionProgressState(currentFile = "Przygotowanie...", bytesDone = 0L, totalBytes = 0L)

                    extractionJob = scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            try {
                                destFolder.mkdirs()
                                val canonicalDest = destFolder.canonicalPath + File.separator

                                if (!hasSelection) {
                                    if (use7z) {
                                        Rar5Helper.extractAll(
                                            archiveFile = currentArchive,
                                            password = archivePassword,
                                            isCancelled = { !isActive },
                                            onProgress = { fname, done, total ->
                                                extractProgress = ExtractionProgressState(fname, done, total)
                                            }
                                        ) { rawEntryPath ->
                                            val clean = rawEntryPath.replace('\\', '/').trimStart('/')
                                            val target = File(destFolder, clean)
                                            if (!target.canonicalPath.startsWith(canonicalDest)) {
                                                throw SecurityException("Niebezpieczna ścieżka: $clean")
                                            }
                                            target
                                        }
                                    } else {
                                        CompressionUtils.unzipAll(
                                            zipFile = currentArchive,
                                            destinationDir = destFolder,
                                            isCancelled = { !isActive },
                                            onProgress = { fname, done, total ->
                                                extractProgress = ExtractionProgressState(fname, done, total)
                                            }
                                        )
                                    }
                                } else {
                                    val matchingFiles = allEntries.filter { item ->
                                        !item.isDirectory && selectionSnapshot.any { sel ->
                                            item.name == sel || item.name.startsWith("$sel/")
                                        }
                                    }
                                    val totalSelBytes = matchingFiles.sumOf { it.size }
                                    var doneSelBytes = 0L

                                    for (item in matchingFiles) {
                                        if (!isActive) throw CancellationException("Anulowano")
                                        val shortName = item.name.substringAfterLast('/')
                                        extractProgress = ExtractionProgressState(shortName, doneSelBytes, totalSelBytes)

                                        val target = File(destFolder, item.name)
                                        if (!target.canonicalPath.startsWith(canonicalDest)) {
                                            throw SecurityException("Niebezpieczna ścieżka: ${item.name}")
                                        }
                                        target.parentFile?.mkdirs()

                                        if (use7z) {
                                            Rar5Helper.extractSingle(
                                                archiveFile = currentArchive,
                                                targetEntryPath = item.name,
                                                outputFile = target,
                                                password = archivePassword,
                                                isCancelled = { !isActive },
                                                onChunkWritten = { added ->
                                                    doneSelBytes += added
                                                    extractProgress = ExtractionProgressState(shortName, doneSelBytes, totalSelBytes)
                                                }
                                            )
                                        } else {
                                            val subCache = File(previewCacheDir, "extract_tmp")
                                            CompressionUtils.extractSingleZipEntry(currentArchive, item.name, subCache)
                                                ?.copyTo(target, overwrite = true)
                                            doneSelBytes += item.size
                                            extractProgress = ExtractionProgressState(shortName, doneSelBytes, totalSelBytes)
                                        }
                                    }
                                }
                                Result.success(Unit)
                            } catch (ce: CancellationException) {
                                Result.failure(ce)
                            } catch (e: Exception) {
                                Result.failure(e)
                            }
                        }
                        isExtracting = false
                        extractProgress = null
                        extractionJob = null

                        result.onSuccess {
                            Toast.makeText(context, "Wypakowano do: ${destFolder.name}", Toast.LENGTH_SHORT).show()
                            onExtracted()
                            onDismiss()
                        }.onFailure { err ->
                            val msg = err.message ?: ""
                            if (err is CancellationException) {
                                Toast.makeText(context, "Rozpakowywanie anulowane", Toast.LENGTH_SHORT).show()
                            } else if (msg.lowercase().contains("encrypted") || msg.lowercase().contains("password") || msg.lowercase().contains("hasł")) {
                                forceSevenZip = true
                                showPasswordDialog = true
                            } else {
                                Toast.makeText(context, "Błąd: $msg", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hasSelection = selectedEntryNames.isNotEmpty()
                    val extractLabel = if (hasSelection) "Wypakuj zaznaczone (${selectedEntryNames.size})" else "Wypakuj wszystko"

                    TextButton(
                        enabled = !isLoading && !isExtracting && errorMsg == null && allEntries.isNotEmpty(),
                        onClick = { showExtractDestDialog = true }
                    ) { Text(extractLabel) }

                    if (isExtracting) {
                        TextButton(onClick = { extractionJob?.cancel() }) {
                            Text("Anuluj", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        TextButton(onClick = onDismiss) { Text("Zamknij") }
                    }
                }

                if (showExtractDestDialog) {
                    val defaultDir = file.parentFile ?: Environment.getExternalStorageDirectory()
                    ExtractDestinationDialog(
                        initialDir = defaultDir,
                        onDismiss = { showExtractDestDialog = false },
                        onConfirmExtract = { chosenDir ->
                            showExtractDestDialog = false
                            startExtractionTo(chosenDir)
                        }
                    )
                }
            }
        }
    }

    innerPdfFile?.let { PdfViewerDialog(file = it, onDismiss = { innerPdfFile = null }) }
    innerImageFile?.let { ImageViewerDialog(initialFile = it, onDismiss = { innerImageFile = null }) }
    innerTextFile?.let { TextEditorDialog(file = it, onDismiss = { innerTextFile = null }) }
}
