package com.jarvis.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MorningBriefingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val ctx = applicationContext
        ensureChannel(ctx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val timeStr = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())
        val telemetry = DeviceTelemetry.read(ctx)
        val tasks = MemoryStore.listPendingTasks(ctx)
        val cashSummary = FinanceManager.summary(ctx, onlyToday = true)
        val pendingNotifs = JarvisNotificationService.getRecentList().size

        val taskLine = if (tasks.isEmpty()) {
            "Bekleyen görev yok."
        } else {
            "Öncelikli ${tasks.size} göreviniz: ${tasks.take(3).joinToString(", ")}."
        }

        val body = buildString {
            append("Günaydın efendim ($timeStr).\n")
            append("Pil: %${telemetry.batteryPct}\n")
            append(taskLine).append("\n")
            append(cashSummary)
            if (pendingNotifs > 0) append("\nOkunmamış bildirim: $pendingNotifs")
        }

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            ctx,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, MorningBriefingScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS — Günlük Özet")
            .setContentText("Pil %${telemetry.batteryPct} • ${tasks.size} bekleyen görev")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(ctx).notify(1001, notification)
        return Result.success()
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                MorningBriefingScheduler.CHANNEL_ID,
                "JARVIS Sabah Özeti",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Her sabah belirlenen saatte günlük özet bildirimi gönderir."
            }
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }
}

object MorningBriefingScheduler {
    const val CHANNEL_ID = "jarvis_morning_briefing"
    private const val WORK_NAME = "jarvis_morning_briefing_work"
    private const val PREF_NAME = "jarvis_mk7_prefs"
    private const val KEY_ENABLED = "briefing_enabled"
    private const val KEY_HOUR = "briefing_hour"
    private const val KEY_MINUTE = "briefing_minute"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun schedule(ctx: Context, hour: Int, minute: Int): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)

        prefs(ctx).edit()
            .putBoolean(KEY_ENABLED, true)
            .putInt(KEY_HOUR, h)
            .putInt(KEY_MINUTE, m)
            .apply()

        val delayMs = computeInitialDelayMs(h, m)
        val request = PeriodicWorkRequestBuilder<MorningBriefingWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )

        val timeText = String.format(Locale("tr", "TR"), "%02d:%02d", h, m)
        return "Sabah özeti bildirimi her gün saat $timeText için ayarlandı efendim."
    }

    fun cancel(ctx: Context): String {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, false).apply()
        WorkManager.getInstance(ctx).cancelUniqueWork(WORK_NAME)
        return "Otomatik sabah özeti bildirimi kapatıldı efendim."
    }

    fun runTestNow(ctx: Context): String {
        val req = OneTimeWorkRequestBuilder<MorningBriefingWorker>().build()
        WorkManager.getInstance(ctx).enqueue(req)
        return "Örnek sabah özeti bildirimi birkaç saniye içinde gönderiliyor efendim."
    }

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, false)
    fun getHour(ctx: Context): Int = prefs(ctx).getInt(KEY_HOUR, 8)
    fun getMinute(ctx: Context): Int = prefs(ctx).getInt(KEY_MINUTE, 0)

    fun getTimeLabel(ctx: Context): String =
        String.format(Locale("tr", "TR"), "%02d:%02d", getHour(ctx), getMinute(ctx))

    private fun computeInitialDelayMs(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis - now.timeInMillis
    }
}
