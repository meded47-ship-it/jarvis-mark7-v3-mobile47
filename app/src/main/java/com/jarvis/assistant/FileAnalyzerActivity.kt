package com.jarvis.assistant

import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class FileAnalyzerActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvOutput: TextView
    private lateinit var tts: TextToSpeech

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) processUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#04070C"))
            setPadding(36, 48, 36, 36)
        }
        root.addView(TextView(this).apply {
            text = "PROJE & DOSYA ANALİZ MERKEZİ"
            setTextColor(Color.parseColor("#4DE1FF"))
            textSize = 15.5f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
        })
        root.addView(TextView(this).apply {
            text = "Excel (.xlsx) puantaj veya AutoCAD (.dxf) metraj dosyası seçin."
            setTextColor(Color.parseColor("#8AA4B5"))
            textSize = 12f
            setPadding(0, 10, 0, 20)
        })

        val btnPick = Button(this).apply {
            text = "DOSYA SEÇ (.XLSX / .DXF / .CSV)"
            setBackgroundColor(Color.parseColor("#4DE1FF"))
            setTextColor(Color.parseColor("#04070C"))
            setOnClickListener { picker.launch(arrayOf("*/*")) }
        }
        root.addView(btnPick)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = 20
                bottomMargin = 14
            }
            setBackgroundColor(Color.parseColor("#081624"))
        }
        tvOutput = TextView(this).apply {
            text = "Henüz dosya seçilmedi efendim.\n\nNot: .dwg kapalı AutoCAD formatıdır; metraj çıkarmak için dosyayı AutoCAD'de .dxf olarak kaydedip seçebilirsiniz."
            setTextColor(Color.parseColor("#EAF7FF"))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setPadding(24, 24, 24, 24)
        }
        scroll.addView(tvOutput)
        root.addView(scroll)

        root.addView(Button(this).apply {
            text = "ANA EKRANA DÖN"
            setTextColor(Color.parseColor("#8AA4B5"))
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun getFileName(uri: Uri): String {
        var name = "dosya"
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) name = c.getString(idx)
        }
        return name
    }

    private fun processUri(uri: Uri) {
        val name = getFileName(uri)
        val lower = name.lowercase(Locale.US)
        try {
            val report = when {
                lower.endsWith(".xlsx") -> contentResolver.openInputStream(uri)?.use { XlsxTools.summarizeXlsx(it) } ?: "Dosya okunamadı."
                lower.endsWith(".dxf") -> contentResolver.openInputStream(uri)?.use { DxfParser.summarizeDxf(it) } ?: "Dosya okunamadı."
                lower.endsWith(".csv") || lower.endsWith(".txt") -> {
                    val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines().take(25).joinToString("\n") }.orEmpty()
                    "DOSYA: $name\n\n$text"
                }
                lower.endsWith(".dwg") -> "Bu bir kapalı .dwg dosyası efendim. Doğrudan mobilde metraj çıkarabilmem için projeyi ASCII .dxf formatında kaydedip seçin."
                else -> "Seçilen dosya: $name\nDesteklenen analiz türleri: .xlsx (puantaj), .dxf (metraj), .csv ve .txt."
            }
            tvOutput.text = "DOSYA: $name\n\n$report"
            tts.speak("$name dosyası analiz edildi efendim.", TextToSpeech.QUEUE_FLUSH, null, "file_ok")
        } catch (e: Exception) {
            tvOutput.text = "Dosya okunurken hata oluştu: ${e.localizedMessage}"
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts.language = Locale("tr", "TR")
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.stop()
        tts.shutdown()
    }
}
