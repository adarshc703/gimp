package com.example.gimp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.gimp.model.SelectionShape
import com.example.gimp.model.ToolId
import com.example.gimp.model.ToolOptions
import kotlin.math.roundToInt

fun toolIcon(tool: ToolId): ImageVector {
  return when (tool) {
    ToolId.MOVE -> Icons.Default.OpenWith
    ToolId.PAN_ZOOM -> Icons.Default.PanTool
    ToolId.RECT_SELECT -> Icons.Default.CropSquare
    ToolId.ELLIPSE_SELECT -> Icons.Default.RadioButtonUnchecked
    ToolId.LASSO_SELECT -> Icons.Default.Gesture
    ToolId.FUZZY_SELECT -> Icons.Default.AutoFixHigh
    ToolId.BRUSH -> Icons.Default.Brush
    ToolId.PENCIL -> Icons.Default.Edit
    ToolId.AIRBRUSH -> Icons.Default.Grain
    ToolId.ERASER -> Icons.Outlined.CleaningServices
    ToolId.BUCKET_FILL -> Icons.Default.FormatColorFill
    ToolId.GRADIENT -> Icons.Default.Gradient
    ToolId.CLONE_STAMP -> Icons.Default.ContentCopy
    ToolId.SMUDGE_BLUR -> Icons.Default.BlurOn
    ToolId.EYEDROPPER -> Icons.Default.Colorize
    ToolId.TEXT -> Icons.Default.TextFields
    ToolId.CROP -> Icons.Default.Crop
  }
}

