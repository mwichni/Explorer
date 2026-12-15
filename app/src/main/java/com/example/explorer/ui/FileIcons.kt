package com.example.explorer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FolderVectorIcon(modifier: Modifier = Modifier.size(36.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val backPath = Path().apply {
            moveTo(0f, h * 0.22f)
            lineTo(0f, h * 0.15f)
            lineTo(w * 0.38f, h * 0.15f)
            lineTo(w * 0.48f, h * 0.25f)
            lineTo(w, h * 0.25f)
            lineTo(w, h * 0.85f)
            lineTo(0f, h * 0.85f)
            close()
        }
        drawPath(path = backPath, color = Color(0xFFFFA000))

        drawRoundRect(
            color = Color(0xFFFFCA28),
            topLeft = Offset(0f, h * 0.30f),
            size = Size(w, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
    }
}

@Composable
fun FileVectorIcon(fileName: String, modifier: Modifier = Modifier.size(36.dp)) {
    val ext = fileName.substringAfterLast('.', "").uppercase()
    val badgeColor = when (ext.lowercase()) {
        "pdf" -> Color(0xFFD32F2F)
        "zip", "rar", "7z", "tar", "gz" -> Color(0xFFF57C00)
        "mp4", "mkv", "mov", "webm", "avi" -> Color(0xFF7B1FA2)
        "mp3", "wav", "m4a", "aac", "ogg" -> Color(0xFF388E3C)
        "txt", "md", "json", "xml", "kt", "html", "css", "js" -> Color(0xFF1976D2)
        "apk", "exe" -> Color(0xFF00796B)
        else -> Color(0xFF546E7A)
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val fold = w * 0.26f

            val pagePath = Path().apply {
                moveTo(w * 0.14f, h * 0.06f)
                lineTo(w * 0.86f - fold, h * 0.06f)
                lineTo(w * 0.86f, h * 0.06f + fold)
                lineTo(w * 0.86f, h * 0.94f)
                lineTo(w * 0.14f, h * 0.94f)
                close()
            }
            drawPath(path = pagePath, color = Color(0xFFECEFF1))

            val foldPath = Path().apply {
                moveTo(w * 0.86f - fold, h * 0.06f)
                lineTo(w * 0.86f - fold, h * 0.06f + fold)
                lineTo(w * 0.86f, h * 0.06f + fold)
                close()
            }
            drawPath(path = foldPath, color = Color(0xFFB0BEC5))

            // Nieco wyższy pasek na etykietę (od 48% do 86% wysokości)
            drawRoundRect(
                color = badgeColor,
                topLeft = Offset(w * 0.08f, h * 0.48f),
                size = Size(w * 0.84f, h * 0.38f),
                cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
            )
        }

        val label = if (ext.isEmpty()) "FILE" else ext.take(4)
        Text(
            text = label,
            color = Color.White,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 5.dp) // Idealne wycentrowanie na kolorowym pasku
        )
    }
}
