package com.example.gimp.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.gimp.model.FilterParams
import com.example.gimp.model.FilterType
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object FilterEngine {

  fun applyFilter(
    source: Bitmap,
    filter: FilterType,
    params: FilterParams,
    selectionMask: BooleanArray? = null,
    layerOffsetX: Int = 0,
    layerOffsetY: Int = 0,
    canvasWidth: Int = source.width,
    canvasHeight: Int = source.height,
  ): Bitmap {
    val w = source.width
    val h = source.height
    val srcPixels = IntArray(w * h)
    source.getPixels(srcPixels, 0, w, 0, 0, w, h)

    val outPixels = when (filter) {
      FilterType.BRIGHTNESS_CONTRAST -> applyBrightnessContrast(srcPixels, params)
      FilterType.HUE_SATURATION -> applyHueSaturation(srcPixels, params)
      FilterType.COLOR_BALANCE -> applyColorBalance(srcPixels, params)
      FilterType.LEVELS -> applyLevels(srcPixels, params)
      FilterType.GAUSSIAN_BLUR -> boxBlur3Pass(srcPixels, w, h, params.blurRadius.coerceIn(1, 30))
      FilterType.SHARPEN -> applyUnsharpMask(srcPixels, w, h, params.sharpenAmount)
      FilterType.EDGE_DETECT -> applySobelEdge(srcPixels, w, h)
      FilterType.PIXELIZE -> applyPixelize(srcPixels, w, h, params.pixelSize.coerceIn(2, 64))
      FilterType.POSTERIZE -> applyPosterize(srcPixels, params.posterizeLevels.coerceIn(2, 16))
      FilterType.SEPIA -> applySepia(srcPixels)
      FilterType.VIGNETTE -> applyVignette(srcPixels, w, h, params.vignetteStrength)
      FilterType.DESATURATE -> applyDesaturate(srcPixels)
      FilterType.INVERT -> applyInvert(srcPixels)
    }

    if (selectionMask != null) {
      for (y in 0 until h) {
        val cy = y + layerOffsetY
        val row = y * w
        for (x in 0 until w) {
          val cx = x + layerOffsetX
          val inside = cx in 0 until canvasWidth &&
            cy in 0 until canvasHeight &&
            selectionMask[cy * canvasWidth + cx]
          if (!inside) {
            outPixels[row + x] = srcPixels[row + x]
          }
        }
      }
    }

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(outPixels, 0, w, 0, 0, w, h)
    return out
  }

  private fun applyBrightnessContrast(src: IntArray, params: FilterParams): IntArray {
    val bOffset = (params.brightness / 100f) * 255f
    val c = params.contrast.coerceIn(-100f, 100f)
    val factor = (259f * (c + 255f)) / (255f * (259f - c))
    val lut = IntArray(256) { i ->
      val v = (factor * ((i + bOffset) - 128f) + 128f).roundToInt().coerceIn(0, 255)
      v
    }
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      val r = lut[(p ushr 16) and 0xFF]
      val g = lut[(p ushr 8) and 0xFF]
      val b = lut[p and 0xFF]
      a or (r shl 16) or (g shl 8) or b
    }
  }

  private fun applyHueSaturation(src: IntArray, params: FilterParams): IntArray {
    val hsv = FloatArray(3)
    val hueDelta = params.hueShift
    val satScale = 1f + (params.saturation / 100f)
    val valDelta = params.lightness / 100f

    return IntArray(src.size) { i ->
      val p = src[i]
      val a = (p ushr 24) and 0xFF
      if (a == 0) {
        p
      } else {
        Color.colorToHSV(p, hsv)
        hsv[0] = ((hsv[0] + hueDelta) % 360f + 360f) % 360f
        hsv[1] = (hsv[1] * satScale).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] + valDelta).coerceIn(0f, 1f)
        Color.HSVToColor(a, hsv)
      }
    }
  }

  private fun applyColorBalance(src: IntArray, params: FilterParams): IntArray {
    val rShift = params.balanceRed * 1.28f
    val gShift = params.balanceGreen * 1.28f
    val bShift = params.balanceBlue * 1.28f
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      val r = ((p ushr 16) and 0xFF)
      val g = ((p ushr 8) and 0xFF)
      val b = (p and 0xFF)
      // Midtone bell weight so blacks and whites stay anchored like GIMP Color Balance
      val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
      val weight = 1f - kotlin.math.abs(luma - 0.5f) * 1.2f
      val nr = (r + rShift * weight).roundToInt().coerceIn(0, 255)
      val ng = (g + gShift * weight).roundToInt().coerceIn(0, 255)
      val nb = (b + bShift * weight).roundToInt().coerceIn(0, 255)
      a or (nr shl 16) or (ng shl 8) or nb
    }
  }

  private fun applyLevels(src: IntArray, params: FilterParams): IntArray {
    val inBlack = params.levelsBlack.coerceIn(0, 254)
    val inWhite = params.levelsWhite.coerceIn(inBlack + 1, 255)
    val gamma = params.levelsGamma.coerceIn(0.2f, 3.0f)
    val invGamma = 1f / gamma
    val range = (inWhite - inBlack).toFloat()
    val lut = IntArray(256) { i ->
      val norm = ((i - inBlack) / range).coerceIn(0f, 1f)
      (norm.pow(invGamma) * 255f).roundToInt().coerceIn(0, 255)
    }
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      val r = lut[(p ushr 16) and 0xFF]
      val g = lut[(p ushr 8) and 0xFF]
      val b = lut[p and 0xFF]
      a or (r shl 16) or (g shl 8) or b
    }
  }

  private fun boxBlur3Pass(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
    val r = max(1, (radius * 0.6f).roundToInt())
    var curr = src.copyOf()
    val tmp = IntArray(w * h)
    repeat(3) {
      boxBlurH(curr, tmp, w, h, r)
      boxBlurV(tmp, curr, w, h, r)
    }
    return curr
  }

  private fun boxBlurH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (y in 0 until h) {
      val row = y * w
      var sumA = 0
      var sumR = 0
      var sumG = 0
      var sumB = 0
      for (i in -r..r) {
        val p = src[row + i.coerceIn(0, w - 1)]
        sumA += (p ushr 24) and 0xFF
        sumR += (p ushr 16) and 0xFF
        sumG += (p ushr 8) and 0xFF
        sumB += p and 0xFF
      }
      for (x in 0 until w) {
        dst[row + x] =
          ((sumA / div) shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
        val pOut = src[row + (x - r).coerceIn(0, w - 1)]
        val pIn = src[row + (x + r + 1).coerceIn(0, w - 1)]
        sumA += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
        sumR += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
        sumG += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
        sumB += (pIn and 0xFF) - (pOut and 0xFF)
      }
    }
  }

  private fun boxBlurV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (x in 0 until w) {
      var sumA = 0
      var sumR = 0
      var sumG = 0
      var sumB = 0
      for (i in -r..r) {
        val p = src[i.coerceIn(0, h - 1) * w + x]
        sumA += (p ushr 24) and 0xFF
        sumR += (p ushr 16) and 0xFF
        sumG += (p ushr 8) and 0xFF
        sumB += p and 0xFF
      }
      for (y in 0 until h) {
        dst[y * w + x] =
          ((sumA / div) shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
        val pOut = src[(y - r).coerceIn(0, h - 1) * w + x]
        val pIn = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
        sumA += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
        sumR += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
        sumG += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
        sumB += (pIn and 0xFF) - (pOut and 0xFF)
      }
    }
  }

  private fun applyUnsharpMask(src: IntArray, w: Int, h: Int, amount: Float): IntArray {
    val blurred = boxBlur3Pass(src, w, h, 2)
    return IntArray(src.size) { i ->
      val p = src[i]
      val b = blurred[i]
      val a = p and 0xFF000000.toInt()
      val r = (((p ushr 16) and 0xFF) + (((p ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)) * amount)
        .roundToInt()
        .coerceIn(0, 255)
      val g = (((p ushr 8) and 0xFF) + (((p ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)) * amount)
        .roundToInt()
        .coerceIn(0, 255)
      val bl = ((p and 0xFF) + ((p and 0xFF) - (b and 0xFF)) * amount)
        .roundToInt()
        .coerceIn(0, 255)
      a or (r shl 16) or (g shl 8) or bl
    }
  }

  private fun applySobelEdge(src: IntArray, w: Int, h: Int): IntArray {
    val luma = IntArray(src.size) { i ->
      val p = src[i]
      val r = (p ushr 16) and 0xFF
      val g = (p ushr 8) and 0xFF
      val b = p and 0xFF
      (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
    }
    val out = IntArray(src.size)
    for (y in 0 until h) {
      val ym1 = max(0, y - 1)
      val yp1 = min(h - 1, y + 1)
      for (x in 0 until w) {
        val xm1 = max(0, x - 1)
        val xp1 = min(w - 1, x + 1)
        val p00 = luma[ym1 * w + xm1]
        val p01 = luma[ym1 * w + x]
        val p02 = luma[ym1 * w + xp1]
        val p10 = luma[y * w + xm1]
        val p12 = luma[y * w + xp1]
        val p20 = luma[yp1 * w + xm1]
        val p21 = luma[yp1 * w + x]
        val p22 = luma[yp1 * w + xp1]

        val gx = -p00 + p02 - 2 * p10 + 2 * p12 - p20 + p22
        val gy = -p00 - 2 * p01 - p02 + p20 + 2 * p21 + p22
        val mag = sqrt((gx * gx + gy * gy).toFloat()).roundToInt().coerceIn(0, 255)
        val a = src[y * w + x] and 0xFF000000.toInt()
        out[y * w + x] = a or (mag shl 16) or (mag shl 8) or mag
      }
    }
    return out
  }

  private fun applyPixelize(src: IntArray, w: Int, h: Int, blockSize: Int): IntArray {
    val out = IntArray(src.size)
    var by = 0
    while (by < h) {
      val endY = min(h, by + blockSize)
      var bx = 0
      while (bx < w) {
        val endX = min(w, bx + blockSize)
        var sumA = 0L
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L
        for (y in by until endY) {
          val row = y * w
          for (x in bx until endX) {
            val p = src[row + x]
            sumA += (p ushr 24) and 0xFF
            sumR += (p ushr 16) and 0xFF
            sumG += (p ushr 8) and 0xFF
            sumB += p and 0xFF
            count++
          }
        }
        val avg = ((sumA / count).toInt() shl 24) or
          ((sumR / count).toInt() shl 16) or
          ((sumG / count).toInt() shl 8) or
          (sumB / count).toInt()
        for (y in by until endY) {
          val row = y * w
          for (x in bx until endX) {
            out[row + x] = avg
          }
        }
        bx += blockSize
      }
      by += blockSize
    }
    return out
  }

  private fun applyPosterize(src: IntArray, levels: Int): IntArray {
    val step = 255f / (levels - 1)
    val lut = IntArray(256) { i ->
      (((i / 255f) * (levels - 1)).roundToInt() * step).roundToInt().coerceIn(0, 255)
    }
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      a or (lut[(p ushr 16) and 0xFF] shl 16) or (lut[(p ushr 8) and 0xFF] shl 8) or lut[p and 0xFF]
    }
  }

  private fun applySepia(src: IntArray): IntArray {
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      val r = (p ushr 16) and 0xFF
      val g = (p ushr 8) and 0xFF
      val b = p and 0xFF
      val tr = (0.393f * r + 0.769f * g + 0.189f * b).roundToInt().coerceIn(0, 255)
      val tg = (0.349f * r + 0.686f * g + 0.168f * b).roundToInt().coerceIn(0, 255)
      val tb = (0.272f * r + 0.534f * g + 0.131f * b).roundToInt().coerceIn(0, 255)
      a or (tr shl 16) or (tg shl 8) or tb
    }
  }

  private fun applyVignette(src: IntArray, w: Int, h: Int, strength: Float): IntArray {
    val out = IntArray(src.size)
    val cx = w * 0.5f
    val cy = h * 0.5f
    val maxD = hypot(cx, cy).coerceAtLeast(1f)
    for (y in 0 until h) {
      val dy = y - cy
      val row = y * w
      for (x in 0 until w) {
        val dx = x - cx
        val norm = (hypot(dx, dy) / maxD).coerceIn(0f, 1f)
        val factor = (1f - strength * norm * norm).coerceIn(0f, 1f)
        val p = src[row + x]
        val a = p and 0xFF000000.toInt()
        val r = (((p ushr 16) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        val g = (((p ushr 8) and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        val b = ((p and 0xFF) * factor).roundToInt().coerceIn(0, 255)
        out[row + x] = a or (r shl 16) or (g shl 8) or b
      }
    }
    return out
  }

  private fun applyDesaturate(src: IntArray): IntArray {
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      val r = (p ushr 16) and 0xFF
      val g = (p ushr 8) and 0xFF
      val b = p and 0xFF
      val l = (0.2126f * r + 0.7152f * g + 0.0722f * b).roundToInt().coerceIn(0, 255)
      a or (l shl 16) or (l shl 8) or l
    }
  }

  private fun applyInvert(src: IntArray): IntArray {
    return IntArray(src.size) { i ->
      val p = src[i]
      val a = p and 0xFF000000.toInt()
      val r = 255 - ((p ushr 16) and 0xFF)
      val g = 255 - ((p ushr 8) and 0xFF)
      val b = 255 - (p and 0xFF)
      a or (r shl 16) or (g shl 8) or b
    }
  }
}
