package com.example.explorer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.explorer.network.LocalHttpServer
import com.example.explorer.repository.FileRepository
import com.example.explorer.ui.MainBrowserScreen
import com.example.explorer.ui.VideoPlayerScreen
import com.example.explorer.ui.theme.ExplorerTheme
import java.util.Locale
import com.example.explorer.ui.NetworkFtpScreen
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import com.example.explorer.ui.VideoPlayerScreen


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = FileRepository()
        val rootPath = Environment.getExternalStorageDirectory().absolutePath

        setContent {
            ExplorerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    PermissionWrapper(
                        rootPath = rootPath,
                        repository = repository
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionWrapper(
    rootPath: String,
    repository: FileRepository
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    var hasPermission by remember { mutableStateOf(checkStoragePermission()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = checkStoragePermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions.values.all { it }
    }

    if (hasPermission) {
        AppNavigation(rootPath = rootPath, repository = repository)
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Wymagany dostęp do plików",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Aby przeglądać, kopiować i udostępniać pliki, przyznaj aplikacji pełny dostęp do pamięci urządzenia.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        try {
                            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                            context.startActivity(intent)
                        }
                    } else {
                        legacyPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                            )
                        )
                    }
                }
            ) {
                Text("Przyznaj uprawnienia")
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation(
    rootPath: String,
    repository: FileRepository
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var activeVideoUriString by rememberSaveable { mutableStateOf<String?>(null) }

    val historyList = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf(*it.toTypedArray()) }
        )
    ) { mutableStateListOf(rootPath) }
    var historyIndex by rememberSaveable { mutableStateOf(0) }

    val currentBrowserPath = historyList.getOrElse(historyIndex) { rootPath }
    val canGoBack = selectedTab == 0 && historyIndex > 0
    val canGoForward = selectedTab == 0 && historyIndex < historyList.lastIndex

    fun navigateToPath(newPath: String) {
        if (newPath == currentBrowserPath) return
        while (historyList.size > historyIndex + 1) {
            historyList.removeLast()
        }
        historyList.add(newPath)
        historyIndex = historyList.lastIndex
    }

    val storageInfo = remember(selectedTab) { repository.getStorageInfo() }
    val (totalBytes, freeBytes) = storageInfo
    val usedBytes = totalBytes - freeBytes
    val storageProgress = if (totalBytes > 0L) usedBytes.toFloat() / totalBytes.toFloat() else 0f

    if (activeVideoUriString != null) {
        VideoPlayerScreen(
            fileUri = Uri.parse(activeVideoUriString!!),
            onDismiss = { activeVideoUriString = null }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "Explorer")
                                if (selectedTab == 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { if (canGoBack) historyIndex-- },
                                        enabled = canGoBack,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                                                                Icon(
                                            imageVector = Icons.Default.KeyboardArrowLeft,
                                            contentDescription = "Cofnij"
                                        )

                                    }
                                    IconButton(
                                        onClick = { if (canGoForward) historyIndex++ },
                                        enabled = canGoForward,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                                            contentDescription = "Dalej"
                                        )

                                    }
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${formatCompactSize(usedBytes)} / ${formatCompactSize(totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { storageProgress },
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Lokalne") },
                        label = { Text("Lokalne") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Share, contentDescription = "Sieć") },
                        label = { Text("Sieć") }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (selectedTab == 0) {
                    MainBrowserScreen(
                        rootPath = rootPath,
                        currentPath = currentBrowserPath,
                        canGoBack = canGoBack,
                        onNavigateTo = { targetPath -> navigateToPath(targetPath) },
                        onGoBack = { if (canGoBack) historyIndex-- },
                        repository = repository,
                        onVideoClick = { uri -> activeVideoUriString = uri.toString() }
                    )
                } else {
                    NetworkScreen(rootPath = rootPath)
                }
            }
        }
    }
}

@Composable
fun NetworkScreen(rootPath: String) {
    val context = LocalContext.current
    var networkTab by rememberSaveable { mutableStateOf(0) }
    var isServerRunning by rememberSaveable { mutableStateOf(false) }
    val server = remember { LocalHttpServer() }

    val ipAddress = remember {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            Formatter.formatIpAddress(wifiManager.connectionInfo.ipAddress)
        } catch (e: Exception) {
            "127.0.0.1"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            server.stop()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = networkTab) {
            Tab(
                selected = networkTab == 0,
                onClick = { networkTab = 0 },
                text = { Text("Klient FTP") }
            )
            Tab(
                selected = networkTab == 1,
                onClick = { networkTab = 1 },
                text = { Text("Serwer Wi-Fi") }
            )
        }

        if (networkTab == 0) {
            NetworkFtpScreen()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Udostępnianie plików przez Wi-Fi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isServerRunning) "Serwer działa. Wpisz w przeglądarce:" else "Uruchom serwer, aby przeglądać pliki na komputerze.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (isServerRunning) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "http://$ipAddress:8080",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                if (isServerRunning) {
                                    server.stop()
                                    isServerRunning = false
                                } else {
                                    server.start()
                                    isServerRunning = true
                                }
                            }
                        ) {
                            Text(if (isServerRunning) "Zatrzymaj serwer" else "Uruchom serwer")
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactSize(bytes: Long): String {
    if (bytes <= 0L) return "0 GB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f GB", gb)
}
