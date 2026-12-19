package com.example.explorer.ui

import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.explorer.data.FileItem
import com.example.explorer.network.FtpRepository
import com.example.explorer.network.LocalHttpServer
import kotlinx.coroutines.launch
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkFtpScreen(
    onBack: () -> Unit,
    currentLocalDir: File = Environment.getExternalStorageDirectory()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Serwer HTTP, 1 = Klient FTP

    // Stan serwera HTTP
    var httpServer by remember { mutableStateOf<LocalHttpServer?>(null) }
    var isServerRunning by remember { mutableStateOf(false) }
    var serverPort by remember { mutableStateOf("8080") }
    var serverError by remember { mutableStateOf<String?>(null) }

    // Stan klienta FTP
    val ftpRepository = remember { FtpRepository() }
    var ftpHost by remember { mutableStateOf("") }
    var ftpPort by remember { mutableStateOf("21") }
    var ftpUser by remember { mutableStateOf("anonymous") }
    var ftpPass by remember { mutableStateOf("") }
    var isFtpConnected by remember { mutableStateOf(false) }
    var isFtpLoading by remember { mutableStateOf(false) }
    var currentFtpPath by remember { mutableStateOf("/") }
    var ftpFiles by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var ftpError by remember { mutableStateOf<String?>(null) }

    // Sprzątanie zasobów przy opuszczeniu ekranu
    DisposableEffect(Unit) {
        onDispose {
            try {
                httpServer?.stop()
            } catch (_: Exception) {
            }
            ftpRepository.abortCurrentTransfer()
        }
    }

    fun loadFtpDirectory(path: String) {
        val portInt = ftpPort.toIntOrNull() ?: 21
        isFtpLoading = true
        ftpError = null
        scope.launch {
            ftpRepository.listFiles(
                host = ftpHost.trim(),
                port = portInt,
                user = ftpUser.trim(),
                pass = ftpPass,
                remotePath = path
            ).onSuccess { items ->
                ftpFiles = items
                currentFtpPath = path
                isFtpConnected = true
                isFtpLoading = false
            }.onFailure { err ->
                ftpError = err.message ?: "Błąd połączenia FTP"
                isFtpLoading = false
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sieć i udostępnianie") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Serwer HTTP (Wi-Fi)") },
                    icon = { Icon(Icons.Default.WifiTethering, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Klient FTP") },
                    icon = { Icon(Icons.Default.CloudQueue, contentDescription = null) }
                )
            }

            if (selectedTab == 0) {
                // --- ZAKŁADKA 1: LOKALNY SERWER HTTP ---
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Udostępnianie plików w przeglądarce",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Udostępniany katalog: ${currentLocalDir.absolutePath}",
                                style = MaterialTheme.typography.bodySmall
                            )

                            OutlinedTextField(
                                value = serverPort,
                                onValueChange = { if (it.length <= 5) serverPort = it.filter { c -> c.isDigit() } },
                                label = { Text("Port serwera") },
                                enabled = !isServerRunning,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    if (isServerRunning) {
                                        try {
                                            httpServer?.stop()
                                        } catch (_: Exception) {
                                        }
                                        httpServer = null
                                        isServerRunning = false
                                        serverError = null
                                    } else {
                                        val port = serverPort.toIntOrNull() ?: 8080
                                        try {
                                            val server = LocalHttpServer(port = port, rootDir = currentLocalDir)
                                            server.start()
                                            httpServer = server
                                            isServerRunning = true
                                            serverError = null
                                        } catch (e: Exception) {
                                            serverError = "Błąd startu serwera (port $port zajęty): ${e.message}"
                                            isServerRunning = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isServerRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = if (isServerRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(if (isServerRunning) "Zatrzymaj serwer" else "Uruchom serwer")
                            }
                        }
                    }

                    if (isServerRunning) {
                        val localIp = remember { getLocalIpAddress() }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Serwer aktywny! Otwórz ten adres w przeglądarce:",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "http://$localIp:$serverPort",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    serverError?.let { errorMsg ->
                        Text(
                            text = errorMsg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                // --- ZAKŁADKA 2: KLIENT FTP ---
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    if (!isFtpConnected) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = ftpHost,
                                onValueChange = { ftpHost = it },
                                label = { Text("Adres hosta (np. 192.168.1.10)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = ftpPort,
                                    onValueChange = { ftpPort = it.filter { c -> c.isDigit() } },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(0.3f)
                                )
                                OutlinedTextField(
                                    value = ftpUser,
                                    onValueChange = { ftpUser = it },
                                    label = { Text("Użytkownik") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.7f)
                                )
                            }
                            OutlinedTextField(
                                value = ftpPass,
                                onValueChange = { ftpPass = it },
                                label = { Text("Hasło") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    if (ftpHost.isBlank()) {
                                        ftpError = "Podaj adres hosta FTP"
                                    } else {
                                        loadFtpDirectory("/")
                                    }
                                },
                                enabled = !isFtpLoading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isFtpLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Połącz z serwerem FTP")
                            }

                            ftpError?.let {
                                Text(
                                    text = it,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        // Widok połączonego serwera FTP
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ścieżka: $currentFtpPath",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                ftpRepository.abortCurrentTransfer()
                                isFtpConnected = false
                                ftpFiles = emptyList()
                            }) {
                                Text("Rozłącz", color = MaterialTheme.colorScheme.error)
                            }
                        }

                        if (isFtpLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        ftpError?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            if (currentFtpPath != "/") {
                                item {
                                    ListItem(
                                        headlineContent = { Text(".. (Katalog nadrzędny)") },
                                        leadingContent = { Icon(Icons.Default.Folder, contentDescription = null) },
                                        modifier = Modifier.clickable {
                                            val parent = currentFtpPath.trimEnd('/').substringBeforeLast('/', "/")
                                                .let { if (it.isEmpty()) "/" else it }
                                            loadFtpDirectory(parent)
                                        }
                                    )
                                }
                            }

                            items(ftpFiles) { item ->
                                ListItem(
                                    headlineContent = { Text(item.name) },
                                    supportingContent = {
                                        if (!item.isDirectory) {
                                            Text("${item.size / 1024} KB")
                                        }
                                    },
                                    leadingContent = {
                                        Icon(
                                            imageVector = if (item.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                            contentDescription = null
                                        )
                                    },
                                    trailingContent = {
                                        if (!item.isDirectory) {
                                            IconButton(onClick = {
                                                val destFile = File(currentLocalDir, item.name)
                                                isFtpLoading = true
                                                scope.launch {
                                                    ftpRepository.downloadFile(
                                                        host = ftpHost.trim(),
                                                        port = ftpPort.toIntOrNull() ?: 21,
                                                        user = ftpUser.trim(),
                                                        pass = ftpPass,
                                                        remoteFilePath = item.path,
                                                        localDestination = destFile
                                                    ).onSuccess {
                                                        isFtpLoading = false
                                                        Toast.makeText(
                                                            context,
                                                            "Pobrano do: ${destFile.name}",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }.onFailure { err ->
                                                        isFtpLoading = false
                                                        ftpError = "Błąd pobierania: ${err.message}"
                                                    }
                                                }
                                            }) {
                                                Icon(Icons.Default.Download, contentDescription = "Pobierz")
                                            }
                                        }
                                    },
                                    modifier = Modifier.clickable {
                                        if (item.isDirectory) {
                                            loadFtpDirectory(item.path)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun getLocalIpAddress(): String {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            val addresses = intf.inetAddresses
            for (addr in addresses) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    return addr.hostAddress ?: "127.0.0.1"
                }
            }
        }
    } catch (_: Exception) {
    }
    return "127.0.0.1"
}
