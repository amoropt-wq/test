package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.YuvFormat
import com.example.ui.VirtuCamUiState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant

private data class PipelineNode(
    val title: String,
    val fileName: String,
    val role: String,
    val details: String,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PipelineScreen(
    uiState: VirtuCamUiState,
    contentPadding: PaddingValues
) {
    val nodes = remember {
        listOf(
            PipelineNode(
                title = "1. ConfigManager",
                fileName = "Common.h / ConfigManager.cpp",
                role = "Config struct, LOGI/LOGE, stat() mtime hot-reload",
                details = "Loads /data/local/tmp/virtual_cam_config.json (fallback /system/etc/virtual_cam_config.json), validates parameters into Config, and reloads safely without reboot.",
                icon = Icons.Default.Code
            ),
            PipelineNode(
                title = "2. MediaCodecDecoder",
                fileName = "MediaCodecDecoder.cpp",
                role = "AMediaExtractor + AMediaCodec -> DecodedFrame",
                details = "Opens MP4 via AMediaExtractor_setDataSourceFd(), selects video/ track, decodes to DecodedFrame with EOS looping and PTS/target_fps pacing.",
                icon = Icons.Default.Memory
            ),
            PipelineNode(
                title = "3. YuvFrameConverter",
                fileName = "YuvFrameConverter.cpp",
                role = "Codec Crop Margins, Scale, Mirror & Stride",
                details = "Applies codec crop-left/top/right/bottom margins from DecodedFrame, scales (Crop/Fit/Stretch), mirrors horizontally, and packs NV21/NV12/I420 or RGBA_8888 stride.",
                icon = Icons.Default.Transform
            ),
            PipelineNode(
                title = "4. HookEngine + Injector",
                fileName = "HookEngine.cpp / CameraStreamInjector.cpp",
                role = "ELF64 PLT/GOT interception & Queue",
                details = "Parses /proc/self/maps and PT_DYNAMIC JMPREL tables, mprotect-swaps GOT slots for ANativeWindow_lock / unlockAndPost, and injects the latest queued frame.",
                icon = Icons.Default.SettingsInputComponent
            )
        )
    }

    var selectedNodeIndex by remember { mutableIntStateOf(0) }
    var strideAlignment by remember { mutableIntStateOf(64) }
    var simFormat by remember(uiState.config.yuvFormat) { mutableStateOf(uiState.config.yuvFormat) }

    val width = uiState.config.targetWidth
    val height = uiState.config.targetHeight
    val alignedYStride = ((width + strideAlignment - 1) / strideAlignment) * strideAlignment
    val yPlaneBytes = alignedYStride * height
    val uvPlaneBytes = when (simFormat) {
        YuvFormat.I420 -> {
            val uvStride = ((width / 2 + strideAlignment - 1) / strideAlignment) * strideAlignment
            uvStride * (height / 2) * 2
        }
        YuvFormat.NV12, YuvFormat.NV21 -> alignedYStride * (height / 2)
    }
    val paddingBytesPerRow = alignedYStride - width
    val totalFrameBytes = yPlaneBytes + uvPlaneBytes
    val bandwidthMbps = (totalFrameBytes.toDouble() * uiState.config.targetFps * 8.0) / 1_000_000.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("NDK Frame Injection Pipeline", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Tap any stage in libvirtualcamera.so to inspect its threading, memory, and hook behavior.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                nodes.forEachIndexed { index, node ->
                    val isSelected = selectedNodeIndex == index
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) ObsidianSurfaceVariant else ObsidianSurface
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) CyanSignal else ObsidianOutline
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pipeline_node_$index")
                            .clickable { selectedNodeIndex = index }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = if (isSelected) CyanContainer else ObsidianBase,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = node.icon,
                                                contentDescription = null,
                                                tint = if (isSelected) CyanSignal else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(node.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = node.fileName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyanSignal
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isSelected) node.details else node.role,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("YUV Buffer & Stride Layout Inspector", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Visualizes YuvFrameConverter plane offsets for ${width}×${height} output buffers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text("Row Stride Alignment (bytes)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 16, 32, 64, 128).forEach { align ->
                            FilterChip(
                                selected = strideAlignment == align,
                                onClick = { strideAlignment = align },
                                label = { Text("${align}B") },
                                modifier = Modifier.testTag("stride_align_${align}_chip")
                            )
                        }
                    }

                    Text("Plane Format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YuvFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = simFormat == fmt,
                                onClick = { simFormat = fmt },
                                label = { Text(fmt.jsonValue) },
                                modifier = Modifier.testTag("sim_yuv_${fmt.jsonValue.lowercase()}_chip")
                            )
                        }
                    }

                    // Proportional Y / U / V memory map bar
                    val yWeight = yPlaneBytes.toFloat() / totalFrameBytes.coerceAtLeast(1)
                    val uvWeight = uvPlaneBytes.toFloat() / totalFrameBytes.coerceAtLeast(1)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(yWeight.coerceAtLeast(0.1f))
                                    .fillMaxSize()
                                    .background(CyanSignal),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Y (Luma)", style = MaterialTheme.typography.labelSmall, color = ObsidianBase, fontWeight = FontWeight.Bold)
                            }
                            if (simFormat == YuvFormat.I420) {
                                Box(
                                    modifier = Modifier
                                        .weight((uvWeight / 2f).coerceAtLeast(0.08f))
                                        .fillMaxSize()
                                        .background(EmeraldActive),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("U", style = MaterialTheme.typography.labelSmall, color = ObsidianBase, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight((uvWeight / 2f).coerceAtLeast(0.08f))
                                        .fillMaxSize()
                                        .background(AmberWarn),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("V", style = MaterialTheme.typography.labelSmall, color = ObsidianBase, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .weight(uvWeight.coerceAtLeast(0.1f))
                                        .fillMaxSize()
                                        .background(EmeraldActive),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (simFormat == YuvFormat.NV21) "VU Interleaved" else "UV Interleaved",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ObsidianBase,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Surface(
                            color = ObsidianBase,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                MetricLine("Y-Stride", "$alignedYStride bytes (pad +$paddingBytesPerRow B/row)")
                                MetricLine("Y-Plane Offset", "0x00000000 ($yPlaneBytes bytes)")
                                MetricLine("Chroma Offset", "0x${yPlaneBytes.toString(16).uppercase().padStart(8, '0')} ($uvPlaneBytes bytes)")
                                MetricLine("Frame Buffer", "${String.format("%.2f", totalFrameBytes / 1024.0)} KB ($totalFrameBytes B)")
                                MetricLine("Stream Rate @ ${uiState.config.targetFps}fps", "${String.format("%.1f", bandwidthMbps)} Mbps")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
