package com.example.explorer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.explorer.ui.*
import com.example.explorer.ui.theme.ExplorerTheme
import com.example.explorer.utils.CompressionUtils
import java.io.File

class ViewerActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_FILE_PATH = "extra_file_path"

        fun launchInNewWindow(context: Context, file: File) {
            val intent = Intent(context, ViewerActivity::class.java).apply {
                putExtra(EXTRA_FILE_PATH, file.absolutePath)
                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(EXTRA_FILE_PATH)
        if (path.isNullOrBlank()) {
            finish()
            return
        }
        val file = File(path)
        val ext = file.extension.lowercase()

        setContent {
            ExplorerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when {
                        file.isDirectory -> {
                            val rootPath = Environment.getExternalStorageDirectory().absolutePath
                            val historyList = remember { mutableStateListOf(file.absolutePath) }
                            var historyIndex by remember { mutableIntStateOf(0) }
                            val currentPath = historyList.getOrElse(historyIndex) { file.absolutePath }

                            MainBrowserScreen(
                                rootPath = rootPath,
                                currentPath = currentPath,
                                canGoBack = historyIndex > 0,
                                onNavigateTo = { newPath ->
                                    if (newPath != currentPath) {
                                        while (historyList.size > historyIndex + 1) {
                                            historyList.removeAt(historyList.lastIndex)
                                        }
                                        historyList.add(newPath)
                                        historyIndex = historyList.lastIndex
                                    }
                                },
                                onGoBack = { if (historyIndex > 0) historyIndex-- },
                                onOpenFile = { clicked -> openFileWith(this, clicked) }
                            )
                        }
                        ext == "pdf" -> PdfViewerDialog(file = file, onDismiss = { finish() })
                        CompressionUtils.isArchiveFile(file.name) -> ZipViewerDialog(
                            file = file,
                            onDismiss = { finish() },
                            onExtracted = {}
                        )
                        isImageFile(file.name) -> ImageViewerDialog(
                            initialFile = file,
                            imageFiles = listOf(file),
                            onDismiss = { finish() }
                        )
                        isTextFile(file.name) || ext.isEmpty() -> TextEditorDialog(
                            file = file,
                            onDismiss = { finish() },
                            onSaved = {}
                        )
                        isMediaFile(file.name) -> VideoPlayerScreen(
                            fileUri = Uri.fromFile(file),
                            onDismiss = { finish() }
                        )
                        else -> {
                            openFileWith(this, file)
                            finish()
                        }
                    }
                }
            }
        }
    }
}
