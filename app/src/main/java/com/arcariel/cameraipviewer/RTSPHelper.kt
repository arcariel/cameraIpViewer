// RTSPHelper.kt
package com.arcariel.cameraipviewer

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object RTSPHelper {

    fun testRTSPConnection(url: String, callback: (Boolean, String) -> Unit) {
        Thread {
            try {
                val client = OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build()

                val request = Request.Builder()
                    .url(url)
                    .method("DESCRIBE", null)
                    .header("Accept", "application/sdp")
                    .header("CSeq", "1")
                    .build()

                val response = client.newCall(request).execute()

                if (response.isSuccessful) {
                    callback(true, "Conexión RTSP exitosa")
                } else {
                    callback(false, "Error RTSP: ${response.code}")
                }

                response.close()

            } catch (e: Exception) {
                callback(false, "Excepción: ${e.message}")
            }
        }.start()
    }

    fun buildRTSPUrl(
        ip: String,
        port: Int = 554,
        username: String = "",
        password: String = "",
        path: String = "/stream1"
    ): String {
        return if (username.isNotEmpty() && password.isNotEmpty()) {
            "rtsp://$username:$password@$ip:$port$path"
        } else {
            "rtsp://$ip:$port$path"
        }
    }

    // Rutas comunes de RTSP
    val commonRTSPPaths = listOf(
        "/stream1",
        "/h264",
        "/h264_stream",
        "/live/av0",
        "/live/0",
        "/11",
        "/12",
        "/cam/realmonitor?channel=1&subtype=0",
        "/onvif1",
        "/media/video1"
    )
}