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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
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
    
    var rootUri by remember { mutableStateOf<Uri?>(null) }
    var activeVideoUri by remember { mutableStateOf<Uri?>(null) }
    
    // Zapobiega wielokrotnemu odczytywaniu uprawnień z systemu w trakcie działania aplikacji
    var isPermissionChecked by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or 
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
                rootUri = uri
            } catch (e: Exception) {
                e.printStackTrace()
                rootUri = uri 
            }
        }
    }

    // Uruchamia się tylko RAZ przy starcie aplikacji (Key = Unit)
    LaunchedEffect(Unit) {
        if (!isPermissionChecked) {
            try {
                val persistedPermissions = context.contentResolver.persistedUriPermissions
                if (persistedPermissions.isNotEmpty()) {
                    rootUri = persistedPermissions.first().uri
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isPermissionChecked = true
            }
        }
    }

    when {
        activeVideoUri != null -> {
            VideoPlayerScreen(
                fileUri = activeVideoUri!!,
                onDismiss = { activeVideoUri = null }
            )
        }
        rootUri != null -> {
            MainBrowserScreen(
                rootUri = rootUri!!,
                repository = repository,
                onVideoClick = { videoUri -> activeVideoUri = videoUri },
                onChangeFolderClick = { folderPickerLauncher.launch(null) }
            )
        }
        else -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Menedżer Plików",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    Button(onClick = { folderPickerLauncher.launch(null) }) {
                        Text("Wybierz Folder Bazowy")
                    }
                }
            }
        }
    }
}
