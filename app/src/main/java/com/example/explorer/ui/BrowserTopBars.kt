package com.example.explorer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
fun CompactFolderBar(
    currentDir: File,
    rootDir: File,
    isGridView: Boolean,
    showHidden: Boolean,
    currentSortBy: String,
    onNavigateTo: (File) -> Unit,
    onStartSearch: () -> Unit,
    onToggleView: () -> Unit,
    onToggleHidden: () -> Unit,
    onSortSelected: (String) -> Unit,
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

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
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            pathSegments.forEachIndexed { index, dir ->
                val label = if (dir.absolutePath == rootDir.absolutePath) "Pamięć wewnętrzna" else dir.name
                val isLast = index == pathSegments.lastIndex

                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isLast) FontWeight.Medium else FontWeight.Normal,
                    color = if (isLast) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable { if (!isLast) onNavigateTo(dir) }
                        .padding(vertical = 4.dp)
                )

                if (!isLast) {
                    Text(
                        text = " › ",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        IconButton(onClick = onStartSearch) {
            Icon(Icons.Default.Search, contentDescription = "Szukaj")
        }
        IconButton(onClick = onToggleView) {
            ViewModeIcon(isGridView = isGridView, tint = LocalContentColor.current)
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Więcej")
            }

            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text("Nowy folder") },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                    onClick = { menuExpanded = false; onCreateFolder() }
                )
                DropdownMenuItem(
                    text = { Text("Nowy plik") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = { menuExpanded = false; onCreateFile() }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Sortuj według...") },
                    leadingIcon = { Icon(Icons.Default.Menu, contentDescription = null) },
                    onClick = { menuExpanded = false; sortMenuExpanded = true }
                )
                DropdownMenuItem(
                    text = { Text(if (showHidden) "Ukryj pliki ukryte" else "Pokaż pliki ukryte") },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                    onClick = { menuExpanded = false; onToggleHidden() }
                )
            }

            DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                val sortOptions = listOf(
                    "NAME_ASC" to "Nazwa (A → Z)",
                    "NAME_DESC" to "Nazwa (Z → A)",
                    "DATE_DESC" to "Data (od najnowszych)",
                    "DATE_ASC" to "Data (od najstarszych)",
                    "SIZE_DESC" to "Rozmiar (od największych)",
                    "SIZE_ASC" to "Rozmiar (od najmniejszych)",
                    "TYPE_ASC" to "Typ / Rozszerzenie (A → Z)",
                    "TYPE_DESC" to "Typ / Rozszerzenie (Z → A)"
                )
                sortOptions.forEach { (key, label) ->
                    val isActive = currentSortBy == key
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isActive) "• $label" else label,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSortSelected(key)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SearchCompactBar(
    query: String,
    isRecursive: Boolean,
    onQueryChange: (String) -> Unit,
    onToggleRecursive: () -> Unit,
    onCloseSearch: () -> Unit
) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCloseSearch) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Zamknij szukanie")
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(if (isRecursive) "Szukaj w podfolderach..." else "Szukaj tutaj...") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Wyczyść")
                        }
                    }
                }
            )
            Spacer(Modifier.width(6.dp))
            FilterChip(
                selected = isRecursive,
                onClick = onToggleRecursive,
                label = {
                    Text(
                        text = "Podfoldery",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isRecursive) FontWeight.Bold else FontWeight.Normal
                    )
                }
            )
        }
    }
}

@Composable
fun SelectionActionBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onCopySelected: () -> Unit,
    onCutSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCompressSelected: () -> Unit,
    onRenameSingle: () -> Unit,
    onPropertiesSingle: () -> Unit,
    onOpenNewWindowSingle: () -> Unit,
    onCreateShortcutSingle: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(tonalElevation = 6.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Default.Close, contentDescription = "Anuluj")
                }
                Text(
                    text = "$selectedCount",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSelectAll) {
                    Icon(Icons.Default.Done, contentDescription = "Zaznacz wszystko")
                }
                TextButton(
                    onClick = onCopySelected,
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("Kopiuj", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onCutSelected,
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("Wytnij", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onCompressSelected,
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("ZIP", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onDeleteSelected) {
                    Icon(Icons.Default.Delete, contentDescription = "Usuń", tint = MaterialTheme.colorScheme.error)
                }

                if (selectedCount == 1) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Więcej")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Otwórz w nowym oknie") },
                                leadingIcon = { OpenNewWindowIcon(tint = LocalContentColor.current) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenNewWindowSingle()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Dodaj skrót do ekranu głównego") },
                                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onCreateShortcutSingle()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Zmień nazwę") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onRenameSingle()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Właściwości") },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onPropertiesSingle()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
