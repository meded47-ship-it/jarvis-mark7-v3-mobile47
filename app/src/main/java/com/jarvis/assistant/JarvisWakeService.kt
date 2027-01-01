package com.jarvis.assistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

class JarvisWakeService : Service() {

    companion object {
        const val CHANNEL_ID = "jarvis_wake_channel"
        const val NOTIF_ID = 707
        const val EXTRA_AUTO_LISTEN = "extra_auto_listen"

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private var worker: Thread? = null
    @Volatile
    private var running = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (!running) {
            running = true
            isRunning = true
            worker = Thread { listenForDoubleSnap() }.also { it.start() }
        }
        return START_STICKY
    }

    private fun listenForDoubleSnap() {
        val sampleRate = 16000
        val bufferSize = maxOf(
            1024,
            AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        )
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (_: Exception) {
            stopSelf()
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            stopSelf()
            return
        }

        val frame = ShortArray(512)
        var lastSnapMs = 0L
        var lastWakeMs = 0L

        try {
            recorder.startRecording()
            while (running) {
                val read = recorder.read(frame, 0, frame.size)
                if (read <= 0) continue

                var peak = 0
                var sum = 0L
                for (i in 0 until read) {
                    val v = abs(frame[i].toInt())
                    if (v > peak) peak = v
                    sum += v
                }
                val avg = sum.toDouble() / read
                val crest = peak / (avg + 1.0)
                val now = System.currentTimeMillis()

                // Keskin parmak siklatma darbesi (yuksek tepe + yuksek tepe/ortalama orani)
                val isSnap = peak > 18000 && crest > 4.2 && (now - lastWakeMs > 3000L)
                if (isSnap) {
                    val gap = now - lastSnapMs
                    if (gap in 180L..950L) {
                        // Cift siklatma algilandi!
                        lastSnapMs = 0L
                        lastWakeMs = now
                        wakeJarvis()
                    } else if (gap > 950L) {
                        lastSnapMs = now
                    }
                }
            }
        } catch (_: Exception) {
            // sessizce kapat
        } finally {
            try { recorder.stop() } catch (_: Exception) {}
            recorder.release()
        }
    }

    private fun wakeJarvis() {
        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(EXTRA_AUTO_LISTEN, true)
        }
        try {
            startActivity(launch)
        } catch (_: Exception) {}
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_AUTO_LISTEN, true)
        }
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS Mark 7 Dinliyor")
            .setContentText("Uyandırmak için çift parmak şıklatın veya dokunun")
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Arka Plan Dinleme",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(ch)
        }
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        worker?.interrupt()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
