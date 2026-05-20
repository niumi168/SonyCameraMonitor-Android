package com.sonymonitor.model

data class CameraInfo(
    val modelName: String = "",
    val ipAddress: String = "",
    val ssid: String = "",
    val isConnected: Boolean = false
)

data class CameraSettings(
    val shootMode: String = "still",
    val exposureMode: String = "ProgramAuto",
    val fNumber: String = "F2.8",
    val shutterSpeed: String = "1/60",
    val isoSpeedRate: String = "ISO100",
    val exposureCompensation: String = "0.0",
    val whiteBalance: String = "Daylight",
    val focusMode: String = "AF",
    val stillQuality: String = "Fine",
    val batteryLevel: String = "High"
)

data class LiveViewFrame(
    val imageData: ByteArray? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LiveViewFrame) return false
        if (timestamp != other.timestamp) return false
        return imageData.contentEquals(other.imageData)
    }

    override fun hashCode(): Int {
        var result = imageData?.contentHashCode() ?: 0
        result = 31 * result + timestamp.hashCode()
        return result
    }
}