package com.example.gimp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.gimp.model.FilterParams
import com.example.gimp.model.FilterType
import kotlin.math.roundToInt

@Composable
fun FiltersDockPanel(
  activeFilter: FilterType?,
  params: FilterParams,
  hasSelection: Boolean,
  onSelectFilter: (FilterType) -> Unit,
  onUpdateParams: (FilterParams) -> Unit,
  onApply: () -> Unit,
  onCancel: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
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
          Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Spacer(Modifier.width(8.dp))
          Column {
            Text(
              text = activeFilter?.title ?: "Colors & GEGL Filters",
              style = MaterialTheme.typography.titleMedium,
            )
            if (hasSelection) {
              Text(
                text = "Clipped to active selection mask",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
        IconButton(
          onClick = {
            if (activeFilter != null) onCancel()
            onClose()
          },
          modifier = Modifier.testTag("close_filters_button"),
        ) {
          Icon(Icons.Default.Close, contentDescription = "Close Filters Panel")
        }
      }

      Spacer(Modifier.height(8.dp))

      // Filter Picker Strip
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterType.entries.forEach { filter ->
          FilterChip(
            selected = filter == activeFilter,
            onClick = { onSelectFilter(filter) },
            label = { Text(filter.title) },
            modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
          )
        }
      }

      if (activeFilter != null) {
        Spacer(Modifier.height(10.dp))
        when (activeFilter) {
          FilterType.BRIGHTNESS_CONTRAST -> {
            FilterParamSlider(
              label = "Brightness",
              valueText = "${params.brightness.roundToInt()}",
              value = params.brightness,
              range = -100f..100f,
              onValueChange = { onUpdateParams(params.copy(brightness = it)) },
            )
            FilterParamSlider(
              label = "Contrast",
              valueText = "${params.contrast.roundToInt()}",
              value = params.contrast,
              range = -100f..100f,
              onValueChange = { onUpdateParams(params.copy(contrast = it)) },
            )
          }

          FilterType.HUE_SATURATION -> {
            FilterParamSlider(
              label = "Hue",
              valueText = "${params.hueShift.roundToInt()}°",
              value = params.hueShift,
              range = -180f..180f,
              onValueChange = { onUpdateParams(params.copy(hueShift = it)) },
            )
            FilterParamSlider(
              label = "Saturation",
              valueText = "${params.saturation.roundToInt()}%",
              value = params.saturation,
              range = -100f..100f,
              onValueChange = { onUpdateParams(params.copy(saturation = it)) },
            )
            FilterParamSlider(
              label = "Lightness",
              valueText = "${params.lightness.roundToInt()}%",
              value = params.lightness,
              range = -50f..50f,
              onValueChange = { onUpdateParams(params.copy(lightness = it)) },
            )
          }

          FilterType.COLOR_BALANCE -> {
            FilterParamSlider(
              label = "Cyan / Red",
              valueText = "${params.balanceRed.roundToInt()}",
              value = params.balanceRed,
              range = -100f..100f,
              onValueChange = { onUpdateParams(params.copy(balanceRed = it)) },
            )
            FilterParamSlider(
              label = "Magenta / Green",
              valueText = "${params.balanceGreen.roundToInt()}",
              value = params.balanceGreen,
              range = -100f..100f,
              onValueChange = { onUpdateParams(params.copy(balanceGreen = it)) },
            )
            FilterParamSlider(
              label = "Yellow / Blue",
              valueText = "${params.balanceBlue.roundToInt()}",
              value = params.balanceBlue,
              range = -100f..100f,
              onValueChange = { onUpdateParams(params.copy(balanceBlue = it)) },
            )
          }

          FilterType.LEVELS -> {
            FilterParamSlider(
              label = "Black Point",
              valueText = "${params.levelsBlack}",
              value = params.levelsBlack.toFloat(),
              range = 0f..220f,
              onValueChange = {
                val b = it.roundToInt().coerceAtMost(params.levelsWhite - 10)
                onUpdateParams(params.copy(levelsBlack = b))
              },
            )
            FilterParamSlider(
              label = "Gamma",
              valueText = String.format("%.2f", params.levelsGamma),
              value = params.levelsGamma,
              range = 0.25f..2.6f,
              onValueChange = { onUpdateParams(params.copy(levelsGamma = it)) },
            )
            FilterParamSlider(
              label = "White Point",
              valueText = "${params.levelsWhite}",
              value = params.levelsWhite.toFloat(),
              range = 35f..255f,
              onValueChange = {
                val w = it.roundToInt().coerceAtLeast(params.levelsBlack + 10)
                onUpdateParams(params.copy(levelsWhite = w))
              },
            )
          }

          FilterType.GAUSSIAN_BLUR -> {
            FilterParamSlider(
              label = "Blur Radius",
              valueText = "${params.blurRadius}px",
              value = params.blurRadius.toFloat(),
              range = 1f..28f,
              onValueChange = { onUpdateParams(params.copy(blurRadius = it.roundToInt())) },
            )
          }

          FilterType.SHARPEN -> {
            FilterParamSlider(
              label = "Amount",
              valueText = String.format("%.1f", params.sharpenAmount),
              value = params.sharpenAmount,
              range = 0.2f..3f,
              onValueChange = { onUpdateParams(params.copy(sharpenAmount = it)) },
            )
          }

          FilterType.PIXELIZE -> {
            FilterParamSlider(
              label = "Block Size",
              valueText = "${params.pixelSize}px",
              value = params.pixelSize.toFloat(),
              range = 2f..60f,
              onValueChange = { onUpdateParams(params.copy(pixelSize = it.roundToInt())) },
            )
          }

          FilterType.POSTERIZE -> {
            FilterParamSlider(
              label = "Levels",
              valueText = "${params.posterizeLevels}",
              value = params.posterizeLevels.toFloat(),
              range = 2f..16f,
              onValueChange = { onUpdateParams(params.copy(posterizeLevels = it.roundToInt())) },
            )
          }

          FilterType.VIGNETTE -> {
            FilterParamSlider(
              label = "Strength",
              valueText = "${(params.vignetteStrength * 100).roundToInt()}%",
              value = params.vignetteStrength,
              range = 0.05f..1f,
              onValueChange = { onUpdateParams(params.copy(vignetteStrength = it)) },
            )
          }

          FilterType.EDGE_DETECT, FilterType.SEPIA, FilterType.DESATURATE, FilterType.INVERT -> {
            Text(
              text = "Live preview active on canvas. Tap Apply to commit to the active layer.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 8.dp),
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f).testTag("cancel_filter_button"),
          ) {
            Text("Cancel")
          }
          Button(
            onClick = onApply,
            modifier = Modifier.weight(1f).testTag("apply_filter_button"),
          ) {
            Icon(Icons.Default.Check, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Apply")
          }
        }
      } else {
        Spacer(Modifier.height(6.dp))
        Text(
          text = "Select an adjustment or filter above for real-time canvas preview.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun FilterParamSlider(
  label: String,
  valueText: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(106.dp))
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = valueText,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.width(52.dp),
    )
  }
}
