package com.example.gimp.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import com.example.gimp.model.SelectionShape
import com.example.gimp.model.ToolId
import com.example.gimp.model.ToolOptions
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

object RasterToolEngine {

  fun drawStrokeSegment(
    target: Bitmap,
    layerOffsetX: Float,
    layerOffsetY: Float,
    fromCanvas: Offset,
    toCanvas: Offset,
    tool: ToolId,
    color: Int,
    options: ToolOptions,
    lockAlpha: Boolean,
    selection: SelectionShape,
    selectionMask: BooleanArray?,
    canvasWidth: Int,
    canvasHeight: Int,
    cloneDelta: Offset? = null,
    cloneSourceBitmap: Bitmap? = null,
  ) {
    val fromLocal = Offset(fromCanvas.x - layerOffsetX, fromCanvas.y - layerOffsetY)
    val toLocal = Offset(toCanvas.x - layerOffsetX, toCanvas.y - layerOffsetY)

    if (tool == ToolId.CLONE_STAMP && cloneDelta != null && cloneSourceBitmap != null) {
      stampCloneSegment(
        target = target,
        source = cloneSourceBitmap,
        fromLocal = fromLocal,
        toLocal = toLocal,
        delta = cloneDelta,
        radius = (options.brushSize * 0.5f).coerceAtLeast(1f),
        opacity = options.brushOpacity,
        hardness = options.brushHardness,
        selectionMask = selectionMask,
        layerOffsetX = layerOffsetX,
        layerOffsetY = layerOffsetY,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
      )
      return
    }

    if (tool == ToolId.SMUDGE_BLUR) {
      smudgeSegment(
        target = target,
        fromLocal = fromLocal,
        toLocal = toLocal,
        radius = (options.brushSize * 0.5f).coerceAtLeast(2f),
        strength = options.smudgeStrength,
        selectionMask = selectionMask,
        layerOffsetX = layerOffsetX,
        layerOffsetY = layerOffsetY,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
      )
      return
    }

    // If selection is a complex pixel mask (Magic Wand / Inverted), draw via masked temporary or pixel blit
    if (selection is SelectionShape.Mask && selectionMask != null) {
      val working = target.copy(Bitmap.Config.ARGB_8888, true)
      renderCanvasStroke(
        bitmap = working,
        layerOffsetX = layerOffsetX,
        layerOffsetY = layerOffsetY,
        fromLocal = fromLocal,
        toLocal = toLocal,
        tool = tool,
        color = color,
        options = options,
        lockAlpha = lockAlpha,
        clipPath = null,
      )
      applyMaskedChanges(
        original = target,
        modified = working,
        mask = selectionMask,
        layerOffsetX = layerOffsetX,
        layerOffsetY = layerOffsetY,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
      )
      working.recycle()
      return
    }

    val clipPath = SelectionEngine.buildClipPath(selection)
    renderCanvasStroke(
      bitmap = target,
      layerOffsetX = layerOffsetX,
      layerOffsetY = layerOffsetY,
      fromLocal = fromLocal,
      toLocal = toLocal,
      tool = tool,
      color = color,
      options = options,
      lockAlpha = lockAlpha,
      clipPath = clipPath,
    )
  }

