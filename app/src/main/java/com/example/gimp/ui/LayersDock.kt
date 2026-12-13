package com.example.gimp.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.gimp.model.BlendModeType
import com.example.gimp.model.GimpLayer
import kotlin.math.roundToInt

@Composable
fun LayersDockPanel(
  layers: List<GimpLayer>,
  activeLayerId: String,
  thumbnails: Map<String, Bitmap>,
  onSelectLayer: (String) -> Unit,
  onAddBlankLayer: () -> Unit,
  onImportPhotoLayer: () -> Unit,
  onDuplicateLayer: () -> Unit,
  onMergeDown: () -> Unit,
  onFlatten: () -> Unit,
  onDeleteLayer: (String) -> Unit,
  onMoveLayer: (String, Boolean) -> Unit,
  onToggleVisibility: (String) -> Unit,
  onToggleLockAlpha: (String) -> Unit,
  onSetOpacity: (String, Float, Boolean) -> Unit,
  onSetBlendMode: (String, BlendModeType) -> Unit,
  onRenameLayer: (String, String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeLayer = layers.firstOrNull { it.id == activeLayerId }
  var blendMenuOpen by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<GimpLayer?>(null) }
  var renameText by remember { mutableStateOf("") }

  Surface(
    modifier = modifier,
    color = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      // Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(8.dp))
          Text("Layers (${layers.size})", style = MaterialTheme.typography.titleMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onAddBlankLayer, modifier = Modifier.testTag("add_layer_button")) {
            Icon(Icons.Default.Add, contentDescription = "Add Blank Layer")
          }
          IconButton(onClick = onImportPhotoLayer, modifier = Modifier.testTag("import_photo_layer_button")) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import Photo as Layer")
          }
          IconButton(onClick = onDuplicateLayer, modifier = Modifier.testTag("duplicate_layer_button")) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate Active Layer")
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_layers_button")) {
            Icon(Icons.Default.Close, contentDescription = "Close Layers Panel")
          }
        }
      }

      // Active Layer Controls (Blend Mode, Opacity, Alpha Lock, Merge/Flatten)
      if (activeLayer != null) {
        Spacer(Modifier.height(6.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box {
            OutlinedButton(
              onClick = { blendMenuOpen = true },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.testTag("blend_mode_button"),
            ) {
              Text(
                text = "Mode: ${activeLayer.blendMode.label}",
                style = MaterialTheme.typography.labelMedium,
              )
            }
            DropdownMenu(
              expanded = blendMenuOpen,
              onDismissRequest = { blendMenuOpen = false },
            ) {
              BlendModeType.entries.forEach { mode ->
                DropdownMenuItem(
                  text = { Text(mode.label) },
                  onClick = {
                    blendMenuOpen = false
                    onSetBlendMode(activeLayer.id, mode)
                  },
                )
              }
            }
          }

          FilterChip(
            selected = activeLayer.lockAlpha,
            onClick = { onToggleLockAlpha(activeLayer.id) },
            leadingIcon = {
              Icon(
                imageVector = if (activeLayer.lockAlpha) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text("Alpha") },
          )

          Spacer(Modifier.weight(1f))

          IconButton(onClick = onMergeDown, enabled = layers.indexOf(activeLayer) > 0) {
            Icon(Icons.Default.MergeType, contentDescription = "Merge Down")
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Opacity ${(activeLayer.opacity * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(88.dp),
          )
          Slider(
            value = activeLayer.opacity,
            onValueChange = { onSetOpacity(activeLayer.id, it, false) },
            onValueChangeFinished = { onSetOpacity(activeLayer.id, activeLayer.opacity, true) },
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = onFlatten, enabled = layers.size > 1) {
            Text("Flatten")
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Spacer(Modifier.height(8.dp))

      // Top-to-bottom stack (reverse index like GIMP)
      val reversed = layers.asReversed()
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().height(230.dp),
      ) {
        itemsIndexed(reversed, key = { _, item -> item.id }) { revIdx, layer ->
          val isSelected = layer.id == activeLayerId
          val origIdx = layers.size - 1 - revIdx
          LayerRowCard(
            layer = layer,
            thumbnail = thumbnails[layer.id],
            selected = isSelected,
            canMoveUp = origIdx < layers.lastIndex,
            canMoveDown = origIdx > 0,
            canDelete = layers.size > 1,
            onSelect = { onSelectLayer(layer.id) },
            onRename = {
              renameTarget = layer
              renameText = layer.name
            },
            onToggleVisibility = { onToggleVisibility(layer.id) },
            onMoveUp = { onMoveLayer(layer.id, true) },
            onMoveDown = { onMoveLayer(layer.id, false) },
            onDelete = { onDeleteLayer(layer.id) },
          )
        }
      }
    }
  }

  renameTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text("Rename Layer") },
      text = {
        OutlinedTextField(
          value = renameText,
          onValueChange = { renameText = it },
          singleLine = true,
          label = { Text("Layer Name") },
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onRenameLayer(target.id, renameText)
            renameTarget = null
          },
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun LayerRowCard(
  layer: GimpLayer,
  thumbnail: Bitmap?,
  selected: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  canDelete: Boolean,
  onSelect: () -> Unit,
  onRename: () -> Unit,
  onToggleVisibility: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    else MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(
      width = if (selected) 1.5.dp else 1.dp,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onSelect)
      .testTag("layer_card_${layer.id}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
      IconButton(onClick = onToggleVisibility, modifier = Modifier.size(38.dp)) {
        Icon(
          imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
          contentDescription = if (layer.visible) "Hide Layer" else "Show Layer",
          tint = if (layer.visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }

      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(Color(0xFF2B303A))
          .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
      ) {
        if (thumbnail != null) {
          Image(
            bitmap = thumbnail.asImageBitmap(),
            contentDescription = "${layer.name} thumbnail",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(40.dp),
          )
        }
      }

      Spacer(Modifier.width(10.dp))

      Column(modifier = Modifier.weight(1f).clickable(onClick = onRename)) {
        Text(
          text = layer.name,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${layer.blendMode.label} • ${(layer.opacity * 100).roundToInt()}%",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(34.dp)) {
        Icon(Icons.Default.ArrowUpward, contentDescription = "Move Layer Up", modifier = Modifier.size(16.dp))
      }
      IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(34.dp)) {
        Icon(Icons.Default.ArrowDownward, contentDescription = "Move Layer Down", modifier = Modifier.size(16.dp))
      }
      IconButton(onClick = onDelete, enabled = canDelete, modifier = Modifier.size(34.dp)) {
        Icon(
          Icons.Default.DeleteOutline,
          contentDescription = "Delete Layer",
          tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
