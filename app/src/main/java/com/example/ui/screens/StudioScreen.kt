package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ScaleMode
import com.example.data.YuvFormat
import com.example.ui.VirtuCamUiState
import com.example.ui.VirtuCamViewModel
import com.example.ui.components.ViewfinderMonitor
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    uiState: VirtuCamUiState,
    viewModel: VirtuCamViewModel,
    isWideScreen: Boolean,
    contentPadding: PaddingValues,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val config = uiState.config
    val configJson = remember(config) { config.toConfigJson() }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onVideoPicked(uri)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(configJson.toByteArray(Charsets.UTF_8))
                }
                onShowMessage("Exported virtual_cam_config.json")
            } catch (e: Exception) {
                onShowMessage("Export failed: ${e.message ?: "error"}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AnimatedVisibility(visible = uiState.bannerMessage != null) {
                val msg = uiState.bannerMessage ?: ""
                Surface(
                    color = if (uiState.bannerIsError) MaterialTheme.colorScheme.errorContainer else CyanContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (uiState.bannerIsError) CoralError else CyanSignal.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Status",
                            tint = if (uiState.bannerIsError) CoralError else CyanSignal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissBanner() },
                            modifier = Modifier.testTag("dismiss_banner_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss notification")
                        }
                    }
                }
            }
        }

        if (isWideScreen) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.05f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ViewfinderMonitor(
                            config = config,
                            frames = uiState.videoPreview?.frames.orEmpty(),
                            isLoading = uiState.isLoadingPreview,
                            modifier = Modifier.testTag("viewfinder_monitor")
                        )
                        ConfigJsonPreviewCard(
                            configJson = configJson,
                            suAvailable = uiState.telemetry?.suAvailable == true,
                            onCopy = {
                                copyToClipboard(context, "virtual_cam_config.json", configJson)
                                onShowMessage("Copied JSON config to clipboard")
                            },
                            onExport = { exportJsonLauncher.launch("virtual_cam_config.json") },
                            onShare = { shareText(context, configJson) },
                            onApplyRoot = { viewModel.applyConfigWithRoot() }
                        )
                    }
                    Column(
                        modifier = Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SourceControlCard(
                            uiState = uiState,
                            viewModel = viewModel,
                            onPickVideo = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                        TransformControlCard(uiState = uiState, viewModel = viewModel)
                    }
                }
            }
        } else {
            item {
                ViewfinderMonitor(
                    config = config,
                    frames = uiState.videoPreview?.frames.orEmpty(),
                    isLoading = uiState.isLoadingPreview,
                    modifier = Modifier.testTag("viewfinder_monitor")
                )
            }
            item {
                SourceControlCard(
                    uiState = uiState,
                    viewModel = viewModel,
                    onPickVideo = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
            }
            item {
                TransformControlCard(uiState = uiState, viewModel = viewModel)
            }
            item {
                ConfigJsonPreviewCard(
                    configJson = configJson,
                    suAvailable = uiState.telemetry?.suAvailable == true,
                    onCopy = {
                        copyToClipboard(context, "virtual_cam_config.json", configJson)
                        onShowMessage("Copied JSON config to clipboard")
                    },
                    onExport = { exportJsonLauncher.launch("virtual_cam_config.json") },
                    onShare = { shareText(context, configJson) },
                    onApplyRoot = { viewModel.applyConfigWithRoot() }
                )
            }
        }
    }
}

