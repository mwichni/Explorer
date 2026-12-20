package com.example.explorer.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DocumentTab(
    val file: File,
    val isPdf: Boolean
)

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
    val safeIndex = activeIndex.coerceIn(0, tabs.lastIndex)
    val currentTab = tabs[safeIndex]
    var isFullScreen by remember { mutableStateOf(false) }

    // Pamięć stanu dla każdej otwartej karty (żeby przełączanie nie resetowało tekstu ani strony PDF)
    val textBuffers = remember { mutableStateMapOf<String, String>() }
    val pdfPages = remember { mutableStateMapOf<String, Int>() }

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
                // Pasek narzędzi okna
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
                    IconButton(onClick = { isFullScreen = !isFullScreen }) {
                        FullScreenToggleIcon(isFullScreen = isFullScreen, tint = LocalContentColor.current)
                    }
                    IconButton(onClick = { openInNewWindow(context, currentTab.file) }) {
                        OpenNewWindowIcon(tint = LocalContentColor.current)
                    }
                }

                // Przewijany pasek zakładek (kart)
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
                                    if (currentTab.file.length() > 512 * 1024) "Plik jest zbyt duży (> 512 KB)"
                                    else currentTab.file.readText()
                                } catch (e: Exception) {
                                    "Błąd odczytu: ${e.message}"
                                }
                            }
                        }
                    }

                    val currentText = textBuffers[fileKey] ?: ""

                    OutlinedTextField(
                        value = currentText,
                        onValueChange = { textBuffers[fileKey] = it },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onMinimize) { Text("Wróć do plików") }
                        Button(onClick = {
                            try {
                                currentTab.file.writeText(currentText)
                                Toast.makeText(context, "Zapisano ${currentTab.file.name}", Toast.LENGTH_SHORT).show()
                                onSaved()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Błąd zapisu: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("Zapisz") }
                    }
                }
            }
        }
    }
}
