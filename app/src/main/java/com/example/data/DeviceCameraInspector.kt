package com.example.data

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CameraHardwareInfo(
    val id: String,
    val facing: String,
    val hardwareLevel: String,
    val sensorOrientation: Int,
    val topYuvSizes: List<String>
)

data class DeviceTelemetry(
    val deviceModel: String,
    val androidVersion: String,
    val apiLevel: Int,
    val supportedAbis: List<String>,
    val isArm64: Boolean,
    val isTrebleSupported: Boolean,
    val suAvailable: Boolean,
    val suPath: String?,
    val overrideConfigExists: Boolean,
    val systemConfigExists: Boolean,
    val magiskModuleInstalled: Boolean,
    val cameras: List<CameraHardwareInfo>
)

data class RootWriteResult(
    val success: Boolean,
    val message: String
)

class DeviceCameraInspector(private val context: Context) {

    suspend fun inspect(): DeviceTelemetry = withContext(Dispatchers.IO) {
        val abis = Build.SUPPORTED_ABIS.toList()
        val isArm64 = abis.any { it.equals("arm64-v8a", ignoreCase = true) }

        val suPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/magisk64"
        )
        val detectedSu = suPaths.firstOrNull { File(it).exists() }

        val overrideExists = File(VirtualCamConfig.OVERRIDE_CONFIG_PATH).exists()
        val systemExists = File(VirtualCamConfig.SYSTEM_CONFIG_PATH).exists()
        val magiskInstalled = File("/data/adb/modules/android_virtual_camera").exists()

        val cameras = readCameraCharacteristics()

        DeviceTelemetry(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            supportedAbis = abis,
            isArm64 = isArm64,
            isTrebleSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
            suAvailable = detectedSu != null,
            suPath = detectedSu,
            overrideConfigExists = overrideExists,
            systemConfigExists = systemExists,
            magiskModuleInstalled = magiskInstalled,
            cameras = cameras
        )
    }

    private fun readCameraCharacteristics(): List<CameraHardwareInfo> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
        return try {
            manager.cameraIdList.mapNotNull { id ->
                try {
                    val chars = manager.getCameraCharacteristics(id)
                    val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                        CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                        CameraCharacteristics.LENS_FACING_BACK -> "BACK"
                        CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
                        else -> "UNKNOWN"
                    }
                    val level = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
                        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                        else -> "UNKNOWN"
                    }
                    val orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                    val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888)
                        ?.sortedByDescending { it.width * it.height }
                        ?.take(4)
                        ?.map { "${it.width}×${it.height}" }
                        ?: emptyList()

                    CameraHardwareInfo(
                        id = id,
                        facing = facing,
                        hardwareLevel = level,
                        sensorOrientation = orientation,
                        topYuvSizes = sizes
                    )
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun writeConfigWithRoot(jsonContent: String): RootWriteResult = withContext(Dispatchers.IO) {
        try {
            val tempFile = File(context.cacheDir, "virtual_cam_config_pending.json")
            tempFile.writeText(jsonContent)

            val cmd = "cp '${tempFile.absolutePath}' '${VirtualCamConfig.OVERRIDE_CONFIG_PATH}' && chmod 0644 '${VirtualCamConfig.OVERRIDE_CONFIG_PATH}'"
            val process = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exitCode = process.waitFor()
            tempFile.delete()

            if (exitCode == 0) {
                RootWriteResult(true, "Config written to ${VirtualCamConfig.OVERRIDE_CONFIG_PATH}")
            } else {
                RootWriteResult(false, "su exited with code $exitCode${if (output.isNotEmpty()) ": $output" else ""}")
            }
        } catch (e: Exception) {
            RootWriteResult(false, "Root shell unavailable: ${e.message ?: "su not found"}")
        }
    }
}
