package com.jarvis.assistant

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class WorldGlobeActivity : AppCompatActivity() {

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val query = intent.getStringExtra("target_place").orEmpty().trim()
        val safeTarget = JSONObject.quote(query)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#04070C"))
            setPadding(16, 28, 16, 16)
        }
        root.addView(TextView(this).apply {
            text = if (query.isNotEmpty()) "KÜRESEL KONUM // ${query.uppercase()}" else "HOLOGRAFİK 3D DÜNYA"
            setTextColor(Color.parseColor("#4DE1FF"))
            textSize = 14f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
            setPadding(12, 0, 12, 12)
        })

        val webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.parseColor("#04070C"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webViewClient = WebViewClient()
        }
        root.addView(webView)

        root.addView(Button(this).apply {
            text = "KÜREYİ KAPAT"
            setTextColor(Color.parseColor("#8AA4B5"))
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        })
        setContentView(root)

        val html = """
<!DOCTYPE html>
<html lang="tr">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0,user-scalable=no" />
<style>
  html,body{margin:0;padding:0;background:#04070c;color:#eaf7ff;font-family:monospace;height:100%;overflow:hidden;}
  #wrap{position:relative;width:100%;height:100%;display:flex;flex-direction:column;align-items:center;justify-content:center;}
  canvas{touch-action:none;max-width:100%;max-height:78vh;}
  #info{position:absolute;top:10px;left:12px;right:12px;text-align:center;font-size:12px;color:#7dffb2;}
  #controls{position:absolute;bottom:14px;display:flex;gap:10px;}
  button{background:rgba(77,225,255,0.14);border:1px solid #4de1ff;color:#4de1ff;padding:8px 14px;border-radius:999px;font-size:12px;}
</style>
</head>
<body>
<div id="wrap">
  <div id="info">Parmağınızla döndürün · Yakınlaştırmak için düğmeleri kullanın</div>
  <canvas id="c" width="760" height="760"></canvas>
  <div id="controls">
    <button onclick="zoom(1.2)">+ Yakınlaş</button>
    <button onclick="zoom(0.84)">- Uzaklaş</button>
    <button onclick="resetView()">Sıfırla</button>
  </div>
</div>
<script>
const TARGET_QUERY = $safeTarget;
const CITIES = [
  {name:"İstanbul", lat:41.01, lon:28.97},
  {name:"Ankara", lat:39.93, lon:32.85},
  {name:"İzmir", lat:38.42, lon:27.14},
  {name:"Aliağa", lat:38.80, lon:26.97},
  {name:"Antalya", lat:36.89, lon:30.71},
  {name:"Bursa", lat:40.18, lon:29.06},
  {name:"Trabzon", lat:41.00, lon:39.72},
  {name:"Londra", lat:51.51, lon:-0.13},
  {name:"Paris", lat:48.86, lon:2.35},
  {name:"Berlin", lat:52.52, lon:13.40},
  {name:"Roma", lat:41.90, lon:12.50},
  {name:"New York", lat:40.71, lon:-74.01},
  {name:"Los Angeles", lat:34.05, lon:-118.24},
  {name:"Tokyo", lat:35.68, lon:139.65},
  {name:"Dubai", lat:25.20, lon:55.27},
  {name:"Mekke", lat:21.39, lon:39.86}
];

let rotLon = 28.9, rotLat = 39.0;
let targetLon = 28.9, targetLat = 39.0;
let scale = 1.0;
let activePin = null;
let dragging = false, lx = 0, ly = 0;

const canvas = document.getElementById('c');
const ctx = canvas.getContext('2d');
const info = document.getElementById('info');

function norm(s){ return (s||'').toLowerCase().replace(/ı/g,'i').replace(/ğ/g,'g').replace(/ü/g,'u').replace(/ş/g,'s').replace(/ö/g,'o').replace(/ç/g,'c'); }

function project(lat, lon, R, cx, cy) {
  const phi = lat * Math.PI / 180;
  const lam = (lon - rotLon) * Math.PI / 180;
  const phi0 = rotLat * Math.PI / 180;
  const x = R * Math.cos(phi) * Math.sin(lam);
  const y = -R * (Math.cos(phi0) * Math.sin(phi) - Math.sin(phi0) * Math.cos(phi) * Math.cos(lam));
  const z = Math.sin(phi0) * Math.sin(phi) + Math.cos(phi0) * Math.cos(phi) * Math.cos(lam);
  return { x: cx + x, y: cy + y, z };
}

function draw() {
  rotLon += (targetLon - rotLon) * 0.08;
  rotLat += (targetLat - rotLat) * 0.08;
  if (!dragging && !activePin) targetLon += 0.12;

  const w = canvas.width, h = canvas.height, cx = w/2, cy = h/2;
  const R = 240 * scale;
  ctx.clearRect(0, 0, w, h);

  const g = ctx.createRadialGradient(cx, cy, R*0.2, cx, cy, R*1.18);
  g.addColorStop(0, 'rgba(77,225,255,0.22)');
  g.addColorStop(0.75, 'rgba(8,32,54,0.85)');
  g.addColorStop(1, 'rgba(4,7,12,0)');
  ctx.fillStyle = g;
  ctx.beginPath(); ctx.arc(cx, cy, R*1.18, 0, Math.PI*2); ctx.fill();

  ctx.strokeStyle = 'rgba(77,225,255,0.55)';
  ctx.lineWidth = 2.5;
  ctx.beginPath(); ctx.arc(cx, cy, R, 0, Math.PI*2); ctx.stroke();

  // Enlem & boylam izgara
  ctx.strokeStyle = 'rgba(77,225,255,0.18)';
  ctx.lineWidth = 1.2;
  for (let lat = -60; lat <= 60; lat += 30) {
    ctx.beginPath(); let first = true;
    for (let lon = -180; lon <= 180; lon += 6) {
      const p = project(lat, lon, R, cx, cy);
      if (p.z > 0) { if (first) { ctx.moveTo(p.x, p.y); first = false; } else ctx.lineTo(p.x, p.y); }
      else first = true;
    }
    ctx.stroke();
  }
  for (let lon = -180; lon < 180; lon += 30) {
    ctx.beginPath(); let first = true;
    for (let lat = -84; lat <= 84; lat += 6) {
      const p = project(lat, lon, R, cx, cy);
      if (p.z > 0) { if (first) { ctx.moveTo(p.x, p.y); first = false; } else ctx.lineTo(p.x, p.y); }
      else first = true;
    }
    ctx.stroke();
  }

  // Sehir noktalari
  CITIES.forEach(c => {
    const p = project(c.lat, c.lon, R, cx, cy);
    if (p.z <= 0) return;
    const isAct = activePin && activePin.name === c.name;
    ctx.fillStyle = isAct ? '#ffb547' : '#4de1ff';
    ctx.beginPath(); ctx.arc(p.x, p.y, isAct ? 9 : 4.5, 0, Math.PI*2); ctx.fill();
    ctx.font = isAct ? 'bold 20px monospace' : '15px monospace';
    ctx.fillStyle = isAct ? '#ffb547' : '#bfefff';
    ctx.fillText(c.name, p.x + 10, p.y + 5);
  });

  if (activePin && !CITIES.some(c => c.name === activePin.name)) {
    const p = project(activePin.lat, activePin.lon, R, cx, cy);
    if (p.z > 0) {
      ctx.fillStyle = '#ffb547';
      ctx.beginPath(); ctx.arc(p.x, p.y, 10, 0, Math.PI*2); ctx.fill();
      ctx.font = 'bold 22px monospace';
      ctx.fillText(activePin.name, p.x + 12, p.y + 6);
    }
  }
  requestAnimationFrame(draw);
}

function zoom(f){ scale = Math.max(0.65, Math.min(2.1, scale * f)); }
function resetView(){ scale = 1.0; activePin = null; targetLat = 39; targetLon = 29; info.textContent = 'Serbest görünüm'; }

canvas.addEventListener('pointerdown', e => { dragging = true; lx = e.clientX; ly = e.clientY; });
window.addEventListener('pointerup', () => dragging = false);
window.addEventListener('pointermove', e => {
  if (!dragging) return;
  targetLon -= (e.clientX - lx) * 0.45;
  targetLat = Math.max(-75, Math.min(75, targetLat + (e.clientY - ly) * 0.35));
  lx = e.clientX; ly = e.clientY;
});

if (TARGET_QUERY) {
  const nq = norm(TARGET_QUERY);
  const found = CITIES.find(c => nq.includes(norm(c.name)) || norm(c.name).includes(nq));
  if (found) {
    activePin = found; targetLat = found.lat; targetLon = found.lon; scale = 1.35;
    info.textContent = 'HEDEF KİLİTLENDİ: ' + found.name;
  } else {
    info.textContent = 'Konum aranıyor: ' + TARGET_QUERY + '...';
    fetch('https://nominatim.openstreetmap.org/search?format=json&limit=1&q=' + encodeURIComponent(TARGET_QUERY))
      .then(r => r.json())
      .then(arr => {
        if (arr && arr[0]) {
          activePin = { name: TARGET_QUERY, lat: parseFloat(arr[0].lat), lon: parseFloat(arr[0].lon) };
          targetLat = activePin.lat; targetLon = activePin.lon; scale = 1.4;
          info.textContent = 'HEDEF: ' + (arr[0].display_name || TARGET_QUERY).slice(0, 56);
        } else {
          info.textContent = 'Konum bulunamadı: ' + TARGET_QUERY;
        }
      }).catch(() => { info.textContent = 'Çevrimdışı: kayıtlı şehirlerden birini deneyin.'; });
  }
}
draw();
</script>
</body>
</html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
    }
}
