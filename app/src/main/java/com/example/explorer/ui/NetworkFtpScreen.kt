package com.example.explorer.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.explorer.network.FtpConnectionConfig
import com.example.explorer.network.FtpRemoteItem
import com.example.explorer.network.FtpRepository
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke


private const val FTP_PREFS_NAME = "ftp_servers_prefs"
private const val FTP_PREFS_KEY = "saved_servers_json"

fun loadSavedFtpServers(context: Context): List<FtpConnectionConfig> {
    val prefs = context.getSharedPreferences(FTP_PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(FTP_PREFS_KEY, null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        val list = mutableListOf<FtpConnectionConfig>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                FtpConnectionConfig(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    host = obj.optString("host"),
                    port = obj.optInt("port", 21),
                    username = obj.optString("username", "anonymous"),
                    password = obj.optString("password", ""),
                    useFtps = obj.optBoolean("useFtps", false)
                )
            )
        }
        list
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveFtpServers(context: Context, servers: List<FtpConnectionConfig>) {
    val array = JSONArray()
    for (s in servers) {
        val obj = JSONObject().apply {
            put("id", s.id)
            put("name", s.name)
            put("host", s.host)
            put("port", s.port)
            put("username", s.username)
            put("password", s.password)
            put("useFtps", s.useFtps)
        }
        array.put(obj)
    }
    context.getSharedPreferences(FTP_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(FTP_PREFS_KEY, array.toString())
        .apply()
}

@Composable
fun NetworkFtpScreen() {
    val context = LocalContext.current
    val ftpRepository = remember { FtpRepository() }
    var savedServers by remember { mutableStateOf(loadSavedFtpServers(context)) }
    var activeConnection by remember { mutableStateOf<FtpConnectionConfig?>(null) }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<FtpConnectionConfig?>(null) }

    if (activeConnection != null) {
        FtpRemoteBrowser(
            config = activeConnection!!,
            repository = ftpRepository,
            onDisconnect = { activeConnection = null }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Połączenia FTP / FTPS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = {
                        editingServer = null
                        showAddEditDialog = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dodaj serwer")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (savedServers.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak zapisanych serwerów FTP.\nKliknij „Dodaj serwer”, aby skonfigurować połączenie.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(savedServers, key = { it.id }) { server ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeConnection = server },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = server.name.ifBlank { server.host },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${if (server.useFtps) "ftps" else "ftp"}://${server.username}@${server.host}:${server.port}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingServer = server
                                        showAddEditDialog = true
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edytuj")
                                }
                                IconButton(
                                    onClick = {
                                        val updated = savedServers.filterNot { it.id == server.id }
                                        savedServers = updated
                                        saveFtpServers(context, updated)
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Usuń",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEditDialog) {
        FtpConnectionDialog(
            initial = editingServer,
            onDismiss = { showAddEditDialog = false },
            onSave = { config ->
                val updated = if (editingServer == null) {
                    savedServers + config
                } else {
                    savedServers.map { if (it.id == config.id) config else it }
                }
                savedServers = updated
                saveFtpServers(context, updated)
                showAddEditDialog = false
            }
        )
    }
}
@Composable
fun FtpConnectionDialog(
    initial: FtpConnectionConfig?,
    onDismiss: () -> Unit,
    onSave: (FtpConnectionConfig) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var portText by remember { mutableStateOf((initial?.port ?: 21).toString()) }
    var username by remember { mutableStateOf(initial?.username ?: "anonymous") }
    var password by remember { mutableStateOf(initial?.password ?: "") }
    var useFtps by remember { mutableStateOf(initial?.useFtps ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nowy serwer FTP" else "Edytuj serwer FTP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nazwa (np. Mój NAS / Hosting)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Adres serwera (Host / IP)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Port (domyślnie 21)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Użytkownik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Hasło") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(checked = useFtps, onCheckedChange = { useFtps = it })
                    Text("Użyj szyfrowania FTPS (TLS)")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = host.isNotBlank(),
                onClick = {
                    val port = portText.toIntOrNull() ?: 21
                    onSave(
                        FtpConnectionConfig(
                            id = initial?.id ?: System.currentTimeMillis().toString(),
                            name = name.trim().ifBlank { host.trim() },
                            host = host.trim(),
                            port = port,
                            username = username.trim(),
                            password = password,
                            useFtps = useFtps
                        )
                    )
                }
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FtpRemoteBrowser(
    config: FtpConnectionConfig,
    repository: FtpRepository,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pathStack = remember { mutableStateListOf<String>() }
    val currentRemotePath = pathStack.lastOrNull() ?: "/"

    var items by remember { mutableStateOf<List<FtpRemoteItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isTransferring by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var selectedItemForMenu by remember { mutableStateOf<FtpRemoteItem?>(null) }
    var itemToRename by remember { mutableStateOf<FtpRemoteItem?>(null) }
    var renameText by remember { mutableStateOf("") }

    val dateFormat = remember { SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()) }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isTransferring = true
                try {
                    val fileName = resolveUriFileName(context, uri)
                    repository.uploadUri(context, config, currentRemotePath, uri, fileName)
                    Toast.makeText(context, "Wysłano: $fileName", Toast.LENGTH_SHORT).show()
                    refreshTrigger++
                } catch (e: Exception) {
                    Toast.makeText(context, "Błąd wysyłania: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                } finally {
                    isTransferring = false
                }
            }
        }
    }

    BackHandler {
        if (pathStack.isNotEmpty()) {
            pathStack.removeLast()
        } else {
            onDisconnect()
        }
    }

    LaunchedEffect(currentRemotePath, refreshTrigger) {
        isLoading = true
        errorMessage = null
        try {
            items = repository.listFiles(config, currentRemotePath)
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Błąd połączenia z serwerem FTP"
        } finally {
            isLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (pathStack.isNotEmpty()) pathStack.removeLast()
                    else onDisconnect()
                }
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = config.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentRemotePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { uploadLauncher.launch("*/*") }) {
                Icon(Icons.Default.Add, contentDescription = "Wyślij plik")
            }
            IconButton(onClick = { newFolderName = ""; showNewFolderDialog = true }) {
                NewFolderVectorIcon(tint = MaterialTheme.colorScheme.onSurface)
            }

            IconButton(onClick = { refreshTrigger++ }) {
                Icon(Icons.Default.Refresh, contentDescription = "Odśwież")
            }
            IconButton(onClick = onDisconnect) {
                Icon(Icons.Default.Close, contentDescription = "Rozłącz")
            }
        }

        if (isTransferring) {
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
                errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { refreshTrigger++ }) {
                            Text("Spróbuj ponownie")
                        }
                    }
                }
                items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Ten katalog na serwerze jest pusty")
                    }
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(items) { item ->
                            val remoteItemPath = if (currentRemotePath == "/") "/${item.name}" else "$currentRemotePath/${item.name}"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (item.isDirectory) {
                                                pathStack.add(remoteItemPath)
                                            } else {
                                                scope.launch {
                                                    isTransferring = true
                                                    try {
                                                        val saved = repository.downloadFile(config, remoteItemPath, item.name)
                                                        Toast.makeText(
                                                            context,
                                                            "Pobrano do Download: ${saved.name}",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } catch (e: Exception) {
                                                        Toast.makeText(
                                                            context,
                                                            "Błąd pobierania: ${e.localizedMessage}",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } finally {
                                                        isTransferring = false
                                                    }
                                                }
                                            }
                                        },
                                        onLongClick = { selectedItemForMenu = item }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.isDirectory) {
                                    FolderVectorIcon(modifier = Modifier.size(36.dp))
                                } else {
                                    FileVectorIcon(fileName = item.name, modifier = Modifier.size(36.dp))
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (item.isDirectory) "Folder" else formatFileSize(item.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (item.timestamp > 0L) {
                                            Text(
                                                text = dateFormat.format(Date(item.timestamp)),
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
            }
        }
    }
    selectedItemForMenu?.let { item ->
        val remoteItemPath = if (currentRemotePath == "/") "/${item.name}" else "$currentRemotePath/${item.name}"
        AlertDialog(
            onDismissRequest = { selectedItemForMenu = null },
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    if (!item.isDirectory) {
                        MenuOptionItem(text = "Pobierz do Download") {
                            selectedItemForMenu = null
                            scope.launch {
                                isTransferring = true
                                try {
                                    val saved = repository.downloadFile(config, remoteItemPath, item.name)
                                    Toast.makeText(context, "Pobrano: ${saved.name}", Toast.LENGTH_LONG).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Błąd: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isTransferring = false
                                }
                            }
                        }
                    }
                    MenuOptionItem(text = "Zmień nazwę") {
                        renameText = item.name
                        itemToRename = item
                        selectedItemForMenu = null
                    }
                    MenuOptionItem(text = "Usuń", isDestructive = true) {
                        selectedItemForMenu = null
                        scope.launch {
                            isTransferring = true
                            try {
                                repository.deleteItem(config, remoteItemPath, item.isDirectory)
                                refreshTrigger++
                            } catch (e: Exception) {
                                Toast.makeText(context, "Błąd usuwania: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            } finally {
                                isTransferring = false
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedItemForMenu = null }) { Text("Anuluj") }
            }
        )
    }
    itemToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToRename = null },
            title = { Text("Zmień nazwę") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        val oldPath = if (currentRemotePath == "/") "/${target.name}" else "$currentRemotePath/${target.name}"
                        val newPath = if (currentRemotePath == "/") "/${renameText.trim()}" else "$currentRemotePath/${renameText.trim()}"
                        itemToRename = null
                        scope.launch {
                            isTransferring = true
                            try {
                                repository.renameItem(config, oldPath, newPath)
                                refreshTrigger++
                            } catch (e: Exception) {
                                Toast.makeText(context, "Błąd: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            } finally {
                                isTransferring = false
                            }
                        }
                    }
                ) { Text("Zapisz") }
            },
            dismissButton = {
                TextButton(onClick = { itemToRename = null }) { Text("Anuluj") }
            }
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Nowy folder na serwerze") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("Nazwa folderu") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = newFolderName.isNotBlank(),
                    onClick = {
                        val name = newFolderName.trim()
                        showNewFolderDialog = false
                        scope.launch {
                            isTransferring = true
                            try {
                                repository.createFolder(config, currentRemotePath, name)
                                refreshTrigger++
                            } catch (e: Exception) {
                                Toast.makeText(context, "Błąd: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                            } finally {
                                isTransferring = false
                            }
                        }
                    }
                ) { Text("Utwórz") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Anuluj") }
            }
        )
    }
}

private fun resolveUriFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex != -1 && cursor.moveToFirst()) {
            val name = cursor.getString(nameIndex)
            if (!name.isNullOrBlank()) return name
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "plik_${System.currentTimeMillis()}"
}

@Composable
fun NewFolderVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 3.5f

        // Obrys folderu
        drawRect(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.25f),
            size = Size(w * 0.8f, h * 0.6f),
            style = Stroke(width = stroke)
        )
        // Zakładka (uszko) u góry folderu
        drawRect(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.15f),
            size = Size(w * 0.35f, h * 0.12f),
            style = Stroke(width = stroke)
        )
        // Znak "+" wewnątrz folderu
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.42f),
            end = Offset(w * 0.5f, h * 0.68f),
            strokeWidth = stroke
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.37f, h * 0.55f),
            end = Offset(w * 0.63f, h * 0.55f),
            strokeWidth = stroke
        )
    }
}