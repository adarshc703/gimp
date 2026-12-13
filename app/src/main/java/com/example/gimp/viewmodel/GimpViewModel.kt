package com.example.gimp.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.gimp.engine.FilterEngine
import com.example.gimp.engine.LayerCompositor
import com.example.gimp.engine.RasterToolEngine
import com.example.gimp.engine.SelectionEngine
import com.example.gimp.io.ExportFormat
import com.example.gimp.io.ImageFileManager
import com.example.gimp.model.BlendModeType
import com.example.gimp.model.DockPanel
import com.example.gimp.model.FilterParams
import com.example.gimp.model.FilterType
import com.example.gimp.model.GimpLayer
import com.example.gimp.model.HistogramData
import com.example.gimp.model.HistoryEntry
import com.example.gimp.model.LayerSnapshot
import com.example.gimp.model.SelectionShape
import com.example.gimp.model.ToolId
import com.example.gimp.model.ToolOptions
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SampleTemplate(val title: String, val subtitle: String) {
  ALPINE_SUNSET("Alpine Sunset", "Landscape photo retouching"),
  NEON_CYBERPUNK("Neon Rain", "Vibrant color & layer blending"),
  BLANK_1080("Blank 1080×1080", "Transparent raster canvas"),
  BLANK_PORTRAIT("Blank 1080×1440", "4:3 vertical illustration"),
  BLANK_WIDE("Blank 1440×1080", "4:3 horizontal studio"),
}

data class GimpUiState(
  val projectName: String = "Alpine Sunset",
  val canvasWidth: Int = 1280,
  val canvasHeight: Int = 960,
  val layers: List<GimpLayer> = emptyList(),
  val activeLayerId: String = "",
  val compositeBitmap: Bitmap? = null,
  val renderTick: Long = 0L,
  val layerThumbnails: Map<String, Bitmap> = emptyMap(),
  val histogram: HistogramData = HistogramData.Empty,
  val activeTool: ToolId = ToolId.BRUSH,
  val toolOptions: ToolOptions = ToolOptions(),
  val foregroundColor: Int = Color.parseColor("#38BDF8"),
  val backgroundColor: Int = Color.WHITE,
  val selection: SelectionShape = SelectionShape.None,
  val selectionMask: BooleanArray? = null,
  val cloneSourceCanvas: Offset? = null,
  val cropRect: Rect? = null,
  val activeFilter: FilterType? = null,
  val filterParams: FilterParams = FilterParams(),
  val filterPreviewComposite: Bitmap? = null,
  val historyEntries: List<HistoryEntry> = emptyList(),
  val historyIndex: Int = -1,
  val activeDock: DockPanel = DockPanel.NONE,
  val showHistogram: Boolean = false,
  val cursorCanvasPos: Offset? = null,
  val sampledHex: String? = null,
  val statusMessage: String? = null,
  val isBusy: Boolean = false,
) {
  val activeLayer: GimpLayer?
    get() = layers.firstOrNull { it.id == activeLayerId }

  val canUndo: Boolean
    get() = historyIndex > 0

  val canRedo: Boolean
    get() = historyIndex >= 0 && historyIndex < historyEntries.lastIndex
}

