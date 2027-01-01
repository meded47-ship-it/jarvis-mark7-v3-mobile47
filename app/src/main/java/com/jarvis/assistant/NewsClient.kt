package com.jarvis.assistant

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

object NewsClient {
    private val FEEDS = listOf(
        "https://www.trthaber.com/sondakika.rss",
        "https://www.ntv.com.tr/gundem.rss"
    )

    suspend fun fetchHeadlines(maxCount: Int = 5): List<String> = withContext(Dispatchers.IO) {
        for (feedUrl in FEEDS) {
            try {
                val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "JarvisMark7/1.0")
                }
                if (conn.responseCode !in 200..299) continue
                val items = parseRss(conn.inputStream, maxCount)
                if (items.isNotEmpty()) return@withContext items
            } catch (_: Exception) {}
        }
        emptyList()
    }

    private fun parseRss(input: java.io.InputStream, maxCount: Int): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var inItem = false
        var inTitle = false
        var titleBuf = StringBuilder()

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT && list.size < maxCount) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                    "item" -> inItem = true
                    "title" -> if (inItem) { inTitle = true; titleBuf = StringBuilder() }
                }
                XmlPullParser.TEXT -> if (inTitle) titleBuf.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.lowercase()) {
                    "title" -> {
                        if (inTitle) {
                            val clean = titleBuf.toString().trim()
                            if (clean.isNotEmpty()) list.add(clean)
                            inTitle = false
                        }
                    }
                    "item" -> inItem = false
                }
            }
            ev = parser.next()
        }
        return list
    }
}
