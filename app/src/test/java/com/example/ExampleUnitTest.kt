package com.example

import com.example.data.ScaleMode
import com.example.data.VirtualCamConfig
import com.example.data.YuvFormat
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun configJsonIncludesExpectedFields() {
        val cfg = VirtualCamConfig(
            enabled = true,
            videoPath = "/data/local/tmp/sample.mp4",
            loop = true,
            mirrorHorizontal = true,
            flipVertical = false,
            rotationDeg = 90,
            scaleMode = ScaleMode.FIT,
            targetFps = 60,
            targetWidth = 1920,
            targetHeight = 1080,
            yuvFormat = YuvFormat.NV12,
            logVerbose = true
        )
        val json = cfg.toConfigJson()
        assertTrue(json.contains("\"enabled\": true"))
        assertTrue(json.contains("\"video_path\": \"/data/local/tmp/sample.mp4\""))
        assertTrue(json.contains("\"mirror\": true"))
        assertTrue(json.contains("\"rotation_deg\": 90"))
        assertTrue(json.contains("\"scale_mode\": \"fit\""))
        assertTrue(json.contains("\"yuv_format\": \"NV12\""))
    }
}
