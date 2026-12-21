package com.example.explorer.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class DocumentTab(
    val file: File,
    val isPdf: Boolean
)

@Composable
fun CodeEditorWithLineNumbers(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    verticalScroll: ScrollState = rememberScrollState(),
    highlightQuery: String = "",
    activeMatchIndex: Int = 0
) {
    val horizontalScroll = rememberScrollState()
    val lineCount = remember(text) { text.count { it == '\n' } + 1 }
    val lineNumbersText = remember(lineCount) {
        (1..lineCount).joinToString("\n")
    }
    val codeTextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = MaterialTheme.colorScheme.onSurface
    )

        val highlightedAnnotated = remember(text, highlightQuery, activeMatchIndex) {
        val q = highlightQuery.trim()
        if (q.isEmpty()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                var pos = 0
                var matchIdx = 0
                val maxIndex = text.length - 1
                while (pos in 0..maxIndex) {
                    val found = text.indexOf(q, pos, ignoreCase = true)
                    if (found == -1) {
                        append(text.substring(pos))
                        break
                    }
                    if (found != pos) {
                        append(text.substring(pos, found))
                    }
                    val isCurrent = (matchIdx == activeMatchIndex)
                    pushStyle(
                        SpanStyle(
                            background = if (isCurrent) Color(0xFFFF6D00) else Color(0xFFFFD600),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    append(text.substring(found, found + q.length))
                    pop()
                    matchIdx++
                    pos = found + q.length
                }
            }
        }
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(verticalScroll)
        ) {
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(
                    text = lineNumbersText,
                    style = codeTextStyle.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End
                    )
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Box(
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScroll)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                val q = highlightQuery.trim()
                if (q.isNotEmpty()) {
                    val lines = remember(text) { text.split('\n') }
                    Column {
                        var globalMatchCounter = 0
                        lines.forEach { line ->
                            val lineAnnotated = buildAnnotatedString {
                                var pos = 0
                                while (pos <= line.length) {
                                    val found = line.indexOf(q, pos, ignoreCase = true)
                                    if (found == -1) {
                                        append(line.substring(pos))
                                        break
                                    }
                                    if (found > pos) {
                                        append(line.substring(pos, found))
                                    }
                                    val isCurrent = (globalMatchCounter == activeMatchIndex)
                                    pushStyle(
                                        SpanStyle(
                                            background = if (isCurrent) Color(0xFFFF6D00) else Color(0xFFFFD600),
                                            color = Color.Black,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    append(line.substring(found, found + q.length))
                                    pop()
                                    globalMatchCounter++
                                    pos = found + q.length
                                }
                            }
                            Text(
                                text = lineAnnotated,
                                style = codeTextStyle,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = codeTextStyle,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

        }
    }
}

@Composable
fun DocumentTabsDialog(
    tabs: List<DocumentTab>,
    activeIndex: Int,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onMinimize: () -> Unit,
    onSaved: () -> Unit = {}
) {
    if (tabs.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val safeIndex = activeIndex.coerceIn(0, tabs.lastIndex)
    val currentTab = tabs[safeIndex]
    var isFullScreen by remember { mutableStateOf(false) }

    val textBuffers = remember { mutableStateMapOf<String, String>() }
    val pdfPages = remember { mutableStateMapOf<String, Int>() }

    var isSearchingInText by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var currentMatchIdx by remember { mutableIntStateOf(0) }
    var showSaveAsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentTab.isPdf) {
        if (currentTab.isPdf) isSearchingInText = false
    }

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(usePlatformDefaultWidth = !isFullScreen)
    ) {
        Surface(
            shape = if (isFullScreen) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = if (isFullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = 380.dp, max = 600.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Otwarte karty (${tabs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                    if (!currentTab.isPdf) {
                        IconButton(onClick = {
                            isSearchingInText = !isSearchingInText
                            if (!isSearchingInText) searchQuery = ""
                        }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Szukaj w tekście",
                                tint = if (isSearchingInText) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                    }
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = LocalContentColor.current)
                    }
                    IconButton(onClick = { openInNewWindow(context, currentTab.file) }) {
                        OpenNewWindowIcon(tint = LocalContentColor.current)
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = safeIndex,
                    edgePadding = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = index == safeIndex,
                            onClick = { onSelectTab(index) },
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = tab.file.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 140.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Zamknij kartę",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onCloseTab(index) }
                                    )
                                }
                            }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                val fileKey = currentTab.file.absolutePath
                if (currentTab.isPdf) {
                    val pageIdx = pdfPages[fileKey] ?: 0
                    var totalPages by remember(fileKey) { mutableIntStateOf(0) }
                    var pageBitmap by remember(fileKey, pageIdx) { mutableStateOf<Bitmap?>(null) }
                    var errorMsg by remember(fileKey) { mutableStateOf<String?>(null) }

                    LaunchedEffect(fileKey, pageIdx) {
                        withContext(Dispatchers.IO) {
                            var pfd: ParcelFileDescriptor? = null
                            var renderer: PdfRenderer? = null
                            try {
                                pfd = ParcelFileDescriptor.open(currentTab.file, ParcelFileDescriptor.MODE_READ_ONLY)
                                renderer = PdfRenderer(pfd)
                                totalPages = renderer.pageCount
                                if (totalPages > 0) {
                                    val clamped = pageIdx.coerceIn(0, totalPages - 1)
                                    val page = renderer.openPage(clamped)
                                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    page.close()
                                    pageBitmap = bmp
                                }
                            } catch (e: Exception) {
                                errorMsg = "Błąd PDF: ${e.localizedMessage}"
                            } finally {
                                try { renderer?.close() } catch (_: Exception) {}
                                try { pfd?.close() } catch (_: Exception) {}
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().background(Color.DarkGray),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            errorMsg != null -> Text(errorMsg!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                            pageBitmap != null -> Image(bitmap = pageBitmap!!.asImageBitmap(), contentDescription = "PDF", modifier = Modifier.fillMaxSize())
                            else -> CircularProgressIndicator()
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(enabled = pageIdx > 0, onClick = { pdfPages[fileKey] = pageIdx - 1 }) { Text("< Poprz.") }
                            Text(if (totalPages > 0) "${pageIdx + 1}/$totalPages" else "", style = MaterialTheme.typography.labelMedium)
                            TextButton(enabled = pageIdx < totalPages - 1, onClick = { pdfPages[fileKey] = pageIdx + 1 }) { Text("Nast. >") }
                        }
                        TextButton(onClick = onMinimize) { Text("Wróć do plików") }
                    }
                } else {
                    LaunchedEffect(fileKey) {
                        if (fileKey !in textBuffers) {
                            textBuffers[fileKey] = withContext(Dispatchers.IO) {
                                try {
                                    if (currentTab.file.length() > 1024 * 1024) "Plik jest zbyt duży (> 1 MB)"
                                    else currentTab.file.readText()
                                } catch (e: Exception) {
                                    "Błąd odczytu: ${e.message}"
                                }
                            }
                        }
                    }

                    val currentText = textBuffers[fileKey] ?: ""
                    val totalLines = remember(currentText) { currentText.count { it == '\n' } + 1 }
                    val editorVerticalScroll = rememberScrollState()

                    val matchIndices = remember(currentText, searchQuery) {
                        if (searchQuery.isBlank()) emptyList()
                        else {
                            val list = mutableListOf<Int>()
                            var idx = currentText.indexOf(searchQuery, 0, ignoreCase = true)
                            while (idx != -1) {
                                list.add(idx)
                                idx = currentText.indexOf(searchQuery, idx + 1, ignoreCase = true)
                            }
                            list
                        }
                    }

                    LaunchedEffect(matchIndices) {
                        currentMatchIdx = 0
                    }

                    fun scrollToMatch(matchOrderIndex: Int) {
                        if (matchIndices.isEmpty()) return
                        val safeOrder = matchOrderIndex.coerceIn(0, matchIndices.lastIndex)
                        currentMatchIdx = safeOrder
                        val charPos = matchIndices[safeOrder]
                        val lineNum = currentText.substring(0, charPos).count { it == '\n' }
                        val lineHeightPx = with(density) { 19.sp.toPx() }
                        val targetScroll = (lineNum * lineHeightPx - 80f).toInt().coerceAtLeast(0)
                        scope.launch {
                            editorVerticalScroll.animateScrollTo(targetScroll)
                        }
                    }

                    if (isSearchingInText) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        if (it.isNotBlank()) scrollToMatch(0)
                                    },
                                    placeholder = { Text("Szukaj frazy...", style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (matchIndices.isEmpty()) "0/0" else "${currentMatchIdx + 1}/${matchIndices.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    enabled = matchIndices.isNotEmpty(),
                                    onClick = {
                                        val prev = if (currentMatchIdx - 1 < 0) matchIndices.lastIndex else currentMatchIdx - 1
                                        scrollToMatch(prev)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Poprzednie")
                                }
                                IconButton(
                                    enabled = matchIndices.isNotEmpty(),
                                    onClick = {
                                        val next = if (currentMatchIdx + 1 > matchIndices.lastIndex) 0 else currentMatchIdx + 1
                                        scrollToMatch(next)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Następne")
                                }
                            }
                        }
                    }

                    CodeEditorWithLineNumbers(
                        text = currentText,
                        onTextChange = { textBuffers[fileKey] = it },
                        verticalScroll = editorVerticalScroll,
                        highlightQuery = if (isSearchingInText) searchQuery else "",
                        activeMatchIndex = currentMatchIdx,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Linie: $totalLines",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onMinimize,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Wróć do plików", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { showSaveAsDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Zapisz jako", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = {
                                    try {
                                        currentTab.file.writeText(currentText)
                                        Toast.makeText(context, "Zapisano ${currentTab.file.name}", Toast.LENGTH_SHORT).show()
                                        onSaved()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Błąd zapisu: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Zapisz", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (showSaveAsDialog) {
                        var newFileName by remember { mutableStateOf("kopia_${currentTab.file.name}") }
                        AlertDialog(
                            onDismissRequest = { showSaveAsDialog = false },
                            title = { Text("Zapisz plik jako") },
                            text = {
                                Column {
                                    Text(
                                        text = "Katalog: ${currentTab.file.parentFile?.name ?: "bieżący"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = newFileName,
                                        onValueChange = { newFileName = it },
                                        label = { Text("Nowa nazwa pliku") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = newFileName.trim().isNotEmpty(),
                                    onClick = {
                                        try {
                                            val destFile = File(currentTab.file.parentFile, newFileName.trim())
                                            destFile.writeText(currentText)
                                            showSaveAsDialog = false
                                            Toast.makeText(context, "Zapisano jako ${destFile.name}", Toast.LENGTH_SHORT).show()
                                            onSaved()
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Błąd zapisu: ${e.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) { Text("Zapisz") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showSaveAsDialog = false }) { Text("Anuluj") }
                            }
                        )
                    }
                }
            }
        }
    }
}