  private fun renderCanvasStroke(
    bitmap: Bitmap,
    layerOffsetX: Float,
    layerOffsetY: Float,
    fromLocal: Offset,
    toLocal: Offset,
    tool: ToolId,
    color: Int,
    options: ToolOptions,
    lockAlpha: Boolean,
    clipPath: android.graphics.Path?,
  ) {
    val canvas = Canvas(bitmap)
    if (clipPath != null) {
      val localPath = android.graphics.Path(clipPath)
      localPath.offset(-layerOffsetX, -layerOffsetY)
      canvas.clipPath(localPath)
    }

    val radius = (options.brushSize * 0.5f).coerceAtLeast(1f)
    val baseAlpha = (options.brushOpacity.coerceIn(0.01f, 1f) * 255f).roundToInt()

    when (tool) {
      ToolId.PENCIL -> {
        val paint = Paint().apply {
          isAntiAlias = false
          this.color = color
          alpha = baseAlpha
          style = Paint.Style.FILL
          strokeWidth = options.brushSize.coerceAtLeast(1f)
          strokeCap = Paint.Cap.ROUND
          strokeJoin = Paint.Join.ROUND
          if (lockAlpha) xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        if (fromLocal == toLocal) {
          canvas.drawCircle(toLocal.x, toLocal.y, radius, paint)
        } else {
          paint.style = Paint.Style.STROKE
          canvas.drawLine(fromLocal.x, fromLocal.y, toLocal.x, toLocal.y, paint)
        }
      }

      ToolId.BRUSH -> {
        val dist = hypot(toLocal.x - fromLocal.x, toLocal.y - fromLocal.y)
        val step = max(1f, radius * 0.28f)
        val steps = max(1, (dist / step).roundToInt())
        val hardness = options.brushHardness.coerceIn(0.05f, 1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          if (lockAlpha) xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }

        for (i in 0..steps) {
          val t = if (steps == 0) 1f else i.toFloat() / steps
          val cx = fromLocal.x + (toLocal.x - fromLocal.x) * t
          val cy = fromLocal.y + (toLocal.y - fromLocal.y) * t
          if (hardness >= 0.95f) {
            paint.shader = null
            paint.color = color
            paint.alpha = baseAlpha
          } else {
            val rgb = color and 0x00FFFFFF
            val centerColor = (baseAlpha shl 24) or rgb
            val edgeColor = rgb
            paint.shader = RadialGradient(
              cx,
              cy,
              radius,
              intArrayOf(centerColor, centerColor, edgeColor),
              floatArrayOf(0f, hardness * 0.85f, 1f),
              Shader.TileMode.CLAMP,
            )
          }
          canvas.drawCircle(cx, cy, radius, paint)
        }
      }

      ToolId.AIRBRUSH -> {
        val dist = hypot(toLocal.x - fromLocal.x, toLocal.y - fromLocal.y)
        val steps = max(1, (dist / max(2f, radius * 0.35f)).roundToInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          this.color = color
          alpha = max(12, (baseAlpha * 0.25f).roundToInt())
          if (lockAlpha) xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        val dotsPerStep = (radius * 1.4f).roundToInt().coerceIn(8, 42)
        val dotRadius = max(1f, radius * 0.08f)
        for (i in 0..steps) {
          val t = if (steps == 0) 1f else i.toFloat() / steps
          val cx = fromLocal.x + (toLocal.x - fromLocal.x) * t
          val cy = fromLocal.y + (toLocal.y - fromLocal.y) * t
          repeat(dotsPerStep) {
            val angle = Random.nextFloat() * (2f * Math.PI.toFloat())
            val r = radius * Random.nextFloat() * Random.nextFloat().let { kotlin.math.sqrt(it) }
            val dx = cx + kotlin.math.cos(angle) * r
            val dy = cy + kotlin.math.sin(angle) * r
            canvas.drawCircle(dx, dy, dotRadius, paint)
          }
        }
      }

      ToolId.ERASER -> {
        if (lockAlpha) return // Cannot erase alpha when alpha is locked
        val dist = hypot(toLocal.x - fromLocal.x, toLocal.y - fromLocal.y)
        val step = max(1f, radius * 0.25f)
        val steps = max(1, (dist / step).roundToInt())
        val hardness = options.brushHardness.coerceIn(0.05f, 1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
          xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        for (i in 0..steps) {
          val t = if (steps == 0) 1f else i.toFloat() / steps
          val cx = fromLocal.x + (toLocal.x - fromLocal.x) * t
          val cy = fromLocal.y + (toLocal.y - fromLocal.y) * t
          if (hardness >= 0.95f) {
            paint.shader = null
            paint.color = Color.argb(baseAlpha, 0, 0, 0)
          } else {
            paint.shader = RadialGradient(
              cx,
              cy,
              radius,
              intArrayOf(
                Color.argb(baseAlpha, 0, 0, 0),
                Color.argb(baseAlpha, 0, 0, 0),
                Color.argb(0, 0, 0, 0),
              ),
              floatArrayOf(0f, hardness * 0.8f, 1f),
              Shader.TileMode.CLAMP,
            )
          }
          canvas.drawCircle(cx, cy, radius, paint)
        }
      }

      else -> Unit
    }
  }

  private fun stampCloneSegment(
    target: Bitmap,
    source: Bitmap,
    fromLocal: Offset,
    toLocal: Offset,
    delta: Offset,
    radius: Float,
    opacity: Float,
    hardness: Float,
    selectionMask: BooleanArray?,
    layerOffsetX: Float,
    layerOffsetY: Float,
    canvasWidth: Int,
    canvasHeight: Int,
  ) {
    val tw = target.width
    val th = target.height
    val sw = source.width
    val sh = source.height
    val tPixels = IntArray(tw * th)
    target.getPixels(tPixels, 0, tw, 0, 0, tw, th)
    val sPixels = IntArray(sw * sh)
    source.getPixels(sPixels, 0, sw, 0, 0, sw, sh)

    val dist = hypot(toLocal.x - fromLocal.x, toLocal.y - fromLocal.y)
    val step = max(1f, radius * 0.35f)
    val steps = max(1, (dist / step).roundToInt())
    val ox = layerOffsetX.roundToInt()
    val oy = layerOffsetY.roundToInt()

    for (i in 0..steps) {
      val t = if (steps == 0) 1f else i.toFloat() / steps
      val cx = (fromLocal.x + (toLocal.x - fromLocal.x) * t).roundToInt()
      val cy = (fromLocal.y + (toLocal.y - fromLocal.y) * t).roundToInt()
      val rInt = radius.roundToInt().coerceAtLeast(1)

      val minY = max(0, cy - rInt)
      val maxY = min(th - 1, cy + rInt)
      val minX = max(0, cx - rInt)
      val maxX = min(tw - 1, cx + rInt)

      for (y in minY..maxY) {
        val canvasY = y + oy
        for (x in minX..maxX) {
          val canvasX = x + ox
          if (selectionMask != null) {
            if (canvasX !in 0 until canvasWidth || canvasY !in 0 until canvasHeight) continue
            if (!selectionMask[canvasY * canvasWidth + canvasX]) continue
          }
          val d = hypot((x - cx).toFloat(), (y - cy).toFloat())
          if (d > radius) continue

          val srcX = (x + delta.x).roundToInt()
          val srcY = (y + delta.y).roundToInt()
          if (srcX !in 0 until sw || srcY !in 0 until sh) continue

          val falloff = if (hardness >= 0.98f || d <= radius * hardness) 1f
          else 1f - ((d - radius * hardness) / (radius * (1f - hardness))).coerceIn(0f, 1f)
          val alphaFactor = (opacity * falloff).coerceIn(0f, 1f)

          val sp = sPixels[srcY * sw + srcX]
          val dp = tPixels[y * tw + x]
          tPixels[y * tw + x] = blendArgbOver(dp, sp, alphaFactor)
        }
      }
    }
    target.setPixels(tPixels, 0, tw, 0, 0, tw, th)
  }

  private fun smudgeSegment(
    target: Bitmap,
    fromLocal: Offset,
    toLocal: Offset,
    radius: Float,
    strength: Float,
    selectionMask: BooleanArray?,
    layerOffsetX: Float,
    layerOffsetY: Float,
    canvasWidth: Int,
    canvasHeight: Int,
  ) {
    val w = target.width
    val h = target.height
    val pixels = IntArray(w * h)
    target.getPixels(pixels, 0, w, 0, 0, w, h)

    val dx = toLocal.x - fromLocal.x
    val dy = toLocal.y - fromLocal.y
    val dist = hypot(dx, dy)
    if (dist < 0.5f) return

    val step = max(1f, radius * 0.35f)
    val steps = max(1, (dist / step).roundToInt())
    val ox = layerOffsetX.roundToInt()
    val oy = layerOffsetY.roundToInt()
    val rInt = radius.roundToInt().coerceAtLeast(2)

    val dirX = (dx / dist) * min(radius * 0.5f, dist)
    val dirY = (dy / dist) * min(radius * 0.5f, dist)

    for (i in 0..steps) {
      val t = i.toFloat() / steps
      val cx = (fromLocal.x + dx * t).roundToInt()
      val cy = (fromLocal.y + dy * t).roundToInt()

      val minY = max(0, cy - rInt)
      val maxY = min(h - 1, cy + rInt)
      val minX = max(0, cx - rInt)
      val maxX = min(w - 1, cx + rInt)

      for (y in minY..maxY) {
        val canvasY = y + oy
        for (x in minX..maxX) {
          val canvasX = x + ox
          if (selectionMask != null) {
            if (canvasX !in 0 until canvasWidth || canvasY !in 0 until canvasHeight) continue
            if (!selectionMask[canvasY * canvasWidth + canvasX]) continue
          }
          val d = hypot((x - cx).toFloat(), (y - cy).toFloat())
          if (d > radius) continue

          val sampleX = (x - dirX).roundToInt().coerceIn(0, w - 1)
          val sampleY = (y - dirY).roundToInt().coerceIn(0, h - 1)
          val src = pixels[sampleY * w + sampleX]
          val dst = pixels[y * w + x]
          val falloff = (1f - d / radius) * strength
          pixels[y * w + x] = lerpArgb(dst, src, falloff.coerceIn(0f, 0.9f))
        }
      }
    }
    target.setPixels(pixels, 0, w, 0, 0, w, h)
  }

  fun bucketFill(
    target: Bitmap,
    layerOffsetX: Float,
    layerOffsetY: Float,
    canvasPoint: Offset,
    fillColor: Int,
    tolerance: Int,
    contiguous: Boolean,
    lockAlpha: Boolean,
    selectionMask: BooleanArray?,
    canvasWidth: Int,
    canvasHeight: Int,
  ) {
    val lx = (canvasPoint.x - layerOffsetX).roundToInt()
    val ly = (canvasPoint.y - layerOffsetY).roundToInt()
    val w = target.width
    val h = target.height
    if (lx !in 0 until w || ly !in 0 until h) return

    val ox = layerOffsetX.roundToInt()
    val oy = layerOffsetY.roundToInt()
    if (selectionMask != null) {
      val cx = lx + ox
      val cy = ly + oy
      if (cx !in 0 until canvasWidth || cy !in 0 until canvasHeight || !selectionMask[cy * canvasWidth + cx]) {
        return
      }
    }

    val pixels = IntArray(w * h)
    target.getPixels(pixels, 0, w, 0, 0, w, h)
    val seed = pixels[ly * w + lx]
    if (seed == fillColor) return

    val sr = (seed ushr 16) and 0xFF
    val sg = (seed ushr 8) and 0xFF
    val sb = seed and 0xFF
    val sa = (seed ushr 24) and 0xFF

    fun canFillPixel(x: Int, y: Int, p: Int): Boolean {
      if (selectionMask != null) {
        val cx = x + ox
        val cy = y + oy
        if (cx !in 0 until canvasWidth || cy !in 0 until canvasHeight) return false
        if (!selectionMask[cy * canvasWidth + cx]) return false
      }
      val pa = (p ushr 24) and 0xFF
      if (lockAlpha && pa == 0) return false
      val pr = (p ushr 16) and 0xFF
      val pg = (p ushr 8) and 0xFF
      val pb = p and 0xFF
      return abs(pr - sr) <= tolerance &&
        abs(pg - sg) <= tolerance &&
        abs(pb - sb) <= tolerance &&
        abs(pa - sa) <= tolerance
    }

    fun writePixel(idx: Int) {
      if (lockAlpha) {
        val origAlpha = (pixels[idx] ushr 24) and 0xFF
        pixels[idx] = (origAlpha shl 24) or (fillColor and 0x00FFFFFF)
      } else {
        pixels[idx] = fillColor
      }
    }

    if (!contiguous) {
      for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
          val idx = row + x
          if (canFillPixel(x, y, pixels[idx])) {
            writePixel(idx)
          }
        }
      }
      target.setPixels(pixels, 0, w, 0, 0, w, h)
      return
    }

    val visited = BooleanArray(w * h)
    val queue = IntArray(w * h)
    var head = 0
    var tail = 0
    val startIdx = ly * w + lx
    visited[startIdx] = true
    queue[tail++] = startIdx

    while (head < tail) {
      val idx = queue[head++]
      val x = idx % w
      val y = idx / w
      writePixel(idx)

      if (x > 0) {
        val n = idx - 1
        if (!visited[n] && canFillPixel(x - 1, y, pixels[n])) {
          visited[n] = true
          queue[tail++] = n
        }
      }
      if (x + 1 < w) {
        val n = idx + 1
        if (!visited[n] && canFillPixel(x + 1, y, pixels[n])) {
          visited[n] = true
          queue[tail++] = n
        }
      }
      if (y > 0) {
        val n = idx - w
        if (!visited[n] && canFillPixel(x, y - 1, pixels[n])) {
          visited[n] = true
          queue[tail++] = n
        }
      }
      if (y + 1 < h) {
        val n = idx + w
        if (!visited[n] && canFillPixel(x, y + 1, pixels[n])) {
          visited[n] = true
          queue[tail++] = n
        }
      }
    }
    target.setPixels(pixels, 0, w, 0, 0, w, h)
  }

  fun drawGradient(
    target: Bitmap,
    layerOffsetX: Float,
    layerOffsetY: Float,
    startCanvas: Offset,
    endCanvas: Offset,
    fgColor: Int,
    bgColor: Int,
    radial: Boolean,
    opacity: Float,
    lockAlpha: Boolean,
    selection: SelectionShape,
    selectionMask: BooleanArray?,
    canvasWidth: Int,
    canvasHeight: Int,
  ) {
    val sLocal = Offset(startCanvas.x - layerOffsetX, startCanvas.y - layerOffsetY)
    val eLocal = Offset(endCanvas.x - layerOffsetX, endCanvas.y - layerOffsetY)
    val dist = hypot(eLocal.x - sLocal.x, eLocal.y - sLocal.y).coerceAtLeast(1f)

    val working = if (selection is SelectionShape.Mask && selectionMask != null) {
      target.copy(Bitmap.Config.ARGB_8888, true)
    } else {
      target
    }

    val canvas = Canvas(working)
    val clipPath = SelectionEngine.buildClipPath(selection)
    if (clipPath != null) {
      val localPath = android.graphics.Path(clipPath)
      localPath.offset(-layerOffsetX, -layerOffsetY)
      canvas.clipPath(localPath)
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()
      if (lockAlpha) xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
      shader = if (radial) {
        RadialGradient(
          sLocal.x,
          sLocal.y,
          dist,
          fgColor,
          bgColor,
          Shader.TileMode.CLAMP,
        )
      } else {
        LinearGradient(
          sLocal.x,
          sLocal.y,
          eLocal.x,
          eLocal.y,
          fgColor,
          bgColor,
          Shader.TileMode.CLAMP,
        )
      }
    }
    canvas.drawRect(0f, 0f, working.width.toFloat(), working.height.toFloat(), paint)

    if (working !== target && selectionMask != null) {
      applyMaskedChanges(
        original = target,
        modified = working,
        mask = selectionMask,
        layerOffsetX = layerOffsetX,
        layerOffsetY = layerOffsetY,
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
      )
      working.recycle()
    }
  }

  fun drawTextOnLayer(
    target: Bitmap,
    layerOffsetX: Float,
    layerOffsetY: Float,
    canvasPoint: Offset,
    text: String,
    fontSize: Float,
    color: Int,
    bold: Boolean = true,
  ) {
    if (text.isBlank()) return
    val canvas = Canvas(target)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.color = color
      textSize = fontSize.coerceIn(12f, 320f)
      typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
      style = Paint.Style.FILL
    }
    val lx = canvasPoint.x - layerOffsetX
    val ly = canvasPoint.y - layerOffsetY
    val lines = text.split('\n')
    val lineHeight = paint.fontSpacing
    lines.forEachIndexed { idx, line ->
      canvas.drawText(line, lx, ly + idx * lineHeight, paint)
    }
  }

