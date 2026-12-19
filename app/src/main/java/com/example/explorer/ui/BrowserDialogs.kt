package com.example.explorer.ui

import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CreateNewDialog(
    isDirectory: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val title = if (isDirectory) "Nowy folder" else "Nowy plik"
    val label = if (isDirectory) "Nazwa folderu" else "Nazwa pliku (np. notatka.txt)"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed)
                    }
                },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Utwórz")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}

@Composable
fun RenameDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var newName by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zmień nazwę") },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Nowa nazwa") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotEmpty() && trimmed != currentName) {
                        onConfirm(trimmed)
                    }
                },
                enabled = newName.trim().isNotEmpty() && newName.trim() != currentName
            ) {
                Text("Zapisz")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
@Composable
fun DeleteConfirmDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val msg = if (count == 1) {
        "Czy na pewno chcesz trwale usunąć zaznaczony element?"
    } else {
        "Czy na pewno chcesz trwale usunąć zaznaczone elementy ($count)?"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Potwierdź usunięcie") },
        text = { Text(msg) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Usuń", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}

@Composable
fun FilePropertiesDialog(
    file: File,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()) }
    val lastModText = remember(file) { dateFormat.format(Date(file.lastModified())) }
    val sizeText = remember(file) {
        if (file.isDirectory) {
            "Katalog (${file.listFiles()?.size ?: 0} elementów)"
        } else {
            val bytes = file.length()
            when {
                bytes < 1024 -> "$bytes B"
                bytes < 1024 * 1024 -> "${bytes / 1024} KB ($bytes B)"
                else -> String.format(Locale.US, "%.2f MB (%d B)", bytes / (1024.0 * 1024.0), bytes)
            }
        }
    }
    val permissionsText = remember(file) {
        buildString {
            append(if (file.canRead()) "R" else "-")
            append(if (file.canWrite()) "W" else "-")
            append(if (file.canExecute()) "X" else "-")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Właściwości") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PropertyRow("Nazwa:", file.name)
                PropertyRow("Ścieżka:", file.absolutePath)
                PropertyRow("Rozmiar:", sizeText)
                PropertyRow("Zmodyfikowano:", lastModText)
                PropertyRow("Uprawnienia:", permissionsText)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Zamknij")
            }
        }
    )
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun CompressZipDialog(
    defaultArchiveName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var archiveName by remember { mutableStateOf(defaultArchiveName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kompresuj do ZIP") },
        text = {
            OutlinedTextField(
                value = archiveName,
                onValueChange = { archiveName = it },
                label = { Text("Nazwa archiwum (.zip)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = archiveName.trim()
                    if (trimmed.isNotEmpty()) {
                        val finalName = if (trimmed.endsWith(".zip", ignoreCase = true)) trimmed else "$trimmed.zip"
                        onConfirm(finalName)
                    }
                },
                enabled = archiveName.trim().isNotEmpty()
            ) {
                Text("Kompresuj")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}

@Composable
fun PdfViewerDialog(file: File, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(file, currentPageIndex) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            var pfd: android.os.ParcelFileDescriptor? = null
            var renderer: android.graphics.pdf.PdfRenderer? = null
            try {
                pfd = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = android.graphics.pdf.PdfRenderer(pfd)
                totalPages = renderer.pageCount

                if (totalPages > 0) {
                    val safeIndex = currentPageIndex.coerceIn(0, totalPages - 1)
                    val page = renderer.openPage(safeIndex)
                    val bmp = android.graphics.Bitmap.createBitmap(page.width * 2, page.height * 2, android.graphics.Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = file.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (totalPages > 0) {
                        Text(
                            text = "Strona ${currentPageIndex + 1} z $totalPages",
                            style = MaterialTheme.typography.labelMedium,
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
                    .heightIn(max = 360.dp)
                    .androidx.compose.foundation.background(androidx.compose.ui.graphics.Color.DarkGray),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                if (errorMsg != null) {
                    Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                } else if (pageBitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = pageBitmap!!.asImageBitmap(),
                        contentDescription = "Strona PDF",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Row {
                    TextButton(enabled = currentPageIndex > 0, onClick = { currentPageIndex-- }) {
                        Text("< Poprzednia")
                    }
                    TextButton(enabled = currentPageIndex < totalPages - 1, onClick = { currentPageIndex++ }) {
                        Text("Następna >")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Zamknij") }
            }
        }
    )
}

@Composable
fun ImageViewerDialog(
    file: File? = null,
    initialFile: File? = null,
    imageFiles: List<File> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val targetFile = initialFile ?: file ?: return
    val bitmap = remember(targetFile) {
        android.graphics.BitmapFactory.decodeFile(targetFile.absolutePath)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(targetFile.name, maxLines = 1, modifier = Modifier.weight(1f))
                IconButton(onClick = { openInNewWindow(context, targetFile); onDismiss() }) {
                    OpenNewWindowIcon(tint = LocalContentColor.current)
                }
            }
        },
        text = {
            if (bitmap != null) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                androidx.compose.foundation.Image(
                    bitmap = imageBitmap,
                    contentDescription = targetFile.name,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)
                )
            } else {
                Text("Nie można wczytać obrazu")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
}

@Composable
fun TextEditorDialog(
    file: File,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var content by remember {
        mutableStateOf(
            try {
                if (file.length() > 512 * 1024) "Plik jest zbyt duży (> 512 KB)"
                else file.readText()
            } catch (e: Exception) {
                "Błąd odczytu: ${e.message}"
            }
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(file.name, maxLines = 1, modifier = Modifier.weight(1f))
                IconButton(onClick = { openInNewWindow(context, file); onDismiss() }) {
                    OpenNewWindowIcon(tint = LocalContentColor.current)
                }
            }
        },
        text = {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 380.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    file.writeText(content)
                    android.widget.Toast.makeText(context, "Zapisano", android.widget.Toast.LENGTH_SHORT).show()
                    onSaved()
                    onDismiss()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(context, "Błąd zapisu: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }) { Text("Zapisz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
}
