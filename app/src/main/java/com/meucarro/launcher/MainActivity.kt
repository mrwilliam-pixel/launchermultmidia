package com.meucarro.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

class MainActivity : Activity() {
    // Ajuste para o seu motor (usado só no consumo estimado quando o carro não tem sensor MAF)
    private val CILINDRADA_L = 1.0f
    private val EFICIENCIA_VOLUMETRICA = 0.8f
    private val RELACAO_AR_COMBUSTIVEL = 13.5f
    private val DENSIDADE_G_POR_L = 750f

    private val SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val ciano = Color.parseColor("#35C8FF")
    private val suave = Color.parseColor("#7F98C0")
    private lateinit var status: TextView
    private lateinit var viagem: TextView
    private lateinit var gTemp: GaugeView
    private lateinit var gRpm: GaugeView
    private lateinit var gVel: GaugeView
    private lateinit var gBat: GaugeView
    private lateinit var gCons: GaugeView
    private var km = 0f
    private var ultimo = 0L
    private val obd = ObdClient({ d -> runOnUiThread { atualizar(d) } }, { s -> runOnUiThread { mudarStatus(s) } })

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun botao(t: String, acao: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 18f; setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#0B1A33")); setOnClickListener { acao() }
    }

    private fun gauge(label: String, unit: String, min: Float, max: Float, dec: Int) = GaugeView(this).also {
        it.label = label; it.unit = unit; it.min = min; it.max = max; it.decimals = dec
    }

    private fun peso(v: View, w: Float, horizontal: Boolean): View {
        val lp = if (horizontal) LinearLayout.LayoutParams(0, MATCH_PARENT, w) else LinearLayout.LayoutParams(MATCH_PARENT, 0, w)
        lp.setMargins(dp(4), dp(4), dp(4), dp(4)); v.layoutParams = lp; return v
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        gTemp = gauge("Motor", "°C", 40f, 130f, 0)
        gRpm = gauge("Giro", "rpm", 0f, 8000f, 0)
        gVel = gauge("Velocidade", "km/h", 0f, 200f, 0)
        gBat = gauge("Bateria", "V", 10f, 16f, 1)
        gCons = gauge("Consumo", "km/L", 0f, 25f, 1)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#060D1C")); setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        val topo = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        topo.addView(TextClock(this).apply { format12Hour = "HH:mm"; format24Hour = "HH:mm"; textSize = 38f; setTextColor(Color.WHITE) })
        status = TextView(this).apply { text = "OBD2 desconectado"; textSize = 16f; setTextColor(suave); setPadding(dp(18), 0, dp(18), 0) }
        viagem = TextView(this).apply { text = "Trajeto: 0,0 km"; textSize = 16f; setTextColor(suave) }
        topo.addView(status); topo.addView(viagem)
        topo.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topo.addView(botao("Conectar OBD2") { escolherAdaptador() })
        root.addView(topo)

        val meio = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val esq = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        esq.addView(peso(gTemp, 1f, false)); esq.addView(peso(gRpm, 1f, false))
        val dir = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        dir.addView(peso(gBat, 1f, false)); dir.addView(peso(gCons, 1f, false))
        meio.addView(peso(esq, 1f, true)); meio.addView(peso(gVel, 1.5f, true)); meio.addView(peso(dir, 1f, true))
        root.addView(meio, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val apps = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Waze" to "com.waze", "Google Maps" to "com.google.android.apps.maps", "Spotify" to "com.spotify.music",
            "YouTube Music" to "com.google.android.apps.youtube.music", "Android Auto" to "com.google.android.projection.gearhead")
            .forEach { (nome, pkg) -> apps.addView(peso(botao(nome) { abrirApp(pkg) }, 1f, true)) }
        apps.addView(peso(botao("Todos os apps") { todosOsApps() }, 1f, true))
        root.addView(apps, LinearLayout.LayoutParams(MATCH_PARENT, dp(64)))

        val midia = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        midia.addView(peso(botao("Anterior") { tecla(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, 1f, true))
        midia.addView(peso(botao("Play / Pausa") { tecla(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, 1.5f, true))
        midia.addView(peso(botao("Próxima") { tecla(KeyEvent.KEYCODE_MEDIA_NEXT) }, 1f, true))
        root.addView(midia, LinearLayout.LayoutParams(MATCH_PARENT, dp(64)))
        setContentView(root)
    }

    private fun mudarStatus(s: String) {
        status.text = s
        status.setTextColor(if (s.contains("conectado") && !s.contains("des")) Color.parseColor("#3FE08F") else suave)
    }

    private fun atualizar(d: Dados) {
        gTemp.accent = if ((d.temp ?: 0f) > 105f) Color.parseColor("#FF5A5A") else ciano
        gTemp.set(d.temp); gRpm.set(d.rpm); gVel.set(d.vel); gBat.set(d.volts); gCons.set(consumo(d))
        val agora = System.currentTimeMillis()
        if (ultimo > 0) km += (d.vel ?: 0f) * (agora - ultimo) / 3600000f
        ultimo = agora
        viagem.text = "Trajeto: " + String.format("%.1f", km).replace('.', ',') + " km"
    }

    private fun consumo(d: Dados): Float? {
        val vel = d.vel ?: return null
        if (vel < 3f) return null
        var maf = d.maf
        if (maf == null) {
            val rpm = d.rpm ?: return null
            val map = d.map ?: return null
            val iat = d.iat ?: 30f
            val imap = rpm * map / (iat + 273.15f) / 2f
            maf = imap / 60f * EFICIENCIA_VOLUMETRICA * CILINDRADA_L * 28.97f / 8.314f
        }
        val litrosPorHora = maf / RELACAO_AR_COMBUSTIVEL / DENSIDADE_G_POR_L * 3600f
        if (litrosPorHora <= 0f) return null
        return (vel / litrosPorHora).coerceIn(0f, 50f)
    }

    private fun abrirApp(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) startActivity(i) else Toast.makeText(this, "App não instalado", Toast.LENGTH_SHORT).show()
    }

    private fun todosOsApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val lista = packageManager.queryIntentActivities(intent, 0).sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        AlertDialog.Builder(this).setTitle("Todos os apps")
            .setItems(lista.map { it.loadLabel(packageManager).toString() }.toTypedArray()) { _, i ->
                val a = lista[i].activityInfo
                startActivity(Intent().setClassName(a.packageName, a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.show()
    }

    private fun tecla(code: Int) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    @Suppress("DEPRECATION")
    private fun escolherAdaptador() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1); return
        }
        val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
        val pares = try { adapter?.bondedDevices?.toList() ?: emptyList() } catch (e: SecurityException) { emptyList() }
        val nomes = pares.map { it.name ?: it.address } + "Wi-Fi (192.168.0.10:35000)"
        AlertDialog.Builder(this).setTitle("Adaptador OBD2 (pareie antes nas configurações de Bluetooth)")
            .setItems(nomes.toTypedArray()) { _, i ->
                if (i < pares.size) obd.start {
                    val s = pares[i].createRfcommSocketToServiceRecord(SPP)
                    adapter?.cancelDiscovery(); s.connect()
                    Conexao(s.inputStream, s.outputStream) { try { s.close() } catch (e: Exception) {} }
                } else obd.start {
                    val s = Socket(); s.connect(InetSocketAddress("192.168.0.10", 35000), 5000)
                    Conexao(s.getInputStream(), s.getOutputStream()) { try { s.close() } catch (e: Exception) {} }
                }
            }.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) escolherAdaptador()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() { /* launcher: não fecha */ }

    override fun onDestroy() { obd.stop(); super.onDestroy() }
}
