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
    val isRar = remember(file) { file.extension.equals("rar", ignoreCase = true) }
    val previewCacheDir = remember { File(context.cacheDir, "archive_preview") }

    var entries by remember { mutableStateOf<List<ArchiveEntryItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isExtracting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Stany podglądu pojedynczego pliku ze środka archiwum
    var innerPdfFile by remember { mutableStateOf<File?>(null) }
    var innerImageFile by remember { mutableStateOf<File?>(null) }
    var innerTextFile by remember { mutableStateOf<File?>(null) }

    // Czyszczenie plików tymczasowych przy zamknięciu okna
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
            if (isRar) {
                Rar5Helper.listRarEntries(file)
                    .onSuccess { list ->
                        entries = list.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                    }
                    .onFailure { err ->
                        errorMsg = err.message ?: "Błąd odczytu archiwum RAR"
                    }
            } else {
                try {
                    val list = CompressionUtils.listZipEntries(file)
                    entries = list.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                } catch (e: Exception) {
                    errorMsg = "Nie można odczytać archiwum: ${e.localizedMessage}"
                }
            }
        }
        isLoading = false
    }

    fun openInnerEntry(entry: ArchiveEntryItem) {
        if (entry.isDirectory || isExtracting) return
        isExtracting = true
        scope.launch {
            val extracted = withContext(Dispatchers.IO) {
                if (isRar) {
                    Rar5Helper.extractSingleRarEntry(file, entry.name, previewCacheDir)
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
                Toast.makeText(context, "Nie udało się otworzyć pliku z archiwum", Toast.LENGTH_SHORT).show()
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!isExtracting) onDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!isLoading && errorMsg == null) {
                        Text(
                            text = "${entries.size} elementów (kliknij plik, aby podejrzeć)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { openInNewWindow(context, file); onDismiss() }) {
                    OpenNewWindowIcon(tint = LocalContentColor.current)
                }
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 380.dp),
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
                    entries.isEmpty() -> {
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
                                items(entries, key = { it.name }) { entry ->
                                    val displayName = entry.name.trimEnd('/').substringAfterLast('/')
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !entry.isDirectory && !isExtracting) {
                                                openInnerEntry(entry)
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (entry.isDirectory) {
                                            FolderVectorIcon(modifier = Modifier.size(30.dp))
                                        } else {
                                            FileVectorIcon(fileName = displayName, modifier = Modifier.size(30.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                                                maxLines = 2,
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
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    enabled = !isLoading && !isExtracting && errorMsg == null && entries.isNotEmpty(),
                    onClick = {
                        isExtracting = true
                        val destFolder = File(file.parentFile, file.nameWithoutExtension)
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                if (isRar) {
                                    Rar5Helper.extractAllRar(file, destFolder)
                                } else {
                                    try {
                                        CompressionUtils.unzipAll(file, destFolder)
                                        Result.success(Unit)
                                    } catch (e: Exception) {
                                        Result.failure(e)
                                    }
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
    )

    // Wewnętrzne okna podglądu otwierane po kliknięciu pliku w archiwum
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
