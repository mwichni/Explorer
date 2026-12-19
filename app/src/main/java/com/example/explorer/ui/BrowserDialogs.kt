package com.example.explorer.ui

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
@androidx.compose.runtime.Composable
fun PdfViewerDialog(file: java.io.File, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(file) {
        openFileWith(context, file)
        onDismiss()
    }
}

@androidx.compose.runtime.Composable
fun ImageViewerDialog(file: java.io.File, onDismiss: () -> Unit) {
    val bitmap = androidx.compose.runtime.remember(file) {
        android.graphics.BitmapFactory.decodeFile(file.absolutePath)
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(file.name, maxLines = 1) },
        text = {
            if (bitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = androidx.compose.ui.graphics.asImageBitmap(bitmap),
                    contentDescription = file.name,
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                )
            } else {
                androidx.compose.material3.Text("Nie można wczytać obrazu")
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("Zamknij")
            }
        }
    )
}

@androidx.compose.runtime.Composable
fun TextEditorDialog(file: java.io.File, onDismiss: () -> Unit, onSaved: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var content by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            try {
                if (file.length() > 512 * 1024) "Plik jest zbyt duży do edycji w oknie (> 512 KB)"
                else file.readText()
            } catch (e: Exception) {
                "Błąd odczytu: ${e.message}"
            }
        )
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(file.name, maxLines = 1) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 380.dp)
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                try {
                    file.writeText(content)
                    android.widget.Toast.makeText(context, "Zapisano", android.widget.Toast.LENGTH_SHORT).show()
                    onSaved()
                    onDismiss()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(context, "Błąd zapisu: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }) {
                androidx.compose.material3.Text("Zapisz")
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("Zamknij")
            }
        }
    )
}
