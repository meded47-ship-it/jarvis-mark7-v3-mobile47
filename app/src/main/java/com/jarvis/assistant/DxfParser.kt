package com.jarvis.assistant

import java.io.InputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot

object DxfParser {

    fun summarizeDxf(input: InputStream): String {
        val lines = input.bufferedReader().readLines()
        val layerLength = mutableMapOf<String, Double>()
        val layerCount = mutableMapOf<String, Int>()
        var entityCount = 0

        var inEntity = ""
        var layer = "0"
        var x1 = 0.0; var y1 = 0.0; var x2 = 0.0; var y2 = 0.0
        var radius = 0.0
        val polyPts = mutableListOf<Pair<Double, Double>>()
        var pendingX: Double? = null

        fun flushEntity() {
            if (inEntity.isEmpty()) return
            var len = 0.0
            when (inEntity) {
                "LINE" -> len = hypot(x2 - x1, y2 - y1)
                "CIRCLE" -> len = 2.0 * PI * radius
                "LWPOLYLINE" -> {
                    for (i in 0 until polyPts.size - 1) {
                        len += hypot(polyPts[i + 1].first - polyPts[i].first, polyPts[i + 1].second - polyPts[i].second)
                    }
                }
            }
            if (inEntity in listOf("LINE", "CIRCLE", "LWPOLYLINE", "ARC")) {
                layerLength[layer] = (layerLength[layer] ?: 0.0) + len
                layerCount[layer] = (layerCount[layer] ?: 0) + 1
                entityCount++
            }
            inEntity = ""
            layer = "0"
            x1 = 0.0; y1 = 0.0; x2 = 0.0; y2 = 0.0; radius = 0.0
            polyPts.clear()
            pendingX = null
        }

        var i = 0
        while (i + 1 < lines.size) {
            val code = lines[i].trim()
            val value = lines[i + 1].trim()
            i += 2

            if (code == "0") {
                flushEntity()
                if (value in listOf("LINE", "CIRCLE", "LWPOLYLINE", "ARC")) {
                    inEntity = value
                }
            } else if (inEntity.isNotEmpty()) {
                when (code) {
                    "8" -> layer = value.ifBlank { "0" }
                    "10" -> {
                        val v = value.toDoubleOrNull() ?: 0.0
                        if (inEntity == "LWPOLYLINE") pendingX = v else x1 = v
                    }
                    "20" -> {
                        val v = value.toDoubleOrNull() ?: 0.0
                        if (inEntity == "LWPOLYLINE" && pendingX != null) {
                            polyPts.add(Pair(pendingX!!, v))
                            pendingX = null
                        } else y1 = v
                    }
                    "11" -> x2 = value.toDoubleOrNull() ?: 0.0
                    "21" -> y2 = value.toDoubleOrNull() ?: 0.0
                    "40" -> radius = value.toDoubleOrNull() ?: 0.0
                }
            }
        }
        flushEntity()

        if (entityCount == 0) {
            return "DXF içinde ölçülebilir çizgi/çember bulunamadı efendim (ASCII DXF olduğundan emin olun)."
        }

        val sb = StringBuilder()
        sb.append("DXF METRAJ ÖZETİ\n")
        sb.append("Toplam obje: $entityCount\n")
        sb.append("Katman sayısı: ${layerCount.size}\n\n")
        sb.append("KATMAN BAZLI UZUNLUKLAR:\n")
        layerLength.entries.sortedByDescending { it.value }.forEach { (lay, total) ->
            val cnt = layerCount[lay] ?: 0
            sb.append(String.format(Locale("tr", "TR"), "• %s: %.2f birim (%d obje)\n", lay, total, cnt))
        }
        return sb.toString()
    }
}
