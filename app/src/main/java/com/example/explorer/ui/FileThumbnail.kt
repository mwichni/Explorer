package com.example.explorer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private object ThumbnailMemoryCache {
    private val cache = object : LruCache<String, ImageBitmap>(250) {}

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

@Composable
fun FileThumbnailOrIcon(
    file: File,
    isDirectory: Boolean,
    modifier: Modifier = Modifier.size(38.dp)
) {
    if (isDirectory) {
        FolderVectorIcon(modifier = modifier)
        return
    }

    val isImg = remember(file.name) { isImageFile(file.name) }
    val isVid = remember(file.name) { isVideoFile(file.name) }

    if (!isImg && !isVid) {
        FileVectorIcon(fileName = file.name, modifier = modifier)
        return
    }

    val cacheKey = remember(file.absolutePath, file.lastModified()) {
        "${file.absolutePath}_${file.lastModified()}"
    }
    var thumbnail by remember(cacheKey) { mutableStateOf(ThumbnailMemoryCache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (thumbnail != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            try {
                val bmp: Bitmap? = if (isImg) {
                    decodeSampledImage(file, 160, 160)
                } else {
                    decodeVideoFrame(file)
                }
                bmp?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
        if (loaded != null) {
            ThumbnailMemoryCache.put(cacheKey, loaded)
            thumbnail = loaded
        }
    }

    if (thumbnail != null) {
        Box(
            modifier = modifier.clip(RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = thumbnail!!,
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isVid) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    } else {
        FileVectorIcon(fileName = file.name, modifier = modifier)
    }
}

private fun decodeSampledImage(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null

    var inSampleSize = 1
    if (options.outHeight > reqHeight || options.outWidth > reqWidth) {
        val halfHeight = options.outHeight / 2
        val halfWidth = options.outWidth / 2
        while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
            inSampleSize *= 2
        }
    }

    val decodeOptions = BitmapFactory.Options().apply {
        this.inSampleSize = inSampleSize
        this.inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
}

@Suppress("DEPRECATION")
private fun decodeVideoFrame(file: File): Bitmap? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ThumbnailUtils.createVideoThumbnail(file, Size(160, 160), null)
    } else {
        ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Video.Thumbnails.MINI_KIND)
    }
}
