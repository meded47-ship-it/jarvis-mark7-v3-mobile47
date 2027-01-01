package com.jarvis.assistant

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.util.Locale

data class TelemetrySnapshot(
    val batteryPct: Int,
    val charging: Boolean,
    val ramUsedGb: Float,
    val ramTotalGb: Float,
    val storageFreeGb: Long,
    val networkLabel: String
)

object DeviceTelemetry {
    fun read(context: Context): TelemetrySnapshot {
        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem / (1024f * 1024f * 1024f)
        val usedGb = (memInfo.totalMem - memInfo.availMem) / (1024f * 1024f * 1024f)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "YOK"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "4G/5G"
            else -> "AĞ"
        }
        return TelemetrySnapshot(batteryPct, charging, usedGb, totalGb, freeGb, net)
    }

    fun formatBar(s: TelemetrySnapshot): String {
        val chg = if (s.charging) "+" else ""
        return String.format(Locale.US, "PIL:%d%%%s | RAM:%.1f/%.1fG | DEPO:%dG | %s",
            s.batteryPct, chg, s.ramUsedGb, s.ramTotalGb, s.storageFreeGb, s.networkLabel)
    }

    fun formatSpoken(s: TelemetrySnapshot): String {
        val chgText = if (s.charging) "ve şarj oluyor" else ""
        return String.format(Locale("tr", "TR"),
            "Piliniz yüzde %d %s. Bellek kullanımı %.1f gigabayt, boş depolama alanı %d gigabayt. Ağ bağlantısı: %s.",
            s.batteryPct, chgText, s.ramUsedGb, s.storageFreeGb, s.networkLabel)
    }
}
