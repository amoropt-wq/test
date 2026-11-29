package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ConfigRepository
import com.example.data.DeviceCameraInspector
import com.example.data.DeviceTelemetry
import com.example.data.ExtractedVideoPreview
import com.example.data.ScaleMode
import com.example.data.VideoPreviewExtractor
import com.example.data.VirtualCamConfig
import com.example.data.YuvFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VirtuCamUiState(
    val config: VirtualCamConfig = VirtualCamConfig(),
    val videoPreview: ExtractedVideoPreview? = null,
    val isLoadingPreview: Boolean = false,
    val telemetry: DeviceTelemetry? = null,
    val isInspectingDevice: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
)

class VirtuCamViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ConfigRepository(application)
    private val inspector = DeviceCameraInspector(application)
    private val extractor = VideoPreviewExtractor(application)

    private val _uiState = MutableStateFlow(VirtuCamUiState())
    val uiState: StateFlow<VirtuCamUiState> = _uiState.asStateFlow()

    private var loadedUriString: String? = null

    init {
        viewModelScope.launch {
            repository.configFlow.collect { savedConfig ->
                _uiState.update { it.copy(config = savedConfig) }
                val savedUri = savedConfig.selectedMediaUri
                if (savedUri != null && savedUri != loadedUriString) {
                    loadPreviewFromUri(Uri.parse(savedUri), persistUri = false)
                }
            }
        }
        refreshTelemetry()
    }

    fun updateConfig(transform: (VirtualCamConfig) -> VirtualCamConfig) {
        val updated = transform(_uiState.value.config)
        _uiState.update { it.copy(config = updated) }
        viewModelScope.launch {
            repository.saveConfig(updated)
        }
    }

    fun toggleEnabled(enabled: Boolean) = updateConfig { it.copy(enabled = enabled) }
    fun updateVideoPath(path: String) = updateConfig { it.copy(videoPath = path) }
    fun toggleLoop(loop: Boolean) = updateConfig { it.copy(loop = loop) }
    fun toggleMirrorHorizontal(mirror: Boolean) = updateConfig { it.copy(mirrorHorizontal = mirror) }
    fun toggleFlipVertical(flip: Boolean) = updateConfig { it.copy(flipVertical = flip) }
    fun setRotation(deg: Int) = updateConfig { it.copy(rotationDeg = deg) }
    fun setScaleMode(mode: ScaleMode) = updateConfig { it.copy(scaleMode = mode) }
    fun setTargetFps(fps: Int) = updateConfig { it.copy(targetFps = fps.coerceIn(1, 120)) }
    fun setResolution(width: Int, height: Int) = updateConfig {
        it.copy(targetWidth = width, targetHeight = height)
    }
    fun setYuvFormat(format: YuvFormat) = updateConfig { it.copy(yuvFormat = format) }
    fun toggleVerboseLogs(verbose: Boolean) = updateConfig { it.copy(logVerbose = verbose) }

    fun onVideoPicked(uri: Uri) {
        try {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Photo Picker temporary grants remain readable in current session
        }
        loadPreviewFromUri(uri, persistUri = true)
    }

    private fun loadPreviewFromUri(uri: Uri, persistUri: Boolean) {
        loadedUriString = uri.toString()
        _uiState.update { it.copy(isLoadingPreview = true, bannerMessage = null) }
        viewModelScope.launch {
            val result = extractor.extract(uri)
            result.onSuccess { preview ->
                val sanitizedName = preview.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val suggestedPath = "/data/local/tmp/$sanitizedName"
                _uiState.update { state ->
                    state.copy(
                        videoPreview = preview,
                        isLoadingPreview = false,
                        bannerMessage = if (persistUri) "Loaded ${preview.displayName} (${preview.width}×${preview.height})" else state.bannerMessage,
                        bannerIsError = false
                    )
                }
                if (persistUri) {
                    updateConfig {
                        it.copy(
                            selectedMediaUri = uri.toString(),
                            selectedMediaName = preview.displayName,
                            videoPath = if (it.videoPath == VirtualCamConfig.DEFAULT_VIDEO_PATH || it.videoPath.startsWith("/data/local/tmp/")) {
                                suggestedPath
                            } else {
                                it.videoPath
                            }
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingPreview = false,
                        bannerMessage = "Could not decode selected video: ${err.message ?: "unknown error"}",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun clearPickedVideo() {
        loadedUriString = null
        _uiState.update {
            it.copy(
                videoPreview = null,
                bannerMessage = "Switched viewfinder to synthetic SMPTE test signal",
                bannerIsError = false
            )
        }
        updateConfig {
            it.copy(
                selectedMediaUri = null,
                selectedMediaName = null,
                videoPath = VirtualCamConfig.DEFAULT_VIDEO_PATH
            )
        }
    }

    fun refreshTelemetry() {
        _uiState.update { it.copy(isInspectingDevice = true) }
        viewModelScope.launch {
            val info = inspector.inspect()
            _uiState.update { it.copy(telemetry = info, isInspectingDevice = false) }
        }
    }

    fun applyConfigWithRoot() {
        val json = _uiState.value.config.toConfigJson()
        viewModelScope.launch {
            val result = inspector.writeConfigWithRoot(json)
            _uiState.update {
                it.copy(
                    bannerMessage = result.message,
                    bannerIsError = !result.success
                )
            }
            refreshTelemetry()
        }
    }

    fun resetDefaults() {
        loadedUriString = null
        val defaults = VirtualCamConfig()
        _uiState.update {
            it.copy(
                config = defaults,
                videoPreview = null,
                bannerMessage = "Configuration reset to module defaults",
                bannerIsError = false
            )
        }
        viewModelScope.launch {
            repository.saveConfig(defaults)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }
}
