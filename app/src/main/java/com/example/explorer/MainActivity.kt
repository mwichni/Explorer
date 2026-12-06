package com.example.explorer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.explorer.repository.FileRepository
import com.example.explorer.ui.MainBrowserScreen
import com.example.explorer.ui.VideoPlayerScreen

class MainActivity : ComponentActivity() {
    private val repository = FileRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(repository)
                }
            }
        }
    }
}

@Composable
fun AppNavigation(repository: FileRepository) {
    val context = LocalContext.current
    
    // Sprawdzamy, czy system przyznał nam już pełny dostęp do plików
    var hasFullAccess by remember { 
        mutableStateOf(Environment.isExternalStorageManager()) 
    }
    var activeVideoUri by remember { mutableStateOf<Uri?>(null) }

    // Sprawdzanie uprawnień przy każdym powrocie użytkownika do aplikacji
    LaunchedEffect(hasFullAccess) {
        if (!hasFullAccess) {
            hasFullAccess = Environment.isExternalStorageManager()
        }
    }

    when {
        activeVideoUri != null -> {
            VideoPlayerScreen(
                fileUri = activeVideoUri!!,
                onDismiss = { activeVideoUri = null }
            )
        }
        hasFullAccess -> {
            // Przekazujemy czystą ścieżkę tekstową zamiast drzewa SAF
            MainBrowserScreen(
                rootPath = repository.getRootPath(),
                repository = repository,
                onVideoClick = { videoUri -> activeVideoUri = videoUri }
            )
        }
        else -> {
            // Ekran żądania dostępu do wszystkich plików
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
                        modifier = Modifier.padding(horizontal = 32.dp, bottom = 24.dp)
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
}
