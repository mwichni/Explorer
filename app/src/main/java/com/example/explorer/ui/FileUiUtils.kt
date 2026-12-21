package com.example.explorer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.Locale
import androidx.compose.runtime.saveable.rememberSaveable

fun openFileWith(context: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Otwórz za pomocą"))
    } catch (e: Exception) {
        Toast.makeText(context, "Brak aplikacji do otwarcia tego pliku", Toast.LENGTH_SHORT).show()
    }
}

fun openInNewWindow(context: Context, file: File) {
    try {
        com.example.explorer.ViewerActivity.launchInNewWindow(context, file)
    } catch (e: Exception) {
        Toast.makeText(context, "Nie można otworzyć w nowym oknie", Toast.LENGTH_SHORT).show()
    }
}

fun isImageFile(name: String): Boolean =
    setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic").contains(name.substringAfterLast('.', "").lowercase())

fun isVideoFile(name: String): Boolean =
    setOf("mp4", "mkv", "mov", "webm", "wmv", "asf", "avi", "flv", "vob", "ts", "3gp")
        .contains(name.substringAfterLast('.', "").lowercase())

fun isAudioFile(name: String): Boolean =
    setOf("mp3", "wav", "m4a", "aac", "ogg", "wma", "flac")
        .contains(name.substringAfterLast('.', "").lowercase())

fun isMediaFile(name: String): Boolean = isVideoFile(name) || isAudioFile(name)

fun isTextFile(name: String): Boolean {
    val cleanName = name.trim()
    val lowerName = cleanName.lowercase()
    val specialNames = setOf(
        "dockerfile", "makefile", "license", "readme", "changelog",
        ".gitignore", ".gitattributes", ".env", ".editorconfig", "gradlew"
    )
    if (lowerName in specialNames) return true

    val ext = lowerName.substringAfterLast('.', "")
    return ext in setOf(
        "txt", "md", "markdown", "json", "xml", "yaml", "yml", "toml",
        "kt", "kts", "java", "groovy", "gradle", "properties", "pro",
        "py", "pyw", "js", "mjs", "cjs", "ts", "tsx", "jsx",
        "html", "htm", "css", "scss", "sass", "less", "svg",
        "c", "h", "cpp", "hpp", "cc", "cxx", "cs", "go", "rs", "swift",
        "php", "rb", "pl", "lua", "r", "dart", "scala",
        "sh", "bash", "zsh", "bat", "cmd", "ps1",
        "sql", "csv", "tsv", "log", "ini", "cfg", "conf", "reg", "srt", "sub", "vtt"
    )
}

fun formatFileSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format(Locale.US, "%.2f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}
@Composable
fun VideoPlayerScreen(fileUri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val filePath = remember(fileUri) { fileUri.path ?: fileUri.toString() }

    val libVlc = remember {
        LibVLC(context, arrayListOf("--no-drop-late-frames", "--no-skip-frames"))
    }
    val mediaPlayer = remember { MediaPlayer(libVlc) }

    var isPlaying by remember { mutableStateOf(true) }
        var currentTimeMs by rememberSaveable(filePath) { mutableLongStateOf(0L) }
    var totalTimeMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }

    LaunchedEffect(filePath) {
        val resumePosition = currentTimeMs
        val media = Media(libVlc, filePath)
        media.setHWDecoderEnabled(true, false)
        mediaPlayer.media = media
        media.release()
        mediaPlayer.play()
        if (resumePosition > 500L) {
            delay(150)
            mediaPlayer.time = resumePosition
        }
    }

    LaunchedEffect(mediaPlayer) {
        while (true) {
            delay(300)
            if (!isSeeking) {
                isPlaying = mediaPlayer.isPlaying
                currentTimeMs = mediaPlayer.time.coerceAtLeast(0L)
                totalTimeMs = mediaPlayer.length.coerceAtLeast(0L)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer.stop()
                mediaPlayer.detachViews()
                mediaPlayer.release()
                libVlc.release()
            } catch (_: Exception) {
            }
        }
    }

    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                VLCVideoLayout(ctx).also { layout ->
                    mediaPlayer.attachViews(layout, null, false, false)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(12.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
            ) {
                Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Zamknij", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = File(filePath).name,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .align(Alignment.BottomCenter)
        ) {
            if (totalTimeMs > 0L) {
                Slider(
                    value = (currentTimeMs.toFloat() / totalTimeMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { fraction ->
                        isSeeking = true
                        currentTimeMs = (fraction * totalTimeMs).toLong()
                    },
                    onValueChangeFinished = {
                        mediaPlayer.time = currentTimeMs
                        isSeeking = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatDurationMs(currentTimeMs)} / ${formatDurationMs(totalTimeMs)}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium
                )

                TextButton(
                    onClick = {
                        if (mediaPlayer.isPlaying) {
                            mediaPlayer.pause()
                            isPlaying = false
                        } else {
                            mediaPlayer.play()
                            isPlaying = true
                        }
                    }
                ) {
                    Text(
                        text = if (isPlaying) "⏸ Pauza" else "▶ Odtwórz",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
@Composable
fun ViewModeIcon(isGridView: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        if (isGridView) {
            val barH = h * 0.18f
            drawRoundRect(tint, Offset(0f, h * 0.12f), Size(w, barH), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(0f, h * 0.41f), Size(w, barH), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(0f, h * 0.70f), Size(w, barH), CornerRadius(4f, 4f))
        } else {
            val boxSize = w * 0.42f
            val gap = w * 0.16f
            drawRoundRect(tint, Offset(0f, 0f), Size(boxSize, boxSize), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(boxSize + gap, 0f), Size(boxSize, boxSize), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(0f, boxSize + gap), Size(boxSize, boxSize), CornerRadius(4f, 4f))
            drawRoundRect(tint, Offset(boxSize + gap, boxSize + gap), Size(boxSize, boxSize), CornerRadius(4f, 4f))
        }
    }
}

@Composable
fun InvertSelectionIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawRect(tint, Offset(w * 0.15f, h * 0.15f), Size(w * 0.70f, h * 0.70f), style = Stroke(width = 3.5f))
        drawRect(tint, Offset(w * 0.32f, h * 0.32f), Size(w * 0.36f, h * 0.36f))
    }
}

@Composable
fun CopyVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawRect(tint, Offset(w * 0.15f, h * 0.12f), Size(w * 0.52f, h * 0.62f), style = Stroke(width = 3.5f))
        drawRect(tint, Offset(w * 0.33f, h * 0.26f), Size(w * 0.52f, h * 0.62f), style = Stroke(width = 3.5f))
    }
}

@Composable
fun CutVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.2f, h * 0.2f), Offset(w * 0.8f, h * 0.8f), strokeWidth = 4f)
        drawLine(tint, Offset(w * 0.8f, h * 0.2f), Offset(w * 0.2f, h * 0.8f), strokeWidth = 4f)
        drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.25f, h * 0.75f))
        drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.75f, h * 0.75f))
    }
}

