package com.example.gimp.engine

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.RectF
import com.example.gimp.model.SelectionShape
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object SelectionEngine {

  fun hasActiveSelection(shape: SelectionShape): Boolean = shape !is SelectionShape.None

  fun buildMask(shape: SelectionShape, width: Int, height: Int): BooleanArray? {
    if (width <= 0 || height <= 0) return null
    return when (shape) {
      is SelectionShape.None -> null
      is SelectionShape.Rect -> {
        val l = min(shape.left, shape.right).toInt().coerceIn(0, width)
        val r = max(shape.left, shape.right).toInt().coerceIn(0, width)
        val t = min(shape.top, shape.bottom).toInt().coerceIn(0, height)
        val b = max(shape.top, shape.bottom).toInt().coerceIn(0, height)
        if (r <= l || b <= t) return null
        val mask = BooleanArray(width * height)
        for (y in t until b) {
          val rowOffset = y * width
          for (x in l until r) {
            mask[rowOffset + x] = true
          }
        }
        mask
      }
      is SelectionShape.Ellipse -> {
        val l = min(shape.left, shape.right)
        val r = max(shape.left, shape.right)
        val t = min(shape.top, shape.bottom)
        val b = max(shape.top, shape.bottom)
        val rx = (r - l) * 0.5f
        val ry = (b - t) * 0.5f
        if (rx < 1f || ry < 1f) return null
        val cx = (l + r) * 0.5f
        val cy = (t + b) * 0.5f
        val minX = l.toInt().coerceIn(0, width - 1)
        val maxX = r.toInt().coerceIn(0, width - 1)
        val minY = t.toInt().coerceIn(0, height - 1)
        val maxY = b.toInt().coerceIn(0, height - 1)
        val mask = BooleanArray(width * height)
        for (y in minY..maxY) {
          val dy = (y + 0.5f - cy) / ry
          val dy2 = dy * dy
          val rowOffset = y * width
          for (x in minX..maxX) {
            val dx = (x + 0.5f - cx) / rx
            if (dx * dx + dy2 <= 1f) {
              mask[rowOffset + x] = true
            }
          }
        }
        mask
      }
      is SelectionShape.Polygon -> {
        if (shape.points.size < 3) return null
        val mask = BooleanArray(width * height)
        val pts = shape.points
        var minY = height
        var maxY = 0
        for (p in pts) {
          minY = min(minY, p.y.toInt())
          maxY = max(maxY, p.y.toInt())
        }
        minY = minY.coerceIn(0, height - 1)
        maxY = maxY.coerceIn(0, height - 1)
        val intersections = FloatArray(pts.size)
        for (y in minY..maxY) {
          val py = y + 0.5f
          var count = 0
          var j = pts.size - 1
          for (i in pts.indices) {
            val yi = pts[i].y
            val yj = pts[j].y
            if ((yi < py && yj >= py) || (yj < py && yi >= py)) {
              intersections[count++] =
                pts[i].x + (py - yi) / (yj - yi) * (pts[j].x - pts[i].x)
            }
            j = i
          }
          intersections.sort(0, count)
          val rowOffset = y * width
          var k = 0
          while (k + 1 < count) {
            val startX = intersections[k].toInt().coerceIn(0, width - 1)
            val endX = intersections[k + 1].toInt().coerceIn(0, width - 1)
            for (x in startX..endX) {
              mask[rowOffset + x] = true
            }
            k += 2
          }
        }
        mask
      }
      is SelectionShape.Mask -> {
        if (shape.width == width && shape.height == height) {
          shape.mask
        } else {
          null
        }
      }
    }
  }

  fun buildClipPath(shape: SelectionShape): Path? {
    return when (shape) {
      is SelectionShape.None -> null
      is SelectionShape.Rect -> {
        val l = min(shape.left, shape.right)
        val r = max(shape.left, shape.right)
        val t = min(shape.top, shape.bottom)
        val b = max(shape.top, shape.bottom)
        if (r - l < 1f || b - t < 1f) null
        else Path().apply { addRect(l, t, r, b, Path.Direction.CW) }
      }
      is SelectionShape.Ellipse -> {
        val l = min(shape.left, shape.right)
        val r = max(shape.left, shape.right)
        val t = min(shape.top, shape.bottom)
        val b = max(shape.top, shape.bottom)
        if (r - l < 1f || b - t < 1f) null
        else Path().apply { addOval(RectF(l, t, r, b), Path.Direction.CW) }
      }
      is SelectionShape.Polygon -> {
        if (shape.points.size < 3) null
        else Path().apply {
          moveTo(shape.points[0].x, shape.points[0].y)
          for (i in 1 until shape.points.size) {
            lineTo(shape.points[i].x, shape.points[i].y)
          }
          close()
        }
      }
      is SelectionShape.Mask -> null
    }
  }

  fun invertSelection(shape: SelectionShape, width: Int, height: Int): SelectionShape {
    val current = buildMask(shape, width, height)
    if (current == null) {
      return SelectionShape.Rect(0f, 0f, width.toFloat(), height.toFloat())
    }
    val inverted = BooleanArray(width * height) { idx -> !current[idx] }
    var anyTrue = false
    for (b in inverted) {
      if (b) {
        anyTrue = true
        break
      }
    }
    return if (!anyTrue) {
      SelectionShape.None
    } else {
      SelectionShape.Mask(
        mask = inverted,
        width = width,
        height = height,
        boundsLeft = 0,
        boundsTop = 0,
        boundsRight = width,
        boundsBottom = height,
      )
    }
  }

  fun fuzzySelect(
    source: Bitmap,
    startX: Int,
    startY: Int,
    tolerance: Int,
  ): SelectionShape {
    val w = source.width
    val h = source.height
    if (startX !in 0 until w || startY !in 0 until h) return SelectionShape.None

    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    val seed = pixels[startY * w + startX]
    val sr = (seed ushr 16) and 0xFF
    val sg = (seed ushr 8) and 0xFF
    val sb = seed and 0xFF
    val sa = (seed ushr 24) and 0xFF

    val mask = BooleanArray(w * h)
    val queue = IntArray(w * h)
    var head = 0
    var tail = 0

    val startIdx = startY * w + startX
    mask[startIdx] = true
    queue[tail++] = startIdx

    var minX = startX
    var maxX = startX
    var minY = startY
    var maxY = startY

    while (head < tail) {
      val idx = queue[head++]
      val cx = idx % w
      val cy = idx / w
      if (cx < minX) minX = cx
      if (cx > maxX) maxX = cx
      if (cy < minY) minY = cy
      if (cy > maxY) maxY = cy

      // 4-neighbors
      if (cx > 0) {
        val n = idx - 1
        if (!mask[n] && colorMatch(pixels[n], sr, sg, sb, sa, tolerance)) {
          mask[n] = true
          queue[tail++] = n
        }
      }
      if (cx + 1 < w) {
        val n = idx + 1
        if (!mask[n] && colorMatch(pixels[n], sr, sg, sb, sa, tolerance)) {
          mask[n] = true
          queue[tail++] = n
        }
      }
      if (cy > 0) {
        val n = idx - w
        if (!mask[n] && colorMatch(pixels[n], sr, sg, sb, sa, tolerance)) {
          mask[n] = true
          queue[tail++] = n
        }
      }
      if (cy + 1 < h) {
        val n = idx + w
        if (!mask[n] && colorMatch(pixels[n], sr, sg, sb, sa, tolerance)) {
          mask[n] = true
          queue[tail++] = n
        }
      }
    }

    return SelectionShape.Mask(
      mask = mask,
      width = w,
      height = h,
      boundsLeft = minX,
      boundsTop = minY,
      boundsRight = maxX + 1,
      boundsBottom = maxY + 1,
    )
  }

  private fun colorMatch(
    pixel: Int,
    sr: Int,
    sg: Int,
    sb: Int,
    sa: Int,
    tolerance: Int,
  ): Boolean {
    val pa = (pixel ushr 24) and 0xFF
    val pr = (pixel ushr 16) and 0xFF
    val pg = (pixel ushr 8) and 0xFF
    val pb = pixel and 0xFF
    return abs(pr - sr) <= tolerance &&
      abs(pg - sg) <= tolerance &&
      abs(pb - sb) <= tolerance &&
      abs(pa - sa) <= tolerance
  }
}
