package com.example.gimp.ui

import android.graphics.Rect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.gimp.model.HistogramData
import com.example.gimp.model.SelectionShape
import com.example.gimp.model.ToolId
import com.example.gimp.viewmodel.GimpUiState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun StudioCanvasViewport(
  state: GimpUiState,
  clonePickMode: Boolean,
  onCloneSourcePicked: (Offset) -> Unit,
  onBeginStroke: (Offset) -> Unit,
  onContinueStroke: (Offset) -> Unit,
  onEndStroke: () -> Unit,
  onMoveLayer: (Float, Float, Boolean) -> Unit,
  onSelectionComplete: (SelectionShape) -> Unit,
  onFuzzySelect: (Offset) -> Unit,
  onBucketFill: (Offset) -> Unit,
  onGradientComplete: (Offset, Offset) -> Unit,
  onEyedropper: (Offset) -> Unit,
  onTextTap: (Offset) -> Unit,
  onCropChanged: (Rect) -> Unit,
  modifier: Modifier = Modifier,
) {
  var userZoom by remember(state.canvasWidth, state.canvasHeight) { mutableFloatStateOf(1f) }
  var panOffset by remember(state.canvasWidth, state.canvasHeight) { mutableStateOf(Offset.Zero) }

  var dragStartCanvas by remember { mutableStateOf<Offset?>(null) }
  var dragCurrentCanvas by remember { mutableStateOf<Offset?>(null) }
  val lassoPoints = remember { mutableStateListOf<Offset>() }

  val infiniteTransition = rememberInfiniteTransition(label = "ants")
  val antsPhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 20f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 700, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "antsPhase",
  )

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .clipToBounds()
      .testTag("studio_canvas_viewport"),
  ) {
    val vpW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val vpH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val pad = 32f
    val fitScale = min(
      (vpW - pad) / state.canvasWidth.coerceAtLeast(1),
      (vpH - pad) / state.canvasHeight.coerceAtLeast(1),
    ).coerceAtLeast(0.05f)
    val totalScale = fitScale * userZoom
    val vpCenter = Offset(vpW * 0.5f, vpH * 0.5f)
    val canvasHalf = Offset(state.canvasWidth * 0.5f, state.canvasHeight * 0.5f)

    fun screenToCanvas(screen: Offset): Offset {
      return (screen - vpCenter - panOffset) / totalScale + canvasHalf
    }

    fun canvasToScreen(canvasPt: Offset): Offset {
      return (canvasPt - canvasHalf) * totalScale + vpCenter + panOffset
    }

    val displayBitmap = state.filterPreviewComposite ?: state.compositeBitmap
    val imageBitmap = remember(displayBitmap, state.renderTick) {
      displayBitmap?.asImageBitmap()
    }

    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(
          state.activeTool,
          state.canvasWidth,
          state.canvasHeight,
          clonePickMode,
          totalScale,
          panOffset,
        ) {
          awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            var wasMultiTouch = false
            var lastSingleScreen = firstDown.position
            var startCanvas = screenToCanvas(firstDown.position)
            var currentCanvas = startCanvas
            var movedLayer = false

            val isDrawingTool = state.activeTool in setOf(
              ToolId.BRUSH,
              ToolId.PENCIL,
              ToolId.AIRBRUSH,
              ToolId.ERASER,
              ToolId.SMUDGE_BLUR,
              ToolId.CLONE_STAMP,
            )

            if (state.activeTool != ToolId.PAN_ZOOM) {
              when {
                state.activeTool == ToolId.CLONE_STAMP && clonePickMode -> {
                  onCloneSourcePicked(startCanvas)
                }
                isDrawingTool -> {
                  onBeginStroke(startCanvas)
                }
                state.activeTool == ToolId.EYEDROPPER -> {
                  onEyedropper(startCanvas)
                }
                state.activeTool == ToolId.RECT_SELECT ||
                  state.activeTool == ToolId.ELLIPSE_SELECT ||
                  state.activeTool == ToolId.GRADIENT ||
                  state.activeTool == ToolId.CROP -> {
                  dragStartCanvas = startCanvas
                  dragCurrentCanvas = startCanvas
                }
                state.activeTool == ToolId.LASSO_SELECT -> {
                  lassoPoints.clear()
                  lassoPoints.add(startCanvas)
                }
              }
            }

            while (true) {
              val event = awaitPointerEvent()
              val pressed = event.changes.filter { it.pressed }
              if (pressed.isEmpty()) break

              if (pressed.size >= 2 || state.activeTool == ToolId.PAN_ZOOM) {
                if (!wasMultiTouch && pressed.size >= 2) {
                  wasMultiTouch = true
                  if (isDrawingTool) onEndStroke()
                  dragStartCanvas = null
                  dragCurrentCanvas = null
                  lassoPoints.clear()
                }
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                val centroid = event.calculateCentroid(useCurrent = true)
                val prevZoom = userZoom
                val nextZoom = (prevZoom * zoomChange).coerceIn(0.25f, 10f)
                val zoomFactor = nextZoom / prevZoom
                panOffset =
                  (panOffset + panChange) + (vpCenter + panOffset - centroid) * (zoomFactor - 1f)
                userZoom = nextZoom
                event.changes.forEach { if (it.positionChanged()) it.consume() }
              } else if (!wasMultiTouch) {
                val change = pressed.first()
                val screenPos = change.position
                currentCanvas = screenToCanvas(screenPos)
                change.consume()

                when {
                  state.activeTool == ToolId.CLONE_STAMP && clonePickMode -> {
                    onCloneSourcePicked(currentCanvas)
                  }
                  isDrawingTool -> {
                    onContinueStroke(currentCanvas)
                  }
                  state.activeTool == ToolId.MOVE -> {
                    val deltaScreen = screenPos - lastSingleScreen
                    val dx = deltaScreen.x / totalScale
                    val dy = deltaScreen.y / totalScale
                    if (abs(dx) > 0.01f || abs(dy) > 0.01f) {
                      onMoveLayer(dx, dy, false)
                      movedLayer = true
                    }
                  }
                  state.activeTool == ToolId.EYEDROPPER -> {
                    onEyedropper(currentCanvas)
                  }
                  state.activeTool == ToolId.RECT_SELECT ||
                    state.activeTool == ToolId.ELLIPSE_SELECT ||
                    state.activeTool == ToolId.GRADIENT -> {
                    dragCurrentCanvas = currentCanvas
                  }
                  state.activeTool == ToolId.CROP -> {
                    dragCurrentCanvas = currentCanvas
                    val s = dragStartCanvas
                    if (s != null) {
                      val l = min(s.x, currentCanvas.x).roundToInt()
                      val t = min(s.y, currentCanvas.y).roundToInt()
                      val r = max(s.x, currentCanvas.x).roundToInt()
                      val b = max(s.y, currentCanvas.y).roundToInt()
                      if (r - l >= 16 && b - t >= 16) {
                        onCropChanged(Rect(l, t, r, b))
                      }
                    }
                  }
                  state.activeTool == ToolId.LASSO_SELECT -> {
                    val last = lassoPoints.lastOrNull()
                    if (last == null || (currentCanvas - last).getDistance() > 4f / totalScale) {
                      lassoPoints.add(currentCanvas)
                    }
                  }
                }
                lastSingleScreen = screenPos
              }
            }

            if (!wasMultiTouch && state.activeTool != ToolId.PAN_ZOOM) {
              when {
                state.activeTool == ToolId.CLONE_STAMP && clonePickMode -> Unit
                isDrawingTool -> onEndStroke()
                state.activeTool == ToolId.MOVE && movedLayer -> onMoveLayer(0f, 0f, true)
                state.activeTool == ToolId.RECT_SELECT -> {
                  val s = dragStartCanvas
                  val e = dragCurrentCanvas
                  if (s != null && e != null && abs(e.x - s.x) > 4f && abs(e.y - s.y) > 4f) {
                    onSelectionComplete(
                      SelectionShape.Rect(
                        min(s.x, e.x),
                        min(s.y, e.y),
                        max(s.x, e.x),
                        max(s.y, e.y),
                      ),
                    )
                  }
                }
                state.activeTool == ToolId.ELLIPSE_SELECT -> {
                  val s = dragStartCanvas
                  val e = dragCurrentCanvas
                  if (s != null && e != null && abs(e.x - s.x) > 4f && abs(e.y - s.y) > 4f) {
                    onSelectionComplete(
                      SelectionShape.Ellipse(
                        min(s.x, e.x),
                        min(s.y, e.y),
                        max(s.x, e.x),
                        max(s.y, e.y),
                      ),
                    )
                  }
                }
                state.activeTool == ToolId.LASSO_SELECT -> {
                  if (lassoPoints.size >= 3) {
                    onSelectionComplete(SelectionShape.Polygon(lassoPoints.toList()))
                  }
                }
                state.activeTool == ToolId.FUZZY_SELECT -> {
                  onFuzzySelect(currentCanvas)
                }
                state.activeTool == ToolId.BUCKET_FILL -> {
                  onBucketFill(currentCanvas)
                }
                state.activeTool == ToolId.GRADIENT -> {
                  val s = dragStartCanvas
                  val e = dragCurrentCanvas
                  if (s != null && e != null && (e - s).getDistance() > 3f) {
                    onGradientComplete(s, e)
                  }
                }
                state.activeTool == ToolId.TEXT -> {
                  onTextTap(currentCanvas)
                }
              }
            }
            dragStartCanvas = null
            dragCurrentCanvas = null
            lassoPoints.clear()
          }
        },
    ) {
      val topLeft = canvasToScreen(Offset.Zero)
      val bottomRight = canvasToScreen(Offset(state.canvasWidth.toFloat(), state.canvasHeight.toFloat()))
      val destSize = Size(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)

      // 1. Checkerboard background clipped to canvas bounds
      clipRect(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y) {
        val tile = 22f
        val cols = ((destSize.width) / tile).toInt() + 2
        val rows = ((destSize.height) / tile).toInt() + 2
        drawRect(Color(0xFF2B303A), topLeft = topLeft, size = destSize)
        for (r in 0 until rows) {
          for (c in 0 until cols) {
            if ((r + c) % 2 == 0) {
              drawRect(
                color = Color(0xFF3A404D),
                topLeft = Offset(topLeft.x + c * tile, topLeft.y + r * tile),
                size = Size(tile, tile),
              )
            }
          }
        }
      }

      // 2. Composite Raster Bitmap
      if (imageBitmap != null) {
        drawImage(
          image = imageBitmap,
          dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
          dstSize = IntSize(destSize.width.roundToInt().coerceAtLeast(1), destSize.height.roundToInt().coerceAtLeast(1)),
          filterQuality = if (totalScale >= 2f) FilterQuality.None else FilterQuality.Low,
        )
      }

      // Canvas hairline frame
      drawRect(
        color = Color(0xFF475569),
        topLeft = topLeft,
        size = destSize,
        style = Stroke(width = 1.5f),
      )

      // 3. Active layer boundary guide when Move tool active
      if (state.activeTool == ToolId.MOVE) {
        state.activeLayer?.let { layer ->
          val lTopLeft = canvasToScreen(Offset(layer.offsetX, layer.offsetY))
          val lBottomRight = canvasToScreen(
            Offset(layer.offsetX + layer.bitmap.width, layer.offsetY + layer.bitmap.height),
          )
          drawRect(
            color = Color(0xFFF59E0B),
            topLeft = lTopLeft,
            size = Size(lBottomRight.x - lTopLeft.x, lBottomRight.y - lTopLeft.y),
            style = Stroke(
              width = 2f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), antsPhase),
            ),
          )
        }
      }

      // 4. Selection Marquee (marching ants)
      val antsStroke = Stroke(
        width = 2f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), antsPhase),
      )
      val antsBgStroke = Stroke(width = 2f)

      when (val sel = state.selection) {
        is SelectionShape.Rect -> {
          val p1 = canvasToScreen(Offset(sel.left, sel.top))
          val p2 = canvasToScreen(Offset(sel.right, sel.bottom))
          val sz = Size(p2.x - p1.x, p2.y - p1.y)
          drawRect(Color.Black, topLeft = p1, size = sz, style = antsBgStroke)
          drawRect(Color.White, topLeft = p1, size = sz, style = antsStroke)
        }
        is SelectionShape.Ellipse -> {
          val p1 = canvasToScreen(Offset(sel.left, sel.top))
          val p2 = canvasToScreen(Offset(sel.right, sel.bottom))
          val sz = Size(p2.x - p1.x, p2.y - p1.y)
          drawOval(Color.Black, topLeft = p1, size = sz, style = antsBgStroke)
          drawOval(Color.White, topLeft = p1, size = sz, style = antsStroke)
        }
        is SelectionShape.Polygon -> {
          if (sel.points.size >= 2) {
            val path = Path().apply {
              val first = canvasToScreen(sel.points.first())
              moveTo(first.x, first.y)
              for (i in 1 until sel.points.size) {
                val pt = canvasToScreen(sel.points[i])
                lineTo(pt.x, pt.y)
              }
              close()
            }
            drawPath(path, Color.Black, style = antsBgStroke)
            drawPath(path, Color.White, style = antsStroke)
          }
        }
        is SelectionShape.Mask -> {
          val p1 = canvasToScreen(Offset(sel.boundsLeft.toFloat(), sel.boundsTop.toFloat()))
          val p2 = canvasToScreen(Offset(sel.boundsRight.toFloat(), sel.boundsBottom.toFloat()))
          val sz = Size(p2.x - p1.x, p2.y - p1.y)
          drawRect(Color(0x2238BDF8), topLeft = p1, size = sz)
          drawRect(Color.Black, topLeft = p1, size = sz, style = antsBgStroke)
          drawRect(Color(0xFF38BDF8), topLeft = p1, size = sz, style = antsStroke)
        }
        SelectionShape.None -> Unit
      }

      // 5. Live Drag Previews (Selection drag, Lasso trace, Gradient line)
      val dStart = dragStartCanvas
      val dCurr = dragCurrentCanvas
      if (dStart != null && dCurr != null) {
        val p1 = canvasToScreen(Offset(min(dStart.x, dCurr.x), min(dStart.y, dCurr.y)))
        val p2 = canvasToScreen(Offset(max(dStart.x, dCurr.x), max(dStart.y, dCurr.y)))
        val sz = Size(p2.x - p1.x, p2.y - p1.y)
        when (state.activeTool) {
          ToolId.RECT_SELECT -> drawRect(Color(0xFF38BDF8), topLeft = p1, size = sz, style = Stroke(2f))
          ToolId.ELLIPSE_SELECT -> drawOval(Color(0xFF38BDF8), topLeft = p1, size = sz, style = Stroke(2f))
          ToolId.GRADIENT -> {
            val sPt = canvasToScreen(dStart)
            val ePt = canvasToScreen(dCurr)
            drawLine(Color.Black, sPt, ePt, strokeWidth = 4f)
            drawLine(Color(0xFF38BDF8), sPt, ePt, strokeWidth = 2f)
            drawCircle(Color(0xFF38BDF8), radius = 8f, center = sPt)
            drawCircle(Color(0xFFF59E0B), radius = 8f, center = ePt)
          }
          else -> Unit
        }
      }

      if (lassoPoints.size >= 2) {
        val path = Path().apply {
          val first = canvasToScreen(lassoPoints.first())
          moveTo(first.x, first.y)
          for (i in 1 until lassoPoints.size) {
            val pt = canvasToScreen(lassoPoints[i])
            lineTo(pt.x, pt.y)
          }
        }
        drawPath(path, Color(0xFF38BDF8), style = Stroke(2.5f))
      }

      // 6. Crop Frame Overlay
      if (state.activeTool == ToolId.CROP) {
        state.cropRect?.let { cr ->
          val c1 = canvasToScreen(Offset(cr.left.toFloat(), cr.top.toFloat()))
          val c2 = canvasToScreen(Offset(cr.right.toFloat(), cr.bottom.toFloat()))
          // Dim outer canvas regions
          drawRect(Color(0x88000000), topLeft = topLeft, size = Size(destSize.width, max(0f, c1.y - topLeft.y)))
          drawRect(
            Color(0x88000000),
            topLeft = Offset(topLeft.x, c2.y),
            size = Size(destSize.width, max(0f, bottomRight.y - c2.y)),
          )
          drawRect(
            Color(0x88000000),
            topLeft = Offset(topLeft.x, c1.y),
            size = Size(max(0f, c1.x - topLeft.x), max(0f, c2.y - c1.y)),
          )
          drawRect(
            Color(0x88000000),
            topLeft = Offset(c2.x, c1.y),
            size = Size(max(0f, bottomRight.x - c2.x), max(0f, c2.y - c1.y)),
          )
          val cw = c2.x - c1.x
          val ch = c2.y - c1.y
          drawRect(Color(0xFFF59E0B), topLeft = c1, size = Size(cw, ch), style = Stroke(2.5f))
          // Rule of thirds
          drawLine(Color(0x66FFFFFF), Offset(c1.x + cw / 3f, c1.y), Offset(c1.x + cw / 3f, c2.y), 1f)
          drawLine(Color(0x66FFFFFF), Offset(c1.x + 2f * cw / 3f, c1.y), Offset(c1.x + 2f * cw / 3f, c2.y), 1f)
          drawLine(Color(0x66FFFFFF), Offset(c1.x, c1.y + ch / 3f), Offset(c2.x, c1.y + ch / 3f), 1f)
          drawLine(Color(0x66FFFFFF), Offset(c1.x, c1.y + 2f * ch / 3f), Offset(c2.x, c1.y + 2f * ch / 3f), 1f)
        }
      }

      // 7. Clone Stamp Source Crosshair
      if (state.activeTool == ToolId.CLONE_STAMP) {
        state.cloneSourceCanvas?.let { srcPt ->
          val sp = canvasToScreen(srcPt)
          val r = (state.toolOptions.brushSize * 0.5f * totalScale).coerceIn(8f, 80f)
          drawCircle(Color(0xFF38BDF8), radius = r, center = sp, style = Stroke(2f))
          drawLine(Color(0xFF38BDF8), Offset(sp.x - 10f, sp.y), Offset(sp.x + 10f, sp.y), 2f)
          drawLine(Color(0xFF38BDF8), Offset(sp.x, sp.y - 10f), Offset(sp.x, sp.y + 10f), 2f)
        }
      }

      // 8. Active Brush Cursor Ring
      state.cursorCanvasPos?.let { pos ->
        if (state.activeTool in setOf(ToolId.BRUSH, ToolId.PENCIL, ToolId.AIRBRUSH, ToolId.ERASER, ToolId.SMUDGE_BLUR, ToolId.CLONE_STAMP)) {
          val sp = canvasToScreen(pos)
          val r = (state.toolOptions.brushSize * 0.5f * totalScale).coerceAtLeast(4f)
          drawCircle(Color.Black, radius = r, center = sp, style = Stroke(2.5f))
          drawCircle(Color.White, radius = r, center = sp, style = Stroke(1.3f))
        }
      }
    }

    // Zoom Reset + Coordinates Pill (Bottom-Right of Canvas Viewport)
    Surface(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(10.dp),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
      tonalElevation = 4.dp,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
      ) {
        Text(
          text = "${(userZoom * 100).roundToInt()}%",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        if (state.sampledHex != null && state.activeTool == ToolId.EYEDROPPER) {
          Spacer(Modifier.width(8.dp))
          Box(
            modifier = Modifier
              .size(12.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(Color(state.foregroundColor))
              .border(1.dp, Color.White, RoundedCornerShape(3.dp)),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = state.sampledHex,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        IconButton(
          onClick = {
            userZoom = 1f
            panOffset = Offset.Zero
          },
          modifier = Modifier
            .size(34.dp)
            .testTag("reset_zoom_button"),
        ) {
          Icon(
            imageVector = Icons.Default.CenterFocusStrong,
            contentDescription = "Fit Canvas to Screen",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Optional Histogram HUD Overlay (Top-Right of Canvas)
    if (state.showHistogram) {
      HistogramHud(
        histogram = state.histogram,
        width = state.canvasWidth,
        height = state.canvasHeight,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(10.dp),
      )
    }
  }
}

@Composable
private fun HistogramHud(
  histogram: HistogramData,
  width: Int,
  height: Int,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.width(176.dp),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxSize().let { Modifier.width(156.dp) },
      ) {
        Text("RGB HISTOGRAM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text("${width}×${height}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Spacer(Modifier.height(6.dp))
      Canvas(
        modifier = Modifier
          .width(156.dp)
          .height(54.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(Color(0xFF0E1015)),
      ) {
        val maxVal = max(
          1,
          max(
            histogram.red.maxOrNull() ?: 1,
            max(histogram.green.maxOrNull() ?: 1, histogram.blue.maxOrNull() ?: 1),
          ),
        ).toFloat()

        val barW = size.width / 64f
        for (bin in 0 until 64) {
          val i0 = bin * 4
          val r = ((histogram.red[i0] + histogram.red[i0 + 1] + histogram.red[i0 + 2] + histogram.red[i0 + 3]) / 4f) / maxVal
          val g = ((histogram.green[i0] + histogram.green[i0 + 1] + histogram.green[i0 + 2] + histogram.green[i0 + 3]) / 4f) / maxVal
          val b = ((histogram.blue[i0] + histogram.blue[i0 + 1] + histogram.blue[i0 + 2] + histogram.blue[i0 + 3]) / 4f) / maxVal

          val x = bin * barW
          val rh = (r * size.height).coerceIn(0f, size.height)
          val gh = (g * size.height).coerceIn(0f, size.height)
          val bh = (b * size.height).coerceIn(0f, size.height)

          drawRect(Color(0x66EF4444), Offset(x, size.height - rh), Size(barW, rh))
          drawRect(Color(0x6610B981), Offset(x, size.height - gh), Size(barW, gh))
          drawRect(Color(0x6638BDF8), Offset(x, size.height - bh), Size(barW, bh))
        }
      }
    }
  }
}
