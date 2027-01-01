package com.jarvis.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

class NaturalTtsEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onSpeakingEnd: () -> Unit
) {
    private val prefs by lazy { context.getSharedPreferences("jarvis_mk7_prefs", Context.MODE_PRIVATE) }
    private var mediaPlayer: MediaPlayer? = null

    fun cleanText(raw: String): String {
        return raw
            .replace(Regex("[*#_`~>]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun selectBestTurkishVoice(tts: TextToSpeech): String? {
        return try {
            val savedName = prefs.getString("tts_voice_name", "").orEmpty()
            val voices = tts.voices?.filter {
                it.locale.language.equals("tr", ignoreCase = true)
            }.orEmpty()

            if (voices.isEmpty()) {
                tts.language = Locale("tr", "TR")
                return null
            }

            val chosen = voices.firstOrNull { it.name == savedName }
                ?: voices.maxByOrNull { scoreVoice(it) }

            if (chosen != null) {
                tts.voice = chosen
                tts.setPitch(0.94f)       // Daha sakin ve tok ton
                tts.setSpeechRate(0.97f)  // Robotik hız yerine doğal tempo
                chosen.name
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun listTurkishVoices(tts: TextToSpeech): List<Pair<String, String>> {
        return try {
            tts.voices
                ?.filter { it.locale.language.equals("tr", ignoreCase = true) }
                ?.sortedByDescending { scoreVoice(it) }
                ?.map { v ->
                    val netTag = if (v.isNetworkConnectionRequired) "HD Çevrimiçi" else "Çevrimdışı"
                    val qTag = when {
                        v.quality >= Voice.QUALITY_VERY_HIGH -> "Çok Yüksek"
                        v.quality >= Voice.QUALITY_HIGH -> "Yüksek"
                        else -> "Standart"
                    }
                    v.name to "${v.name} ($qTag • $netTag)"
                }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePreferredVoice(tts: TextToSpeech, voiceName: String) {
        prefs.edit().putString("tts_voice_name", voiceName).apply()
        selectBestTurkishVoice(tts)
    }

    fun speak(tts: TextToSpeech, rawText: String) {
        val text = cleanText(rawText)
        if (text.isEmpty()) {
            onSpeakingEnd()
            return
        }

        val pcUrl = prefs.getString("pc_tts_url", "").orEmpty().trim().trimEnd('/')
        if (pcUrl.isNotEmpty()) {
            scope.launch {
                val ok = tryPlayNeuralFromPc(pcUrl, text)
                if (!ok) {
                    speakLocalNatural(tts, text)
                }
            }
        } else {
            speakLocalNatural(tts, text)
        }
    }

    private fun speakLocalNatural(tts: TextToSpeech, text: String) {
        selectBestTurkishVoice(tts)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_mk7")
    }

    private suspend fun tryPlayNeuralFromPc(baseUrl: String, text: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val endpoint = "$baseUrl/api/tts?text=$encoded"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2500
                readTimeout = 8000
            }
            if (conn.responseCode !in 200..299) return@withContext false

            val outFile = File(context.cacheDir, "jarvis_neural_tts.mp3")
            conn.inputStream.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            if (outFile.length() < 512L) return@withContext false

            withContext(Dispatchers.Main) {
                stopMediaPlayer()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .build()
                    )
                    setDataSource(outFile.absolutePath)
                    setOnCompletionListener { onSpeakingEnd() }
                    setOnErrorListener { _, _, _ ->
                        onSpeakingEnd()
                        true
                    }
                    prepare()
                    start()
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun scoreVoice(v: Voice): Int {
        var score = v.quality
        val n = v.name.lowercase(Locale.US)
        if (n.contains("wavenet") || n.contains("neural") || n.contains("network")) score += 300
        if (n.contains("trd") || n.contains("trf") || n.contains("tre")) score += 150
        if (v.isNetworkConnectionRequired) score += 80
        return score
    }

    private fun stopMediaPlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
    }

    fun release() {
        stopMediaPlayer()
    }
}
