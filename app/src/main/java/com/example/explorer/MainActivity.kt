package com.example.explorer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.explorer.repository.FileRepository
import com.example.explorer.ui.MainBrowserScreen
import com.example.explorer.ui.VideoPlayerScreen
import com.example.explorer.network.LocalHttpServer
import com.example.explorer.network.getWifiIpAddress

class MainActivity : ComponentActivity() {
    private val repository = FileRepository()
    // Inicjalizacja serwera HTTP w cyklu życia aktywności
    private val httpServer = LocalHttpServer()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // 1. Pobieramy aktualny stan motywu z systemu Android (działa dynamicznie w czasie rzeczywistym)
            val isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme()
        
            // 2. Dobieramy odpowiednią paletę Material 3
            val colorScheme = if (isDarkTheme) {
                androidx.compose.material3.darkColorScheme()
            } else {
                androidx.compose.material3.lightColorScheme()
            }
            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(repository, httpServer)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        httpServer.stop() // Bezpieczne zatrzymanie serwera przy zamykaniu apki
    }
}

@Composable
fun AppNavigation(repository: FileRepository, httpServer: LocalHttpServer) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    
    var hasFullAccess by remember { 
        mutableStateOf(Environment.isExternalStorageManager()) 
    }
    var activeVideoUri by remember { mutableStateOf<Uri?>(null) }
    
    // Stan wybranej zakładki w menu dolnym (0 = Lokalne, 1 = Sieć)
    var selectedTab by remember { mutableStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasFullAccess = Environment.isExternalStorageManager()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (activeVideoUri != null) {
        VideoPlayerScreen(
            fileUri = activeVideoUri!!,
            onDismiss = { activeVideoUri = null }
        )
    } else if (hasFullAccess) {
        // Główny kontener aplikacji z dolnym menu
        Scaffold(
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
        ) { paddingValues ->
            Box(modifier = Modifier.padding(paddingValues)) {
                if (selectedTab == 0) {
                    MainBrowserScreen(
                        rootPath = repository.getRootPath(),
                        repository = repository,
                        onVideoClick = { videoUri -> activeVideoUri = videoUri }
                    )
                } else {
                    NetworkScreen(httpServer = httpServer)
                }
            }
        }
    } else {
        // Ekran prośby o uprawnienia (Pozostaje bez zmian)
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Wymagany pełny dostęp",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                Text(
                    text = "Aby zarządzać całą pamięcią urządzenia, zezwól na dostęp w ustawieniach systemu.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 32.dp).padding(bottom = 24.dp)
                )
                Button(onClick = {
                    try {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        context.startActivity(intent)
                    }
                }) {
                    Text("Przejdź do Ustawień")
                }
            }
        }
    }
}

@Composable
fun NetworkScreen(httpServer: LocalHttpServer) {
    val context = LocalContext.current
    var isServerRunning by remember { mutableStateOf(false) }
    val ipAddress = remember(isServerRunning) { getWifiIpAddress(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Dostęp z sieci lokalnej",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Text(
            text = "Możesz przeglądać pliki tego telefonu z poziomu przeglądarki na komputerze.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 32.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center // <-- POPRAWKA
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (isServerRunning) "Serwer aktywny" else "Serwer wyłączony",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (isServerRunning) {
                        Text(
                            text = "http://$ipAddress:8080",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Switch(
                    checked = isServerRunning,
                    onCheckedChange = { checked ->
                        isServerRunning = checked
                        if (checked) httpServer.start() else httpServer.stop()
                    }
                )
            }
        }
    }
}
