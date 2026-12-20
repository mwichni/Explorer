package com.example.explorer.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.explorer.ViewerActivity
import java.io.File

object ShortcutHelper {

    fun pinShortcutToHomeScreen(context: Context, targetFile: File) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Toast.makeText(context, "Twój launcher nie obsługuje przypinania skrótów", Toast.LENGTH_SHORT).show()
            return
        }

        val launchIntent = Intent(context, ViewerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("extra_file_path", targetFile.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
            addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }

        val iconBitmap = createShortcutBitmap(targetFile)
        val shortcutId = "shortcut_${targetFile.absolutePath.hashCode()}"

        val shortcutInfo = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(targetFile.name)
            .setLongLabel(targetFile.name)
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(launchIntent)
            .build()

        ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }

    private fun createShortcutBitmap(file: File): Bitmap {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (file.isDirectory) 0xFF3F51B5.toInt() else 0xFF00796B.toInt()
        }
        canvas.drawRoundRect(RectF(12f, 12f, size - 12f, size - 12f), 42f, 42f, bgPaint)

        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textAlign = Paint.Align.CENTER
            textSize = if (file.isDirectory) 48f else 36f
            isFakeBoldText = true
        }

        val label = if (file.isDirectory) {
            "DIR"
        } else {
            file.extension.uppercase().take(4).ifEmpty { "FILE" }
        }

        val textY = (size / 2f) - ((fgPaint.descent() + fgPaint.ascent()) / 2f)
        canvas.drawText(label, size / 2f, textY, fgPaint)
        return bmp
    }
}
