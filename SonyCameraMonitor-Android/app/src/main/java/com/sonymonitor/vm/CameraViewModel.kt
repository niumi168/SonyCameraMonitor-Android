package com.sonymonitor.vm

import android.graphics.Bitmap
import android.graphics.Color
import androidx.lifecycle.ViewModel
import com.sonymonitor.api.CameraApiClient
import com.sonymonitor.api.CameraStatus
import com.sonymonitor.model.CameraSettings
import com.sonymonitor.service.CameraDiscoveryService
import com.sonymonitor.service.LiveViewService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CameraState(
    val isConnected: Boolean = false,
    val cameraStatus: CameraStatus = CameraStatus(),
    val liveViewBitmap: Bitmap? = null,
    val isStreaming: Boolean = false,
    val zebraThreshold: Int = 70,
    val showZebra: Boolean = false,
    val showPeaking: Boolean = false,
    val showHistogram: Boolean = false,
    val showWaveform: Boolean = false,
    val showFalseColor: Boolean = false,
    val showGrid: Boolean = false,
    val showLevel: Boolean = false,
    val histogramLuma: IntArray = IntArray(256),
    val histogramRed: IntArray = IntArray(256),
    val histogramGreen: IntArray = IntArray(256),
    val histogramBlue: IntArray = IntArray(256),
    val waveformData: IntArray = IntArray(256),
    val errorMessage: String? = null
)

class CameraViewModel : ViewModel() {
    private val _state = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = _state.asStateFlow()

    private var statusJob: Job? = null

    fun connectToCamera(ipAddress: String, onError: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            CameraApiClient.setCameraAddress(ipAddress)

            // 尝试获取 API 列表验证连接
            try {
                val apiList = withTimeout(5000) { CameraApiClient.getAvailableApiList() }
                if (apiList.isEmpty()) {
                    onError?.invoke("无法连接到相机，请确认相机已开启遥控模式")
                    return@launch
                }

                // 启动录制模式
                CameraApiClient.startRecMode()

                _state.value = _state.value.copy(isConnected = true)

                // 启动状态轮询
                startStatusPolling()

                // 启动 live view
                startLiveView()

            } catch (e: Exception) {
                onError?.invoke("连接失败: ${e.message}")
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            statusJob?.cancel()
            LiveViewService.stopStream()
            CameraApiClient.stopLiveview()
            CameraApiClient.stopRecMode()
            _state.value = CameraState()
        }
    }

    private fun startLiveView() {
        viewModelScope.launch {
            try {
                val liveUrl = withTimeout(5000) {
                    CameraApiClient.startLiveview()
                }

                if (liveUrl != null) {
                    val fullUrl = "http://${CameraApiClient.cameraIp}:8080$liveUrl"
                    _state.value = _state.value.copy(isStreaming = true)
                    LiveViewService.startStream(fullUrl) { bitmap ->
                        _state.value = _state.value.copy(liveViewBitmap = bitmap)
                        bitmap?.let {
                            computeHistogram(it)
                            computeWaveform(it)
                        }
                    }
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(errorMessage = "Live view 启动失败: ${e.message}")
            }
        }
    }

    private fun startStatusPolling() {
        statusJob?.cancel()
        statusJob = viewModelScope.launch {
            while (isActive && _state.value.isConnected) {
                try {
                    val status = CameraApiClient.fetchCameraStatus()
                    _state.value = _state.value.copy(cameraStatus = status)
                } catch (_: Exception) {}
                delay(2000)
            }
        }
    }

    // === 拍摄控制 ===
    fun takePhoto() {
        viewModelScope.launch { CameraApiClient.actTakePicture() }
    }

    fun startRecording() {
        viewModelScope.launch { CameraApiClient.startMovieRec() }
    }

    fun stopRecording() {
        viewModelScope.launch { CameraApiClient.stopMovieRec() }
    }

    fun setShootMode(mode: String) {
        viewModelScope.launch { CameraApiClient.setShootMode(mode) }
    }

    // === 曝光 ===
    fun setFNumber(value: String) {
        viewModelScope.launch { CameraApiClient.setFNumber(value) }
    }

    fun setShutterSpeed(value: String) {
        viewModelScope.launch { CameraApiClient.setShutterSpeed(value) }
    }

    fun setIso(value: String) {
        viewModelScope.launch { CameraApiClient.setIsoSpeedRate(value) }
    }

    fun setExposureCompensation(value: String) {
        viewModelScope.launch { CameraApiClient.setExposureCompensation(value) }
    }

    // === 白平衡/对焦 ===
    fun setWhiteBalance(value: String) {
        viewModelScope.launch { CameraApiClient.setWhiteBalance(value) }
    }

    fun setFocusMode(mode: String) {
        viewModelScope.launch { CameraApiClient.setFocusMode(mode) }
    }

    // === 辅助工具 ===
    fun toggleZebra() { _state.value = _state.value.copy(showZebra = !_state.value.showZebra) }
    fun togglePeaking() { _state.value = _state.value.copy(showPeaking = !_state.value.showPeaking) }
    fun toggleHistogram() { _state.value = _state.value.copy(showHistogram = !_state.value.showHistogram) }
    fun toggleWaveform() { _state.value = _state.value.copy(showWaveform = !_state.value.showWaveform) }
    fun toggleFalseColor() { _state.value = _state.value.copy(showFalseColor = !_state.value.showFalseColor) }
    fun toggleGrid() { _state.value = _state.value.copy(showGrid = !_state.value.showGrid) }
    fun toggleLevel() { _state.value = _state.value.copy(showLevel = !_state.value.showLevel) }
    fun setZebraThreshold(t: Int) { _state.value = _state.value.copy(zebraThreshold = t) }

    // === 直方图计算 ===
    private fun computeHistogram(bitmap: Bitmap) {
        val width = bitmap.width
        val height = bitmap.height
        val luma = IntArray(256)
        val red = IntArray(256)
        val green = IntArray(256)
        val blue = IntArray(256)

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val step = maxOf(1, (width * height) / 50000)
        for (i in pixels.indices step step) {
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt().coerceIn(0, 255)
            luma[lum]++
            red[r]++
            green[g]++
            blue[b]++
        }

        _state.value = _state.value.copy(
            histogramLuma = luma,
            histogramRed = red,
            histogramGreen = green,
            histogramBlue = blue
        )
    }

    // === 波形计算 ===
    private fun computeWaveform(bitmap: Bitmap) {
        val width = bitmap.width
        val height = bitmap.height
        val waveform = IntArray(256)

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val stepX = maxOf(1, width / 256)
        for (col in 0 until width step stepX) {
            var maxLum = 0
            for (row in 0 until height step maxOf(1, height / 50)) {
                val idx = row * width + col
                if (idx < pixels.size) {
                    val r = Color.red(pixels[idx])
                    val g = Color.green(pixels[idx])
                    val b = Color.blue(pixels[idx])
                    val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt().coerceIn(0, 255)
                    if (lum > maxLum) maxLum = lum
                }
            }
            waveform[col.coerceIn(0, 255)] = maxLum
        }
        _state.value = _state.value.copy(waveformData = waveform)
    }
}