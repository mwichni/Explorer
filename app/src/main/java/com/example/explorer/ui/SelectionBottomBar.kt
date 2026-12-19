package com.example.explorer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.explorer.repository.FileRepository
import com.example.explorer.utils.CompressionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SelectionBottomBar(
    selectedPaths: List<String>,
    currentPath: String,
    repository: FileRepository,
    onClearSelection: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onOpenZipDialog: () -> Unit,
    onOpenBatchDeleteDialog: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showMoreMenu by remember { mutableStateOf(false) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var showPropertiesDialog by rememberSaveable { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }

    val singleFile = remember(selectedPaths) {
        if (selectedPaths.size == 1) File(selectedPaths.first()) else null
    }
    val isSingleZip = singleFile != null && !singleFile.isDirectory &&
        singleFile.extension.equals("zip", ignoreCase = true)

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 8.dp
    ) {
        NavigationBarItem(
            selected = false,
            onClick = onCopy,
            icon = { CopyVectorIcon(tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            label = { Text("Kopiuj") }
        )
        NavigationBarItem(
            selected = false,
            onClick = onCut,
            icon = { CutVectorIcon(tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            label = { Text("Przenieś") }
        )
        NavigationBarItem(
            selected = false,
            enabled = singleFile != null,
            onClick = {
                singleFile?.let {
                    renameText = it.name
                    showRenameDialog = true
                }
            },
            icon = {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Zmień nazwę",
                    tint = if (singleFile != null) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                )
            },
            label = { Text("Nazwa") }
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenBatchDeleteDialog,
            icon = {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Usuń",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            label = { Text("Usuń", color = MaterialTheme.colorScheme.error) }
        )
        NavigationBarItem(
            selected = false,
            onClick = { showMoreMenu = true },
            icon = {
                Box {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Więcej",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        val hasOnlyFiles = selectedPaths.all { !File(it).isDirectory }
                        if (hasOnlyFiles) {
                            DropdownMenuItem(
                                text = { Text("Udostępnij") },
                                onClick = {
                                    showMoreMenu = false
                                    shareSelectedFiles(context, selectedPaths.map { File(it) })
                                }
                            )
                        }
                        if (isSingleZip && singleFile != null) {
                            DropdownMenuItem(
                                text = { Text("Rozpakuj tutaj") },
                                onClick = {
                                    showMoreMenu = false
                                    val zipFile = singleFile
                                    onClearSelection()
                                    scope.launch {
                                        isExtracting = true
                                        try {
                                            val targetDir = File(currentPath, zipFile.nameWithoutExtension)
                                            withContext(Dispatchers.IO) {
                                                CompressionUtils.unzipFile(zipFile, targetDir)
                                            }
                                            Toast.makeText(
                                                context,
                                                "Wypakowano do: ${targetDir.name}/",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            onRefresh()
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                context,
                                                "Błąd rozpakowywania: ${e.localizedMessage}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } finally {
                                            isExtracting = false
                                        }
                                    }
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Spakuj do ZIP") },
                            onClick = {
                                showMoreMenu = false
                                onOpenZipDialog()
                            }
                        )
                        if (singleFile != null && !singleFile.isDirectory) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Otwórz w nowym oknie") },
                                onClick = {
                                    showMoreMenu = false
                                    openInNewWindow(context, singleFile)
                                    onClearSelection()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Otwórz za pomocą") },
                                onClick = {
                                    showMoreMenu = false
                                    openFileWith(context, singleFile)
                                    onClearSelection()
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Właściwości") },
                            onClick = {
                                showMoreMenu = false
                                showPropertiesDialog = true
                            }
                        )
                    }
                }
            },
            label = { Text("Więcej") }
        )
    }
    if (showRenameDialog && singleFile != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Zmień nazwę") },
            text = {
                TextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        val oldPath = singleFile.absolutePath
                        val newName = renameText.trim()
                        showRenameDialog = false
                        onClearSelection()
                        scope.launch {
                            repository.renameFile(oldPath, newName)
                            onRefresh()
                        }
                    }
                ) { Text("Zapisz") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Anuluj") }
            }
        )
    }

    if (showPropertiesDialog) {
        if (singleFile != null) {
            FilePropertiesDialog(
                file = singleFile,
                onDismiss = { showPropertiesDialog = false }
            )
        } else {
            MultiSelectionPropertiesDialog(
                paths = selectedPaths,
                onDismiss = { showPropertiesDialog = false }
            )
        }
    }
}

@Composable
fun MultiSelectionPropertiesDialog(
    paths: List<String>,
    onDismiss: () -> Unit
) {
    val stats = remember(paths) {
        var fileCount = 0
        var folderCount = 0
        var totalSize = 0L

        fun scan(f: File) {
            if (f.isDirectory) {
                folderCount++
                f.listFiles()?.forEach { scan(it) }
            } else {
                fileCount++
                totalSize += f.length()
            }
        }

        paths.forEach { path ->
            val f = File(path)
            if (f.exists()) scan(f)
        }
        Triple(fileCount, folderCount, totalSize)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Właściwości (${paths.size} elem.)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Zaznaczono elementów: ${paths.size}", style = MaterialTheme.typography.bodyMedium)
                Text("Zawiera: ${stats.first} plików, ${stats.second} folderów", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Łączny rozmiar: ${formatFileSize(stats.third)} (${stats.third} B)",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    )
}

fun shareSelectedFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    try {
        val uris = ArrayList<Uri>()
        var commonMime: String? = null

        for (file in files) {
            if (!file.exists() || file.isDirectory) continue
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            uris.add(uri)
            val mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            commonMime = when {
                commonMime == null -> mime
                commonMime == mime -> mime
                else -> "*/*"
            }
        }

        if (uris.isEmpty()) return

        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = commonMime ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime ?: "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(intent, "Udostępnij").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    } catch (e: Exception) {
        Toast.makeText(context, "Nie można udostępnić wybranych plików", Toast.LENGTH_SHORT).show()
    }
}
