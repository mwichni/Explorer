package com.example.explorer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandardBrowserTopBar(
    currentDirName: String,
    canNavigateUp: Boolean,
    isGridView: Boolean,
    showHidden: Boolean,
    onNavigateUp: () -> Unit,
    onToggleView: () -> Unit,
    onStartSearch: () -> Unit,
    onOpenNetwork: () -> Unit,
    onToggleHidden: () -> Unit,
    onSortSelected: (String) -> Unit,
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Text(
                text = currentDirName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            if (canNavigateUp) {
                IconButton(onClick = onNavigateUp) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                }
            }
        },
        actions = {
            IconButton(onClick = onStartSearch) {
                Icon(Icons.Default.Search, contentDescription = "Szukaj")
            }
            IconButton(onClick = onToggleView) {
                Icon(
                    imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                    contentDescription = "Zmień widok"
                )
            }
            IconButton(onClick = onOpenNetwork) {
                Icon(Icons.Default.WifiTethering, contentDescription = "Sieć i FTP")
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Więcej opcji")
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Nowy folder") },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onCreateFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Nowy plik") },
                        leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onCreateFile()
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Sortuj według...") },
                        leadingIcon = { Icon(Icons.Default.Sort, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            sortMenuExpanded = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (showHidden) "Ukryj pliki ukryte" else "Pokaż pliki ukryte") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (showHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleHidden()
                        }
                    )
                }

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Nazwa (A-Z)") },
                        onClick = {
                            sortMenuExpanded = false
                            onSortSelected("NAME_ASC")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Nazwa (Z-A)") },
                        onClick = {
                            sortMenuExpanded = false
                            onSortSelected("NAME_DESC")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rozmiar (największe)") },
                        onClick = {
                            sortMenuExpanded = false
                            onSortSelected("SIZE_DESC")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Data (najnowsze)") },
                        onClick = {
                            sortMenuExpanded = false
                            onSortSelected("DATE_DESC")
                        }
                    )
                }
            }
        }
    )
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit
) {
    TopAppBar(
        title = {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Szukaj w bieżącym folderze...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        navigationIcon = {
            IconButton(onClick = onCloseSearch) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zamknij szukanie")
            }
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = "Wyczyść")
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onCopySelected: () -> Unit,
    onCutSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCompressSelected: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        title = {
            Text(
                text = "Zaznaczono: $selectedCount",
                fontWeight = FontWeight.Bold
            )
        },
        navigationIcon = {
            IconButton(onClick = onClearSelection) {
                Icon(Icons.Default.Close, contentDescription = "Anuluj zaznaczenie")
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Default.SelectAll, contentDescription = "Zaznacz wszystko")
            }
            IconButton(onClick = onCopySelected) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Kopiuj")
            }
            IconButton(onClick = onCutSelected) {
                Icon(Icons.Default.ContentCut, contentDescription = "Wytnij")
            }
            IconButton(onClick = onCompressSelected) {
                Icon(Icons.Default.FolderZip, contentDescription = "Kompresuj ZIP")
            }
            IconButton(onClick = onDeleteSelected) {
                Icon(Icons.Default.Delete, contentDescription = "Usuń", tint = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
fun BreadcrumbBar(
    currentDir: File,
    rootDir: File,
    onNavigateTo: (File) -> Unit
) {
    val scrollState = rememberScrollState()
    val pathSegments = remember(currentDir, rootDir) {
        val list = mutableListOf<File>()
        var temp: File? = currentDir
        while (temp != null && temp.absolutePath.startsWith(rootDir.absolutePath)) {
            list.add(0, temp)
            if (temp.absolutePath == rootDir.absolutePath) break
            temp = temp.parentFile
        }
        if (list.isEmpty()) list.add(currentDir)
        list
    }

    LaunchedEffect(pathSegments) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        pathSegments.forEachIndexed { index, dir ->
            val label = if (dir.absolutePath == rootDir.absolutePath) "Pamięć wewnętrzna" else dir.name
            val isLast = index == pathSegments.lastIndex

            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable { if (!isLast) onNavigateTo(dir) }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )

            if (!isLast) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
