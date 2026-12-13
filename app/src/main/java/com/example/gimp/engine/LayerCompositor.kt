package com.example.gimp.engine

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import com.example.gimp.model.BlendModeType
import com.example.gimp.model.GimpLayer
import com.example.gimp.model.HistogramData
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object LayerCompositor {

  fun composite(layers: List<GimpLayer>, width: Int, height: Int): Bitmap {
    val safeW = width.coerceAtLeast(1)
    val safeH = height.coerceAtLeast(1)
    val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)

    val canUseHardwareBlendMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    for (layer in layers) {
      if (!layer.visible || layer.opacity <= 0.001f) continue

      if (canUseHardwareBlendMode) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
          alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
          blendMode = toAndroidBlendMode(layer.blendMode)
        }
        canvas.drawBitmap(layer.bitmap, layer.offsetX, layer.offsetY, paint)
      } else {
        if (layer.blendMode == BlendModeType.NORMAL ||
          layer.blendMode == BlendModeType.MULTIPLY ||
          layer.blendMode == BlendModeType.SCREEN ||
          layer.blendMode == BlendModeType.DARKEN ||
          layer.blendMode == BlendModeType.LIGHTEN ||
          layer.blendMode == BlendModeType.ADDITION ||
          layer.blendMode == BlendModeType.OVERLAY
        ) {
          val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            val mode = toLegacyPorterDuff(layer.blendMode)
            if (mode != null) {
              xfermode = PorterDuffXfermode(mode)
            }
          }
          canvas.drawBitmap(layer.bitmap, layer.offsetX, layer.offsetY, paint)
        } else {
          // Software blend for Difference / Color Dodge on API 24-28
          blendSoftware(out, layer)
        }
      }
    }
    return out
  }

  private fun toAndroidBlendMode(mode: BlendModeType): BlendMode {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      when (mode) {
        BlendModeType.NORMAL -> BlendMode.SRC_OVER
        BlendModeType.MULTIPLY -> BlendMode.MULTIPLY
        BlendModeType.SCREEN -> BlendMode.SCREEN
        BlendModeType.OVERLAY -> BlendMode.OVERLAY
        BlendModeType.DARKEN -> BlendMode.DARKEN
        BlendModeType.LIGHTEN -> BlendMode.LIGHTEN
        BlendModeType.ADDITION -> BlendMode.PLUS
        BlendModeType.DIFFERENCE -> BlendMode.DIFFERENCE
        BlendModeType.COLOR_DODGE -> BlendMode.COLOR_DODGE
      }
    } else {
      throw IllegalStateException("BlendMode requires API 29+")
    }
  }

  private fun toLegacyPorterDuff(mode: BlendModeType): PorterDuff.Mode? {
    return when (mode) {
      BlendModeType.NORMAL -> PorterDuff.Mode.SRC_OVER
      BlendModeType.MULTIPLY -> PorterDuff.Mode.MULTIPLY
      BlendModeType.SCREEN -> PorterDuff.Mode.SCREEN
      BlendModeType.DARKEN -> PorterDuff.Mode.DARKEN
      BlendModeType.LIGHTEN -> PorterDuff.Mode.LIGHTEN
      BlendModeType.ADDITION -> PorterDuff.Mode.ADD
      BlendModeType.OVERLAY -> PorterDuff.Mode.OVERLAY
      else -> null
    }
  }

  private fun blendSoftware(dstBitmap: Bitmap, layer: GimpLayer) {
    val w = dstBitmap.width
    val h = dstBitmap.height
    val lw = layer.bitmap.width
    val lh = layer.bitmap.height
    val ox = layer.offsetX.roundToInt()
    val oy = layer.offsetY.roundToInt()

    val dstPixels = IntArray(w * h)
    dstBitmap.getPixels(dstPixels, 0, w, 0, 0, w, h)
    val srcPixels = IntArray(lw * lh)
    layer.bitmap.getPixels(srcPixels, 0, lw, 0, 0, lw, lh)

    val startX = max(0, ox)
    val startY = max(0, oy)
    val endX = min(w, ox + lw)
    val endY = min(h, oy + lh)
    val op = layer.opacity.coerceIn(0f, 1f)

    for (y in startY until endY) {
      val dstRow = y * w
      val srcRow = (y - oy) * lw
      for (x in startX until endX) {
        val sp = srcPixels[srcRow + (x - ox)]
        val sa = (((sp ushr 24) and 0xFF) / 255f) * op
        if (sa <= 0.001f) continue

        val dp = dstPixels[dstRow + x]
        val da = ((dp ushr 24) and 0xFF) / 255f
        val sr = ((sp ushr 16) and 0xFF) / 255f
        val sg = ((sp ushr 8) and 0xFF) / 255f
        val sb = (sp and 0xFF) / 255f

        val dr = ((dp ushr 16) and 0xFF) / 255f
        val dg = ((dp ushr 8) and 0xFF) / 255f
        val db = (dp and 0xFF) / 255f

        val br: Float
        val bg: Float
        val bb: Float
        when (layer.blendMode) {
          BlendModeType.DIFFERENCE -> {
            br = kotlin.math.abs(dr - sr)
            bg = kotlin.math.abs(dg - sg)
            bb = kotlin.math.abs(db - sb)
          }
          BlendModeType.COLOR_DODGE -> {
            br = if (sr >= 0.999f) 1f else min(1f, dr / (1f - sr))
            bg = if (sg >= 0.999f) 1f else min(1f, dg / (1f - sg))
            bb = if (sb >= 0.999f) 1f else min(1f, db / (1f - sb))
          }
          else -> {
            br = sr
            bg = sg
            bb = sb
          }
        }

        val outR = (dr * (1f - sa) + br * sa).coerceIn(0f, 1f)
        val outG = (dg * (1f - sa) + bg * sa).coerceIn(0f, 1f)
        val outB = (db * (1f - sa) + bb * sa).coerceIn(0f, 1f)
        val outA = (sa + da * (1f - sa)).coerceIn(0f, 1f)

        dstPixels[dstRow + x] =
          ((outA * 255f).roundToInt() shl 24) or
            ((outR * 255f).roundToInt() shl 16) or
            ((outG * 255f).roundToInt() shl 8) or
            (outB * 255f).roundToInt()
      }
    }
    dstBitmap.setPixels(dstPixels, 0, w, 0, 0, w, h)
  }

  fun computeHistogram(bitmap: Bitmap): HistogramData {
    val w = bitmap.width
    val h = bitmap.height
    val step = max(1, min(w, h) / 180)
    val red = IntArray(256)
    val green = IntArray(256)
    val blue = IntArray(256)
    val luma = IntArray(256)
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    var y = 0
    while (y < h) {
      val row = y * w
      var x = 0
      while (x < w) {
        val c = pixels[row + x]
        val a = (c ushr 24) and 0xFF
        if (a > 12) {
          val r = (c ushr 16) and 0xFF
          val g = (c ushr 8) and 0xFF
          val b = c and 0xFF
          val l = ((0.299f * r + 0.587f * g + 0.114f * b).roundToInt()).coerceIn(0, 255)
          red[r]++
          green[g]++
          blue[b]++
          luma[l]++
        }
        x += step
      }
      y += step
    }
    return HistogramData(red, green, blue, luma)
  }

  fun createThumbnail(bitmap: Bitmap, maxDim: Int = 96): Bitmap {
    val w = bitmap.width.coerceAtLeast(1)
    val h = bitmap.height.coerceAtLeast(1)
    val scale = min(maxDim.toFloat() / w, maxDim.toFloat() / h)
    val tw = (w * scale).roundToInt().coerceAtLeast(1)
    val th = (h * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, tw, th, true)
  }
}
