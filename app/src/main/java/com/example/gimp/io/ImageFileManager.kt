package com.example.gimp.io

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class ExportFormat(val label: String, val ext: String, val mime: String) {
  PNG("PNG (Lossless + Alpha)", "png", "image/png"),
  JPEG("JPEG (Compact)", "jpg", "image/jpeg"),
}

object ImageFileManager {

  fun loadScaledBitmapFromUri(context: Context, uri: Uri, maxDimension: Int = 1600): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val rawW = bounds.outWidth
    val rawH = bounds.outHeight
    if (rawW <= 0 || rawH <= 0) return null

    var sampleSize = 1
    while (max(rawW / sampleSize, rawH / sampleSize) > maxDimension * 2) {
      sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    var bitmap = resolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: return null

    if (bitmap.config != Bitmap.Config.ARGB_8888) {
      val converted = bitmap.copy(Bitmap.Config.ARGB_8888, true)
      bitmap.recycle()
      bitmap = converted
    }

    // Apply EXIF orientation if present
    val rotation = try {
      resolver.openInputStream(uri)?.use { stream ->
        val exif = android.media.ExifInterface(stream)
        when (exif.getAttributeInt(
          android.media.ExifInterface.TAG_ORIENTATION,
          android.media.ExifInterface.ORIENTATION_NORMAL,
        )) {
          android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
          android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
          android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
          else -> 0f
        }
      } ?: 0f
    } catch (_: Exception) {
      0f
    }

    if (rotation != 0f) {
      val m = Matrix().apply { postRotate(rotation) }
      val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
      if (rotated !== bitmap) bitmap.recycle()
      bitmap = rotated
    }

    val maxSide = max(bitmap.width, bitmap.height)
    if (maxSide > maxDimension) {
      val scale = maxDimension.toFloat() / maxSide
      val tw = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
      val th = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
      val scaled = Bitmap.createScaledBitmap(bitmap, tw, th, true)
      if (scaled !== bitmap) bitmap.recycle()
      bitmap = scaled
    }

    return if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
  }

  fun loadScaledDrawable(context: Context, resId: Int, maxDimension: Int = 1280): Bitmap {
    val opts = BitmapFactory.Options().apply {
      inPreferredConfig = Bitmap.Config.ARGB_8888
      inMutable = true
    }
    val raw = BitmapFactory.decodeResource(context.resources, resId, opts)
    val maxSide = max(raw.width, raw.height)
    if (maxSide <= maxDimension) {
      return if (raw.isMutable) raw else raw.copy(Bitmap.Config.ARGB_8888, true)
    }
    val scale = maxDimension.toFloat() / maxSide
    val tw = (raw.width * scale).roundToInt().coerceAtLeast(1)
    val th = (raw.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(raw, tw, th, true)
    if (scaled !== raw) raw.recycle()
    return if (scaled.isMutable) scaled else scaled.copy(Bitmap.Config.ARGB_8888, true)
  }

  fun saveToGallery(
    context: Context,
    bitmap: Bitmap,
    fileNameBase: String,
    format: ExportFormat,
    quality: Int,
  ): Result<String> {
    return runCatching {
      val cleanName = fileNameBase.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "gimp_export" }
      val displayName = "${cleanName}_${System.currentTimeMillis()}.${format.ext}"
      val compressFormat =
        if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
          put(MediaStore.Images.Media.MIME_TYPE, format.mime)
          put(
            MediaStore.Images.Media.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/GIMP Studio",
          )
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
          ?: error("Failed to create MediaStore entry")

        context.contentResolver.openOutputStream(uri)?.use { out ->
          if (!bitmap.compress(compressFormat, quality.coerceIn(10, 100), out)) {
            error("Bitmap compression failed")
          }
        } ?: error("Failed to open output stream")

        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
        "Saved to Pictures/GIMP Studio/$displayName"
      } else {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, displayName)
        FileOutputStream(file).use { out ->
          bitmap.compress(compressFormat, quality.coerceIn(10, 100), out)
        }
        "Exported to ${file.name}"
      }
    }
  }

  fun createShareUri(
    context: Context,
    bitmap: Bitmap,
    fileNameBase: String,
    format: ExportFormat,
    quality: Int,
  ): Result<Uri> {
    return runCatching {
      val cleanName = fileNameBase.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "gimp_export" }
      val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
      val outFile = File(exportDir, "${cleanName}.${format.ext}")
      val compressFormat =
        if (format == ExportFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
      FileOutputStream(outFile).use { out ->
        bitmap.compress(compressFormat, quality.coerceIn(10, 100), out)
      }
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }
  }
}
