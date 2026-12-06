package com.example.explorer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import com.example.explorer.ui.theme.Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Theme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val repository = remember { FileRepository(context) }
    
    // Zapamiętany root URI (główny folder wybrany przez użytkownika)
    var rootUri by remember { mutableStateOf<Uri?>(null) }
    // URI aktualnie odtwarzanego pliku wideo
    var activeVideoUri by remember { mutableStateOf<Uri?>(null) }

    // Launcher wywołujący systemowe okno wyboru katalogu (SAF)
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            // Utrwalamy uprawnienia do tego folderu na stałe (będą działać po restarcie aplikacji)
            val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            
            rootUri = uri
        }
    }

    // Sprawdzamy na starcie, czy aplikacja ma już zapisany jakiś stały dostęp do folderów
    LaunchedEffect(Unit) {
        val persistedPermissions = context.contentResolver.persistedUriPermissions
        if (persistedPermissions.isNotEmpty()) {
            rootUri = persistedPermissions.first().uri
        }
    }

    // Decyzja o wyświetlanym ekranie
    when {
        activeVideoUri != null -> {
            // Ekran odtwarzacza VLC
            VideoPlayerScreen(
                fileUri = activeVideoUri!!,
                onDismiss = { activeVideoUri = null }
            )
        }
        rootUri != null -> {
            // Ekran przeglądarki plików (Przekazujemy rootUri oraz repozytorium)
            MainBrowserScreen(
                rootUri = rootUri!!,
                repository = repository,
                onVideoClick = { videoUri -> activeVideoUri = videoUri },
                onChangeFolderClick = { folderPickerLauncher.launch(null) }
            )
        }
        else -> {
            // Ekran startowy zachęcający do wybrania folderu roboczego
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Witaj w Menedżerze Plików!",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    Text(
                        text = "Wybierz folder bazowy, aby rozpocząć przeglądanie.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )
                    Button(onClick = { folderPickerLauncher.launch(null) }) {
                        Text("Wybierz Folder")
                    }
                }
            }
        }
    }
}
