package com.example.explorer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import com.example.explorer.repository.FileRepository
import com.example.explorer.ui.MainBrowserScreen
import com.example.explorer.ui.NetworkFtpScreen
import com.example.explorer.ui.VideoPlayerScreen
import com.example.explorer.ui.isMediaFile
import com.example.explorer.ui.openFileWith
import com.example.explorer.ui.theme.ExplorerTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = FileRepository()
        val rootPath = Environment.getExternalStorageDirectory().absolutePath
                //CRASH LOG
                Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            try {
                val logFile = File(Environment.getExternalStorageDirectory(), "explorer_crash.txt")
                logFile.writeText(throwable.stackTraceToString())
            } catch (_: Exception) {}
            android.os.Process.killProcess(android.os.Process.myPid())
        }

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
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activeVideoUriString by rememberSaveable { mutableStateOf<String?>(null) }

    val historyList = remember { mutableStateListOf(rootPath) }
    var historyIndex by rememberSaveable { mutableIntStateOf(0) }
    val currentPath = historyList.getOrElse(historyIndex) { rootPath }

    val storageInfo = remember(selectedTab) { repository.getStorageInfo() }
    val (totalBytes, freeBytes) = storageInfo
    val usedBytes = totalBytes - freeBytes
    val storageProgress = if (totalBytes > 0L) usedBytes.toFloat() / totalBytes.toFloat() else 0f

    fun navigateTo(newPath: String) {
        if (newPath == currentPath) return
        while (historyList.size > historyIndex + 1) {
            historyList.removeAt(historyList.lastIndex)
        }
        historyList.add(newPath)
        historyIndex = historyList.lastIndex
    }

    if (activeVideoUriString != null) {
        VideoPlayerScreen(
            fileUri = Uri.parse(activeVideoUriString!!),
            onDismiss = { activeVideoUriString = null }
        )
    } else {
        Scaffold(
            topBar = {
                if (selectedTab == 0) {
                    TopAppBar(
                        title = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Explorer",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(
                                        onClick = { if (historyIndex > 0) historyIndex-- },
                                        enabled = historyIndex > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = "Wstecz w historii"
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (historyIndex < historyList.lastIndex) historyIndex++ },
                                        enabled = historyIndex < historyList.lastIndex,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "Dalej w historii"
                                        )
                                    }
                                }

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    val usedText = Formatter.formatShortFileSize(context, usedBytes)
                                    val totalText = Formatter.formatShortFileSize(context, totalBytes)
                                    Text(
                                        text = "$usedText / $totalText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { storageProgress },
                                        modifier = Modifier
                                            .width(105.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    )
                }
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
                        currentPath = currentPath,
                        canGoBack = historyIndex > 0,
                        onNavigateTo = { navigateTo(it) },
                        onGoBack = { if (historyIndex > 0) historyIndex-- },
                        onOpenFile = { file ->
                            if (isMediaFile(file.name)) {
                                activeVideoUriString = Uri.fromFile(file).toString()
                            } else {
                                openFileWith(context, file)
                            }
                        }
                    )
                } else {
                    NetworkFtpScreen(
                        onBack = { selectedTab = 0 },
                        currentLocalDir = File(currentPath)
                    )
                }
            }
        }
    }
}
