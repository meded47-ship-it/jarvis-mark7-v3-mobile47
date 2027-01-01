package com.jarvis.assistant

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

object XlsxTools {

    fun summarizeXlsx(input: InputStream): String {
        val sharedStrings = mutableListOf<String>()
        var sheetXmlBytes: ByteArray? = null

        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name == "xl/sharedStrings.xml" -> {
                        sharedStrings.addAll(parseSharedStrings(zis.readBytes()))
                    }
                    entry.name == "xl/worksheets/sheet1.xml" -> {
                        sheetXmlBytes = zis.readBytes()
                    }
                }
                entry = zis.nextEntry
            }
        }

        val sheetData = sheetXmlBytes ?: return "Excel içinde sheet1.xml bulunamadı efendim."
        val rows = parseSheetRows(sheetData, sharedStrings)
        if (rows.isEmpty()) return "Excel dosyası boş görünüyor efendim."

        val colSums = mutableMapOf<Int, Double>()
        rows.drop(1).forEach { row ->
            row.forEachIndexed { idx, value ->
                val v = value.replace(",", ".").toDoubleOrNull()
                if (v != null) colSums[idx] = (colSums[idx] ?: 0.0) + v
            }
        }

        val sb = StringBuilder()
        sb.append("EXCEL / PUANTAJ RAPORU\n")
        sb.append("Toplam satır: ").append(rows.size).append("\n")
        sb.append("İlk satır (başlık): ").append(rows.first().joinToString(" | ")).append("\n\n")

        if (colSums.isNotEmpty()) {
            sb.append("SAYISAL SÜTUN TOPLAMLARI:\n")
            val headers = rows.first()
            colSums.toSortedMap().forEach { (col, total) ->
                val h = headers.getOrNull(col)?.ifBlank { "Sütun ${col + 1}" } ?: "Sütun ${col + 1}"
                val fmt = if (total % 1.0 == 0.0) total.toLong().toString() else String.format(Locale("tr", "TR"), "%.2f", total)
                sb.append("• $h: $fmt\n")
            }
            sb.append("\n")
        }

        sb.append("İLK 8 SATIR ÖNİZLEME:\n")
        rows.take(8).forEachIndexed { i, r ->
            sb.append("${i + 1}) ").append(r.joinToString(" | ")).append("\n")
        }
        return sb.toString()
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) current.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> { inSi = false; list.add(current.toString()) }
                }
            }
            ev = parser.next()
        }
        return list
    }

    private fun parseSheetRows(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var inV = false
        var valText = StringBuilder()

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> cellType = parser.getAttributeValue(null, "t").orEmpty()
                    "v" -> { inV = true; valText = StringBuilder() }
                }
                XmlPullParser.TEXT -> if (inV) valText.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> {
                        inV = false
                        val raw = valText.toString()
                        val resolved = if (cellType == "s") {
                            shared.getOrNull(raw.toIntOrNull() ?: -1) ?: raw
                        } else raw
                        currentRow.add(resolved)
                    }
                    "row" -> if (currentRow.isNotEmpty()) rows.add(currentRow)
                }
            }
            ev = parser.next()
        }
        return rows
    }
}
