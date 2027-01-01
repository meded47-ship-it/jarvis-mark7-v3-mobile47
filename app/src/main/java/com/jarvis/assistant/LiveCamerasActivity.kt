package com.jarvis.assistant

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class LiveCamerasActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var etSearch: EditText
    private lateinit var tvTitle: TextView

    private val prefs by lazy { getSharedPreferences("jarvis_live_cams_v1", Context.MODE_PRIVATE) }

    private val cityPresets = listOf(
        "İstanbul Boğazı" to "İstanbul Boğazı canlı kamera",
        "İzmir" to "İzmir canlı kamera",
        "Tokyo" to "Tokyo Shibuya live camera",
        "Londra" to "London live webcam",
        "New York" to "Times Square live camera",
        "Paris" to "Paris live webcam",
        "Roma" to "Rome live webcam",
        "Dubai" to "Dubai live camera"
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#050B12"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Üst başlık çubuğu
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20, 18, 20, 12)
            setBackgroundColor(Color.parseColor("#0A1522"))
        }
        val btnBack = Button(this).apply {
            text = "←"
            setTextColor(Color.parseColor("#4DE1FF"))
            setBackgroundColor(Color.TRANSPARENT)
            textSize = 18f
            setOnClickListener { finish() }
        }
        tvTitle = TextView(this).apply {
            text = "JARVIS // CANLI DÜNYA KAMERALARI"
            setTextColor(Color.parseColor("#4DE1FF"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(12, 0, 0, 0)
        }
        val btnMyCams = Button(this).apply {
            text = "KAMERALARIM"
            textSize = 10f
            setTextColor(Color.parseColor("#FFB547"))
            setBackgroundColor(Color.parseColor("#1AFFB547"))
            setOnClickListener { showMyCamerasDialog() }
        }
        topBar.addView(btnBack)
        topBar.addView(tvTitle)
        topBar.addView(btnMyCams)
        root.addView(topBar)

        // Kaynak seçici şeridi
        val sourceScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#08121E"))
            setPadding(16, 8, 16, 8)
        }
        val sourceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sources = listOf(
            "🌍 Windy Harita" to "https://www.windy.com/-Webcams/webcams",
            "🏙 Skyline" to "https://www.skylinewebcams.com/en/webcam.html",
            "🌎 EarthCam" to "https://www.earthcam.com/",
            "▶ YouTube Canlı" to "https://www.youtube.com/results?search_query=world+live+webcam&sp=EgJAAQ%253D%253D"
        )
        for ((label, url) in sources) {
            sourceRow.addView(makeChip(label, "#4DE1FF") {
                tvTitle.text = "JARVIS // $label"
                webView.loadUrl(url)
            })
        }
        sourceScroll.addView(sourceRow)
        root.addView(sourceScroll)

        // Şehir arama çubuğu
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 8, 16, 6)
        }
        etSearch = EditText(this).apply {
            hint = "Şehir / ülke yaz (ör. Tokyo, Antalya, Berlin)..."
            setHintTextColor(Color.parseColor("#6E88A0"))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0E1D2E"))
            setPadding(24, 18, 24, 18)
            textSize = 13f
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    searchCity(text.toString())
                    true
                } else false
            }
        }
        val btnSearch = Button(this).apply {
            text = "ARA"
            textSize = 11f
            setTextColor(Color.parseColor("#050B12"))
            setBackgroundColor(Color.parseColor("#4DE1FF"))
            setOnClickListener { searchCity(etSearch.text.toString()) }
        }
        searchRow.addView(etSearch)
        searchRow.addView(btnSearch)
        root.addView(searchRow)

        // Hızlı şehir kısayolları
        val cityScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(16, 4, 16, 10)
        }
        val cityRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((city, query) in cityPresets) {
            cityRow.addView(makeChip(city, "#C9F4FF") {
                etSearch.setText(city)
                openYouTubeLiveSearch(query)
            })
        }
        cityScroll.addView(cityRow)
        root.addView(cityScroll)

        // WebView
        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setBackgroundColor(Color.parseColor("#050B12"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
        }
        root.addView(webView)
        setContentView(root)

        val initialQuery = intent.getStringExtra("camera_query").orEmpty().trim()
        val openMode = intent.getStringExtra("camera_mode").orEmpty().trim()
        when {
            openMode == "my" -> {
                webView.loadUrl("https://www.windy.com/-Webcams/webcams")
                showMyCamerasDialog()
            }
            initialQuery.isNotEmpty() -> {
                etSearch.setText(initialQuery)
                openYouTubeLiveSearch("$initialQuery live camera")
            }
            else -> webView.loadUrl("https://www.windy.com/-Webcams/webcams")
        }
    }

    private fun makeChip(label: String, colorHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 11.5f
            setTextColor(Color.parseColor(colorHex))
            setBackgroundColor(Color.parseColor("#13263B"))
            setPadding(24, 12, 24, 12)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 12 }
            setOnClickListener { onClick() }
        }
    }

    private fun searchCity(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) {
            Toast.makeText(this, "Şehir veya yer adı yazın efendim", Toast.LENGTH_SHORT).show()
            return
        }
        openYouTubeLiveSearch("$q live camera")
    }

    private fun openYouTubeLiveSearch(query: String) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        // sp=EgJAAQ%3D%3D -> YouTube canlı yayın filtresi
        tvTitle.text = "JARVIS // $query"
        webView.loadUrl("https://www.youtube.com/results?search_query=$encoded&sp=EgJAAQ%253D%253D")
    }

    private fun showMyCamerasDialog() {
        val arr = loadSavedCameras()
        val names = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            names.add(o.optString("name", "Kamera ${i + 1}"))
        }
        names.add("+ Yeni Yetkili Kamera Ekle")

        AlertDialog.Builder(this)
            .setTitle("Yetkili Kameralarım (Ev / Ofis / Şantiye)")
            .setItems(names.toTypedArray()) { _, which ->
                if (which == arr.length()) {
                    showAddCameraDialog()
                } else {
                    val o = arr.optJSONObject(which) ?: return@setItems
                    val name = o.optString("name")
                    val url = o.optString("url")
                    tvTitle.text = "JARVIS // $name"
                    webView.loadUrl(url)
                }
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun showAddCameraDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etName = EditText(this).apply { hint = "Kamera adı (ör. Şantiye Giriş)" }
        val etUrl = EditText(this).apply { hint = "Yayın linki (https://... veya http://...)" }
        box.addView(etName)
        box.addView(etUrl)

        AlertDialog.Builder(this)
            .setTitle("Yetkili Kamera Ekle")
            .setView(box)
            .setPositiveButton("Kaydet") { _, _ ->
                val name = etName.text.toString().trim()
                val url = etUrl.text.toString().trim()
                if (name.isEmpty() || url.isEmpty()) {
                    Toast.makeText(this, "Ad ve bağlantı gerekli efendim", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val arr = loadSavedCameras()
                arr.put(JSONObject().put("name", name).put("url", url))
                prefs.edit().putString("saved_cams", arr.toString()).apply()
                tvTitle.text = "JARVIS // $name"
                webView.loadUrl(url)
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun loadSavedCameras(): JSONArray {
        return try {
            JSONArray(prefs.getString("saved_cams", "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
