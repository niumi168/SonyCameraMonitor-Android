package com.sonymonitor.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.*
import okhttp3.*
import java.io.*

/**
 * MJPEG Live View 流服务
 */
object LiveViewService {
    private var streamingJob: Job? = null
    private var frameCallback: ((Bitmap?) -> Unit)? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    fun startStream(url: String, onFrame: (Bitmap?) -> Unit) {
        stopStream()
        frameCallback = onFrame

        streamingJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = Request.Builder().url(url).build()
                val response = client.newCall(request).execute()

                if (!response.isSuccessful) {
                    withContext(Dispatchers.Main) { onFrame(null) }
                    return@launch
                }

                val body = response.body ?: return@launch
                val inputStream = body.byteStream()

                // 解析 MJPEG boundary
                val contentType = body.contentType()?.toString() ?: ""
                val boundary = contentType.split("boundary=").getOrNull(1)
                    ?.trim() ?: "--frame"

                val boundaryBytes = boundary.toByteArray()
                val buffer = ByteArray(1024 * 1024) // 1MB buffer for frames
                var frameStart = -1
                var readPos = 0

                while (isActive) {
                    val b = inputStream.read()
                    if (b == -1) break

                    buffer[readPos] = b.toByte()
                    readPos++
                    if (readPos >= buffer.size) readPos = 0

                    // 找 JPEG SOI (FF D8)
                    if (frameStart == -1) {
                        for (i in 0 until readPos - 1) {
                            if (buffer[i].toInt() and 0xFF == 0xFF &&
                                buffer[i + 1].toInt() and 0xFF == 0xD8) {
                                frameStart = i
                                break
                            }
                        }
                    }

                    // 找 JPEG EOI (FF D9)
                    if (frameStart >= 0 && b.toInt() and 0xFF == 0xD9) {
                        val prev = if (readPos >= 2) buffer[readPos - 2] else 0.toByte()
                        if (prev.toInt() and 0xFF == 0xFF) {
                            val frameLen = readPos - frameStart
                            if (frameLen > 0) {
                                val bitmap = BitmapFactory.decodeByteArray(buffer, frameStart, frameLen)
                                withContext(Dispatchers.Main) { onFrame(bitmap) }
                            }
                            frameStart = -1
                        }
                    }
                }

                inputStream.close()
                response.close()
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onFrame(null) }
            }
        }
    }

    fun stopStream() {
        streamingJob?.cancel()
        streamingJob = null
        frameCallback = null
    }
}