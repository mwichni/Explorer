package com.example.explorer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.explorer.repository.FileRepository
import com.example.explorer.ui.FileExplorerScreen
import com.example.explorer.ui.theme.ExplorerTheme

class MainActivity : ComponentActivity() {
    
    private lateinit var fileRepository: FileRepository
    private var hasPermissionState by mutableStateOf(false)
    private var showDialogState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        fileRepository = FileRepository(this)
        
        // Bezpieczne sprawdzenie przy starcie - brak intencji, brak zwiechy
        if (isStoragePermissionGranted()) {
            hasPermissionState = true
        } else {
            showDialogState = true
        }
        
        setContent {
            ExplorerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (hasPermissionState) {
                        FileExplorerScreen(fileRepository)
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Oczekiwanie na uprawnienia do pamięci...",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }

                        // Bezpieczne okno dialogowe wbudowane w Compose
                        if (showDialogState) {
                            AlertDialog(
                                onDismissRequest = { },
                                title = { Text("Wymagane uprawnienia") },
                                text = { Text("Aplikacja Explorer potrzebuje dostępu do plików, aby móc je wyświetlić. Przejdź do ustawień i nadaj uprawnienie.") },
                                confirmButton = {
                                    Button(onClick = {
                                        showDialogState = false
                                        triggerPermissionIntent()
                                    }) {
                                        Text("Przejdź do ustawień")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Kiedy użytkownik wróci z ustawień systemu, ekran sam się odświeży
        if (isStoragePermissionGranted()) {
            hasPermissionState = true
            showDialogState = false
        }
    }

    private fun isStoragePermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
            read == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun triggerPermissionIntent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            } catch (e: Exception) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    startActivity(intent)
                } catch (anfe: Exception) {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                    startActivity(intent)
                }
            }
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                100
            )
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            hasPermissionState = true
        }
    }
}
