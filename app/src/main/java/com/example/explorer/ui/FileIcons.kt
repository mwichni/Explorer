package com.example.explorer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun FolderVectorIcon(modifier: Modifier = Modifier.size(36.dp)) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Tylna część folderu z zakładką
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
        drawPath(path = backPath, color = Color(0xFFFFA000)) // Ciemniejszy złoty

        // Przednia część folderu
        drawRoundRect(
            color = Color(0xFFFFCA28), // Jasny złoty/żółty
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
        "pdf" -> Color(0xFFE53935) // Czerwony
        "zip", "rar", "7z", "tar", "gz" -> Color(0xFFFB8C00) // Pomarańczowy
        "mp4", "mkv", "mov", "webm", "avi" -> Color(0xFF8E24AA) // Fioletowy
        "mp3", "wav", "m4a", "aac", "ogg" -> Color(0xFF43A047) // Zielony
        "txt", "md", "json", "xml", "kt", "html", "css", "js" -> Color(0xFF1E88E5) // Niebieski
        "apk" -> Color(0xFF00897B) // Morski
        else -> Color(0xFF757575) // Szary
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val fold = w * 0.26f

            // Kartka papieru z wyciętym rogiem
            val pagePath = Path().apply {
                moveTo(w * 0.14f, h * 0.08f)
                lineTo(w * 0.86f - fold, h * 0.08f)
                lineTo(w * 0.86f, h * 0.08f + fold)
                lineTo(w * 0.86f, h * 0.92f)
                lineTo(w * 0.14f, h * 0.92f)
                close()
            }
            drawPath(path = pagePath, color = Color(0xFFECEFF1))

            // Zagięty róg
            val foldPath = Path().apply {
                moveTo(w * 0.86f - fold, h * 0.08f)
                lineTo(w * 0.86f - fold, h * 0.08f + fold)
                lineTo(w * 0.86f, h * 0.08f + fold)
                close()
            }
            drawPath(path = foldPath, color = Color(0xFFB0BEC5))

            // Kolorowy pasek na rozszerzenie na dole kartki
            drawRoundRect(
                color = badgeColor,
                topLeft = Offset(w * 0.10f, h * 0.52f),
                size = Size(w * 0.80f, h * 0.30f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
            )
        }

        // Tekst rozszerzenia (maksymalnie 4 znaki, np. PDF, ZIP, MP4)
        val label = if (ext.isEmpty()) "FILE" else ext.take(4)
        Text(
            text = label,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).size(width = 28.dp, height = 16.dp),
            maxLines = 1
        )
    }
}
