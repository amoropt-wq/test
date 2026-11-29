package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.VirtuCamUiState
import com.example.ui.VirtuCamViewModel
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceVariant

private data class ModuleFileEntry(
    val path: String,
    val summary: String
)

@Composable
fun ModuleScreen(
    uiState: VirtuCamUiState,
    viewModel: VirtuCamViewModel,
    contentPadding: PaddingValues,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val telemetry = uiState.telemetry

    val moduleFiles = remember {
        listOf(
            ModuleFileEntry("CMakeLists.txt", "NDK C++17 build -> libvirtualcamera.so (log, mediandk, android, dl)"),
            ModuleFileEntry("build_magisk.sh", "Compiles arm64-v8a & packages out/android-virtual-camera-magisk.zip"),
            ModuleFileEntry("magisk-module/module.prop", "Magisk module ID, version, and author metadata"),
            ModuleFileEntry("magisk-module/customize.sh", "Validates arm64 + API >= 29 and sets 0755/0644 permissions"),
            ModuleFileEntry("magisk-module/service.sh", "Late-start script preparing /data/local/tmp/virtual_cam_config.json"),
            ModuleFileEntry("magisk-module/sepolicy.rule", "SELinux rules for cameraserver & hal_camera_default media reads"),
            ModuleFileEntry("magisk-module/system/etc/virtual_cam_config.json", "Default overlay config (MP4 path, loop, flip, mirror, fps)"),
            ModuleFileEntry("src/Common.h & ConfigManager.{h,cpp}", "Config structs, logging macros, and stat() mtime JSON hot-reload"),
            ModuleFileEntry("src/MediaCodecDecoder.{h,cpp}", "AMediaExtractor + AMediaCodec YUV decoding, EOS loop & FPS pacing"),
            ModuleFileEntry("src/YuvFrameConverter.{h,cpp}", "NV12/NV21/I420/RGBA conversion, crop/fit/stretch, mirror & stride"),
            ModuleFileEntry("src/HookEngine.{h,cpp}", "ELF PLT/GOT hook wrapper via /proc/self/maps and mprotect"),
            ModuleFileEntry("src/CameraStreamInjector.{h,cpp} & LibraryEntry.cpp", "Thread-safe frame queue, buffer writer & constructor/destructor")
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(154.dp)
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = "VirtuCam native optics and pipeline artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, ObsidianBase.copy(alpha = 0.92f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text("android-virtual-camera", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(
                        text = "NDK C++17 Module • Magisk Overlay • Camera2 HAL Inspector",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanSignal
                    )
                }
            }
        }

        // Device & Camera2 HAL Telemetry
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Device & Camera2 HAL Telemetry", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            onClick = { viewModel.refreshTelemetry() },
                            modifier = Modifier.testTag("refresh_telemetry_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan")
                        }
                    }

                    if (telemetry != null) {
                        StatusRow(
                            label = "Device & ABI",
                            value = "${telemetry.deviceModel} (${telemetry.supportedAbis.joinToString()})",
                            ok = telemetry.isArm64
                        )
                        StatusRow(
                            label = "Android API / Treble",
                            value = "API ${telemetry.apiLevel} (Android ${telemetry.androidVersion}) • ${if (telemetry.isTrebleSupported) "Treble Active" else "Legacy"}",
                            ok = telemetry.apiLevel >= 29
                        )
                        StatusRow(
                            label = "Root / su Binary",
                            value = telemetry.suPath ?: "Not detected (Config Export Mode)",
                            ok = telemetry.suAvailable
                        )
                        StatusRow(
                            label = "Magisk Module Dir",
                            value = if (telemetry.magiskModuleInstalled) "Installed at /data/adb/modules/android_virtual_camera" else "Not installed on this device",
                            ok = telemetry.magiskModuleInstalled
                        )
                        StatusRow(
                            label = "Config Overlay",
                            value = when {
                                telemetry.overrideConfigExists -> "/data/local/tmp/virtual_cam_config.json active"
                                telemetry.systemConfigExists -> "/system/etc/virtual_cam_config.json active"
                                else -> "No runtime JSON deployed yet"
                            },
                            ok = telemetry.overrideConfigExists || telemetry.systemConfigExists
                        )

                        if (telemetry.cameras.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Camera2 Hardware Capabilities", style = MaterialTheme.typography.labelLarge, color = CyanSignal)
                            telemetry.cameras.forEach { cam ->
                                Surface(
                                    color = ObsidianSurfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = CyanSignal, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Camera ${cam.id} • ${cam.facing} • HAL ${cam.hardwareLevel} (${cam.sensorOrientation}°)",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            if (cam.topYuvSizes.isNotEmpty()) {
                                                Text(
                                                    text = "YUV_420_888: ${cam.topYuvSizes.joinToString(" | ")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Module Source Tree
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = CyanSignal)
                        Spacer(Modifier.width(8.dp))
                        Text("Module Project Structure", style = MaterialTheme.typography.titleMedium)
                    }

                    moduleFiles.forEach { entry ->
                        Surface(
                            color = ObsidianBase,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(entry.path, style = MaterialTheme.typography.labelMedium, color = CyanSignal)
                                Spacer(Modifier.height(2.dp))
                                Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Build & ADB Debug Commands
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldActive)
                        Spacer(Modifier.width(8.dp))
                        Text("NDK Build & ADB Debug Commands", style = MaterialTheme.typography.titleMedium)
                    }

                    CommandCopyRow(
                        title = "Build Magisk Zip (arm64-v8a)",
                        command = "cd android-virtual-camera && chmod +x build_magisk.sh && ./build_magisk.sh",
                        tag = "copy_build_cmd_button",
                        onCopy = {
                            copyCommand(context, it)
                            onShowMessage("Copied build command")
                        }
                    )
                    CommandCopyRow(
                        title = "Push MP4 & Config via ADB",
                        command = "adb push video.mp4 /data/local/tmp/virtual_cam.mp4 && adb push virtual_cam_config.json /data/local/tmp/virtual_cam_config.json",
                        tag = "copy_push_cmd_button",
                        onCopy = {
                            copyCommand(context, it)
                            onShowMessage("Copied ADB push command")
                        }
                    )
                    CommandCopyRow(
                        title = "Monitor Native Logcat & SELinux AVC",
                        command = "adb logcat -s VirtualCam:V",
                        tag = "copy_logcat_cmd_button",
                        onCopy = {
                            copyCommand(context, it)
                            onShowMessage("Copied logcat command")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (ok) EmeraldActive else AmberWarn,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CommandCopyRow(
    title: String,
    command: String,
    tag: String,
    onCopy: (String) -> Unit
) {
    Surface(
        color = ObsidianBase,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(2.dp))
                Text(command, style = MaterialTheme.typography.labelSmall, color = CyanSignal)
            }
            IconButton(
                onClick = { onCopy(command) },
                modifier = Modifier.testTag(tag)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy command")
            }
        }
    }
}

private fun copyCommand(context: Context, command: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("VirtuCam Command", command))
}