@Composable
fun GimpColorSwatches(
  fgColor: Int,
  bgColor: Int,
  onOpenPicker: () -> Unit,
  onSwap: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier,
  ) {
    Box(
      modifier = Modifier
        .size(44.dp)
        .clickable(onClick = onOpenPicker)
        .testTag("fg_bg_swatch_button"),
    ) {
      // Background swatch
      Box(
        modifier = Modifier
          .size(26.dp)
          .align(Alignment.BottomEnd)
          .clip(RoundedCornerShape(6.dp))
          .background(Color(bgColor))
          .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
      )
      // Foreground swatch
      Box(
        modifier = Modifier
          .size(28.dp)
          .align(Alignment.TopStart)
          .clip(RoundedCornerShape(6.dp))
          .background(Color(fgColor))
          .border(2.dp, Color.White, RoundedCornerShape(6.dp)),
      )
    }
    IconButton(
      onClick = onSwap,
      modifier = Modifier
        .size(34.dp)
        .testTag("swap_colors_button"),
    ) {
      Icon(
        imageVector = Icons.Default.SwapHoriz,
        contentDescription = "Swap Foreground and Background Colors",
        modifier = Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun VerticalToolRail(
  activeTool: ToolId,
  fgColor: Int,
  bgColor: Int,
  onSelectTool: (ToolId) -> Unit,
  onOpenColorPicker: () -> Unit,
  onSwapColors: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxHeight().width(76.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .verticalScroll(rememberScrollState())
        .padding(vertical = 8.dp, horizontal = 6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      GimpColorSwatches(
        fgColor = fgColor,
        bgColor = bgColor,
        onOpenPicker = onOpenColorPicker,
        onSwap = onSwapColors,
      )
      Spacer(Modifier.height(4.dp))
      ToolId.entries.forEach { tool ->
        val selected = tool == activeTool
        ToolItemTile(
          tool = tool,
          selected = selected,
          onClick = { onSelectTool(tool) },
        )
      }
    }
  }
}

@Composable
fun HorizontalToolDock(
  activeTool: ToolId,
  fgColor: Int,
  bgColor: Int,
  onSelectTool: (ToolId) -> Unit,
  onOpenColorPicker: () -> Unit,
  onSwapColors: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
      GimpColorSwatches(
        fgColor = fgColor,
        bgColor = bgColor,
        onOpenPicker = onOpenColorPicker,
        onSwap = onSwapColors,
      )
      Spacer(Modifier.width(6.dp))
      Row(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ToolId.entries.forEach { tool ->
          ToolItemTile(
            tool = tool,
            selected = tool == activeTool,
            onClick = { onSelectTool(tool) },
          )
        }
      }
    }
  }
}

@Composable
private fun ToolItemTile(
  tool: ToolId,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
  val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
  val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = bg,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .width(58.dp)
      .testTag("tool_${tool.name.lowercase()}"),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
      Icon(
        imageVector = toolIcon(tool),
        contentDescription = tool.label,
        tint = fg,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = tool.shortLabel,
        style = MaterialTheme.typography.bodySmall,
        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun ToolOptionsStrip(
  activeTool: ToolId,
  options: ToolOptions,
  selection: SelectionShape,
  clonePickMode: Boolean,
  hasCloneSource: Boolean,
  onToggleClonePickMode: () -> Unit,
  onUpdateOptions: ((ToolOptions) -> ToolOptions) -> Unit,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onInvertSelection: () -> Unit,
  onDeleteSelectedPixels: () -> Unit,
  onApplyCrop: () -> Unit,
  onRotate90: (Boolean) -> Unit,
  onFlipActive: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
      ) {
        Text(
          text = activeTool.label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }

      when (activeTool) {
        ToolId.BRUSH, ToolId.PENCIL, ToolId.AIRBRUSH, ToolId.ERASER, ToolId.SMUDGE_BLUR, ToolId.CLONE_STAMP -> {
          CompactSlider(
            label = "Size ${options.brushSize.roundToInt()}px",
            value = options.brushSize,
            range = 2f..140f,
            onValueChange = { v -> onUpdateOptions { it.copy(brushSize = v) } },
          )
          if (activeTool != ToolId.SMUDGE_BLUR) {
            CompactSlider(
              label = "Opacity ${(options.brushOpacity * 100).roundToInt()}%",
              value = options.brushOpacity,
              range = 0.05f..1f,
              onValueChange = { v -> onUpdateOptions { it.copy(brushOpacity = v) } },
            )
          }
          if (activeTool == ToolId.BRUSH || activeTool == ToolId.ERASER || activeTool == ToolId.CLONE_STAMP) {
            CompactSlider(
              label = "Hard ${(options.brushHardness * 100).roundToInt()}%",
              value = options.brushHardness,
              range = 0.05f..1f,
              onValueChange = { v -> onUpdateOptions { it.copy(brushHardness = v) } },
            )
          }
          if (activeTool == ToolId.CLONE_STAMP) {
            FilterChip(
              selected = clonePickMode,
              onClick = onToggleClonePickMode,
              label = {
                Text(
                  if (clonePickMode) "Tap Canvas for Source"
                  else if (hasCloneSource) "Repick Source"
                  else "Pick Source",
                )
              },
            )
          }
        }

        ToolId.BUCKET_FILL, ToolId.FUZZY_SELECT -> {
          CompactSlider(
            label = "Tolerance ${options.fillTolerance}",
            value = options.fillTolerance.toFloat(),
            range = 0f..140f,
            onValueChange = { v -> onUpdateOptions { it.copy(fillTolerance = v.roundToInt()) } },
          )
          if (activeTool == ToolId.BUCKET_FILL) {
            FilterChip(
              selected = options.fillContiguous,
              onClick = { onUpdateOptions { it.copy(fillContiguous = !it.fillContiguous) } },
              label = { Text(if (options.fillContiguous) "Contiguous" else "Global Color") },
            )
          }
        }

        ToolId.GRADIENT -> {
          FilterChip(
            selected = !options.gradientRadial,
            onClick = { onUpdateOptions { it.copy(gradientRadial = false) } },
            label = { Text("Linear") },
          )
          FilterChip(
            selected = options.gradientRadial,
            onClick = { onUpdateOptions { it.copy(gradientRadial = true) } },
            label = { Text("Radial") },
          )
          CompactSlider(
            label = "Opacity ${(options.brushOpacity * 100).roundToInt()}%",
            value = options.brushOpacity,
            range = 0.1f..1f,
            onValueChange = { v -> onUpdateOptions { it.copy(brushOpacity = v) } },
          )
        }

        ToolId.CROP -> {
          FilterChip(
            selected = true,
            onClick = onApplyCrop,
            leadingIcon = { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) },
            label = { Text("Apply Crop") },
          )
          IconButton(onClick = { onRotate90(false) }) {
            Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate 90° CCW")
          }
          IconButton(onClick = { onRotate90(true) }) {
            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90° CW")
          }
          FilterChip(
            selected = false,
            onClick = { onFlipActive(true) },
            leadingIcon = { Icon(Icons.Default.Flip, null, Modifier.size(16.dp)) },
            label = { Text("Flip H") },
          )
        }

        ToolId.MOVE -> {
          FilterChip(
            selected = false,
            onClick = { onFlipActive(true) },
            leadingIcon = { Icon(Icons.Default.Flip, null, Modifier.size(16.dp)) },
            label = { Text("Flip H") },
          )
          FilterChip(
            selected = false,
            onClick = { onFlipActive(false) },
            label = { Text("Flip V") },
          )
          IconButton(onClick = { onRotate90(false) }) {
            Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate Canvas CCW")
          }
          IconButton(onClick = { onRotate90(true) }) {
            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate Canvas CW")
          }
        }

        ToolId.TEXT -> {
          Text(
            text = "Tap anywhere on the canvas to add a text layer",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        else -> Unit
      }

      // Quick Selection controls whenever selection tools or active selection exists
      if (selection !is SelectionShape.None || activeTool in setOf(
          ToolId.RECT_SELECT,
          ToolId.ELLIPSE_SELECT,
          ToolId.LASSO_SELECT,
          ToolId.FUZZY_SELECT,
        )
      ) {
        FilterChip(
          selected = false,
          onClick = onSelectAll,
          leadingIcon = { Icon(Icons.Default.SelectAll, null, Modifier.size(15.dp)) },
          label = { Text("All") },
        )
        if (selection !is SelectionShape.None) {
          FilterChip(
            selected = false,
            onClick = onInvertSelection,
            label = { Text("Invert") },
          )
          FilterChip(
            selected = false,
            onClick = onDeleteSelectedPixels,
            leadingIcon = { Icon(Icons.Default.DeleteSweep, null, Modifier.size(15.dp)) },
            label = { Text("Clear Px") },
          )
          FilterChip(
            selected = false,
            onClick = onClearSelection,
            leadingIcon = { Icon(Icons.Default.Close, null, Modifier.size(15.dp)) },
            label = { Text("Deselect") },
          )
        }
      }
    }
  }
}

@Composable
private fun CompactSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.width(86.dp),
    )
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      modifier = Modifier.width(106.dp),
      colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
      ),
    )
  }
}
