package com.example.data

enum class ScaleMode(val jsonValue: String, val label: String) {
    CROP("crop", "Crop"),
    FIT("fit", "Fit"),
    STRETCH("stretch", "Stretch");

    companion object {
        fun fromJson(value: String?): ScaleMode =
            entries.firstOrNull { it.jsonValue.equals(value, ignoreCase = true) } ?: CROP
    }
}

enum class YuvFormat(val jsonValue: String, val description: String) {
    NV21("NV21", "Y + interleaved VU (Android Camera1/HAL default)"),
    NV12("NV12", "Y + interleaved UV (MediaCodec Semi-Planar)"),
    I420("I420", "Y + U + V planar (YUV_420_888)");

    companion object {
        fun fromJson(value: String?): YuvFormat =
            entries.firstOrNull { it.jsonValue.equals(value, ignoreCase = true) } ?: NV21
    }
}

data class VirtualCamConfig(
    val enabled: Boolean = true,
    val videoPath: String = DEFAULT_VIDEO_PATH,
    val loop: Boolean = true,
    val mirrorHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val rotationDeg: Int = 0,
    val scaleMode: ScaleMode = ScaleMode.CROP,
    val targetFps: Int = 30,
    val targetWidth: Int = 1280,
    val targetHeight: Int = 720,
    val yuvFormat: YuvFormat = YuvFormat.NV21,
    val logVerbose: Boolean = false,
    val selectedMediaUri: String? = null,
    val selectedMediaName: String? = null
) {
    fun toConfigJson(): String {
        val resolvedPath = videoPath.ifBlank { DEFAULT_VIDEO_PATH }
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        return buildString {
            appendLine("{")
            appendLine("  \"enabled\": $enabled,")
            appendLine("  \"video_path\": \"$resolvedPath\",")
            appendLine("  \"loop\": $loop,")
            appendLine("  \"mirror\": $mirrorHorizontal,")
            appendLine("  \"flip_vertical\": $flipVertical,")
            appendLine("  \"rotation_deg\": $rotationDeg,")
            appendLine("  \"scale_mode\": \"${scaleMode.jsonValue}\",")
            appendLine("  \"target_fps\": $targetFps,")
            appendLine("  \"target_width\": $targetWidth,")
            appendLine("  \"target_height\": $targetHeight,")
            appendLine("  \"yuv_format\": \"${yuvFormat.jsonValue}\",")
            appendLine("  \"log_verbose\": $logVerbose")
            append("}")
        }
    }

    companion object {
        const val DEFAULT_VIDEO_PATH = "/data/local/tmp/virtual_cam.mp4"
        const val OVERRIDE_CONFIG_PATH = "/data/local/tmp/virtual_cam_config.json"
        const val SYSTEM_CONFIG_PATH = "/system/etc/virtual_cam_config.json"
    }
}
