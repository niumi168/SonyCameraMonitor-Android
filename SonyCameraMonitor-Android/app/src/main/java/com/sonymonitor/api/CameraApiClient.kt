package com.sonymonitor.api

import com.google.gson.*
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Sony Camera Remote API 客户端
 * 基于 Sony Camera Remote API v2.4
 */
object CameraApiClient {
    private const val API_PORT = 8080
    private const val LIVEVIEW_PORT = 8080
    private const val LIVEVIEW_PATH = "/liveview/liveviewstream"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    private var baseUrl: String? = null

    fun setCameraAddress(ip: String) {
        baseUrl = "http://$ip:$API_PORT"
    }

    val cameraIp: String get() = baseUrl?.replace("http://", "")?.replace(":$API_PORT", "") ?: ""
    val liveviewUrl: String get() = "http://$cameraIp:$LIVEVIEW_PORT$LIVEVIEW_PATH"

    private suspend fun call(method: String, params: List<Any> = emptyList()): JsonObject? {
        val url = baseUrl ?: return null

        val body = mapOf(
            "method" to method,
            "params" to params,
            "id" to 1,
            "version" to "1.0"
        )

        val json = gson.toJson(body)
        val requestBody = json.toRequestBody("application/json".toMediaType())

        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$url/sony/camera")
                    .post(requestBody)
                    .build()
                val response = client.newCall(request).execute()
                val responseBody = response.body?.string() ?: ""
                gson.fromJson(responseBody, JsonObject::class.java)
            } catch (e: Exception) {
                null
            }
        }
    }

    // === 基础 API ===
    suspend fun getAvailableApiList(): List<String> {
        val result = call("getAvailableApiList") ?: return emptyList()
        return result.getAsJsonArray("result")
            ?.firstOrNull()
            ?.asJsonArray
            ?.map { it.asString } ?: emptyList()
    }

    suspend fun getApplicationInfo(): String {
        val result = call("getApplicationInfo") ?: return ""
        return result.toString()
    }

    suspend fun getVersions(): List<String> {
        val result = call("getVersions") ?: return emptyList()
        return try {
            val arr = result.getAsJsonArray("result") ?: return emptyList()
            arr.firstOrNull()?.asJsonArray?.map { it.asString } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    // === 拍摄模式 ===
    suspend fun startRecMode(): Boolean {
        val result = call("startRecMode") ?: return false
        return result.get("result") != null && !result.has("error")
    }

    suspend fun stopRecMode(): Boolean {
        val result = call("stopRecMode") ?: return false
        return result.get("result") != null && !result.has("error")
    }

    // === 拍照 ===
    suspend fun actTakePicture(): String? {
        val result = call("actTakePicture")
        return try {
            result?.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun awaitTakePicture(): String? {
        val result = call("awaitTakePicture")
        return try {
            result?.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun actHalfPressShutter(): Boolean {
        val result = call("actHalfPressShutter") ?: return false
        return !result.has("error")
    }

    suspend fun cancelHalfPressShutter(): Boolean {
        val result = call("cancelHalfPressShutter") ?: return false
        return !result.has("error")
    }

    suspend fun startContShooting(): Boolean {
        val result = call("startContShooting") ?: return false
        return !result.has("error")
    }

    suspend fun stopContShooting(): Boolean {
        val result = call("stopContShooting") ?: return false
        return !result.has("error")
    }

    suspend fun startMovieRec(): Boolean {
        val result = call("startMovieRec") ?: return false
        return !result.has("error")
    }

    suspend fun stopMovieRec(): Boolean {
        val result = call("stopMovieRec") ?: return false
        return !result.has("error")
    }

    suspend fun actZoom(dir: String, movement: String): Boolean {
        val result = call("actZoom", listOf(dir, movement)) ?: return false
        return !result.has("error")
    }

    // === Live View ===
    suspend fun startLiveview(): String? {
        val result = call("startLiveview") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun stopLiveview(): Boolean {
        val result = call("stopLiveview") ?: return false
        return !result.has("error")
    }

    suspend fun startLiveviewWithSize(size: String): String? {
        val result = call("startLiveviewWithSize", listOf(size)) ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    // === 事件 ===
    suspend fun getEvent(fromVersion: Boolean): JsonObject? {
        val params = if (fromVersion) listOf(true) else listOf(false)
        val result = call("getEvent", params)
        return try {
            result?.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asJsonObject
        } catch (e: Exception) { null }
    }

    // === 设置 API ===
    suspend fun setShootMode(mode: String): Boolean {
        val result = call("setShootMode", listOf(mode)) ?: return false
        return !result.has("error")
    }

    suspend fun getShootMode(): String? {
        val result = call("getShootMode") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    // === 曝光 ===
    suspend fun getExposureMode(): String? {
        val result = call("getExposureMode") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun setExposureMode(mode: String): Boolean {
        val result = call("setExposureMode", listOf(mode)) ?: return false
        return !result.has("error")
    }

    suspend fun getFNumber(): Int? {
        val result = call("getFNumber") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asInt
        } catch (e: Exception) { null }
    }

    suspend fun setFNumber(fNumber: String): Boolean {
        val result = call("setFNumber", listOf(fNumber)) ?: return false
        return !result.has("error")
    }

    suspend fun getShutterSpeed(): Int? {
        val result = call("getShutterSpeed") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asInt
        } catch (e: Exception) { null }
    }

    suspend fun setShutterSpeed(speed: String): Boolean {
        val result = call("setShutterSpeed", listOf(speed)) ?: return false
        return !result.has("error")
    }

    suspend fun getIsoSpeedRate(): Int? {
        val result = call("getIsoSpeedRate") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asInt
        } catch (e: Exception) { null }
    }

    suspend fun setIsoSpeedRate(iso: String): Boolean {
        val result = call("setIsoSpeedRate", listOf(iso)) ?: return false
        return !result.has("error")
    }

    suspend fun getExposureCompensation(): Int? {
        val result = call("getExposureCompensation") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asInt
        } catch (e: Exception) { null }
    }

    suspend fun setExposureCompensation(ev: String): Boolean {
        val result = call("setExposureCompensation", listOf(ev)) ?: return false
        return !result.has("error")
    }

    // === 白平衡 ===
    suspend fun getWhiteBalance(): String? {
        val result = call("getWhiteBalance") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun setWhiteBalance(wb: String): Boolean {
        val result = call("setWhiteBalance", listOf(wb)) ?: return false
        return !result.has("error")
    }

    // === 对焦 ===
    suspend fun getFocusMode(): String? {
        val result = call("getFocusMode") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun setFocusMode(mode: String): Boolean {
        val result = call("setFocusMode", listOf(mode)) ?: return false
        return !result.has("error")
    }

    suspend fun actTouchAFPosition(x: Double, y: Double): Boolean {
        val result = call("actTouchAFPosition", listOf(x, y)) ?: return false
        return !result.has("error")
    }

    suspend fun cancelTouchAFPosition(): Boolean {
        val result = call("cancelTouchAFPosition") ?: return false
        return !result.has("error")
    }

    // === 拍照风格 ===
    suspend fun getStillQuality(): String? {
        val result = call("getStillQuality") ?: return null
        return try {
            result.getAsJsonArray("result")
                ?.firstOrNull()
                ?.asJsonArray
                ?.firstOrNull()
                ?.asString
        } catch (e: Exception) { null }
    }

    suspend fun setStillQuality(quality: String): Boolean {
        val result = call("setStillQuality", listOf(quality)) ?: return false
        return !result.has("error")
    }

    // === 存储 ===
    suspend fun setCameraFunction(mode: String): Boolean {
        val result = call("setCameraFunction", listOf(mode)) ?: return false
        return !result.has("error")
    }

    suspend fun actFormatStorage(storageId: String): Boolean {
        val result = call("actFormatStorage", listOf(storageId)) ?: return false
        return !result.has("error")
    }

    // === 实时获取相机状态（轮询） ===
    suspend fun fetchCameraStatus(): CameraStatus {
        val event = getEvent(false) ?: return CameraStatus()
        return parseCameraStatus(event)
    }

    private fun parseCameraStatus(event: JsonObject): CameraStatus {
        return CameraStatus(
            shootMode = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("shootMode")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            exposureMode = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("exposureMode")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            fNumber = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("fNumber")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            shutterSpeed = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("shutterSpeed")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            iso = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("isoSpeedRate")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            ev = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("exposureCompensation")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            wb = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("whiteBalance")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            focusMode = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("focusMode")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: "",

            batteryLevel = event.getAsJsonArray("cameraStatus")
                ?.asList
                ?.firstOrNull()
                ?.asJsonObject
                ?.get("batteryLevel")
                ?.asJsonObject
                ?.get("current")
                ?.asString ?: ""
        )
    }
}

data class CameraStatus(
    val shootMode: String = "",
    val exposureMode: String = "",
    val fNumber: String = "",
    val shutterSpeed: String = "",
    val iso: String = "",
    val ev: String = "",
    val wb: String = "",
    val focusMode: String = "",
    val batteryLevel: String = ""
)