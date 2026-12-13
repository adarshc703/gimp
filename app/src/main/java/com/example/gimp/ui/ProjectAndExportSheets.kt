package com.example.gimp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.gimp.io.ExportFormat
import com.example.gimp.model.HistoryEntry
import com.example.gimp.viewmodel.SampleTemplate

@Composable
fun HistoryDockPanel(
  entries: List<HistoryEntry>,
  currentIndex: Int,
  onJumpToHistory: (Int) -> Unit,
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
          Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(8.dp))
          Text("Undo History (${entries.size})", style = MaterialTheme.typography.titleMedium)
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("close_history_button")) {
          Icon(Icons.Default.Close, contentDescription = "Close History")
        }
      }
      Spacer(Modifier.height(8.dp))
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().height(210.dp),
      ) {
        itemsIndexed(entries) { idx, entry ->
          val active = idx == currentIndex
          val future = idx > currentIndex
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (active) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (future) 0.45f else 1f),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onJumpToHistory(idx) },
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Text(
                text = "${idx + 1}. ${entry.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface.copy(alpha = if (future) 0.55f else 1f),
              )
              Text(
                text = "${entry.layers.size} layers",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun NewProjectDockPanel(
  onOpenTemplate: (SampleTemplate) -> Unit,
  onCreateCustom: (String, Int, Int, Boolean) -> Unit,
  onPickPhoto: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var projectName by remember { mutableStateOf("Artwork") }
  var widthText by remember { mutableStateOf("1080") }
  var heightText by remember { mutableStateOf("1080") }
  var whiteBg by remember { mutableStateOf(false) }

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
        Text("New Canvas & Samples", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onClose, modifier = Modifier.testTag("close_new_project_button")) {
          Icon(Icons.Default.Close, contentDescription = "Close")
        }
      }

      Spacer(Modifier.height(6.dp))
      OutlinedButton(
        onClick = onPickPhoto,
        modifier = Modifier.fillMaxWidth().testTag("open_photo_picker_button"),
      ) {
        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Open Photo from Gallery")
      }

      Spacer(Modifier.height(10.dp))
      Text("Starter Studios", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.height(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SampleTemplate.entries) { tpl ->
          Surface(
            onClick = { onOpenTemplate(tpl) },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.width(148.dp),
          ) {
            Column(modifier = Modifier.padding(8.dp)) {
              val previewRes = when (tpl) {
                SampleTemplate.ALPINE_SUNSET -> R.drawable.img_sample_landscape_1797176684112
                SampleTemplate.NEON_CYBERPUNK -> R.drawable.img_sample_cyberpunk_1797176683549
                else -> null
              }
              if (previewRes != null) {
                Image(
                  painter = painterResource(previewRes),
                  contentDescription = tpl.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.height(6.dp))
              }
              Text(tpl.title, style = MaterialTheme.typography.titleSmall)
              Text(tpl.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }

      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = projectName,
          onValueChange = { projectName = it },
          label = { Text("Name") },
          singleLine = true,
          modifier = Modifier.weight(1.4f),
        )
        OutlinedTextField(
          value = widthText,
          onValueChange = { widthText = it.filter(Char::isDigit) },
          label = { Text("W (px)") },
          singleLine = true,
          modifier = Modifier.weight(0.8f),
        )
        OutlinedTextField(
          value = heightText,
          onValueChange = { heightText = it.filter(Char::isDigit) },
          label = { Text("H (px)") },
          singleLine = true,
          modifier = Modifier.weight(0.8f),
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { whiteBg = !whiteBg }) {
          Checkbox(checked = whiteBg, onCheckedChange = { whiteBg = it })
          Text("White Background", style = MaterialTheme.typography.bodyMedium)
        }
        Button(
          onClick = {
            val w = widthText.toIntOrNull() ?: 1080
            val h = heightText.toIntOrNull() ?: 1080
            onCreateCustom(projectName, w, h, whiteBg)
          },
          modifier = Modifier.testTag("create_canvas_button"),
        ) {
          Text("Create Canvas")
        }
      }
    }
  }
}

@Composable
fun ExportDockPanel(
  projectName: String,
  canvasWidth: Int,
  canvasHeight: Int,
  onSaveToGallery: (ExportFormat, Int) -> Unit,
  onShare: (ExportFormat, Int) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var format by remember { mutableStateOf(ExportFormat.PNG) }
  var quality by remember { mutableIntStateOf(95) }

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
        Column {
          Text("Export Composite Image", style = MaterialTheme.typography.titleMedium)
          Text(
            "$projectName • ${canvasWidth}×${canvasHeight}px",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("close_export_button")) {
          Icon(Icons.Default.Close, contentDescription = "Close Export")
        }
      }

      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExportFormat.entries.forEach { fmt ->
          FilterChip(
            selected = format == fmt,
            onClick = { format = fmt },
            label = { Text(fmt.label) },
          )
        }
      }

      if (format == ExportFormat.JPEG) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Quality $quality%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(84.dp))
          Slider(
            value = quality.toFloat(),
            onValueChange = { quality = it.toInt() },
            valueRange = 40f..100f,
            modifier = Modifier.weight(1f),
          )
        }
      }

      Spacer(Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = { onShare(format, quality) },
          modifier = Modifier.weight(1f).testTag("share_export_button"),
        ) {
          Icon(Icons.Default.Share, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text("Share")
        }
        Button(
          onClick = { onSaveToGallery(format, quality) },
          modifier = Modifier.weight(1f).testTag("save_gallery_button"),
        ) {
          Icon(Icons.Default.Download, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text("Save to Gallery")
        }
      }
    }
  }
}

@Composable
fun TextToolDialog(
  initialText: String,
  initialSize: Float,
  onConfirm: (String, Float) -> Unit,
  onDismiss: () -> Unit,
) {
  var text by remember { mutableStateOf(initialText) }
  var size by remember { mutableStateOf(initialSize) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Text Layer") },
    text = {
      Column {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          label = { Text("Text") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text("Size: ${size.toInt()}px", style = MaterialTheme.typography.labelSmall)
        Slider(
          value = size,
          onValueChange = { size = it },
          valueRange = 18f..180f,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(text, size) }) {
        Text("Place Text")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
