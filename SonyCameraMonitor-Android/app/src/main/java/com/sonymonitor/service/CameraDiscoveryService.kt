package com.sonymonitor.service

import com.sonymonitor.model.CameraInfo
import kotlinx.coroutines.*
import java.net.*

/**
 * SSDP 相机发现服务
 */
object CameraDiscoveryService {
    private const val SSDP_ADDR = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val SEARCH_TIMEOUT = 5000L

    private var searchJob: Job? = null

    fun searchCameras(
        onFound: (CameraInfo) -> Unit,
        onComplete: () -> Unit
    ) {
        searchJob?.cancel()
        searchJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                val group = InetAddress.getByName(SSDP_ADDR)
                val socket = MulticastSocket()
                socket.joinGroup(InetSocketAddress(group, SSDP_PORT), NetworkInterface.getNetworkInterfaces().nextElement())
                socket.soTimeout = SEARCH_TIMEOUT.toInt()

                val searchMsg = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: $SSDP_ADDR:$SSDP_PORT\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 3\r\n")
                    append("ST: urn:schemas-sony-com:service:ScalarWebAPI:1\r\n")
                    append("\r\n")
                }

                val sendPacket = DatagramPacket(
                    searchMsg.toByteArray(),
                    searchMsg.length,
                    group,
                    SSDP_PORT
                )
                socket.send(sendPacket)

                // 接收响应（带超时）
                val buf = ByteArray(2048)
                val received = mutableSetOf<String>()

                try {
                    while (true) {
                        val recvPacket = DatagramPacket(buf, buf.size)
                        socket.receive(recvPacket)
                        val response = String(recvPacket.data, 0, recvPacket.length)

                        val location = response.lines()
                            .firstOrNull { it.startsWith("LOCATION:", true) }
                            ?.substringAfter(" ")?.trim() ?: continue

                        if (location in received) continue
                        received.add(location)

                        // 获取相机信息
                        val cameraInfo = fetchCameraInfo(location)
                        if (cameraInfo != null) {
                            withContext(Dispatchers.Main) { onFound(cameraInfo) }
                        }
                    }
                } catch (e: SocketTimeoutException) {
                    // 超时 = 搜索完成
                } finally {
                    socket.leaveGroup(group)
                    socket.close()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                withContext(Dispatchers.Main) { onComplete() }
            }
        }
    }

    fun stopSearch() {
        searchJob?.cancel()
    }

    private fun fetchCameraInfo(locationUrl: String): CameraInfo? {
        return try {
            val url = URL(locationUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            val xml = conn.inputStream.bufferedReader().readText()

            val modelName = Regex("<av:X_ScalarWebAPI_BaseURL>(.*?)</av:X_ScalarWebAPI_BaseURL>")
                .find(xml)?.groupValues?.get(1)
                ?.let { extractIp(it) }
                ?: "Unknown"

            CameraInfo(
                modelName = modelName,
                ipAddress = extractIp(locationUrl),
                isConnected = false
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun extractIp(url: String): String {
        return try {
            val addr = InetAddress.getByName(URL(url).host)
            addr.hostAddress ?: ""
        } catch (e: Exception) { "" }
    }
}