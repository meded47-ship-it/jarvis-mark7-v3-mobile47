package com.jarvis.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class DeviceScannerActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var listContainer: LinearLayout
    private var btAdapter: BluetoothAdapter? = null
    private val seen = LinkedHashSet<String>()

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                    if (dev != null) {
                        val name = try { dev.name ?: "Bilinmeyen Cihaz" } catch (_: Exception) { "Cihaz" }
                        val addr = try { dev.address } catch (_: Exception) { "" }
                        val label = "BT · $name ($addr)" + if (rssi != Short.MIN_VALUE) " · ${rssi} dBm" else ""
                        if (seen.add(label)) addRow(label, "#4DE1FF")
                        tvStatus.text = "Tarama sürüyor… ${seen.size} cihaz bulundu."
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    tvStatus.text = "Tarama tamamlandı. Toplam ${seen.size} kayıt."
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#04070C"))
            setPadding(36, 48, 36, 36)
        }
        root.addView(TextView(this).apply {
            text = "AĞ VE CİHAZ TARAYICI"
            setTextColor(Color.parseColor("#4DE1FF"))
            textSize = 16f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
        })
        tvStatus = TextView(this).apply {
            text = "Tarama başlatılıyor…"
            setTextColor(Color.parseColor("#7DFFB2"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(0, 14, 0, 20)
        }
        root.addView(tvStatus)

        val btnRescan = Button(this).apply {
            text = "YENİDEN TARA"
            setBackgroundColor(Color.parseColor("#4DE1FF"))
            setTextColor(Color.parseColor("#04070C"))
            setOnClickListener { startScan() }
        }
        root.addView(btnRescan)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = 20 }
        }
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listContainer)
        root.addView(scroll)

        root.addView(Button(this).apply {
            text = "KAPAT"
            setTextColor(Color.parseColor("#8AA4B5"))
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        })

        setContentView(root)

        val bm = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        btAdapter = bm.adapter

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        startScan()
    }

    private fun hasScanPermissions(): Boolean {
        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 302)
            return false
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun startScan() {
        seen.clear()
        listContainer.removeAllViews()

        // Wi-Fi ozeti
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wm.connectionInfo
            val ip = info.ipAddress
            val ipStr = String.format("%d.%d.%d.%d", ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)
            val wifiLine = "WIFI · Bağlı Ağ: ${info.ssid ?: "Bilinmiyor"} · IP: $ipStr"
            seen.add(wifiLine)
            addRow(wifiLine, "#7DFFB2")
        } catch (_: Exception) {}

        if (!hasScanPermissions()) {
            tvStatus.text = "Bluetooth ve Konum izinlerini onaylayın, ardından YENİDEN TARA."
            return
        }

        val adapter = btAdapter
        if (adapter == null) {
            tvStatus.text = "Bu cihazda Bluetooth desteği bulunamadı."
            return
        }
        if (!adapter.isEnabled) {
            tvStatus.text = "Bluetooth kapalı. Açıp yeniden tarayın efendim."
            return
        }

        // Eslesmis cihazlar
        try {
            adapter.bondedDevices?.forEach { d ->
                val line = "EŞLEŞMİŞ · ${d.name ?: "Cihaz"} (${d.address})"
                if (seen.add(line)) addRow(line, "#FFB547")
            }
        } catch (_: Exception) {}

        // Canli cevre taramasi
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
            tvStatus.text = "Bluetooth çevresi taranıyor…"
        } catch (_: Exception) {
            tvStatus.text = "Canlı tarama başlatılamadı."
        }
    }

    private fun addRow(text: String, hexColor: String) {
        val tv = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor(hexColor))
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            setBackgroundColor(Color.parseColor("#0A1826"))
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 10
            }
        }
        listContainer.addView(tv)
    }

    @SuppressLint("MissingPermission")
    override fun onDestroy() {
        super.onDestroy()
        try { btAdapter?.cancelDiscovery() } catch (_: Exception) {}
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
    }
}
