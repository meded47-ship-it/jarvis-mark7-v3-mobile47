package com.jarvis.assistant

import android.app.KeyguardManager
import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SecurityCenter {

    fun auditDevice(ctx: Context): String {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val secureLock = km?.isDeviceSecure == true
        val tel = DeviceTelemetry.read(ctx)
        val lockTxt = if (secureLock) "Ekran kilidi aktif ve güvenli." else "Uyarı: Cihazda ekran kilidi yok."
        return "Güvenlik özeti: $lockTxt Pil yüzde ${tel.batteryPct}, yerel hafıza ve kasa verileri cihaz içinde saklanıyor."
    }

    fun checkUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        return try {
            val uri = URI(withScheme)
            val host = (uri.host ?: "").lowercase(Locale.ROOT)
            val warnings = mutableListOf<String>()
            if (trimmed.startsWith("http://")) warnings.add("şifresiz HTTP bağlantısı")
            if (trimmed.contains("@")) warnings.add("gizli yönlendirme işareti (@)")
            if (host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) warnings.add("doğrudan IP adresi")
            if (listOf(".xyz", ".top", ".zip", ".click", ".gq", ".tk").any { host.endsWith(it) }) {
                warnings.add("yüksek riskli alan adı uzantısı")
            }
            if (warnings.isEmpty()) {
                "Bağlantı temel kontrolde temiz görünüyor ($host), yine de şifre girmeden önce adresi kontrol et."
            } else {
                "Dikkat, bu bağlantıda şüpheli işaret var: ${warnings.joinToString(", ")}."
            }
        } catch (_: Exception) {
            "Bağlantı adresi çözümlenemedi, açmadan önce dikkatli ol."
        }
    }

    fun backupToLocalFile(ctx: Context): String {
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
            val root = JSONObject()
                .put("backup_time", stamp)
                .put("memory_and_tasks", JSONObject(MemoryStore.exportAllJson(ctx)))
                .put("finance_ledger_raw", FinanceManager.exportAllJson(ctx))
            val out = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "jarvis_yedek_$stamp.json")
            out.writeText(root.toString(2), Charsets.UTF_8)
            "Yerel yedek oluşturuldu: ${out.name}."
        } catch (e: Exception) {
            "Yedek alınamadı: ${e.message ?: "bilinmeyen hata"}."
        }
    }
}
