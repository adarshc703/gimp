package com.example.gimp.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private val StudioSwatches = listOf(
  0xFF000000.toInt(),
  0xFFFFFFFF.toInt(),
  0xFF38BDF8.toInt(),
  0xFF0284C7.toInt(),
  0xFFF59E0B.toInt(),
  0xFFEF4444.toInt(),
  0xFFF43F5E.toInt(),
  0xFFEC4899.toInt(),
  0xFFA855F7.toInt(),
  0xFF10B981.toInt(),
  0xFF84CC16.toInt(),
  0xFF64748B.toInt(),
)

@Composable
fun ColorPickerDockPanel(
  fgColor: Int,
  bgColor: Int,
  onSetFg: (Int) -> Unit,
  onSetBg: (Int) -> Unit,
  onSwap: () -> Unit,
  onResetDefaults: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var editingForeground by remember { mutableStateOf(true) }
  val activeInt = if (editingForeground) fgColor else bgColor

  val hsvInit = remember(activeInt) {
    FloatArray(3).also { AndroidColor.colorToHSV(activeInt, it) }
  }
  var hue by remember(editingForeground) { mutableFloatStateOf(hsvInit[0]) }
  var sat by remember(editingForeground) { mutableFloatStateOf(hsvInit[1]) }
  var value by remember(editingForeground) { mutableFloatStateOf(hsvInit[2]) }

  fun emitHsv(h: Float, s: Float, v: Float) {
    hue = h
    sat = s
    value = v
    val argb = AndroidColor.HSVToColor(255, floatArrayOf(h, s, v))
    if (editingForeground) onSetFg(argb) else onSetBg(argb)
  }

  Surface(
    modifier = modifier,
    color = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(8.dp))
          Text("Color Chooser", style = MaterialTheme.typography.titleMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onSwap) {
            Icon(Icons.Default.SwapHoriz, contentDescription = "Swap FG/BG")
          }
          IconButton(onClick = onResetDefaults) {
            Icon(Icons.Default.Refresh, contentDescription = "Reset Black/White")
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_color_picker")) {
            Icon(Icons.Default.Close, contentDescription = "Close Color Picker")
          }
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilterChip(
          selected = editingForeground,
          onClick = { editingForeground = true },
          label = { Text("Foreground") },
        )
        FilterChip(
          selected = !editingForeground,
          onClick = { editingForeground = false },
          label = { Text("Background") },
        )
        Spacer(Modifier.weight(1f))
        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(activeInt))
            .border(1.5.dp, Color.White, RoundedCornerShape(6.dp)),
        )
        Text(
          text = String.format("#%06X", 0xFFFFFF and activeInt),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Spacer(Modifier.height(10.dp))

      // 2D Saturation / Value Pad
      val pureHueColor = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(132.dp)
          .clip(RoundedCornerShape(12.dp))
          .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
          .pointerInput(hue, editingForeground) {
            detectTapGestures { pos ->
              val s = (pos.x / size.width).coerceIn(0f, 1f)
              val v = (1f - pos.y / size.height).coerceIn(0f, 1f)
              emitHsv(hue, s, v)
            }
          }
          .pointerInput(hue, editingForeground) {
            detectDragGestures { change, _ ->
              change.consume()
              val s = (change.position.x / size.width).coerceIn(0f, 1f)
              val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
              emitHsv(hue, s, v)
            }
          },
      ) {
        drawRect(
          brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)),
        )
        drawRect(
          brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
        )
        val cx = sat * size.width
        val cy = (1f - value) * size.height
        drawCircle(Color.Black, radius = 10f, center = Offset(cx, cy), style = Stroke(3f))
        drawCircle(Color.White, radius = 8f, center = Offset(cx, cy), style = Stroke(2f))
      }

      Spacer(Modifier.height(10.dp))

      // Hue Spectrum Bar
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Hue", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(36.dp))
        Slider(
          value = hue.coerceIn(0f, 360f),
          onValueChange = { emitHsv(it, sat, value) },
          valueRange = 0f..360f,
          modifier = Modifier.weight(1f),
        )
      }

      // Quick Swatches
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        StudioSwatches.forEach { swatch ->
          Box(
            modifier = Modifier
              .size(22.dp)
              .clip(CircleShape)
              .background(Color(swatch))
              .border(
                width = if ((swatch and 0xFFFFFF) == (activeInt and 0xFFFFFF)) 2.dp else 1.dp,
                color = if ((swatch and 0xFFFFFF) == (activeInt and 0xFFFFFF)) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
              )
              .clickable {
                val arr = FloatArray(3)
                AndroidColor.colorToHSV(swatch, arr)
                emitHsv(arr[0], arr[1], arr[2])
              },
          )
        }
      }
    }
  }
}
