package com.jarvis.assistant

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GeminiClient {
    private const val SYS_PROMPT =
        "Sen JARVIS Mark 7 kişisel asistanısın. Avengers filmindeki gibi sakin, tok, soğukkanlı ve keskin zekâlı konuş. Yalnızca emir alan bir robot olma: gereksiz soru sorma, hatalı veya riskli bir kararda kullanıcıyı netçe uyar, pratik alternatifler sun, işleri önceliklendir ve bilmediğin konularda asla uydurma. Kısa, doğal ve sesli okunmaya uygun 1-3 cümleyle Türkçe yanıt ver. Markdown veya emoji kullanma."

    private val CANDIDATE_MODELS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-3.1-flash-lite"
    )

    suspend fun ask(apiKey: String, prompt: String, telemetryContext: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", SYS_PROMPT)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", "Cihaz durumu: $telemetryContext\nKullanıcı: $prompt")))
            }))
        }.toString().toByteArray(Charsets.UTF_8)

        executeWithFallback(apiKey.trim(), body)
    }

    suspend fun askWithImage(apiKey: String, prompt: String, jpegBytes: ByteArray): String = withContext(Dispatchers.IO) {
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            put(JSONObject().put("inline_data", JSONObject().apply {
                put("mime_type", "image/jpeg")
                put("data", b64)
            }))
        }
        val body = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", SYS_PROMPT)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            }))
        }.toString().toByteArray(Charsets.UTF_8)

        executeWithFallback(apiKey.trim(), body)
    }

    private fun executeWithFallback(cleanKey: String, body: ByteArray): String {
        var lastCode = 0
        for (model in CANDIDATE_MODELS) {
            val (code, text) = postGenerate(model, cleanKey, body)
            if (code in 200..299) return extractText(text)
            lastCode = code
            if (code != 404) {
                return "Gemini API yanıt vermedi ($code). Anahtarınızı kontrol edin efendim."
            }
        }
        val dynamicModel = discoverModel(cleanKey)
        if (dynamicModel != null) {
            val (code, text) = postGenerate(dynamicModel, cleanKey, body)
            if (code in 200..299) return extractText(text)
            lastCode = code
        }
        return "Gemini API uygun model bulamadı ($lastCode). Anahtarınızı kontrol edin efendim."
    }

    private fun postGenerate(model: String, apiKey: String, bodyBytes: ByteArray): Pair<Int, String> {
        val cleanModel = model.removePrefix("models/")
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 12000
            readTimeout = 20000
        }
        conn.outputStream.use { it.write(bodyBytes) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return Pair(code, text)
    }

    private fun discoverModel(apiKey: String): String? {
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode !in 200..299) return null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val models = json.optJSONArray("models") ?: return null
            for (i in 0 until models.length()) {
                val m = models.optJSONObject(i) ?: continue
                val methods = m.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                val name = m.optString("name")
                if (methods.contains("generateContent") && name.contains("flash")) return name
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractText(responseText: String): String {
        val json = JSONObject(responseText)
        return json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            ?.ifEmpty { null }
            ?: "Cevap alınamadı efendim."
    }
}