@Composable
private fun SourceControlCard(
    uiState: VirtuCamUiState,
    viewModel: VirtuCamViewModel,
    onPickVideo: () -> Unit
) {
    val config = uiState.config
    var pathDraft by remember(config.videoPath) { mutableStateOf(config.videoPath) }

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ObsidianOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = if (config.enabled) EmeraldActive else AmberWarn
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.section_stream_injection),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (config.enabled) "Hook replaces camera buffers" else "Physical camera passthrough",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { viewModel.toggleEnabled(it) },
                    modifier = Modifier.testTag("enable_injection_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBase,
                        checkedTrackColor = EmeraldActive
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPickVideo,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_video_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanSignal, contentColor = ObsidianBase)
                ) {
                    Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.videoPreview != null) "Change MP4" else "Pick MP4 Video",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (uiState.videoPreview != null) {
                    OutlinedButton(
                        onClick = { viewModel.clearPickedVideo() },
                        modifier = Modifier.testTag("clear_video_button"),
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Clear selected video", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test Signal")
                    }
                }
            }

            if (uiState.videoPreview != null) {
                val meta = uiState.videoPreview
                Surface(
                    color = ObsidianSurfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = meta.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${meta.width}×${meta.height} • ${(meta.durationMs / 1000.0).let { String.format("%.1fs", it) }} • ${meta.frames.size} sampled frames",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanSignal
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = pathDraft,
                onValueChange = {
                    pathDraft = it
                    viewModel.updateVideoPath(it)
                },
                label = { Text("Device MP4 Path (for NDK AMediaExtractor)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_path_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Loop, contentDescription = null, tint = CyanSignal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Loop Playback on EOS", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = config.loop,
                    onCheckedChange = { viewModel.toggleLoop(it) },
                    modifier = Modifier.testTag("loop_playback_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Verbose NDK Logcat (VirtualCam)", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = config.logVerbose,
                    onCheckedChange = { viewModel.toggleVerboseLogs(it) },
                    modifier = Modifier.testTag("verbose_logs_switch")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransformControlCard(
    uiState: VirtuCamUiState,
    viewModel: VirtuCamViewModel
) {
    val config = uiState.config
    val resolutions = listOf(
        Pair(640, 480) to "480p",
        Pair(1280, 720) to "720p HD",
        Pair(1920, 1080) to "1080p FHD",
        Pair(720, 720) to "720×720"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ObsidianOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_yuv_transforms),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(
                    onClick = { viewModel.resetDefaults() },
                    modifier = Modifier.testTag("reset_defaults_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }

            // Mirror & Flip toggles
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = config.mirrorHorizontal,
                    onClick = { viewModel.toggleMirrorHorizontal(!config.mirrorHorizontal) },
                    label = { Text("Mirror Horizontal") },
                    leadingIcon = { Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("mirror_horizontal_chip"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanContainer,
                        selectedLabelColor = CyanSignal
                    )
                )
                FilterChip(
                    selected = config.flipVertical,
                    onClick = { viewModel.toggleFlipVertical(!config.flipVertical) },
                    label = { Text("Flip Vertical") },
                    leadingIcon = { Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("flip_vertical_chip"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanContainer,
                        selectedLabelColor = CyanSignal
                    )
                )
            }

            // Rotation
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Rotation", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(0, 90, 180, 270).forEach { deg ->
                        FilterChip(
                            selected = config.rotationDeg == deg,
                            onClick = { viewModel.setRotation(deg) },
                            label = { Text("${deg}°") },
                            leadingIcon = if (deg != 0) {
                                { Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(15.dp)) }
                            } else null,
                            modifier = Modifier.testTag("rotation_${deg}_chip")
                        )
                    }
                }
            }

            // Scale Mode
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Scale Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScaleMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.scaleMode == mode,
                            onClick = { viewModel.setScaleMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("scale_${mode.jsonValue}_chip")
                        )
                    }
                }
            }

            // Target Resolution
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Target Stream Dimensions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    resolutions.forEach { (dims, label) ->
                        val selected = config.targetWidth == dims.first && config.targetHeight == dims.second
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setResolution(dims.first, dims.second) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("res_${dims.first}x${dims.second}_chip")
                        )
                    }
                }
            }

            // YUV Format
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Target YUV Pixel Format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YuvFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = config.yuvFormat == fmt,
                            onClick = { viewModel.setYuvFormat(fmt) },
                            label = { Text(fmt.jsonValue) },
                            modifier = Modifier.testTag("yuv_${fmt.jsonValue.lowercase()}_chip")
                        )
                    }
                }
                Text(
                    text = config.yuvFormat.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Target FPS Slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Target Pacing FPS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${config.targetFps} FPS", style = MaterialTheme.typography.labelMedium, color = CyanSignal)
                }
                Slider(
                    value = config.targetFps.toFloat(),
                    onValueChange = { viewModel.setTargetFps(it.roundToInt()) },
                    valueRange = 10f..60f,
                    steps = 9,
                    modifier = Modifier.testTag("fps_slider"),
                    colors = SliderDefaults.colors(thumbColor = CyanSignal, activeTrackColor = CyanSignal)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfigJsonPreviewCard(
    configJson: String,
    suAvailable: Boolean,
    onCopy: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onApplyRoot: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ObsidianOutline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("virtual_cam_config.json", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "/data/local/tmp/virtual_cam_config.json",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSignal
                    )
                }
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("copy_json_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy JSON configuration")
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBase, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = configJson,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExport,
                    modifier = Modifier.testTag("export_json_button"),
                    border = BorderStroke(1.dp, ObsidianOutline)
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save JSON")
                }

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("share_json_button"),
                    border = BorderStroke(1.dp, ObsidianOutline)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }

                Button(
                    onClick = onApplyRoot,
                    enabled = suAvailable,
                    modifier = Modifier.testTag("apply_root_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldActive,
                        contentColor = ObsidianBase
                    )
                ) {
                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (suAvailable) "Deploy via Root" else "Root Not Detected")
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareText(context: Context, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_SUBJECT, "virtual_cam_config.json")
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(intent, "Share VirtualCam Config"))
}
