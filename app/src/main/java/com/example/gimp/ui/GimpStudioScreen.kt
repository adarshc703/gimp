package com.example.gimp.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gimp.model.DockPanel
import com.example.gimp.model.SelectionShape
import com.example.gimp.model.ToolId
import com.example.gimp.viewmodel.GimpUiState
import com.example.gimp.viewmodel.GimpViewModel

@Composable
fun GimpStudioScreen(viewModel: GimpViewModel) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  var clonePickMode by remember { mutableStateOf(false) }
  var pendingTextPos by remember { mutableStateOf<Offset?>(null) }

  val openPhotoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.importPhotoAsNewProject(uri)
    }
  }

  val importLayerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.importPhotoAsLayer(uri)
    }
  }

  BackHandler(enabled = state.activeDock != DockPanel.NONE) {
    if (state.activeFilter != null) viewModel.cancelFilter()
    viewModel.closeDock()
  }

  LaunchedEffect(state.statusMessage) {
    val msg = state.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  LaunchedEffect(state.activeTool) {
    if (state.activeTool != ToolId.CLONE_STAMP) {
      clonePickMode = false
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      StudioTopBar(
        state = state,
        onNewProject = { viewModel.toggleDock(DockPanel.NEW_PROJECT) },
        onUndo = { viewModel.undo() },
        onRedo = { viewModel.redo() },
        onToggleHistogram = { viewModel.toggleHistogram() },
        onToggleHistory = { viewModel.toggleDock(DockPanel.HISTORY) },
        onExport = { viewModel.toggleDock(DockPanel.EXPORT) },
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      val isWide = maxWidth >= 680.dp

      if (isWide) {
        Row(modifier = Modifier.fillMaxSize()) {
          VerticalToolRail(
            activeTool = state.activeTool,
            fgColor = state.foregroundColor,
            bgColor = state.backgroundColor,
            onSelectTool = { viewModel.selectTool(it) },
            onOpenColorPicker = { viewModel.toggleDock(DockPanel.COLOR_PICKER) },
            onSwapColors = { viewModel.swapColors() },
          )

          Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            ToolOptionsStrip(
              activeTool = state.activeTool,
              options = state.toolOptions,
              selection = state.selection,
              clonePickMode = clonePickMode,
              hasCloneSource = state.cloneSourceCanvas != null,
              onToggleClonePickMode = { clonePickMode = !clonePickMode },
              onUpdateOptions = { viewModel.updateToolOptions(it) },
              onSelectAll = { viewModel.selectAll() },
              onClearSelection = { viewModel.clearSelection() },
              onInvertSelection = { viewModel.invertSelection() },
              onDeleteSelectedPixels = { viewModel.clearSelectedPixelsOnActiveLayer() },
              onApplyCrop = { viewModel.applyCrop() },
              onRotate90 = { viewModel.rotateCanvas90(it) },
              onFlipActive = { viewModel.flipActiveLayer(it) },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
              StudioCanvasViewport(
                state = state,
                clonePickMode = clonePickMode,
                onCloneSourcePicked = {
                  viewModel.setCloneSource(it)
                  clonePickMode = false
                },
                onBeginStroke = { viewModel.beginStroke(it) },
                onContinueStroke = { viewModel.continueStroke(it) },
                onEndStroke = { viewModel.endStroke() },
                onMoveLayer = { dx, dy, commit -> viewModel.moveActiveLayerBy(dx, dy, commit) },
                onSelectionComplete = { viewModel.setSelectionShape(it) },
                onFuzzySelect = { viewModel.fuzzySelectAt(it) },
                onBucketFill = { viewModel.applyBucketFill(it) },
                onGradientComplete = { s, e -> viewModel.applyGradient(s, e) },
                onEyedropper = { viewModel.pickColorAt(it) },
                onTextTap = { pendingTextPos = it },
                onCropChanged = { viewModel.updateCropRect(it) },
              )
              if (state.isBusy) {
                BusyOverlay()
              }
            }

            StudioBottomPanelSwitcher(
              activeDock = state.activeDock,
              layerCount = state.layers.size,
              hasFilter = state.activeFilter != null,
              onToggleLayers = { viewModel.toggleDock(DockPanel.LAYERS) },
              onToggleFilters = { viewModel.toggleDock(DockPanel.FILTERS) },
              onToggleColors = { viewModel.toggleDock(DockPanel.COLOR_PICKER) },
              onToggleHistory = { viewModel.toggleDock(DockPanel.HISTORY) },
            )
          }

          if (state.activeDock != DockPanel.NONE) {
            DockPanelContent(
              state = state,
              viewModel = viewModel,
              onLaunchOpenPhoto = {
                openPhotoLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
              onLaunchImportLayer = {
                importLayerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
              onShare = { format, quality ->
                viewModel.prepareShareUri(format, quality) { uri, mime ->
                  val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                  }
                  context.startActivity(Intent.createChooser(intent, "Share GIMP Export"))
                }
              },
              modifier = Modifier.width(340.dp).fillMaxHeight(),
            )
          }
        }
      } else {
        // Compact Portrait Phone Layout
        Column(modifier = Modifier.fillMaxSize()) {
          ToolOptionsStrip(
            activeTool = state.activeTool,
            options = state.toolOptions,
            selection = state.selection,
            clonePickMode = clonePickMode,
            hasCloneSource = state.cloneSourceCanvas != null,
            onToggleClonePickMode = { clonePickMode = !clonePickMode },
            onUpdateOptions = { viewModel.updateToolOptions(it) },
            onSelectAll = { viewModel.selectAll() },
            onClearSelection = { viewModel.clearSelection() },
            onInvertSelection = { viewModel.invertSelection() },
            onDeleteSelectedPixels = { viewModel.clearSelectedPixelsOnActiveLayer() },
            onApplyCrop = { viewModel.applyCrop() },
            onRotate90 = { viewModel.rotateCanvas90(it) },
            onFlipActive = { viewModel.flipActiveLayer(it) },
          )

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            StudioCanvasViewport(
              state = state,
              clonePickMode = clonePickMode,
              onCloneSourcePicked = {
                viewModel.setCloneSource(it)
                clonePickMode = false
              },
              onBeginStroke = { viewModel.beginStroke(it) },
              onContinueStroke = { viewModel.continueStroke(it) },
              onEndStroke = { viewModel.endStroke() },
              onMoveLayer = { dx, dy, commit -> viewModel.moveActiveLayerBy(dx, dy, commit) },
              onSelectionComplete = { viewModel.setSelectionShape(it) },
              onFuzzySelect = { viewModel.fuzzySelectAt(it) },
              onBucketFill = { viewModel.applyBucketFill(it) },
              onGradientComplete = { s, e -> viewModel.applyGradient(s, e) },
              onEyedropper = { viewModel.pickColorAt(it) },
              onTextTap = { pendingTextPos = it },
              onCropChanged = { viewModel.updateCropRect(it) },
            )

            if (state.isBusy) {
              BusyOverlay()
            }

            androidx.compose.animation.AnimatedVisibility(
              visible = state.activeDock != DockPanel.NONE,
              enter = slideInVertically { it } + fadeIn(),
              exit = slideOutVertically { it } + fadeOut(),
              modifier = Modifier.align(Alignment.BottomCenter),
            ) {
              DockPanelContent(
                state = state,
                viewModel = viewModel,
                onLaunchOpenPhoto = {
                  openPhotoLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                },
                onLaunchImportLayer = {
                  importLayerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                },
                onShare = { format, quality ->
                  viewModel.prepareShareUri(format, quality) { uri, mime ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                      type = mime
                      putExtra(Intent.EXTRA_STREAM, uri)
                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share GIMP Export"))
                  }
                },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }

          HorizontalToolDock(
            activeTool = state.activeTool,
            fgColor = state.foregroundColor,
            bgColor = state.backgroundColor,
            onSelectTool = { viewModel.selectTool(it) },
            onOpenColorPicker = { viewModel.toggleDock(DockPanel.COLOR_PICKER) },
            onSwapColors = { viewModel.swapColors() },
          )

          StudioBottomPanelSwitcher(
            activeDock = state.activeDock,
            layerCount = state.layers.size,
            hasFilter = state.activeFilter != null,
            onToggleLayers = { viewModel.toggleDock(DockPanel.LAYERS) },
            onToggleFilters = { viewModel.toggleDock(DockPanel.FILTERS) },
            onToggleColors = { viewModel.toggleDock(DockPanel.COLOR_PICKER) },
            onToggleHistory = { viewModel.toggleDock(DockPanel.HISTORY) },
            modifier = Modifier.navigationBarsPadding(),
          )
        }
      }
    }
  }

  pendingTextPos?.let { pos ->
    TextToolDialog(
      initialText = state.toolOptions.textValue,
      initialSize = state.toolOptions.fontSize,
      onConfirm = { txt, sz ->
        viewModel.updateToolOptions { it.copy(textValue = txt, fontSize = sz) }
        viewModel.placeTextOnNewLayer(pos, txt, sz)
        pendingTextPos = null
      },
      onDismiss = { pendingTextPos = null },
    )
  }
}

@Composable
private fun StudioTopBar(
  state: GimpUiState,
  onNewProject: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onToggleHistogram: () -> Unit,
  onToggleHistory: () -> Unit,
  onExport: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
      IconButton(onClick = onNewProject, modifier = Modifier.testTag("new_project_button")) {
        Icon(Icons.Default.AddBox, contentDescription = "New Canvas or Open Photo")
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = state.projectName,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = buildString {
            append("${state.canvasWidth}×${state.canvasHeight}")
            state.activeLayer?.let { append(" • ${it.name}") }
            if (state.selection !is SelectionShape.None) append(" • Sel")
          },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(
        onClick = onUndo,
        enabled = state.canUndo,
        modifier = Modifier.testTag("undo_button"),
      ) {
        Icon(
          Icons.AutoMirrored.Filled.Undo,
          contentDescription = "Undo",
          tint = if (state.canUndo) MaterialTheme.colorScheme.onSurface
          else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        )
      }

      IconButton(
        onClick = onRedo,
        enabled = state.canRedo,
        modifier = Modifier.testTag("redo_button"),
      ) {
        Icon(
          Icons.AutoMirrored.Filled.Redo,
          contentDescription = "Redo",
          tint = if (state.canRedo) MaterialTheme.colorScheme.onSurface
          else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        )
      }

      IconButton(
        onClick = onToggleHistogram,
        modifier = Modifier.testTag("histogram_button"),
      ) {
        Icon(
          Icons.Default.BarChart,
          contentDescription = "Toggle Histogram",
          tint = if (state.showHistogram) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      IconButton(onClick = onExport, modifier = Modifier.testTag("export_button")) {
        Icon(
          Icons.Default.Download,
          contentDescription = "Export Image",
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun StudioBottomPanelSwitcher(
  activeDock: DockPanel,
  layerCount: Int,
  hasFilter: Boolean,
  onToggleLayers: () -> Unit,
  onToggleFilters: () -> Unit,
  onToggleColors: () -> Unit,
  onToggleHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 8.dp),
    ) {
      DockSwitchItem(
        label = "Layers",
        selected = activeDock == DockPanel.LAYERS,
        badgeText = "$layerCount",
        icon = { Icon(Icons.Default.Layers, contentDescription = "Layers Dock", Modifier.size(18.dp)) },
        onClick = onToggleLayers,
        tag = "dock_layers_button",
      )
      DockSwitchItem(
        label = "Filters",
        selected = activeDock == DockPanel.FILTERS || hasFilter,
        badgeText = null,
        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Filters Dock", Modifier.size(18.dp)) },
        onClick = onToggleFilters,
        tag = "dock_filters_button",
      )
      DockSwitchItem(
        label = "History",
        selected = activeDock == DockPanel.HISTORY,
        badgeText = null,
        icon = { Icon(Icons.Default.History, contentDescription = "History Dock", Modifier.size(18.dp)) },
        onClick = onToggleHistory,
        tag = "dock_history_button",
      )
    }
  }
}

@Composable
private fun DockSwitchItem(
  label: String,
  selected: Boolean,
  badgeText: String?,
  icon: @Composable () -> Unit,
  onClick: () -> Unit,
  tag: String,
) {
  val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
  val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = bg,
    modifier = Modifier.testTag(tag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
      if (badgeText != null) {
        BadgedBox(
          badge = {
            Badge(containerColor = MaterialTheme.colorScheme.primary) {
              Text(badgeText, style = MaterialTheme.typography.labelSmall)
            }
          },
        ) {
          Box(modifier = Modifier.padding(end = 4.dp)) {
            icon()
          }
        }
      } else {
        icon()
      }
      Spacer(Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else fg,
      )
    }
  }
}

@Composable
private fun DockPanelContent(
  state: GimpUiState,
  viewModel: GimpViewModel,
  onLaunchOpenPhoto: () -> Unit,
  onLaunchImportLayer: () -> Unit,
  onShare: (com.example.gimp.io.ExportFormat, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  when (state.activeDock) {
    DockPanel.LAYERS -> {
      LayersDockPanel(
        layers = state.layers,
        activeLayerId = state.activeLayerId,
        thumbnails = state.layerThumbnails,
        onSelectLayer = { viewModel.selectLayer(it) },
        onAddBlankLayer = { viewModel.addBlankLayer() },
        onImportPhotoLayer = onLaunchImportLayer,
        onDuplicateLayer = { viewModel.duplicateActiveLayer() },
        onMergeDown = { viewModel.mergeDownActiveLayer() },
        onFlatten = { viewModel.flattenAllLayers() },
        onDeleteLayer = { viewModel.deleteLayer(it) },
        onMoveLayer = { id, up -> viewModel.moveLayerOrder(id, up) },
        onToggleVisibility = { viewModel.toggleLayerVisibility(it) },
        onToggleLockAlpha = { viewModel.toggleLayerLockAlpha(it) },
        onSetOpacity = { id, op, commit -> viewModel.setLayerOpacity(id, op, commit) },
        onSetBlendMode = { id, mode -> viewModel.setLayerBlendMode(id, mode) },
        onRenameLayer = { id, name -> viewModel.renameLayer(id, name) },
        onClose = { viewModel.closeDock() },
        modifier = modifier,
      )
    }

    DockPanel.FILTERS -> {
      FiltersDockPanel(
        activeFilter = state.activeFilter,
        params = state.filterParams,
        hasSelection = state.selection !is SelectionShape.None,
        onSelectFilter = { viewModel.openFilter(it) },
        onUpdateParams = { viewModel.updateFilterParams(it) },
        onApply = { viewModel.applyActiveFilter() },
        onCancel = { viewModel.cancelFilter() },
        onClose = { viewModel.closeDock() },
        modifier = modifier,
      )
    }

    DockPanel.COLOR_PICKER -> {
      ColorPickerDockPanel(
        fgColor = state.foregroundColor,
        bgColor = state.backgroundColor,
        onSetFg = { viewModel.setForegroundColor(it) },
        onSetBg = { viewModel.setBackgroundColor(it) },
        onSwap = { viewModel.swapColors() },
        onResetDefaults = { viewModel.resetDefaultColors() },
        onClose = { viewModel.closeDock() },
        modifier = modifier,
      )
    }

    DockPanel.HISTORY -> {
      HistoryDockPanel(
        entries = state.historyEntries,
        currentIndex = state.historyIndex,
        onJumpToHistory = { viewModel.jumpToHistory(it) },
        onClose = { viewModel.closeDock() },
        modifier = modifier,
      )
    }

    DockPanel.NEW_PROJECT -> {
      NewProjectDockPanel(
        onOpenTemplate = { viewModel.loadSampleTemplate(it) },
        onCreateCustom = { name, w, h, white -> viewModel.createCustomProject(name, w, h, white) },
        onPickPhoto = onLaunchOpenPhoto,
        onClose = { viewModel.closeDock() },
        modifier = modifier,
      )
    }

    DockPanel.EXPORT -> {
      ExportDockPanel(
        projectName = state.projectName,
        canvasWidth = state.canvasWidth,
        canvasHeight = state.canvasHeight,
        onSaveToGallery = { fmt, q -> viewModel.exportToGallery(fmt, q) },
        onShare = onShare,
        onClose = { viewModel.closeDock() },
        modifier = modifier,
      )
    }

    DockPanel.NONE -> Unit
  }
}

@Composable
private fun BusyOverlay() {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background.copy(alpha = 0.45f)),
    contentAlignment = Alignment.Center,
  ) {
    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
  }
}
