package com.jarvis.assistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object WebhookClient {
    suspend fun trigger(baseUrl: String, eventName: String, payload: String = ""): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val url = URL(baseUrl.trim())
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 6000
                    readTimeout = 8000
                }
                val body = JSONObject().apply {
                    put("event", eventName)
                    put("payload", payload)
                    put("source", "jarvis-android-mk7")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..299
            } catch (_: Exception) {
                false
            }
        }
}