@Composable
fun ZipVectorIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(tint, Offset(w * 0.18f, h * 0.12f), Size(w * 0.64f, h * 0.76f), CornerRadius(4f, 4f), style = Stroke(width = 3.5f))
        drawLine(tint, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.85f), strokeWidth = 4f)
    }
}

@Composable
fun FullScreenToggleIcon(isFullScreen: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val len = w * 0.28f
        val stroke = 3.5f
        if (!isFullScreen) {
            drawLine(tint, Offset(0f, 0f), Offset(len, 0f), stroke)
            drawLine(tint, Offset(0f, 0f), Offset(0f, len), stroke)
            drawLine(tint, Offset(w, 0f), Offset(w - len, 0f), stroke)
            drawLine(tint, Offset(w, 0f), Offset(w, len), stroke)
            drawLine(tint, Offset(0f, h), Offset(len, h), stroke)
            drawLine(tint, Offset(0f, h), Offset(0f, h - len), stroke)
            drawLine(tint, Offset(w, h), Offset(w - len, h), stroke)
            drawLine(tint, Offset(w, h), Offset(w, h - len), stroke)
        } else {
            drawLine(tint, Offset(len, 0f), Offset(len, len), stroke)
            drawLine(tint, Offset(0f, len), Offset(len, len), stroke)
            drawLine(tint, Offset(w - len, 0f), Offset(w - len, len), stroke)
            drawLine(tint, Offset(w, len), Offset(w - len, len), stroke)
            drawLine(tint, Offset(len, h), Offset(len, h - len), stroke)
            drawLine(tint, Offset(0f, h - len), Offset(len, h - len), stroke)
            drawLine(tint, Offset(w - len, h), Offset(w - len, h - len), stroke)
            drawLine(tint, Offset(w, h - len), Offset(w - len, h - len), stroke)
        }
    }
}

@Composable
fun OpenNewWindowIcon(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 3.5f
        drawRect(tint, Offset(w * 0.1f, h * 0.25f), Size(w * 0.65f, h * 0.65f), style = Stroke(width = stroke))
        drawLine(tint, Offset(w * 0.45f, h * 0.55f), Offset(w * 0.9f, h * 0.1f), stroke)
        drawLine(tint, Offset(w * 0.6f, h * 0.1f), Offset(w * 0.9f, h * 0.1f), stroke)
        drawLine(tint, Offset(w * 0.9f, h * 0.1f), Offset(w * 0.9f, h * 0.4f), stroke)
    }
}

@Composable
fun MenuOptionItem(text: String, isDestructive: Boolean = false, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
    )
}