  fun cropBitmap(
    source: Bitmap,
    layerOffsetX: Float,
    layerOffsetY: Float,
    cropRect: Rect,
  ): Bitmap {
    val w = cropRect.width().coerceAtLeast(1)
    val h = cropRect.height().coerceAtLeast(1)
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawBitmap(source, layerOffsetX - cropRect.left, layerOffsetY - cropRect.top, null)
    return out
  }

  fun rotateBitmap90(source: Bitmap, clockwise: Boolean): Bitmap {
    val matrix = Matrix().apply { postRotate(if (clockwise) 90f else -90f) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
  }

  fun flipBitmap(source: Bitmap, horizontal: Boolean): Bitmap {
    val matrix = Matrix().apply {
      if (horizontal) postScale(-1f, 1f, source.width / 2f, source.height / 2f)
      else postScale(1f, -1f, source.width / 2f, source.height / 2f)
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
  }

  private fun applyMaskedChanges(
    original: Bitmap,
    modified: Bitmap,
    mask: BooleanArray,
    layerOffsetX: Float,
    layerOffsetY: Float,
    canvasWidth: Int,
    canvasHeight: Int,
  ) {
    val w = original.width
    val h = original.height
    val origPixels = IntArray(w * h)
    val modPixels = IntArray(w * h)
    original.getPixels(origPixels, 0, w, 0, 0, w, h)
    modified.getPixels(modPixels, 0, w, 0, 0, w, h)

    val ox = layerOffsetX.roundToInt()
    val oy = layerOffsetY.roundToInt()

    for (y in 0 until h) {
      val cy = y + oy
      if (cy !in 0 until canvasHeight) continue
      val row = y * w
      val cRow = cy * canvasWidth
      for (x in 0 until w) {
        val cx = x + ox
        if (cx in 0 until canvasWidth && mask[cRow + cx]) {
          origPixels[row + x] = modPixels[row + x]
        }
      }
    }
    original.setPixels(origPixels, 0, w, 0, 0, w, h)
  }

  private fun blendArgbOver(dst: Int, src: Int, alphaScale: Float): Int {
    val sa = (((src ushr 24) and 0xFF) / 255f) * alphaScale
    if (sa <= 0.001f) return dst
    val da = ((dst ushr 24) and 0xFF) / 255f
    val sr = (src ushr 16) and 0xFF
    val sg = (src ushr 8) and 0xFF
    val sb = src and 0xFF
    val dr = (dst ushr 16) and 0xFF
    val dg = (dst ushr 8) and 0xFF
    val db = dst and 0xFF

    val outA = (sa + da * (1f - sa)).coerceIn(0f, 1f)
    val inv = 1f - sa
    val outR = (sr * sa + dr * inv).roundToInt().coerceIn(0, 255)
    val outG = (sg * sa + dg * inv).roundToInt().coerceIn(0, 255)
    val outB = (sb * sa + db * inv).roundToInt().coerceIn(0, 255)
    return ((outA * 255f).roundToInt() shl 24) or (outR shl 16) or (outG shl 8) or outB
  }

  private fun lerpArgb(a: Int, b: Int, t: Float): Int {
    val inv = 1f - t
    val aa = ((a ushr 24) and 0xFF)
    val ar = ((a ushr 16) and 0xFF)
    val ag = ((a ushr 8) and 0xFF)
    val ab = (a and 0xFF)

    val ba = ((b ushr 24) and 0xFF)
    val br = ((b ushr 16) and 0xFF)
    val bg = ((b ushr 8) and 0xFF)
    val bb = (b and 0xFF)

    val oa = (aa * inv + ba * t).roundToInt().coerceIn(0, 255)
    val or = (ar * inv + br * t).roundToInt().coerceIn(0, 255)
    val og = (ag * inv + bg * t).roundToInt().coerceIn(0, 255)
    val ob = (ab * inv + bb * t).roundToInt().coerceIn(0, 255)
    return (oa shl 24) or (or shl 16) or (og shl 8) or ob
  }
}
