package com.jarvis.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FinanceManager {
    private const val PREF = "jarvis_finance_v3"
    private const val KEY_LEDGER = "ledger"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun today(): String = SimpleDateFormat("dd.MM.yyyy", Locale("tr", "TR")).format(Date())

    fun addEntry(ctx: Context, type: String, amount: Double, note: String): String {
        val arr = load(ctx)
        val entry = JSONObject()
            .put("type", type) // income | expense
            .put("amount", amount)
            .put("note", note.trim().ifEmpty { if (type == "income") "Gelir" else "Gider" })
            .put("date", today())
        arr.put(entry)
        prefs(ctx).edit().putString(KEY_LEDGER, arr.toString()).apply()
        val label = if (type == "income") "gelir" else "gider"
        return String.format(Locale("tr", "TR"), "%.0f TL %s kaydedildi: %s.", amount, label, entry.optString("note"))
    }

    fun summary(ctx: Context, onlyToday: Boolean = false): String {
        val arr = load(ctx)
        val t = today()
        var inc = 0.0
        var exp = 0.0
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (onlyToday && o.optString("date") != t) continue
            val a = o.optDouble("amount", 0.0)
            if (o.optString("type") == "income") inc += a else exp += a
            count++
        }
        val net = inc - exp
        val prefix = if (onlyToday) "Bugün" else "Toplam"
        if (count == 0) return "$prefix için henüz kayıtlı gelir veya gider yok."
        return String.format(
            Locale("tr", "TR"),
            "%s kasa durumu: %.0f TL gelir, %.0f TL gider, net bakiye %.0f TL (%d kayıt).",
            prefix, inc, exp, net, count
        )
    }

    fun calcProfit(cost: Double, marginPct: Double): String {
        val profit = cost * (marginPct / 100.0)
        val sale = cost + profit
        return String.format(
            Locale("tr", "TR"),
            "%.0f TL alış fiyatına yüzde %.0f kâr eklenirse satış fiyatı %.0f TL, net kâr %.0f TL olur.",
            cost, marginPct, sale, profit
        )
    }

    fun calcVat(amount: Double, vatPct: Double = 20.0): String {
        val vat = amount * (vatPct / 100.0)
        val total = amount + vat
        return String.format(
            Locale("tr", "TR"),
            "%.0f TL tutara yüzde %.0f KDV eklendiğinde KDV %.0f TL, genel toplam %.0f TL olur.",
            amount, vatPct, vat, total
        )
    }

    fun exportAllJson(ctx: Context): String = load(ctx).toString(2)

    private fun load(ctx: Context): JSONArray {
        return try {
            JSONArray(prefs(ctx).getString(KEY_LEDGER, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
    }
}
