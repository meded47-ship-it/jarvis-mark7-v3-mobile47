package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import java.net.URLEncoder

class ActionExecutor(private val context: Context) {

    fun setFlashlight(on: Boolean): String {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull() ?: return "Flaş bulunamadı efendim."
            cm.setTorchMode(cameraId, on)
            if (on) "El fenerini açtım efendim." else "El fenerini kapattım efendim."
        } catch (_: Exception) {
            "El fenerine erişilemedi efendim."
        }
    }

    fun setAlarm(hour: Int, minute: Int): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis Alarm")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            String.format("Alarmınızı %02d:%02d için ayarlıyorum efendim.", hour, minute)
        } catch (_: Exception) {
            "Alarm uygulaması açılamadı efendim."
        }
    }

    fun setTimer(seconds: Int): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Sayacı başlattım efendim."
        } catch (_: Exception) {
            "Sayaç kurulamadı efendim."
        }
    }

    fun openApp(packageName: String, label: String): String {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "$label açılıyor efendim."
            } else {
                "$label cihazınızda yüklü görünmüyor efendim."
            }
        } catch (_: Exception) {
            "$label açılamadı efendim."
        }
    }

    fun searchYouTube(query: String): String {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "$query YouTube'da açılıyor efendim."
        } catch (_: Exception) {
            "YouTube açılamadı efendim."
        }
    }

    fun adjustVolume(direction: Int): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return when (direction) {
            AudioManager.ADJUST_RAISE -> "Sesi yükselttim efendim."
            AudioManager.ADJUST_LOWER -> "Sesi kıstım efendim."
            AudioManager.ADJUST_MUTE -> "Sesi kapattım efendim."
            else -> "Ses ayarlandı efendim."
        }
    }

    fun openWifiPanel(): String {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
        return startSettings(action, "Wi-Fi panelini açtım efendim.")
    }

    fun openBluetoothSettings(): String = startSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth ayarlarını açtım efendim.")
    fun openSettings(): String = startSettings(Settings.ACTION_SETTINGS, "Telefon ayarlarını açtım efendim.")
    fun openNotificationAccessSettings(): String = startSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "Bildirim erişimi ayarları açılıyor.")
    fun openAccessibilitySettings(): String = startSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Erişilebilirlik ayarları açılıyor.")

    fun dialNumber(number: String): String {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            "$number aranmaya hazır efendim."
        } catch (_: Exception) { "Arama ekranı açılamadı efendim." }
    }

    private fun startSettings(action: String, msg: String): String {
        return try {
            context.startActivity(Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
            msg
        } catch (_: Exception) { "Ayar ekranı açılamadı efendim." }
    }

    fun openWhatsApp(message: String): String {
        return try {
            val encoded = URLEncoder.encode(message, "UTF-8")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?text=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "WhatsApp mesajı gönderime hazır efendim."
        } catch (_: Exception) {
            "WhatsApp açılamadı efendim."
        }
    }

    fun openSms(message: String): String {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "SMS ekranı mesajınızla birlikte açıldı efendim."
        } catch (_: Exception) {
            "SMS uygulaması açılamadı efendim."
        }
    }

    fun openNavigation(destination: String): String {
        return try {
            val encoded = URLEncoder.encode(destination, "UTF-8")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded")).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(web)
            }
            "$destination için navigasyon başlatılıyor efendim."
        } catch (_: Exception) {
            "Navigasyon açılamadı efendim."
        }
    }
}
