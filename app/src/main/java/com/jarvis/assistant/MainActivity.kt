package com.jarvis.assistant

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var arcReactor: ArcReactorView
    private lateinit var tvState: TextView
    private lateinit var tvCaption: TextView
    private lateinit var tvTelemetry: TextView
    private lateinit var etCommand: EditText

    private lateinit var tts: TextToSpeech
    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var executor: ActionExecutor
    private lateinit var router: CommandRouter

    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var autoListenLoop = false
    private val prefs by lazy { getSharedPreferences("jarvis_mk7_prefs", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val telemetryTicker = object : Runnable {
        override fun run() {
            val snap = DeviceTelemetry.read(this@MainActivity)
            tvTelemetry.text = DeviceTelemetry.formatBar(snap)
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        arcReactor = findViewById(R.id.arcReactor)
        tvState = findViewById(R.id.tvState)
        tvCaption = findViewById(R.id.tvCaption)
        tvTelemetry = findViewById(R.id.tvTelemetry)
        etCommand = findViewById(R.id.etCommand)

        executor = ActionExecutor(this)
        router = CommandRouter(this, executor)
        tts = TextToSpeech(this, this)

        requestBasicPermissions()

        findViewById<Button>(R.id.btnMic).setOnClickListener { startListening() }
        arcReactor.setOnClickListener { startListening() }
        findViewById<Button>(R.id.btnSend).setOnClickListener { submitInput() }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { showSystemDialog() }

        etCommand.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) { submitInput(); true } else false
        }

                findViewById<TextView>(R.id.chipCamera).setOnClickListener { handleCommand("Etrafı tara") }
        findViewById<TextView>(R.id.chipScan).setOnClickListener { handleCommand("Cihazları tara") }
        findViewById<TextView>(R.id.chipGlobe).setOnClickListener { handleCommand("Dünya küresini aç") }
        findViewById<TextView>(R.id.chipFiles).setOnClickListener { handleCommand("Dosya analiz") }
        findViewById<TextView>(R.id.chipBrief).setOnClickListener { handleCommand("Sabah brifingi") }
        findViewById<TextView>(R.id.chipNotif).setOnClickListener { handleCommand("Bildirimleri oku") }
        findViewById<TextView>(R.id.chipNight).setOnClickListener { handleCommand("Gece protokolü") }
        findViewById<TextView>(R.id.chipCoffee).setOnClickListener { handleCommand("Türk kahvesi yap") }
        findViewById<TextView>(R.id.chipFlash).setOnClickListener { handleCommand("Feneri aç") }
        findViewById<TextView>(R.id.chipShot).setOnClickListener { handleCommand("Ekran görüntüsü al") }
        findViewById<TextView>(R.id.chipLofi).setOnClickListener { handleCommand("Lo-fi çalışma müziği aç") }

        handler.post(telemetryTicker)
        handleWakeIntent(intent)
    }

    private fun requestBasicPermissions() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), 202)
    }

    private fun submitInput() {
        val text = etCommand.text.toString().trim()
        if (text.isEmpty()) return
        etCommand.text.clear()
        handleCommand(text)
    }

    private fun handleCommand(text: String) {
        setMode(ArcReactorView.Mode.THINKING, "ANALİZ EDİLİYOR")
        when (val result = router.route(text)) {
            is RouteResult.Spoken -> respond(result.message, result.alert)
            is RouteResult.OpenScreen -> {
                if (result.screen == "news") {
                    respond(result.spoken)
                    loadNewsOverlay()
                } else {
                    respond(result.spoken)
                    try {
                        val target = when (result.screen) {
                            "camera" -> Intent(this, VisionScannerActivity::class.java).putExtra("camera_mode", result.arg)
                            "scanner" -> Intent(this, DeviceScannerActivity::class.java)
                            "globe" -> Intent(this, WorldGlobeActivity::class.java).putExtra("target_place", result.arg)
                            "files" -> Intent(this, FileAnalyzerActivity::class.java)
                            else -> null
                        }
                        if (target != null) startActivity(target)
                    } catch (e: Exception) {
                        respond("Bu modül açılırken hata oluştu efendim: ${e.javaClass.simpleName}", true)
                    }
                }
            }
            is RouteResult.TriggerWebhook -> {
                val url = prefs.getString("webhook_url", "").orEmpty().trim()
                if (url.isEmpty()) {
                    respond("Akıllı ev webhook adresi tanımlı değil efendim. Sistem menüsünden Home Assistant veya MacroDroid adresinizi ekleyebilirsiniz.", true)
                } else {
                    respond(result.spokenBefore)
                    uiScope.launch {
                        val ok = WebhookClient.trigger(url, result.event, text)
                        if (!ok) respond("Webhook isteği başarısız oldu efendim.", true)
                    }
                }
            }
            RouteResult.Unhandled -> {
                val apiKey = prefs.getString("gemini_key", "").orEmpty().trim()
                if (apiKey.isEmpty()) {
                    respond("Bu komutu doğrudan tanıyamadım efendim. Serbest sohbet için Sistem menüsünden Gemini API anahtarınızı ekleyin.")
                    return
                }
                val ctx = DeviceTelemetry.formatBar(DeviceTelemetry.read(this))
                uiScope.launch {
                    val reply = try {
                        GeminiClient.ask(apiKey, text, ctx)
                    } catch (_: Exception) {
                        "Bağlantı hatası oluştu efendim."
                    }
                    respond(reply)
                }
            }
        }
    }

    private fun respond(text: String, alert: Boolean = false) {
        tvCaption.text = text
        setMode(if (alert) ArcReactorView.Mode.ALERT else ArcReactorView.Mode.SPEAKING, if (alert) "UYARI" else "KONUŞUYORUM")
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_mk7")
    }

    private fun setMode(mode: ArcReactorView.Mode, label: String) {
        arcReactor.mode = mode
        tvState.text = label
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestBasicPermissions()
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = setMode(ArcReactorView.Mode.LISTENING, "DİNLİYORUM")
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) = setMode(ArcReactorView.Mode.IDLE, "HAZIR")
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) handleCommand(text) else setMode(ArcReactorView.Mode.IDLE, "HAZIR")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
        }
        speechRecognizer?.startListening(intent)
    }

    private fun showSystemDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etGemini = EditText(this).apply {
            hint = "Gemini API Anahtarı (AIza...)"
            setText(prefs.getString("gemini_key", ""))
        }
        val etWebhook = EditText(this).apply {
            hint = "Akıllı Ev Webhook URL (MacroDroid / HA)"
            setText(prefs.getString("webhook_url", ""))
        }
        val btnNotif = Button(this).apply {
            text = "Bildirim Erişimini Aç"
            setOnClickListener { executor.openNotificationAccessSettings() }
        }
        val btnAcc = Button(this).apply {
            text = "Erişilebilirlik Servisini Aç"
            setOnClickListener { executor.openAccessibilitySettings() }
        }
        layout.addView(etGemini)
        layout.addView(etWebhook)
        val btnWakeToggle = Button(this).apply {
            text = if (JarvisWakeService.isRunning) "Çift Şıklatma Dinlemeyi DURDUR" else "Çift Şıklatma Dinlemeyi BAŞLAT"
            setOnClickListener { toggleWakeService() }
        }
        val btnOverlay = Button(this).apply {
            text = "Arka Planda Uyandırma İznini Aç"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    startActivity(i)
                } else {
                    Toast.makeText(this@MainActivity, "İzin zaten açık efendim", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val btnAutoLoop = Button(this).apply {
            text = if (autoListenLoop) "Eller Serbest Konuşma: AÇIK" else "Eller Serbest Konuşma: KAPALI"
            setOnClickListener {
                autoListenLoop = !autoListenLoop
                text = if (autoListenLoop) "Eller Serbest Konuşma: AÇIK" else "Eller Serbest Konuşma: KAPALI"
                Toast.makeText(this@MainActivity, if (autoListenLoop) "Sürekli dinleme açıldı" else "Sürekli dinleme kapatıldı", Toast.LENGTH_SHORT).show()
            }
        }
        layout.addView(btnAutoLoop)
        layout.addView(btnWakeToggle)
        layout.addView(btnOverlay)
        layout.addView(btnNotif)
        layout.addView(btnAcc)

        AlertDialog.Builder(this)
            .setTitle("JARVIS Mark 7 — Sistem Ayarları")
            .setView(layout)
            .setPositiveButton("Kaydet") { _, _ ->
                prefs.edit()
                    .putString("gemini_key", etGemini.text.toString().trim())
                    .putString("webhook_url", etWebhook.text.toString().trim())
                    .apply()
                Toast.makeText(this, "Sistem ayarları kaydedildi efendim", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("tr", "TR")
            tts.setSpeechRate(1.02f)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) = runOnUiThread {
                    setMode(ArcReactorView.Mode.IDLE, "HAZIR")
                    if (autoListenLoop) handler.postDelayed({ startListening() }, 450)
                }
                override fun onError(utteranceId: String?) = runOnUiThread { setMode(ArcReactorView.Mode.IDLE, "HAZIR") }
            })
        }
    }


    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent) {
        if (intent.getBooleanExtra(JarvisWakeService.EXTRA_AUTO_LISTEN, false)) {
            intent.removeExtra(JarvisWakeService.EXTRA_AUTO_LISTEN)
            tvCaption.text = "Emredin efendim, sizi dinliyorum."
            handler.postDelayed({ startListening() }, 350)
        }
    }

    private fun toggleWakeService() {
        val serviceIntent = Intent(this, JarvisWakeService::class.java)
        if (JarvisWakeService.isRunning) {
            stopService(serviceIntent)
            Toast.makeText(this, "Arka plan dinleme durduruldu", Toast.LENGTH_SHORT).show()
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestBasicPermissions()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 203)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            Toast.makeText(this, "Çift şıklatma dinleme aktif efendim", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(telemetryTicker)
        uiScope.cancel()
        speechRecognizer?.destroy()
        tts.stop()
        tts.shutdown()
    }
private fun loadNewsOverlay() {
        uiScope.launch {
            val headlines = try {
                NewsClient.fetchHeadlines(5)
            } catch (_: Exception) {
                emptyList()
            }
            val body = if (headlines.isEmpty()) {
                "Şu an haber başlıklarına ulaşılamadı efendim."
            } else {
                headlines.mapIndexed { idx, h -> "${idx + 1}. $h" }.joinToString("\n\n")
            }
            tvCaption.text = if (headlines.isNotEmpty()) headlines.first() else body
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Günün Haber Başlıkları")
                .setMessage(body)
                .setPositiveButton("Kapat", null)
                .show()
        }
    }}
