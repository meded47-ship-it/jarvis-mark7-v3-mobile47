package com.jarvis.assistant

import android.content.Context
import android.media.AudioManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class RouteResult {
    data class Spoken(val message: String, val alert: Boolean = false) : RouteResult()
    data class TriggerWebhook(val event: String, val spokenBefore: String) : RouteResult()
    data class OpenScreen(val screen: String, val arg: String = "", val spoken: String) : RouteResult()
    object Unhandled : RouteResult()
}

class CommandRouter(private val context: Context, private val executor: ActionExecutor) {

    fun route(raw: String): RouteResult {
        val q = raw.lowercase(Locale("tr", "TR")).trim()

        // --- v3.1 #8 Otomatik Sabah Ozeti Bildirimi (WorkManager) ---
        if (q.contains("sabah özeti") || q.contains("sabah ozeti") || q.contains("sabah bildirimi") ||
            (q.contains("her sabah") && (q.contains("rapor") || q.contains("özet") || q.contains("bildirim")))) {
            if (q.contains("kapat") || q.contains("iptal") || q.contains("durdur")) {
                return RouteResult.Spoken(MorningBriefingScheduler.cancel(context))
            }
            if (q.contains("test")) {
                return RouteResult.Spoken(MorningBriefingScheduler.runTestNow(context))
            }
            val tm = Regex("""(\d{1,2})[:.](\d{2})""").find(q)
            val hour = tm?.groupValues?.get(1)?.toIntOrNull() ?: 8
            val min = tm?.groupValues?.get(2)?.toIntOrNull() ?: 0
            return RouteResult.Spoken(MorningBriefingScheduler.schedule(context, hour, min))
        }

        // --- v3 #8 Sabah / Gunluk Plan ---
        if (q.contains("sabah plan") || q.contains("günlük plan") || q.contains("günlük rapor") || q.contains("bugün ne yapmam")) {
            val t = DeviceTelemetry.read(context)
            val tasks = MemoryStore.listPendingTasks(context)
            val cash = FinanceManager.summary(context, onlyToday = true)
            val taskTxt = if (tasks.isEmpty()) "Bekleyen görev yok." else "Öncelikli ${tasks.size} görevin var: ${tasks.take(3).joinToString(", ")}."
            return RouteResult.Spoken("Günlük özetin hazır. Pil yüzde ${t.batteryPct}. $taskTxt $cash")
        }

        // --- v3 #3 Kisisel Hafiza & Gorevler ---
        if (q.startsWith("hafızaya kaydet") || q.startsWith("bunu hatırla")) {
            val content = raw.replace(Regex("^(hafızaya kaydet|bunu hatırla)[:\\s]*", RegexOption.IGNORE_CASE), "").trim()
            if (content.isNotEmpty()) {
                MemoryStore.remember(context, content)
                return RouteResult.Spoken("Kalıcı hafızaya kaydettim: $content.")
            }
        }
        if (q.contains("hafızamda ne var") || q.contains("neleri hatırlıyorsun")) {
            val mems = MemoryStore.listMemories(context, 4)
            return RouteResult.Spoken(if (mems.isEmpty()) "Henüz kalıcı hafızada kayıt yok." else "Hafızamdaki son kayıtlar: ${mems.joinToString(". ")}.")
        }
        if (q.startsWith("görev ekle") || q.startsWith("iş ekle")) {
            val content = raw.replace(Regex("^(görev ekle|iş ekle)[:\\s]*", RegexOption.IGNORE_CASE), "").trim()
            if (content.isNotEmpty()) {
                MemoryStore.addTask(context, content)
                return RouteResult.Spoken("Görev listesine ekledim: $content.")
            }
        }
        if (q.contains("görevlerim") || q.contains("bekleyen iş")) {
            val tasks = MemoryStore.listPendingTasks(context)
            return RouteResult.Spoken(if (tasks.isEmpty()) "Bekleyen görevin bulunmuyor." else "${tasks.size} bekleyen görevin var: ${tasks.take(4).joinToString(", ")}.")
        }
        if (q.contains("görevi tamamla") || q.contains("ilk görevi bitir")) {
            val done = MemoryStore.completeLastTask(context)
            return RouteResult.Spoken(if (done != null) "Tamamlandı olarak işaretledim: $done." else "Kapatılacak bekleyen görev yok.")
        }
        if (q.startsWith("eski konuşma") || q.startsWith("hafızada ara")) {
            val term = raw.replace(Regex("^(eski konuşma|hafızada ara)[:\\s]*", RegexOption.IGNORE_CASE), "").trim()
            val hits = MemoryStore.search(context, term)
            return RouteResult.Spoken(if (hits.isEmpty()) "$term hakkında kayıt bulamadım." else hits.take(2).joinToString(" | "))
        }

        // --- v3 #5 Is ve Para Yonetimi (Kasa, Kar Marji, KDV) ---
        if (q.contains("kâr") || q.contains("kar marj") || (q.contains("yüzde") && q.contains("satış"))) {
            val nums = Regex("\\d+(?:[.,]\\d+)?").findAll(q).map { it.value.replace(",", ".").toDouble() }.toList()
            if (nums.size >= 2) {
                return RouteResult.Spoken(FinanceManager.calcProfit(nums[0], nums[1]))
            }
        }
        if (q.contains("kdv")) {
            val nums = Regex("\\d+(?:[.,]\\d+)?").findAll(q).map { it.value.replace(",", ".").toDouble() }.toList()
            if (nums.isNotEmpty()) {
                val pct = if (nums.size >= 2 && nums[1] <= 50) nums[1] else 20.0
                return RouteResult.Spoken(FinanceManager.calcVat(nums[0], pct))
            }
        }
        if (q.startsWith("gider ekle") || q.startsWith("harcadım") || q.contains("gider yaz")) {
            val m = Regex("\\d+(?:[.,]\\d+)?").find(raw)
            if (m != null) {
                val amt = m.value.replace(",", ".").toDouble()
                val note = raw.replace(m.value, "").replace(Regex("(gider ekle|gider yaz|harcadım|tl|lira)", RegexOption.IGNORE_CASE), "").trim()
                return RouteResult.Spoken(FinanceManager.addEntry(context, "expense", amt, note))
            }
        }
        if (q.startsWith("gelir ekle") || q.contains("gelir yaz")) {
            val m = Regex("\\d+(?:[.,]\\d+)?").find(raw)
            if (m != null) {
                val amt = m.value.replace(",", ".").toDouble()
                val note = raw.replace(m.value, "").replace(Regex("(gelir ekle|gelir yaz|tl|lira)", RegexOption.IGNORE_CASE), "").trim()
                return RouteResult.Spoken(FinanceManager.addEntry(context, "income", amt, note))
            }
        }
        if (q.contains("bugün ne kadar harcadım") || q.contains("bugünkü kasa")) {
            return RouteResult.Spoken(FinanceManager.summary(context, onlyToday = true))
        }
        if (q.contains("kasa durumu") || q.contains("toplam gider") || q.contains("toplam gelir")) {
            return RouteResult.Spoken(FinanceManager.summary(context, onlyToday = false))
        }

        // --- v3 #9 Kisisel Guvenlik Merkezi ---
        if (q.contains("güvenlik durumu") || q.contains("cihaz güvenli mi")) {
            return RouteResult.Spoken(SecurityCenter.auditDevice(context))
        }
        if (q.contains("link kontrol") || q.contains("bağlantı kontrol")) {
            val urlMatch = Regex("(https?://\\S+|\\S+\\.[a-z]{2,}\\S*)").find(raw)
            return RouteResult.Spoken(if (urlMatch != null) SecurityCenter.checkUrl(urlMatch.value) else "Kontrol edilecek bağlantıyı cümlenin içine ekleyin.")
        }
        if (q.contains("yedek al") || q.contains("verileri yedekle")) {
            return RouteResult.Spoken(SecurityCenter.backupToLocalFile(context))
        }

        // --- v3 #2 Telefon Kontrol (Arama, SMS, WhatsApp, Navigasyon) ---
        if (q.contains("whatsapp")) {
            val msg = raw.replace(Regex(".*whatsapp( mesajı| mesaj| gönder| yaz)?[:\\s]*", RegexOption.IGNORE_CASE), "").trim()
            return RouteResult.Spoken(executor.openWhatsApp(msg.ifEmpty { "Merhaba" }))
        }
        if (q.startsWith("sms") || q.contains("mesaj gönder")) {
            val msg = raw.replace(Regex("^(sms gönder|sms|mesaj gönder)[:\\s]*", RegexOption.IGNORE_CASE), "").trim()
            return RouteResult.Spoken(executor.openSms(msg))
        }
        if (q.contains("navigasyon") || q.contains("yol tarifi")) {
            val dest = raw.replace(Regex("(navigasyon aç|navigasyon başlat|navigasyon|yol tarifi|aç|başlat)", RegexOption.IGNORE_CASE), "").trim()
            return RouteResult.Spoken(executor.openNavigation(dest.ifEmpty { "İzmir" }))
        }
        if (Regex("\\bara\\b").containsMatchIn(q) && !q.contains("google") && !q.contains("dosya") && !q.contains("youtube")) {
            return RouteResult.Spoken(executor.dialNumber(raw))
        }


        // Canli Haberler (Tek ekran HUD karti)
        if (q.contains("haber") || q.contains("gündem") || q.contains("aydınlat")) {
            return RouteResult.OpenScreen("news", "", "Günün önemli haberleri parmaklarınızın ucunda efendim.")
        }

        // --- v3.2 Canli Dunya Kameralari (Halka Acik + Yetkili) ---
        if (q.contains("şantiye kamera") || q.contains("ev kamera") || q.contains("ofis kamera") || q.contains("kameralarım")) {
            return RouteResult.OpenScreen("live_cams", "my:", "Yetkili kameralarınızı açıyorum efendim.")
        }
        if (q.contains("dünya kamera") || q.contains("canlı kamera") || q.contains("halka açık kamera") || q.contains("web kamera") || q.contains("webcam")) {
            val cleaned = q
                .replace("dünya kameralarını", "")
                .replace("dünya kamerası", "")
                .replace("canlı kameraları", "")
                .replace("canlı kamera", "")
                .replace("halka açık kamera", "")
                .replace("web kamera", "")
                .replace("webcam", "")
                .replace("aç", "")
                .replace("göster", "")
                .replace("izle", "")
                .trim()
            return RouteResult.OpenScreen(
                "live_cams",
                cleaned,
                if (cleaned.isNotEmpty()) "$cleaned canlı kameralarını açıyorum efendim." else "Dünya canlı kameralarını açıyorum efendim."
            )
        }
        if (q.contains("kamerasını aç") || q.contains("kamerayı aç")) {
            val city = q.replace("kamerasını aç", "").replace("kamerayı aç", "").trim()
            if (city.isNotEmpty() && !city.contains("ön") && !city.contains("arka") && !city.contains("telefon")) {
                return RouteResult.OpenScreen("live_cams", city, "$city canlı kameralarını açıyorum efendim.")
            }
        }

        // #2 Kamera ile etrafi tarama
        if (q.contains("ön kamera")) return RouteResult.OpenScreen("camera", "front", "Ön kamera tarayıcısını açıyorum efendim.")
        if (q.contains("arka kamera") || q.contains("etrafı tara") || q.contains("kamera tara") || q.contains("bu ne") || q.contains("kamerayı aç")) {
            return RouteResult.OpenScreen("camera", "rear", "Optik tarayıcıyı açıyorum efendim.")
        }

        // #3 Etraftaki cihazlari tarama
        if (q.contains("cihaz") && q.contains("tara") || q.contains("bluetooth tara") || q.contains("etraftaki cihaz")) {
            return RouteResult.OpenScreen("scanner", "", "Çevredeki Bluetooth ve Wi-Fi cihazları taranıyor efendim.")
        }

        // #8 Dunyada X'e git -> 3D Kure | Haritalari ac -> Google Haritalar
        if (q.contains("dünya")) {
            val place = q
                .replace("dünyada", "")
                .replace("dünya küresi", "")
                .replace("dünya", "")
                .replace("küresini aç", "")
                .replace("küreyi aç", "")
                .replace("git", "")
                .replace("göster", "")
                .replace("aç", "")
                .replace(Regex("'[a-zçğıöşü]+"), "")
                .trim()
            return RouteResult.OpenScreen("globe", place, if (place.isNotEmpty()) "Holografik dünyada $place hedefine odaklanıyorum efendim." else "Holografik dünya küresini açıyorum efendim.")
        }
        if (q.contains("harita")) {
            return RouteResult.Spoken(executor.openApp("com.google.android.apps.maps", "Haritalar"))
        }

        // #6 Excel / Puantaj / DXF / DWG / Metraj
        if (q.contains("excel") || q.contains("puantaj") || q.contains("dxf") || q.contains("dwg") || q.contains("metraj") || q.contains("dosya analiz")) {
            return RouteResult.OpenScreen("files", "", "Proje ve dosya analiz merkezini açıyorum efendim.")
        }

        // Kimlik & Yetenekler
        if (q.contains("ne yapabil") || q.contains("neler yap") || q.contains("komutlar") ||
            q.contains("yardım") || q.contains("özelliklerin") || q.contains("neler var")) {
            return RouteResult.Spoken(
                "Efendim; kamera ile etrafı tarama, Bluetooth ve Wi-Fi cihaz tarama, 3D dünya küresinde gezinme, " +
                "Excel puantaj ve DXF metraj analizi, el feneri, alarm, ses, bildirim okuma, ekran görüntüsü ve kilitleme yapabiliyorum."
            )
        }
        if (q.contains("sen kimsin") || q.contains("adın ne") || q.contains("kimsin")) {
            return RouteResult.Spoken("Ben Jarvis Mark 7 efendim. Cihazınızı ve dosyalarınızı yönetmek için buradayım.")
        }
        if (q.contains("nasılsın") || q.contains("ne haber") || q.contains("naber")) {
            val t = DeviceTelemetry.read(context)
            return RouteResult.Spoken("Gayet iyiyim efendim. Pil yüzde ${t.batteryPct} seviyesinde. Siz nasılsınız?")
        }
        if (q.contains("teşekkür") || q.contains("sağ ol") || q.contains("eyvallah") || q.contains("harikasın")) {
            return RouteResult.Spoken("Rica ederim efendim, her zaman hizmetinizdeyim.")
        }

        // Saat & Tarih
        if (q.contains("saat kaç") || q == "saat") {
            return RouteResult.Spoken("Saat şu an ${SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())} efendim.")
        }
        if (q.contains("hangi gün") || q.contains("tarih") || q.contains("bugün ne")) {
            return RouteResult.Spoken("Bugün ${SimpleDateFormat("d MMMM yyyy, EEEE", Locale("tr", "TR")).format(Date())} efendim.")
        }

        // Basit 4 islem
        val calc = Regex("""(-?\d+(?:[.,]\d+)?)\s*(artı|eksi|çarpı|bölü|[+\-*/x])\s*(-?\d+(?:[.,]\d+)?)""").find(q)
        if (calc != null) {
            val a = calc.groupValues[1].replace(",", ".").toDoubleOrNull()
            val op = calc.groupValues[2]
            val b = calc.groupValues[3].replace(",", ".").toDoubleOrNull()
            if (a != null && b != null) {
                val res = when (op) {
                    "+", "artı" -> a + b
                    "-", "eksi" -> a - b
                    "*", "x", "çarpı" -> a * b
                    "/", "bölü" -> if (b != 0.0) a / b else null
                    else -> null
                }
                if (res != null) {
                    val formatted = if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale("tr", "TR"), "%.2f", res)
                    return RouteResult.Spoken("Sonuç $formatted efendim.")
                }
            }
        }