class GimpViewModel(application: Application) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(GimpUiState())
  val uiState: StateFlow<GimpUiState> = _uiState.asStateFlow()

  private var lastStrokePoint: Offset? = null
  private var cloneSourceSnapshot: Bitmap? = null
  private var cloneDelta: Offset? = null
  private var strokeDirty = false
  private var filterJob: Job? = null

  private val maxHistoryEntries = 14

  init {
    loadSampleTemplate(SampleTemplate.ALPINE_SUNSET)
  }

  fun loadSampleTemplate(template: SampleTemplate) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, activeDock = DockPanel.NONE) }
      val result = withContext(Dispatchers.Default) {
        val ctx = getApplication<Application>()
        when (template) {
          SampleTemplate.ALPINE_SUNSET -> {
            val bmp = ImageFileManager.loadScaledDrawable(
              ctx,
              R.drawable.img_sample_landscape_1797176684112,
              maxDimension = 1280,
            )
            val overlay = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            Triple(
              bmp.width to bmp.height,
              listOf(
                GimpLayer(id = newId(), name = "Background Photo", bitmap = bmp),
                GimpLayer(id = newId(), name = "Paint Layer", bitmap = overlay),
              ),
              0, // select Background Photo or top? Let's select top Paint Layer or Base? Base is great for Filters; Paint Layer is great for Brushes. Let's make Background Photo active if user wants filters, or actually index 0 so filters immediately transform the visible photo!
            )
          }
          SampleTemplate.NEON_CYBERPUNK -> {
            val bmp = ImageFileManager.loadScaledDrawable(
              ctx,
              R.drawable.img_sample_cyberpunk_1797176683549,
              maxDimension = 1280,
            )
            val overlay = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            Triple(
              bmp.width to bmp.height,
              listOf(
                GimpLayer(id = newId(), name = "Neon Street", bitmap = bmp),
                GimpLayer(id = newId(), name = "Paint Layer", bitmap = overlay),
              ),
              0,
            )
          }
          SampleTemplate.BLANK_1080 -> createBlankProject(1080, 1080)
          SampleTemplate.BLANK_PORTRAIT -> createBlankProject(1080, 1440)
          SampleTemplate.BLANK_WIDE -> createBlankProject(1440, 1080)
        }
      }

      val (dims, layers, activeIdx) = result
      val (w, h) = dims
      val activeId = layers.getOrElse(activeIdx) { layers.first() }.id
      initializeProject(template.title, w, h, layers, activeId)
    }
  }

  private fun createBlankProject(w: Int, h: Int): Triple<Pair<Int, Int>, List<GimpLayer>, Int> {
    val bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.WHITE)
    }
    val paintLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    return Triple(
      w to h,
      listOf(
        GimpLayer(id = newId(), name = "Canvas Background", bitmap = bg),
        GimpLayer(id = newId(), name = "Layer 1", bitmap = paintLayer),
      ),
      1,
    )
  }

  fun createCustomProject(name: String, width: Int, height: Int, whiteBg: Boolean) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, activeDock = DockPanel.NONE) }
      val safeW = width.coerceIn(64, 2048)
      val safeH = height.coerceIn(64, 2048)
      val layers = withContext(Dispatchers.Default) {
        val base = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        if (whiteBg) base.eraseColor(Color.WHITE)
        listOf(GimpLayer(id = newId(), name = "Background", bitmap = base))
      }
      initializeProject(name.ifBlank { "Untitled" }, safeW, safeH, layers, layers.first().id)
    }
  }

  fun importPhotoAsNewProject(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val bmp = withContext(Dispatchers.IO) {
        ImageFileManager.loadScaledBitmapFromUri(getApplication(), uri, maxDimension = 1440)
      }
      if (bmp == null) {
        _uiState.update { it.copy(isBusy = false, statusMessage = "Could not open image") }
        return@launch
      }
      val overlay = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
      val layers = listOf(
        GimpLayer(id = newId(), name = "Imported Image", bitmap = bmp),
        GimpLayer(id = newId(), name = "Paint Layer", bitmap = overlay),
      )
      initializeProject("Imported Photo", bmp.width, bmp.height, layers, layers.first().id)
    }
  }

  fun importPhotoAsLayer(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val bmp = withContext(Dispatchers.IO) {
        ImageFileManager.loadScaledBitmapFromUri(getApplication(), uri, maxDimension = 1440)
      }
      if (bmp == null) {
        _uiState.update { it.copy(isBusy = false, statusMessage = "Could not import layer") }
        return@launch
      }
      val state = _uiState.value
      val newLayer = GimpLayer(
        id = newId(),
        name = "Photo Layer ${state.layers.size + 1}",
        bitmap = bmp,
        offsetX = ((state.canvasWidth - bmp.width) * 0.5f),
        offsetY = ((state.canvasHeight - bmp.height) * 0.5f),
      )
      val updated = state.layers + newLayer
      commitStateChange(
        label = "Import Photo Layer",
        layers = updated,
        activeLayerId = newLayer.id,
      )
    }
  }

  private suspend fun initializeProject(
    title: String,
    width: Int,
    height: Int,
    layers: List<GimpLayer>,
    activeLayerId: String,
  ) {
    val composite = withContext(Dispatchers.Default) {
      LayerCompositor.composite(layers, width, height)
    }
    val thumbs = withContext(Dispatchers.Default) {
      layers.associate { it.id to LayerCompositor.createThumbnail(it.bitmap) }
    }
    val hist = withContext(Dispatchers.Default) {
      LayerCompositor.computeHistogram(composite)
    }
    val initialHistory = createHistoryEntry(
      label = "Open $title",
      width = width,
      height = height,
      activeLayerId = activeLayerId,
      layers = layers,
      selection = SelectionShape.None,
    )
    _uiState.update {
      it.copy(
        projectName = title,
        canvasWidth = width,
        canvasHeight = height,
        layers = layers,
        activeLayerId = activeLayerId,
        compositeBitmap = composite,
        renderTick = it.renderTick + 1,
        layerThumbnails = thumbs,
        histogram = hist,
        selection = SelectionShape.None,
        selectionMask = null,
        cloneSourceCanvas = null,
        cropRect = Rect(0, 0, width, height),
        activeFilter = null,
        filterPreviewComposite = null,
        historyEntries = listOf(initialHistory),
        historyIndex = 0,
        activeDock = DockPanel.NONE,
        isBusy = false,
        statusMessage = "$title (${width}×${height})",
      )
    }
  }

  // --- Tool & Color Selection ---

  fun selectTool(tool: ToolId) {
    _uiState.update { state ->
      val crop = if (tool == ToolId.CROP) {
        state.cropRect ?: Rect(0, 0, state.canvasWidth, state.canvasHeight)
      } else {
        state.cropRect
      }
      state.copy(activeTool = tool, cropRect = crop)
    }
  }

  fun updateToolOptions(transform: (ToolOptions) -> ToolOptions) {
    _uiState.update { it.copy(toolOptions = transform(it.toolOptions)) }
  }

  fun setForegroundColor(color: Int) {
    _uiState.update { it.copy(foregroundColor = color) }
  }

  fun setBackgroundColor(color: Int) {
    _uiState.update { it.copy(backgroundColor = color) }
  }

  fun swapColors() {
    _uiState.update {
      it.copy(foregroundColor = it.backgroundColor, backgroundColor = it.foregroundColor)
    }
  }

  fun resetDefaultColors() {
    _uiState.update { it.copy(foregroundColor = Color.BLACK, backgroundColor = Color.WHITE) }
  }

  fun toggleDock(dock: DockPanel) {
    _uiState.update { state ->
      val next = if (state.activeDock == dock) DockPanel.NONE else dock
      state.copy(activeDock = next)
    }
  }

  fun closeDock() {
    _uiState.update { it.copy(activeDock = DockPanel.NONE) }
  }

  fun toggleHistogram() {
    _uiState.update { it.copy(showHistogram = !it.showHistogram) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  // --- Canvas Pointer & Raster Tool Actions ---

  fun setCloneSource(canvasPos: Offset) {
    _uiState.update {
      it.copy(
        cloneSourceCanvas = canvasPos,
        statusMessage = "Clone source set (${canvasPos.x.roundToInt()}, ${canvasPos.y.roundToInt()})",
      )
    }
  }

  fun updateCursorPos(canvasPos: Offset?) {
    _uiState.update { it.copy(cursorCanvasPos = canvasPos) }
  }

  fun pickColorAt(canvasPos: Offset) {
    val state = _uiState.value
    val comp = state.compositeBitmap ?: return
    val x = canvasPos.x.roundToInt().coerceIn(0, comp.width - 1)
    val y = canvasPos.y.roundToInt().coerceIn(0, comp.height - 1)
    val pixel = comp.getPixel(x, y)
    val hex = String.format("#%06X", 0xFFFFFF and pixel)
    _uiState.update {
      it.copy(
        foregroundColor = pixel or 0xFF000000.toInt(),
        sampledHex = hex,
        cursorCanvasPos = canvasPos,
      )
    }
  }

  fun beginStroke(canvasPos: Offset) {
    val state = _uiState.value
    val layer = state.activeLayer ?: return
    if (!layer.visible) {
      _uiState.update { it.copy(statusMessage = "Active layer is hidden") }
      return
    }
    lastStrokePoint = canvasPos
    strokeDirty = false

    if (state.activeTool == ToolId.CLONE_STAMP) {
      val src = state.cloneSourceCanvas
      if (src == null) {
        setCloneSource(canvasPos)
        return
      }
      cloneSourceSnapshot = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
      cloneDelta = Offset(src.x - canvasPos.x, src.y - canvasPos.y)
    }

    RasterToolEngine.drawStrokeSegment(
      target = layer.bitmap,
      layerOffsetX = layer.offsetX,
      layerOffsetY = layer.offsetY,
      fromCanvas = canvasPos,
      toCanvas = canvasPos,
      tool = state.activeTool,
      color = state.foregroundColor,
      options = state.toolOptions,
      lockAlpha = layer.lockAlpha,
      selection = state.selection,
      selectionMask = state.selectionMask,
      canvasWidth = state.canvasWidth,
      canvasHeight = state.canvasHeight,
      cloneDelta = cloneDelta,
      cloneSourceBitmap = cloneSourceSnapshot,
    )
    strokeDirty = true
    refreshCompositeSync(cursorPos = canvasPos)
  }

  fun continueStroke(canvasPos: Offset) {
    val state = _uiState.value
    val layer = state.activeLayer ?: return
    if (!layer.visible) return
    val prev = lastStrokePoint ?: canvasPos
    if (state.activeTool == ToolId.CLONE_STAMP && cloneSourceSnapshot == null) return

    RasterToolEngine.drawStrokeSegment(
      target = layer.bitmap,
      layerOffsetX = layer.offsetX,
      layerOffsetY = layer.offsetY,
      fromCanvas = prev,
      toCanvas = canvasPos,
      tool = state.activeTool,
      color = state.foregroundColor,
      options = state.toolOptions,
      lockAlpha = layer.lockAlpha,
      selection = state.selection,
      selectionMask = state.selectionMask,
      canvasWidth = state.canvasWidth,
      canvasHeight = state.canvasHeight,
      cloneDelta = cloneDelta,
      cloneSourceBitmap = cloneSourceSnapshot,
    )
    lastStrokePoint = canvasPos
    strokeDirty = true
    refreshCompositeSync(cursorPos = canvasPos)
  }

  fun endStroke() {
    lastStrokePoint = null
    cloneSourceSnapshot?.recycle()
    cloneSourceSnapshot = null
    cloneDelta = null
    if (strokeDirty) {
      strokeDirty = false
      val state = _uiState.value
      val toolLabel = state.activeTool.label
      viewModelScope.launch {
        commitStateChange(
          label = toolLabel,
          layers = state.layers,
          activeLayerId = state.activeLayerId,
          alreadyMutated = true,
        )
      }
    } else {
      _uiState.update { it.copy(cursorCanvasPos = null) }
    }
  }

  fun moveActiveLayerBy(dx: Float, dy: Float, commit: Boolean) {
    val state = _uiState.value
    val updated = state.layers.map { layer ->
      if (layer.id == state.activeLayerId) {
        layer.copy(offsetX = layer.offsetX + dx, offsetY = layer.offsetY + dy)
      } else {
        layer
      }
    }
    if (commit) {
      viewModelScope.launch {
        commitStateChange("Move Layer", updated, state.activeLayerId)
      }
    } else {
      val comp = LayerCompositor.composite(updated, state.canvasWidth, state.canvasHeight)
      _uiState.update {
        it.copy(layers = updated, compositeBitmap = comp, renderTick = it.renderTick + 1)
      }
    }
  }

  fun applyBucketFill(canvasPos: Offset) {
    val state = _uiState.value
    val layer = state.activeLayer ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      withContext(Dispatchers.Default) {
        RasterToolEngine.bucketFill(
          target = layer.bitmap,
          layerOffsetX = layer.offsetX,
          layerOffsetY = layer.offsetY,
          canvasPoint = canvasPos,
          fillColor = state.foregroundColor,
          tolerance = state.toolOptions.fillTolerance,
          contiguous = state.toolOptions.fillContiguous,
          lockAlpha = layer.lockAlpha,
          selectionMask = state.selectionMask,
          canvasWidth = state.canvasWidth,
          canvasHeight = state.canvasHeight,
        )
      }
      commitStateChange("Bucket Fill", state.layers, state.activeLayerId, alreadyMutated = true)
    }
  }

  fun applyGradient(startCanvas: Offset, endCanvas: Offset) {
    val state = _uiState.value
    val layer = state.activeLayer ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      withContext(Dispatchers.Default) {
        RasterToolEngine.drawGradient(
          target = layer.bitmap,
          layerOffsetX = layer.offsetX,
          layerOffsetY = layer.offsetY,
          startCanvas = startCanvas,
          endCanvas = endCanvas,
          fgColor = state.foregroundColor,
          bgColor = state.backgroundColor,
          radial = state.toolOptions.gradientRadial,
          opacity = state.toolOptions.brushOpacity,
          lockAlpha = layer.lockAlpha,
          selection = state.selection,
          selectionMask = state.selectionMask,
          canvasWidth = state.canvasWidth,
          canvasHeight = state.canvasHeight,
        )
      }
      commitStateChange("Gradient Blend", state.layers, state.activeLayerId, alreadyMutated = true)
    }
  }

  fun placeTextOnNewLayer(canvasPos: Offset, text: String, fontSize: Float) {
    if (text.isBlank()) return
    val state = _uiState.value
    viewModelScope.launch {
      val bmp = withContext(Dispatchers.Default) {
        Bitmap.createBitmap(state.canvasWidth, state.canvasHeight, Bitmap.Config.ARGB_8888).also {
          RasterToolEngine.drawTextOnLayer(
            target = it,
            layerOffsetX = 0f,
            layerOffsetY = 0f,
            canvasPoint = canvasPos,
            text = text,
            fontSize = fontSize,
            color = state.foregroundColor,
          )
        }
      }
      val textLayer = GimpLayer(
        id = newId(),
        name = "Text: ${text.take(14)}",
        bitmap = bmp,
      )
      commitStateChange(
        label = "Add Text Layer",
        layers = state.layers + textLayer,
        activeLayerId = textLayer.id,
      )
    }
  }

  // --- Selection Tools ---

  fun setSelectionShape(shape: SelectionShape) {
    val state = _uiState.value
    viewModelScope.launch {
      val mask = withContext(Dispatchers.Default) {
        SelectionEngine.buildMask(shape, state.canvasWidth, state.canvasHeight)
      }
      _uiState.update {
        it.copy(
          selection = if (mask == null) SelectionShape.None else shape,
          selectionMask = mask,
        )
      }
    }
  }

  fun fuzzySelectAt(canvasPos: Offset) {
    val state = _uiState.value
    val comp = state.compositeBitmap ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val result = withContext(Dispatchers.Default) {
        SelectionEngine.fuzzySelect(
          source = comp,
          startX = canvasPos.x.roundToInt(),
          startY = canvasPos.y.roundToInt(),
          tolerance = state.toolOptions.fillTolerance,
        )
      }
      val mask = (result as? SelectionShape.Mask)?.mask
      _uiState.update {
        it.copy(
          selection = result,
          selectionMask = mask,
          isBusy = false,
          statusMessage = if (mask != null) "Magic Wand selection ready" else null,
        )
      }
    }
  }

  fun selectAll() {
    val s = _uiState.value
    setSelectionShape(
      SelectionShape.Rect(0f, 0f, s.canvasWidth.toFloat(), s.canvasHeight.toFloat()),
    )
  }

  fun clearSelection() {
    _uiState.update { it.copy(selection = SelectionShape.None, selectionMask = null) }
  }

  fun invertSelection() {
    val s = _uiState.value
    viewModelScope.launch {
      val inverted = withContext(Dispatchers.Default) {
        SelectionEngine.invertSelection(s.selection, s.canvasWidth, s.canvasHeight)
      }
      val mask = withContext(Dispatchers.Default) {
        SelectionEngine.buildMask(inverted, s.canvasWidth, s.canvasHeight)
      }
      _uiState.update { it.copy(selection = inverted, selectionMask = mask) }
    }
  }

  fun clearSelectedPixelsOnActiveLayer() {
    val s = _uiState.value
    val layer = s.activeLayer ?: return
    val mask = s.selectionMask
    viewModelScope.launch {
      withContext(Dispatchers.Default) {
        if (mask == null) {
          layer.bitmap.eraseColor(Color.TRANSPARENT)
        } else {
          val w = layer.bitmap.width
          val h = layer.bitmap.height
          val pixels = IntArray(w * h)
          layer.bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
          val ox = layer.offsetX.roundToInt()
          val oy = layer.offsetY.roundToInt()
          for (y in 0 until h) {
            val cy = y + oy
            if (cy !in 0 until s.canvasHeight) continue
            val row = y * w
            val cRow = cy * s.canvasWidth
            for (x in 0 until w) {
              val cx = x + ox
              if (cx in 0 until s.canvasWidth && mask[cRow + cx]) {
                pixels[row + x] = Color.TRANSPARENT
              }
            }
          }
          layer.bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        }
      }
      commitStateChange("Clear Pixels", s.layers, s.activeLayerId, alreadyMutated = true)
    }
  }

  // --- Crop & Canvas Transforms ---

  fun updateCropRect(rect: Rect) {
    val s = _uiState.value
    val clamped = Rect(
      rect.left.coerceIn(0, s.canvasWidth - 16),
      rect.top.coerceIn(0, s.canvasHeight - 16),
      rect.right.coerceIn(16, s.canvasWidth),
      rect.bottom.coerceIn(16, s.canvasHeight),
    )
    if (clamped.width() >= 16 && clamped.height() >= 16) {
      _uiState.update { it.copy(cropRect = clamped) }
    }
  }

  fun applyCrop() {
    val s = _uiState.value
    val rect = s.cropRect ?: return
    if (rect.width() < 16 || rect.height() < 16) return
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val croppedLayers = withContext(Dispatchers.Default) {
        s.layers.map { layer ->
          val newBmp = RasterToolEngine.cropBitmap(layer.bitmap, layer.offsetX, layer.offsetY, rect)
          layer.copy(bitmap = newBmp, offsetX = 0f, offsetY = 0f)
        }
      }
      commitStateChange(
        label = "Crop ${rect.width()}×${rect.height()}",
        layers = croppedLayers,
        activeLayerId = s.activeLayerId,
        newWidth = rect.width(),
        newHeight = rect.height(),
        newSelection = SelectionShape.None,
      )
    }
  }

  fun rotateCanvas90(clockwise: Boolean) {
    val s = _uiState.value
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val newW = s.canvasHeight
      val newH = s.canvasWidth
      val rotatedLayers = withContext(Dispatchers.Default) {
        s.layers.map { layer ->
          // Normalize layer to full canvas first before rotating
          val full = Bitmap.createBitmap(s.canvasWidth, s.canvasHeight, Bitmap.Config.ARGB_8888)
          Canvas(full).drawBitmap(layer.bitmap, layer.offsetX, layer.offsetY, null)
          val rot = RasterToolEngine.rotateBitmap90(full, clockwise)
          full.recycle()
          layer.copy(bitmap = rot, offsetX = 0f, offsetY = 0f)
        }
      }
      commitStateChange(
        label = if (clockwise) "Rotate 90° CW" else "Rotate 90° CCW",
        layers = rotatedLayers,
        activeLayerId = s.activeLayerId,
        newWidth = newW,
        newHeight = newH,
        newSelection = SelectionShape.None,
      )
    }
  }

  fun flipActiveLayer(horizontal: Boolean) {
    val s = _uiState.value
    val active = s.activeLayer ?: return
    viewModelScope.launch {
      val flipped = withContext(Dispatchers.Default) {
        RasterToolEngine.flipBitmap(active.bitmap, horizontal)
      }
      val updated = s.layers.map {
        if (it.id == active.id) it.copy(bitmap = flipped) else it
      }
      commitStateChange(
        label = if (horizontal) "Flip Layer H" else "Flip Layer V",
        layers = updated,
        activeLayerId = active.id,
      )
    }
  }

  // --- Layer Stack Management ---

  fun selectLayer(layerId: String) {
    _uiState.update { it.copy(activeLayerId = layerId) }
  }

  fun addBlankLayer() {
    val s = _uiState.value
    val bmp = Bitmap.createBitmap(s.canvasWidth, s.canvasHeight, Bitmap.Config.ARGB_8888)
    val layer = GimpLayer(id = newId(), name = "Layer ${s.layers.size + 1}", bitmap = bmp)
    viewModelScope.launch {
      commitStateChange("Add Layer", s.layers + layer, layer.id)
    }
  }

  fun duplicateActiveLayer() {
    val s = _uiState.value
    val active = s.activeLayer ?: return
    val idx = s.layers.indexOfFirst { it.id == active.id }
    val copy = active.copy(
      id = newId(),
      name = "${active.name} Copy",
      bitmap = active.bitmap.copy(Bitmap.Config.ARGB_8888, true),
    )
    val mutable = s.layers.toMutableList()
    mutable.add(idx + 1, copy)
    viewModelScope.launch {
      commitStateChange("Duplicate Layer", mutable, copy.id)
    }
  }

  fun deleteLayer(layerId: String) {
    val s = _uiState.value
    if (s.layers.size <= 1) {
      _uiState.update { it.copy(statusMessage = "Cannot delete the last layer") }
      return
    }
    val idx = s.layers.indexOfFirst { it.id == layerId }
    if (idx < 0) return
    val remaining = s.layers.filterNot { it.id == layerId }
    val nextActive = if (s.activeLayerId == layerId) {
      remaining[min(idx, remaining.lastIndex)].id
    } else {
      s.activeLayerId
    }
    viewModelScope.launch {
      commitStateChange("Delete Layer", remaining, nextActive)
    }
  }

  fun moveLayerOrder(layerId: String, moveUp: Boolean) {
    val s = _uiState.value
    val idx = s.layers.indexOfFirst { it.id == layerId }
    if (idx < 0) return
    val targetIdx = if (moveUp) idx + 1 else idx - 1
    if (targetIdx !in s.layers.indices) return
    val mutable = s.layers.toMutableList()
    val item = mutable.removeAt(idx)
    mutable.add(targetIdx, item)
    viewModelScope.launch {
      commitStateChange("Reorder Layers", mutable, s.activeLayerId)
    }
  }

  fun mergeDownActiveLayer() {
    val s = _uiState.value
    val idx = s.layers.indexOfFirst { it.id == s.activeLayerId }
    if (idx <= 0) {
      _uiState.update { it.copy(statusMessage = "No layer below to merge with") }
      return
    }
    val top = s.layers[idx]
    val bottom = s.layers[idx - 1]
    viewModelScope.launch {
      val mergedBmp = withContext(Dispatchers.Default) {
        LayerCompositor.composite(listOf(bottom, top), s.canvasWidth, s.canvasHeight)
      }
      val mergedLayer = bottom.copy(
        bitmap = mergedBmp,
        offsetX = 0f,
        offsetY = 0f,
        opacity = 1f,
        blendMode = BlendModeType.NORMAL,
      )
      val mutable = s.layers.toMutableList()
      mutable[idx - 1] = mergedLayer
      mutable.removeAt(idx)
      commitStateChange("Merge Down", mutable, mergedLayer.id)
    }
  }

  fun flattenAllLayers() {
    val s = _uiState.value
    if (s.layers.size <= 1) return
    viewModelScope.launch {
      val flatBmp = withContext(Dispatchers.Default) {
        LayerCompositor.composite(s.layers, s.canvasWidth, s.canvasHeight)
      }
      val flatLayer = GimpLayer(id = newId(), name = "Flattened Image", bitmap = flatBmp)
      commitStateChange("Flatten Image", listOf(flatLayer), flatLayer.id)
    }
  }

  fun toggleLayerVisibility(layerId: String) {
    val s = _uiState.value
    val updated = s.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it }
    viewModelScope.launch {
      commitStateChange("Toggle Visibility", updated, s.activeLayerId)
    }
  }

  fun toggleLayerLockAlpha(layerId: String) {
    val s = _uiState.value
    val updated = s.layers.map { if (it.id == layerId) it.copy(lockAlpha = !it.lockAlpha) else it }
    viewModelScope.launch {
      commitStateChange("Toggle Alpha Lock", updated, s.activeLayerId)
    }
  }

  fun setLayerOpacity(layerId: String, opacity: Float, commit: Boolean) {
    val s = _uiState.value
    val updated = s.layers.map {
      if (it.id == layerId) it.copy(opacity = opacity.coerceIn(0f, 1f)) else it
    }
    if (commit) {
      viewModelScope.launch {
        commitStateChange("Layer Opacity", updated, s.activeLayerId)
      }
    } else {
      val comp = LayerCompositor.composite(updated, s.canvasWidth, s.canvasHeight)
      _uiState.update {
        it.copy(layers = updated, compositeBitmap = comp, renderTick = it.renderTick + 1)
      }
    }
  }

  fun setLayerBlendMode(layerId: String, mode: BlendModeType) {
    val s = _uiState.value
    val updated = s.layers.map { if (it.id == layerId) it.copy(blendMode = mode) else it }
    viewModelScope.launch {
      commitStateChange("Blend: ${mode.label}", updated, s.activeLayerId)
    }
  }

  fun renameLayer(layerId: String, name: String) {
    if (name.isBlank()) return
    val s = _uiState.value
    val updated = s.layers.map { if (it.id == layerId) it.copy(name = name.trim()) else it }
    viewModelScope.launch {
      commitStateChange("Rename Layer", updated, s.activeLayerId)
    }
  }

  // --- Filters & Color Adjustments ---

  fun openFilter(filter: FilterType) {
    val defaults = FilterParams()
    _uiState.update {
      it.copy(
        activeFilter = filter,
        filterParams = defaults,
        activeDock = DockPanel.FILTERS,
      )
    }
    computeFilterPreview(filter, defaults)
  }

  fun updateFilterParams(params: FilterParams) {
    val filter = _uiState.value.activeFilter ?: return
    _uiState.update { it.copy(filterParams = params) }
    computeFilterPreview(filter, params)
  }

  private fun computeFilterPreview(filter: FilterType, params: FilterParams) {
    filterJob?.cancel()
    val state = _uiState.value
    val active = state.activeLayer ?: return
    filterJob = viewModelScope.launch {
      val previewComp = withContext(Dispatchers.Default) {
        val filteredLayerBmp = FilterEngine.applyFilter(
          source = active.bitmap,
          filter = filter,
          params = params,
          selectionMask = state.selectionMask,
          layerOffsetX = active.offsetX.roundToInt(),
          layerOffsetY = active.offsetY.roundToInt(),
          canvasWidth = state.canvasWidth,
          canvasHeight = state.canvasHeight,
        )
        val previewLayers = state.layers.map {
          if (it.id == active.id) it.copy(bitmap = filteredLayerBmp) else it
        }
        val comp = LayerCompositor.composite(previewLayers, state.canvasWidth, state.canvasHeight)
        filteredLayerBmp.recycle()
        comp
      }
      _uiState.update {
        it.copy(filterPreviewComposite = previewComp, renderTick = it.renderTick + 1)
      }
    }
  }

  fun applyActiveFilter() {
    val state = _uiState.value
    val filter = state.activeFilter ?: return
    val active = state.activeLayer ?: return
    filterJob?.cancel()
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val resultBmp = withContext(Dispatchers.Default) {
        FilterEngine.applyFilter(
          source = active.bitmap,
          filter = filter,
          params = state.filterParams,
          selectionMask = state.selectionMask,
          layerOffsetX = active.offsetX.roundToInt(),
          layerOffsetY = active.offsetY.roundToInt(),
          canvasWidth = state.canvasWidth,
          canvasHeight = state.canvasHeight,
        )
      }
      val updated = state.layers.map {
        if (it.id == active.id) it.copy(bitmap = resultBmp) else it
      }
      _uiState.update { it.copy(activeFilter = null, filterPreviewComposite = null) }
      commitStateChange(filter.title, updated, state.activeLayerId)
    }
  }

  fun cancelFilter() {
    filterJob?.cancel()
    _uiState.update {
      it.copy(activeFilter = null, filterPreviewComposite = null, renderTick = it.renderTick + 1)
    }
  }

  // --- Undo / Redo History ---

  fun undo() {
    val s = _uiState.value
    if (!s.canUndo) return
    restoreHistoryAt(s.historyIndex - 1)
  }

  fun redo() {
    val s = _uiState.value
    if (!s.canRedo) return
    restoreHistoryAt(s.historyIndex + 1)
  }

  fun jumpToHistory(index: Int) {
    val s = _uiState.value
    if (index !in s.historyEntries.indices || index == s.historyIndex) return
    restoreHistoryAt(index)
  }

  private fun restoreHistoryAt(index: Int) {
    val s = _uiState.value
    val entry = s.historyEntries[index]
    viewModelScope.launch {
      val restoredLayers = withContext(Dispatchers.Default) {
        entry.layers.map { snap ->
          GimpLayer(
            id = snap.id,
            name = snap.name,
            bitmap = snap.bitmap.copy(Bitmap.Config.ARGB_8888, true),
            visible = snap.visible,
            opacity = snap.opacity,
            blendMode = snap.blendMode,
            offsetX = snap.offsetX,
            offsetY = snap.offsetY,
            lockAlpha = snap.lockAlpha,
          )
        }
      }
      val comp = withContext(Dispatchers.Default) {
        LayerCompositor.composite(restoredLayers, entry.canvasWidth, entry.canvasHeight)
      }
      val thumbs = withContext(Dispatchers.Default) {
        restoredLayers.associate { it.id to LayerCompositor.createThumbnail(it.bitmap) }
      }
      val hist = withContext(Dispatchers.Default) {
        LayerCompositor.computeHistogram(comp)
      }
      val mask = withContext(Dispatchers.Default) {
        SelectionEngine.buildMask(entry.selection, entry.canvasWidth, entry.canvasHeight)
      }
      _uiState.update {
        it.copy(
          canvasWidth = entry.canvasWidth,
          canvasHeight = entry.canvasHeight,
          layers = restoredLayers,
          activeLayerId = entry.activeLayerId,
          compositeBitmap = comp,
          renderTick = it.renderTick + 1,
          layerThumbnails = thumbs,
          histogram = hist,
          selection = entry.selection,
          selectionMask = mask,
          cropRect = Rect(0, 0, entry.canvasWidth, entry.canvasHeight),
          historyIndex = index,
          activeFilter = null,
          filterPreviewComposite = null,
        )
      }
    }
  }

  // --- Export & Share ---

  fun exportToGallery(format: ExportFormat, quality: Int) {
    val comp = _uiState.value.compositeBitmap ?: return
    val name = _uiState.value.projectName
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val result = withContext(Dispatchers.IO) {
        ImageFileManager.saveToGallery(getApplication(), comp, name, format, quality)
      }
      _uiState.update {
        it.copy(
          isBusy = false,
          activeDock = DockPanel.NONE,
          statusMessage = result.getOrElse { e -> "Export failed: ${e.message}" },
        )
      }
    }
  }

  fun prepareShareUri(format: ExportFormat, quality: Int, onReady: (Uri, String) -> Unit) {
    val comp = _uiState.value.compositeBitmap ?: return
    val name = _uiState.value.projectName
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true) }
      val result = withContext(Dispatchers.IO) {
        ImageFileManager.createShareUri(getApplication(), comp, name, format, quality)
      }
      _uiState.update { it.copy(isBusy = false, activeDock = DockPanel.NONE) }
      result.onSuccess { uri -> onReady(uri, format.mime) }
        .onFailure { e -> _uiState.update { it.copy(statusMessage = "Share failed: ${e.message}") } }
    }
  }

  // --- Internal State Commit Helpers ---

  private fun refreshCompositeSync(cursorPos: Offset? = null) {
    val s = _uiState.value
    val comp = LayerCompositor.composite(s.layers, s.canvasWidth, s.canvasHeight)
    _uiState.update {
      it.copy(
        compositeBitmap = comp,
        renderTick = it.renderTick + 1,
        cursorCanvasPos = cursorPos ?: it.cursorCanvasPos,
      )
    }
  }

  private suspend fun commitStateChange(
    label: String,
    layers: List<GimpLayer>,
    activeLayerId: String,
    newWidth: Int = _uiState.value.canvasWidth,
    newHeight: Int = _uiState.value.canvasHeight,
    newSelection: SelectionShape = _uiState.value.selection,
    alreadyMutated: Boolean = false,
  ) {
    val s = _uiState.value
    val comp = withContext(Dispatchers.Default) {
      LayerCompositor.composite(layers, newWidth, newHeight)
    }
    val thumbs = withContext(Dispatchers.Default) {
      layers.associate { it.id to LayerCompositor.createThumbnail(it.bitmap) }
    }
    val hist = withContext(Dispatchers.Default) {
      LayerCompositor.computeHistogram(comp)
    }
    val mask = withContext(Dispatchers.Default) {
      if (newSelection == s.selection && newWidth == s.canvasWidth && newHeight == s.canvasHeight) {
        s.selectionMask
      } else {
        SelectionEngine.buildMask(newSelection, newWidth, newHeight)
      }
    }
    val entry = withContext(Dispatchers.Default) {
      createHistoryEntry(
        label = label,
        width = newWidth,
        height = newHeight,
        activeLayerId = activeLayerId,
        layers = layers,
        selection = newSelection,
      )
    }

    _uiState.update { cur ->
      val truncated = if (cur.historyIndex >= 0 && cur.historyIndex < cur.historyEntries.lastIndex) {
        cur.historyEntries.subList(0, cur.historyIndex + 1)
      } else {
        cur.historyEntries
      }
      val appended = (truncated + entry).let { list ->
        if (list.size > maxHistoryEntries) list.drop(list.size - maxHistoryEntries) else list
      }
      cur.copy(
        canvasWidth = newWidth,
        canvasHeight = newHeight,
        layers = layers,
        activeLayerId = activeLayerId,
        compositeBitmap = comp,
        renderTick = cur.renderTick + 1,
        layerThumbnails = thumbs,
        histogram = hist,
        selection = newSelection,
        selectionMask = mask,
        cropRect = if (newWidth != cur.canvasWidth || newHeight != cur.canvasHeight) {
          Rect(0, 0, newWidth, newHeight)
        } else {
          cur.cropRect
        },
        historyEntries = appended,
        historyIndex = appended.lastIndex,
        cursorCanvasPos = if (alreadyMutated) null else cur.cursorCanvasPos,
        isBusy = false,
      )
    }
  }

  private fun createHistoryEntry(
    label: String,
    width: Int,
    height: Int,
    activeLayerId: String,
    layers: List<GimpLayer>,
    selection: SelectionShape,
  ): HistoryEntry {
    val snapshots = layers.map { l ->
      LayerSnapshot(
        id = l.id,
        name = l.name,
        bitmap = l.bitmap.copy(Bitmap.Config.ARGB_8888, false),
        visible = l.visible,
        opacity = l.opacity,
        blendMode = l.blendMode,
        offsetX = l.offsetX,
        offsetY = l.offsetY,
        lockAlpha = l.lockAlpha,
      )
    }
    return HistoryEntry(
      id = newId(),
      label = label,
      timestampMs = System.currentTimeMillis(),
      canvasWidth = width,
      canvasHeight = height,
      activeLayerId = activeLayerId,
      layers = snapshots,
      selection = selection,
    )
  }

  private fun newId(): String = UUID.randomUUID().toString().take(8)
}
