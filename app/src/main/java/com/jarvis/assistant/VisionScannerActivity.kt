package com.jarvis.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.Locale

class VisionScannerActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var ivPreview: ImageView
    private lateinit var tvResult: TextView
    private lateinit var tts: TextToSpeech
    private val uiScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val prefs by lazy { getSharedPreferences("jarvis_mk7_prefs", MODE_PRIVATE) }

    private val captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            @Suppress("DEPRECATION")
            val bmp = res.data?.extras?.get("data") as? Bitmap
            if (bmp != null) {
                ivPreview.setImageBitmap(bmp)
                analyzeBitmap(bmp)
            } else {
                tvResult.text = "Görüntü alınamadı efendim."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#04070C"))
            setPadding(36, 48, 36, 36)
        }

        val title = TextView(this).apply {
            text = "OPTİK TARAYICI // KAMERA"
            setTextColor(Color.parseColor("#4DE1FF"))
            textSize = 16f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        }
        root.addView(title)

        ivPreview = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 680).apply {
                topMargin = 28
                bottomMargin = 24
            }
            setBackgroundColor(Color.parseColor("#081624"))
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        root.addView(ivPreview)

        tvResult = TextView(this).apply {
            text = "Ön veya arka kamerayı seçip etrafı tarayın efendim."
            setTextColor(Color.parseColor("#EAF7FF"))
            textSize = 14.5f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0A1A2A"))
            setPadding(28, 28, 28, 28)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 28
            }
        }
        root.addView(tvResult)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnRear = Button(this).apply {
            text = "ARKA KAMERA"
            setBackgroundColor(Color.parseColor("#4DE1FF"))
            setTextColor(Color.parseColor("#04070C"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 12 }
            setOnClickListener { openCamera(false) }
        }
        val btnFront = Button(this).apply {
            text = "ÖN KAMERA"
            setBackgroundColor(Color.parseColor("#FFB547"))
            setTextColor(Color.parseColor("#04070C"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 12 }
            setOnClickListener { openCamera(true) }
        }
        row.addView(btnRear)
        row.addView(btnFront)
        root.addView(row)

        val btnBack = Button(this).apply {
            text = "ANA EKRANA DÖN"
            setTextColor(Color.parseColor("#8AA4B5"))
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        }
        root.addView(btnBack)

        setContentView(root)

        val mode = intent.getStringExtra("camera_mode")
        if (mode == "rear") openCamera(false)
        else if (mode == "front") openCamera(true)
    }

    private fun openCamera(front: Boolean) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 301)
            Toast.makeText(this, "Kamera izni gerekli efendim", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            if (front) {
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            } else {
                putExtra("android.intent.extras.CAMERA_FACING", 0)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", false)
            }
        }
        try {
            captureLauncher.launch(intent)
        } catch (_: Exception) {
            tvResult.text = "Kamera açılamadı efendim."
        }
    }

    private fun analyzeBitmap(bmp: Bitmap) {
        val apiKey = prefs.getString("gemini_key", "").orEmpty().trim()
        if (apiKey.isEmpty()) {
            val msg = "Kare yakalandı efendim. Görseli yorumlamam için Sistem menüsünden Gemini API anahtarınızı ekleyin."
            tvResult.text = msg
            tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "vision_no_key")
            return
        }

        tvResult.text = "Görüntü analiz ediliyor efendim…"
        val stream = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        val bytes = stream.toByteArray()

        uiScope.launch {
            val reply = try {
                GeminiClient.askWithImage(
                    apiKey,
                    "Bu kamera karesini Iron Man'deki Jarvis gibi kısa ve net biçimde Türkçe analiz et. Gördüğün nesneleri, yazıları veya ortamı 2 cümlede anlat.",
                    bytes
                )
            } catch (_: Exception) {
                "Görüntü analizi sırasında bağlantı hatası oluştu efendim."
            }
            tvResult.text = reply
            tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "vision_ok")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts.language = Locale("tr", "TR")
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
        tts.stop()
        tts.shutdown()
    }
}