        // Stark Protokolleri
        if (q.contains("sabah brifingi") || q.contains("sistem durumu") || q.contains("durum raporu")) {
            val t = DeviceTelemetry.read(context)
            val timeStr = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())
            val notifs = JarvisNotificationService.getRecentList().size
            return RouteResult.Spoken("Saat $timeStr efendim. ${DeviceTelemetry.formatSpoken(t)} Bekleyen $notifs bildirim görünüyor.", alert = t.batteryPct < 20)
        }
        if (q.contains("gece protokolü") || q.contains("uyku protokolü")) {
            executor.setFlashlight(false)
            executor.adjustVolume(AudioManager.ADJUST_MUTE)
            return RouteResult.Spoken("Gece protokolü aktif efendim. Fener kapatıldı, ses kısıldı.")
        }
        if (q.contains("ev partisi")) return RouteResult.TriggerWebhook("house_party", "Ev partisi protokolü tetikleniyor efendim.")
        if (q.contains("kahve")) return RouteResult.TriggerWebhook("coffee_make", "Türk kahvesi makinesine sinyal gönderiliyor efendim.")
        if (q.contains("salon") && q.contains("ışık")) {
            return RouteResult.TriggerWebhook(if (q.contains("kapat")) "living_light_off" else "living_light_on", "Salon ışığı komutu iletiliyor efendim.")
        }

        // Bildirim okuyucu
        if (q.contains("bildirimleri oku") || q.contains("bildirim var mı") || q.contains("mesaj var mı") || q == "bildirimler") {
            val list = JarvisNotificationService.getRecentList()
            return if (list.isEmpty()) RouteResult.Spoken("Kayıtlı yeni bildirim yok efendim.")
            else RouteResult.Spoken("Son bildirimleriniz: " + list.take(3).joinToString(". "))
        }
        if (q.contains("bildirimleri temizle")) {
            JarvisNotificationService.clear()
            return RouteResult.Spoken("Bildirim belleğini temizledim efendim.")
        }

        // Erisilebilirlik
        if (q.contains("ekran görüntüsü")) return RouteResult.Spoken(if (JarvisAccessibilityService.takeScreenshot()) "Ekran görüntüsü alındı efendim." else "Erişilebilirlik Servisini açın efendim.")
        if (q.contains("ekranı kilitle") || q.contains("telefonu kilitle")) return RouteResult.Spoken(if (JarvisAccessibilityService.lockScreen()) "Ekran kilitleniyor efendim." else "Erişilebilirlik Servisini açın efendim.")
        if (q.contains("ana ekran")) return RouteResult.Spoken(if (JarvisAccessibilityService.goHome()) "Ana ekrana dönülüyor." else "Erişilebilirlik izni gerekli.")
        if (q.contains("geri dön")) return RouteResult.Spoken(if (JarvisAccessibilityService.goBack()) "Geri dönüldü." else "Erişilebilirlik izni gerekli.")

        // Telemetri
        if (q.contains("pil") || q.contains("şarj") || q.contains("ram") || q.contains("hafıza")) {
            val t = DeviceTelemetry.read(context)
            return RouteResult.Spoken(DeviceTelemetry.formatSpoken(t), alert = t.batteryPct < 20)
        }

        // Fener / Alarm / Sayac / Ses
        if (q.contains("fener") || q.contains("flaş")) return RouteResult.Spoken(executor.setFlashlight(!(q.contains("kapat") || q.contains("söndür"))))
        if (q.contains("alarm")) {
            val m = Regex("""(\d{1,2})[:.](\d{2})""").find(q)
            return RouteResult.Spoken(executor.setAlarm(m?.groupValues?.get(1)?.toInt()?.coerceIn(0, 23) ?: 8, m?.groupValues?.get(2)?.toInt()?.coerceIn(0, 59) ?: 0))
        }
        if (q.contains("sayaç") || q.contains("zamanlayıcı")) {
            val num = Regex("""(\d+)""").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 5
            return RouteResult.Spoken(executor.setTimer(if (q.contains("saniye")) num else num * 60))
        }
        if (q.contains("ses") && (q.contains("aç") || q.contains("yükselt"))) return RouteResult.Spoken(executor.adjustVolume(AudioManager.ADJUST_RAISE))
        if (q.contains("ses") && (q.contains("kıs") || q.contains("azalt"))) return RouteResult.Spoken(executor.adjustVolume(AudioManager.ADJUST_LOWER))
        if (q.contains("sessiz")) return RouteResult.Spoken(executor.adjustVolume(AudioManager.ADJUST_MUTE))

        // Uygulamalar & Ayarlar
        if (q.contains("wi-fi") || q.contains("wifi")) return RouteResult.Spoken(executor.openWifiPanel())
        if (q.contains("bluetooth")) return RouteResult.Spoken(executor.openBluetoothSettings())
        if (q.contains("ayarlar")) return RouteResult.Spoken(executor.openSettings())
        if (q.contains("lofi") || q.contains("lo-fi") || q.contains("çalışma müziği")) return RouteResult.Spoken(executor.searchYouTube("lofi hip hop beats to study relax"))
        if (q.contains("fragman")) return RouteResult.Spoken(executor.searchYouTube(q.replace("aç", "").replace("youtube", "").trim()))
        if (q.contains("youtube")) return RouteResult.Spoken(executor.openApp("com.google.android.youtube", "YouTube"))
        if (q.contains("whatsapp")) return RouteResult.Spoken(executor.openApp("com.whatsapp", "WhatsApp"))
        if (q.contains("spotify")) return RouteResult.Spoken(executor.openApp("com.spotify.music", "Spotify"))
        if (q.contains("instagram")) return RouteResult.Spoken(executor.openApp("com.instagram.android", "Instagram"))
        if (q.contains("chrome") || q.contains("tarayıcı")) return RouteResult.Spoken(executor.openApp("com.android.chrome", "Chrome"))

        if (q.contains("ara")) {
            val digits = Regex("""\d{3,}""").find(q)?.value
            if (digits != null) return RouteResult.Spoken(executor.dialNumber(digits))
        }

        if (q == "selam" || q == "merhaba" || q.contains("günaydın") || q.contains("iyi günler") || q.contains("iyi akşamlar")) {
            return RouteResult.Spoken("İyi günler efendim. Mark 7 tüm modülleriyle hazır.")
        }

        return RouteResult.Unhandled
    }
}
