package com.example.explorer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
                    if (trimmed.isNotEmpty()) onConfirm(trimmed)
                },
                enabled = name.trim().isNotEmpty()
            ) { Text("Utwórz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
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
                    if (trimmed.isNotEmpty() && trimmed != currentName) onConfirm(trimmed)
                },
                enabled = newName.trim().isNotEmpty() && newName.trim() != currentName
            ) { Text("Zapisz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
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
            TextButton(onClick = onDismiss) { Text("Anuluj") }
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
            TextButton(onClick = onDismiss) { Text("Zamknij") }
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
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CompressZipDialog(
    defaultArchiveName: String,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, format: com.example.explorer.utils.ArchiveFormat, password: String?) -> Unit
) {
    var selectedFormat by remember { mutableStateOf(com.example.explorer.utils.ArchiveFormat.ZIP) }
    var baseName by remember { mutableStateOf(defaultArchiveName) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Utwórz archiwum") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Format archiwum:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.explorer.utils.ArchiveFormat.entries.forEach { format ->
                        FilterChip(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format },
                            label = {
                                Text(
                                    text = format.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selectedFormat == format) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = baseName,
                    onValueChange = { baseName = it },
                    label = { Text("Nazwa archiwum (${selectedFormat.extension})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedFormat == com.example.explorer.utils.ArchiveFormat.ZIP) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Hasło (opcjonalnie)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) {
                            androidx.compose.ui.text.input.VisualTransformation.None
                        } else {
                            androidx.compose.ui.text.input.PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(onClick = { showPassword = !showPassword }) {
                                Text(
                                    text = if (showPassword) "Ukryj" else "Pokaż",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (password.isNotEmpty()) {
                        Text(
                            text = "Szyfrowanie AES-256 aktywne",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Text(
                        text = when (selectedFormat) {
                            com.example.explorer.utils.ArchiveFormat.SEVEN_Z -> "Wysoka kompresja LZMA2 (.7z)"
                            com.example.explorer.utils.ArchiveFormat.TAR_GZ -> "Archiwum uniksowe GZIP (.tar.gz)"
                            com.example.explorer.utils.ArchiveFormat.ISO -> "Obraz płyty ISO-9660 + Joliet (.iso)"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = baseName.trim()
                    if (trimmed.isNotEmpty()) {
                        val cleanBase = trimmed
                            .removeSuffix(".zip")
                            .removeSuffix(".7z")
                            .removeSuffix(".tar.gz")
                            .removeSuffix(".iso")
                        val finalName = "$cleanBase${selectedFormat.extension}"
                        val passToUse = if (selectedFormat == com.example.explorer.utils.ArchiveFormat.ZIP) {
                            password.ifEmpty { null }
                        } else {
                            null
                        }
                        onConfirm(finalName, selectedFormat, passToUse)
                    }
                },
                enabled = baseName.trim().isNotEmpty()
            ) { Text("Utwórz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
        }
    )
}

@Composable
fun PdfViewerDialog(file: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isFullScreen by remember { mutableStateOf(false) }

    LaunchedEffect(file, currentPageIndex) {
        withContext(Dispatchers.IO) {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                totalPages = renderer.pageCount

                if (totalPages > 0) {
                    val safeIndex = currentPageIndex.coerceIn(0, totalPages - 1)
                    val page = renderer.openPage(safeIndex)
                    val bmp = Bitmap.createBitmap(
                        page.width * 2,
                        page.height * 2,
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = !isFullScreen)
    ) {
        Surface(
            shape = if (isFullScreen) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 560.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (totalPages > 0) {
                            Text(
                                text = "Strona ${currentPageIndex + 1} z $totalPages",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = LocalContentColor.current)
                    }
                    IconButton(onClick = { openInNewWindow(context, file); onDismiss() }) {
                        OpenNewWindowIcon(tint = LocalContentColor.current)
                    }
                }

                Spacer(Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.DarkGray),
                    contentAlignment = Alignment.Center
                ) {
                    if (errorMsg != null) {
                        Text(text = errorMsg!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                    } else if (pageBitmap != null) {
                        Image(
                            bitmap = pageBitmap!!.asImageBitmap(),
                            contentDescription = "Strona PDF",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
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
        }
    }
}
@Composable
fun ImageViewerDialog(
    file: File? = null,
    initialFile: File? = null,
    imageFiles: List<File> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val targetFile = initialFile ?: file ?: return

    var allImages by remember(targetFile.parent) {
        val initialValid = imageFiles.filter { it.exists() && it.isFile }
        mutableStateOf(
            if (initialValid.any { it.absolutePath == targetFile.absolutePath }) initialValid
            else listOf(targetFile)
        )
    }

    LaunchedEffect(targetFile.parent) {
        if (allImages.size <= 1) {
            val loadedList = withContext(Dispatchers.IO) {
                targetFile.parentFile?.listFiles()
                    ?.filter { it.isFile && isImageFile(it.name) }
                    ?.sortedBy { it.name.lowercase() }
                    ?: listOf(targetFile)
            }
            if (loadedList.isNotEmpty()) {
                allImages = loadedList
            }
        }
    }

    var currentPath by rememberSaveable(targetFile.absolutePath) {
        mutableStateOf(targetFile.absolutePath)
    }
    val currentIndex = remember(allImages, currentPath) {
        allImages.indexOfFirst { it.absolutePath == currentPath }.coerceAtLeast(0)
    }
    val currentFile = allImages.getOrElse(currentIndex) { File(currentPath) }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var scale by remember(currentPath) { mutableFloatStateOf(1f) }
    var offset by remember(currentPath) { mutableStateOf(Offset.Zero) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = newScale
        if (newScale > 1.01f) {
            offset += panChange
        } else {
            offset = Offset.Zero
        }
    }

    LaunchedEffect(currentFile.absolutePath) {
        val path = currentFile.absolutePath
        val newBmp = withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                var sample = 1
                while ((bounds.outWidth / sample) > 2560 || (bounds.outHeight / sample) > 2560) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = BitmapFactory.decodeFile(path, opts) ?: return@withContext null

                val exif = ExifInterface(path)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                val degrees = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                if (degrees != 0f) {
                    val matrix = Matrix().apply { postRotate(degrees) }
                    val rotated = Bitmap.createBitmap(
                        decoded, 0, 0, decoded.width, decoded.height, matrix, true
                    )
                    if (rotated != decoded) decoded.recycle()
                    rotated
                } else {
                    decoded
                }
            } catch (_: Throwable) {
                null
            }
        }
        val previous = currentBitmap
        currentBitmap = newBmp
        if (previous != null && previous != newBmp && !previous.isRecycled) {
            previous.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                if (currentBitmap != null && !currentBitmap!!.isRecycled) {
                    currentBitmap!!.recycle()
                }
            } catch (_: Throwable) {}
        }
    }
    Dialog(
        onDismissRequest = {
            if (scale > 1.05f) {
                scale = 1f
                offset = Offset.Zero
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentFile.name,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val infoLine = buildString {
                            if (allImages.size > 1) append("Zdjęcie ${currentIndex + 1} z ${allImages.size}")
                            if (scale > 1.05f) {
                                if (isNotEmpty()) append(" • ")
                                append("Zoom ${String.format(Locale.US, "%.1fx", scale)}")
                            }
                        }
                        if (infoLine.isNotEmpty()) {
                            Text(
                                text = infoLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray
                            )
                        }
                    }
                    if (scale > 1.05f) {
                        TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                            Text("1:1", color = Color.White)
                        }
                    }
                    IconButton(onClick = { openInNewWindow(context, currentFile); onDismiss() }) {
                        OpenNewWindowIcon(tint = Color.White)
                    }
                }

                var dragOffset by remember { mutableFloatStateOf(0f) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .clipToBounds()
                        .transformable(state = transformState)
                        .pointerInput(allImages.size, currentIndex) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (scale <= 1.05f) {
                                        if (dragOffset < -60f && currentIndex < allImages.lastIndex) {
                                            currentPath = allImages[currentIndex + 1].absolutePath
                                        } else if (dragOffset > 60f && currentIndex > 0) {
                                            currentPath = allImages[currentIndex - 1].absolutePath
                                        }
                                    }
                                    dragOffset = 0f
                                },
                                onDragCancel = { dragOffset = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (scale <= 1.05f) {
                                        change.consume()
                                        dragOffset += dragAmount
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = currentBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = currentFile.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (allImages.size > 1) {
                        Row {
                            TextButton(
                                enabled = currentIndex > 0,
                                onClick = { currentPath = allImages[currentIndex - 1].absolutePath }
                            ) {
                                Text("< Poprzednie", color = if (currentIndex > 0) Color.White else Color.Gray)
                            }
                            TextButton(
                                enabled = currentIndex < allImages.lastIndex,
                                onClick = { currentPath = allImages[currentIndex + 1].absolutePath }
                            ) {
                                Text("Następne >", color = if (currentIndex < allImages.lastIndex) Color.White else Color.Gray)
                            }
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Zamknij", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun TextEditorDialog(
    file: File,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    var isFullScreen by remember { mutableStateOf(false) }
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = !isFullScreen)
    ) {
        Surface(
            shape = if (isFullScreen) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 560.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = LocalContentColor.current)
                    }
                    IconButton(onClick = { openInNewWindow(context, file); onDismiss() }) {
                        OpenNewWindowIcon(tint = LocalContentColor.current)
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        try {
                            file.writeText(content)
                            Toast.makeText(context, "Zapisano", Toast.LENGTH_SHORT).show()
                            onSaved()
                            onDismiss()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Błąd zapisu: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Zapisz") }
                }
            }
        }
    }
}
@Composable
fun ExtractDestinationDialog(
    initialDir: File,
    onDismiss: () -> Unit,
    onConfirmExtract: (File) -> Unit
) {
    val context = LocalContext.current
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    var currentDir by remember { mutableStateOf(initialDir) }
    var subFolders by remember { mutableStateOf<List<File>>(emptyList()) }
    var showNewFolderInput by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentDir, refreshTrigger) {
        withContext(Dispatchers.IO) {
            val dirs = currentDir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
            subFolders = dirs
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Wybierz folder docelowy", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = currentDir.absolutePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showNewFolderInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            placeholder = { Text("Nazwa nowego folderu") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        TextButton(
                            enabled = newFolderName.trim().isNotEmpty(),
                            onClick = {
                                val target = File(currentDir, newFolderName.trim())
                                if (target.mkdirs() || target.exists()) {
                                    currentDir = target
                                    newFolderName = ""
                                    showNewFolderInput = false
                                    refreshTrigger++
                                } else {
                                    Toast.makeText(context, "Nie udało się utworzyć folderu", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) { Text("OK") }
                    }
                } else {
                    TextButton(
                        onClick = { showNewFolderInput = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ Utwórz nowy folder tutaj")
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 280.dp)
                ) {
                    if (currentDir.absolutePath != rootDir.absolutePath && currentDir.parentFile != null) {
                        item(key = ".._up") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        currentDir.parentFile?.let { currentDir = it }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FolderVectorIcon(modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(".. (Katalog nadrzędny)", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    items(subFolders.size) { index ->
                        val folder = subFolders[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { currentDir = folder }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FolderVectorIcon(modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = folder.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirmExtract(currentDir) }) {
                Text("Wypakuj tutaj")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
