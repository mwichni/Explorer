package com.example.explorer.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.explorer.utils.CompressionUtils
import com.example.explorer.utils.ZipEntryInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ZipViewerDialog(
    file: File,
    onDismiss: () -> Unit,
    onExtracted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var allEntries by remember(file.absolutePath) { mutableStateOf<List<ZipEntryInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isExtracting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var currentSubPath by rememberSaveable(file.absolutePath) { mutableStateOf("") }
    var isFullScreen by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(file.absolutePath) {
        isLoading = true
        errorMsg = null
        try {
            allEntries = withContext(Dispatchers.IO) {
                CompressionUtils.listZipEntries(file)
            }
        } catch (e: Exception) {
            errorMsg = "Nie można odczytać archiwum: ${e.localizedMessage}"
        } finally {
            isLoading = false
        }
    }

    val visibleEntries = remember(allEntries, currentSubPath) {
        allEntries.filter { entry ->
            val parent = if (entry.fullPath.contains('/')) {
                entry.fullPath.substringBeforeLast('/')
            } else {
                ""
            }
            parent == currentSubPath
        }.sortedWith(compareBy<ZipEntryInfo> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    BackHandler(enabled = currentSubPath.isNotEmpty()) {
        currentSubPath = if (currentSubPath.contains('/')) {
            currentSubPath.substringBeforeLast('/')
        } else {
            ""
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
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (currentSubPath.isNotEmpty()) {
                                currentSubPath = if (currentSubPath.contains('/')) {
                                    currentSubPath.substringBeforeLast('/')
                                } else {
                                    ""
                                }
                            } else {
                                onDismiss()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (currentSubPath.isNotEmpty()) Icons.Default.ArrowBack else Icons.Default.Close,
                            contentDescription = "Wstecz"
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (currentSubPath.isEmpty()) "/" else "/$currentSubPath",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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

                if (isExtracting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                HorizontalDivider()
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        errorMsg != null -> {
                            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        visibleEntries.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Pusty folder w archiwum")
                            }
                        }
                        else -> {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(visibleEntries) { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (entry.isDirectory) {
                                                    currentSubPath = entry.fullPath
                                                } else {
                                                    scope.launch {
                                                        isExtracting = true
                                                        try {
                                                            val targetDir = File(file.parentFile, file.nameWithoutExtension)
                                                            val extracted = withContext(Dispatchers.IO) {
                                                                CompressionUtils.extractSingleEntry(file, entry.fullPath, targetDir)
                                                            }
                                                            Toast.makeText(
                                                                context,
                                                                "Wypakowano: ${extracted.name} do ${targetDir.name}/",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                            onExtracted()
                                                        } catch (e: Exception) {
                                                            Toast.makeText(
                                                                context,
                                                                "Błąd wypakowania: ${e.localizedMessage}",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        } finally {
                                                            isExtracting = false
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (entry.isDirectory) {
                                            FolderVectorIcon(modifier = Modifier.size(36.dp))
                                        } else {
                                            FileVectorIcon(fileName = entry.name, modifier = Modifier.size(36.dp))
                                        }
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (entry.isDirectory) "Folder" else formatFileSize(entry.size),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Zamknij")
                    }
                    Button(
                        enabled = !isExtracting && !isLoading,
                        onClick = {
                            scope.launch {
                                isExtracting = true
                                try {
                                    val targetDir = File(file.parentFile, file.nameWithoutExtension)
                                    withContext(Dispatchers.IO) {
                                        CompressionUtils.unzipFile(file, targetDir)
                                    }
                                    Toast.makeText(
                                        context,
                                        "Wypakowano wszystko do: ${targetDir.name}/",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    onExtracted()
                                    onDismiss()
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
                    ) {
                        Text("Wypakuj wszystko")
                    }
                }
            }
        }
    }
}
