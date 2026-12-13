package com.example.gimp.model

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset

enum class ToolId(val label: String, val shortLabel: String) {
  MOVE("Move Layer", "Move"),
  PAN_ZOOM("Pan & Zoom", "Pan"),
  RECT_SELECT("Rectangle Select", "Rect"),
  ELLIPSE_SELECT("Ellipse Select", "Ellipse"),
  LASSO_SELECT("Freehand Lasso", "Lasso"),
  FUZZY_SELECT("Magic Wand", "Wand"),
  BRUSH("Paintbrush", "Brush"),
  PENCIL("Pencil", "Pencil"),
  AIRBRUSH("Airbrush", "Spray"),
  ERASER("Eraser", "Eraser"),
  BUCKET_FILL("Bucket Fill", "Fill"),
  GRADIENT("Gradient Blend", "Grad"),
  CLONE_STAMP("Clone Stamp", "Clone"),
  SMUDGE_BLUR("Smudge / Blur", "Smudge"),
  EYEDROPPER("Color Picker", "Picker"),
  TEXT("Text Tool", "Text"),
  CROP("Crop Canvas", "Crop"),
}

enum class BlendModeType(val label: String) {
  NORMAL("Normal"),
  MULTIPLY("Multiply"),
  SCREEN("Screen"),
  OVERLAY("Overlay"),
  DARKEN("Darken Only"),
  LIGHTEN("Lighten Only"),
  ADDITION("Addition"),
  DIFFERENCE("Difference"),
  COLOR_DODGE("Dodge"),
}

data class GimpLayer(
  val id: String,
  val name: String,
  val bitmap: Bitmap,
  val visible: Boolean = true,
  val opacity: Float = 1f,
  val blendMode: BlendModeType = BlendModeType.NORMAL,
  val offsetX: Float = 0f,
  val offsetY: Float = 0f,
  val lockAlpha: Boolean = false,
)

sealed class SelectionShape {
  data object None : SelectionShape()

  data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) :
    SelectionShape()

  data class Ellipse(val left: Float, val top: Float, val right: Float, val bottom: Float) :
    SelectionShape()

  data class Polygon(val points: List<Offset>) : SelectionShape()

  data class Mask(
    val mask: BooleanArray,
    val width: Int,
    val height: Int,
    val contourPoints: List<Offset> = emptyList(),
    val boundsLeft: Int = 0,
    val boundsTop: Int = 0,
    val boundsRight: Int = width,
    val boundsBottom: Int = height,
  ) : SelectionShape()
}

data class ToolOptions(
  val brushSize: Float = 28f,
  val brushOpacity: Float = 1f,
  val brushHardness: Float = 0.78f,
  val fillTolerance: Int = 34,
  val fillContiguous: Boolean = true,
  val gradientRadial: Boolean = false,
  val smudgeStrength: Float = 0.55f,
  val fontSize: Float = 64f,
  val textValue: String = "GIMP Studio",
)

enum class FilterType(val title: String, val category: String) {
  BRIGHTNESS_CONTRAST("Brightness & Contrast", "Colors"),
  HUE_SATURATION("Hue & Saturation", "Colors"),
  COLOR_BALANCE("Color Balance", "Colors"),
  LEVELS("Levels & Gamma", "Colors"),
  GAUSSIAN_BLUR("Gaussian Blur", "Blur"),
  SHARPEN("Unsharp Sharpen", "Enhance"),
  EDGE_DETECT("Sobel Edge Detect", "Edge"),
  PIXELIZE("Pixelize Mosaic", "Stylize"),
  POSTERIZE("Posterize", "Colors"),
  SEPIA("Warm Sepia", "Colors"),
  VIGNETTE("Darkroom Vignette", "Light"),
  DESATURATE("Desaturate (Luma)", "Colors"),
  INVERT("Invert Colors", "Colors"),
}

data class FilterParams(
  val brightness: Float = 0f, // -100..100
  val contrast: Float = 0f, // -100..100
  val hueShift: Float = 0f, // -180..180
  val saturation: Float = 0f, // -100..100
  val lightness: Float = 0f, // -100..100
  val balanceRed: Float = 0f, // -100..100
  val balanceGreen: Float = 0f, // -100..100
  val balanceBlue: Float = 0f, // -100..100
  val levelsBlack: Int = 0, // 0..254
  val levelsGamma: Float = 1f, // 0.2..3.0
  val levelsWhite: Int = 255, // 1..255
  val blurRadius: Int = 8, // 1..30
  val sharpenAmount: Float = 1.2f, // 0.2..3.0
  val pixelSize: Int = 14, // 2..64
  val posterizeLevels: Int = 5, // 2..16
  val vignetteStrength: Float = 0.65f, // 0..1
)

data class LayerSnapshot(
  val id: String,
  val name: String,
  val bitmap: Bitmap,
  val visible: Boolean,
  val opacity: Float,
  val blendMode: BlendModeType,
  val offsetX: Float,
  val offsetY: Float,
  val lockAlpha: Boolean,
)

data class HistoryEntry(
  val id: String,
  val label: String,
  val timestampMs: Long,
  val canvasWidth: Int,
  val canvasHeight: Int,
  val activeLayerId: String,
  val layers: List<LayerSnapshot>,
  val selection: SelectionShape,
)

enum class DockPanel {
  NONE,
  LAYERS,
  FILTERS,
  COLOR_PICKER,
  HISTORY,
  EXPORT,
  NEW_PROJECT,
}

data class HistogramData(
  val red: IntArray,
  val green: IntArray,
  val blue: IntArray,
  val luma: IntArray,
) {
  companion object {
    val Empty = HistogramData(IntArray(256), IntArray(256), IntArray(256), IntArray(256))
  }
}
