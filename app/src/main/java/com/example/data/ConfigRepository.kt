package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.virtuCamDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "virtucam_config_prefs"
)

class ConfigRepository(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val VIDEO_PATH = stringPreferencesKey("video_path")
        val LOOP = booleanPreferencesKey("loop")
        val MIRROR_HORIZONTAL = booleanPreferencesKey("mirror_horizontal")
        val FLIP_VERTICAL = booleanPreferencesKey("flip_vertical")
        val ROTATION_DEG = intPreferencesKey("rotation_deg")
        val SCALE_MODE = stringPreferencesKey("scale_mode")
        val TARGET_FPS = intPreferencesKey("target_fps")
        val TARGET_WIDTH = intPreferencesKey("target_width")
        val TARGET_HEIGHT = intPreferencesKey("target_height")
        val YUV_FORMAT = stringPreferencesKey("yuv_format")
        val LOG_VERBOSE = booleanPreferencesKey("log_verbose")
        val SELECTED_URI = stringPreferencesKey("selected_media_uri")
        val SELECTED_NAME = stringPreferencesKey("selected_media_name")
    }

    val configFlow: Flow<VirtualCamConfig> = context.virtuCamDataStore.data.map { prefs ->
        VirtualCamConfig(
            enabled = prefs[Keys.ENABLED] ?: true,
            videoPath = prefs[Keys.VIDEO_PATH] ?: VirtualCamConfig.DEFAULT_VIDEO_PATH,
            loop = prefs[Keys.LOOP] ?: true,
            mirrorHorizontal = prefs[Keys.MIRROR_HORIZONTAL] ?: false,
            flipVertical = prefs[Keys.FLIP_VERTICAL] ?: false,
            rotationDeg = prefs[Keys.ROTATION_DEG] ?: 0,
            scaleMode = ScaleMode.fromJson(prefs[Keys.SCALE_MODE]),
            targetFps = prefs[Keys.TARGET_FPS] ?: 30,
            targetWidth = prefs[Keys.TARGET_WIDTH] ?: 1280,
            targetHeight = prefs[Keys.TARGET_HEIGHT] ?: 720,
            yuvFormat = YuvFormat.fromJson(prefs[Keys.YUV_FORMAT]),
            logVerbose = prefs[Keys.LOG_VERBOSE] ?: false,
            selectedMediaUri = prefs[Keys.SELECTED_URI],
            selectedMediaName = prefs[Keys.SELECTED_NAME]
        )
    }

    suspend fun saveConfig(config: VirtualCamConfig) {
        context.virtuCamDataStore.edit { prefs ->
            prefs[Keys.ENABLED] = config.enabled
            prefs[Keys.VIDEO_PATH] = config.videoPath
            prefs[Keys.LOOP] = config.loop
            prefs[Keys.MIRROR_HORIZONTAL] = config.mirrorHorizontal
            prefs[Keys.FLIP_VERTICAL] = config.flipVertical
            prefs[Keys.ROTATION_DEG] = config.rotationDeg
            prefs[Keys.SCALE_MODE] = config.scaleMode.jsonValue
            prefs[Keys.TARGET_FPS] = config.targetFps
            prefs[Keys.TARGET_WIDTH] = config.targetWidth
            prefs[Keys.TARGET_HEIGHT] = config.targetHeight
            prefs[Keys.YUV_FORMAT] = config.yuvFormat.jsonValue
            prefs[Keys.LOG_VERBOSE] = config.logVerbose
            if (config.selectedMediaUri != null) {
                prefs[Keys.SELECTED_URI] = config.selectedMediaUri
            } else {
                prefs.remove(Keys.SELECTED_URI)
            }
            if (config.selectedMediaName != null) {
                prefs[Keys.SELECTED_NAME] = config.selectedMediaName
            } else {
                prefs.remove(Keys.SELECTED_NAME)
            }
        }
    }
}
