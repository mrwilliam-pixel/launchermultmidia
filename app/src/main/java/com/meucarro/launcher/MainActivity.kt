package com.meucarro.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import org.osmdroid.config.Configuration as OsmConfig
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

class MainActivity : Activity() {
    private val NOME_CARRO = "Honda Fit 2005"
    // Usados só no consumo estimado quando o carro não tem sensor MAF
    private val CILINDRADA_L = 1.4f
    private val EFICIENCIA_VOLUMETRICA = 0.8f
    private val RELACAO_AR_COMBUSTIVEL = 13.5f
    private val DENSIDADE_G_POR_L = 750f

    private val SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val ciano = Color.parseColor("#35C8FF")
    private val suave = Color.parseColor("#7F98C0")
    private val verde = Color.parseColor("#3FE08F")

    private lateinit var status: TextView
    private lateinit var cTemp: MetricCard
    private lateinit var cRpm: MetricCard
    private lateinit var cVel: MetricCard
    private lateinit var cBat: MetricCard
    private lateinit var cTrip: MetricCard
    private lateinit var cCons: MetricCard
    private var statusAtual = "OBD2 desconectado"
    private var modoMapa = false
    private var ultimosDados: Dados? = null
    private var km = 0f
    private var ultimo = 0L
    private var mapa: MapView? = null
    private var cTempMapa: MetricCard? = null
    private var cVelMapa: MetricCard? = null
    private var marcador: Marker? = null
    private var zoomFeito = false
    private var lm: LocationManager? = null
    private val obd = ObdClient({ d -> runOnUiThread { acumular(d); exibir(d) } }, { s -> runOnUiThread { mudarStatus(s) } })

    private val ouvinte = object : LocationListener {
        override fun onLocationChanged(l: Location) { posicao(l) }
        override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun botao(t: String, acao: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 18f; setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#0B1A33")); setOnClickListener { acao() }
    }

    private fun card(label: String, unit: String, dec: Int) = MetricCard(this).also { it.label = label; it.unit = unit; it.decimals = dec }

    private fun peso(v: View, w: Float, horizontal: Boolean): View {
        val lp = if (horizontal) LinearLayout.LayoutParams(0, MATCH_PARENT, w) else LinearLayout.LayoutParams(MATCH_PARENT, 0, w)
        lp.setMargins(dp(4), dp(4), dp(4), dp(4)); v.layoutParams = lp; return v
    }

    private fun coluna(vararg v: View) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; v.forEach { addView(peso(it, 1f, false)) } }
    private fun linha(vararg v: View) = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; v.forEach { addView(peso(it, 1f, true)) } }

    private fun carroView(): View {
        val id = resources.getIdentifier("carro", "drawable", packageName)
        return if (id != 0) ImageView(this).apply { setImageResource(id); scaleType = ImageView.ScaleType.FIT_CENTER } else CarView(this)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        OsmConfig.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(filesDir, "osm")
            setExpirationOverrideDuration(31536000000L)
            osmdroidTileCache = File(filesDir, "osm/tiles")
        }
        montar()
    }

    private fun montar() {
        pararLocalizacao(); mapa?.onDetach(); mapa = null; marcador = null; zoomFeito = false; cTempMapa = null; cVelMapa = null
        cTemp = card("Motor", "°C", 0); cRpm = card("Giro", "rpm", 0); cVel = card("Velocidade", "km/h", 0)
        cBat = card("Bateria", "V", 1); cTrip = card("Trajeto hoje", "km", 1); cCons = card("Consumo", "km/L", 1)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#060D1C")); setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        status = TextView(this).apply { text = statusAtual; textSize = 16f; setTextColor(corStatus(statusAtual)) }
        val topo = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        topo.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(status) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        topo.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(TextClock(this@MainActivity).apply { format12Hour = "HH:mm"; format24Hour = "HH:mm"; textSize = 40f; setTextColor(Color.WHITE) })
            addView(TextClock(this@MainActivity).apply { format12Hour = "EEEE, d 'de' MMMM"; format24Hour = "EEEE, d 'de' MMMM"; textSize = 14f; setTextColor(suave) })
        })
        topo.addView(LinearLayout(this).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            if (modoMapa) addView(botao("Baixar mapa") { baixarRegiao() })
            addView(botao(if (modoMapa) "Painel" else "Mapa") { modoMapa = !modoMapa; montar() })
            addView(botao("Conectar OBD2") { escolherAdaptador() })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        root.addView(topo)

        val meio = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (!modoMapa) {
            val centro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            centro.addView(peso(carroView(), 1f, false))
            centro.addView(TextView(this).apply { text = NOME_CARRO; textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
            meio.addView(peso(coluna(cTemp, cRpm, cVel), 1f, true))
            meio.addView(peso(centro, 1.7f, true))
            meio.addView(peso(coluna(cBat, cTrip, cCons), 1f, true))
        } else {
            val esq = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            esq.addView(peso(carroView(), 0.9f, false))
            esq.addView(peso(linha(cTemp, cRpm, cVel), 0.5f, false))
            esq.addView(peso(linha(cBat, cTrip, cCons), 0.5f, false))
            meio.addView(peso(esq, 1f, true))
            val painelMapa = FrameLayout(this)
            painelMapa.addView(criarMapa(), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            val tm = card("Motor", "°C", 0); val vm = card("Velocidade", "km/h", 0)
            cTempMapa = tm; cVelMapa = vm
            painelMapa.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(tm, LinearLayout.LayoutParams(dp(170), dp(78)).also { it.setMargins(dp(8), dp(8), dp(8), 0) })
                addView(vm, LinearLayout.LayoutParams(dp(170), dp(78)).also { it.setMargins(dp(8), dp(6), dp(8), 0) })
            }, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START))
            meio.addView(peso(painelMapa, 1f, true))
        }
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

        ultimosDados?.let { exibir(it) }
        cTrip.set(km)
        if (modoMapa) iniciarLocalizacao()
    }

    private fun corStatus(s: String) = if (s.contains("conectado") && !s.contains("des")) verde else suave

    private fun mudarStatus(s: String) { statusAtual = s; status.text = s; status.setTextColor(corStatus(s)) }

    private fun acumular(d: Dados) {
        val agora = System.currentTimeMillis()
        if (ultimo > 0) km += (d.vel ?: 0f) * (agora - ultimo) / 3600000f
        ultimo = agora
    }

    private fun exibir(d: Dados) {
        ultimosDados = d
        cTemp.accent = if ((d.temp ?: 0f) > 105f) Color.parseColor("#FF5A5A") else Color.WHITE
        cTemp.set(d.temp); cRpm.set(d.rpm); cVel.set(d.vel); cBat.set(d.volts); cCons.set(consumo(d)); cTrip.set(km)
        cTempMapa?.let { it.accent = cTemp.accent; it.set(d.temp) }
        cVelMapa?.set(d.vel)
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

    // ---------- mapa e localização ----------
    private fun criarMapa(): MapView {
        val m = MapView(this)
        m.setTileSource(TileSourceFactory.MAPNIK)
        m.setMultiTouchControls(true)
        m.overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
        m.controller.setZoom(4.0)
        m.controller.setCenter(GeoPoint(-15.78, -47.93))
        val mk = Marker(m)
        mk.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        mk.isEnabled = false
        m.overlays.add(mk)
        mapa = m; marcador = mk
        return m
    }

    private fun posicao(l: Location) {
        val m = mapa ?: return
        val p = GeoPoint(l.latitude, l.longitude)
        marcador?.position = p
        marcador?.isEnabled = true
        if (!zoomFeito) { m.controller.setZoom(16.0); zoomFeito = true }
        m.controller.animateTo(p)
        m.invalidate()
    }

    private fun iniciarLocalizacao() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 2); return
        }
        val l = getSystemService(LOCATION_SERVICE) as LocationManager
        lm = l
        try {
            for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (l.isProviderEnabled(prov)) {
                    l.requestLocationUpdates(prov, 1000L, 0f, ouvinte)
                    l.getLastKnownLocation(prov)?.let { posicao(it) }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Não foi possível obter a localização", Toast.LENGTH_SHORT).show()
        }
    }

    // Salva no aparelho o mapa ao redor do centro da tela (uns 15 km), para usar sem internet depois
    private fun baixarRegiao() {
        val m = mapa ?: return
        if (m.zoomLevelDouble < 9.0) {
            Toast.makeText(this, "Aproxime o mapa da sua região (ou espere o GPS) e toque de novo", Toast.LENGTH_LONG).show(); return
        }
        val c = m.mapCenter
        val dLat = 0.14
        val dLon = 0.14 / Math.cos(Math.toRadians(c.latitude)).coerceAtLeast(0.2)
        val box = BoundingBox(c.latitude + dLat, c.longitude + dLon, c.latitude - dLat, c.longitude - dLon)
        val cm = CacheManager(m)
        val total = cm.possibleTilesInArea(box, 10, 15)
        if (total > 6000) { Toast.makeText(this, "Área grande demais", Toast.LENGTH_LONG).show(); return }
        Toast.makeText(this, "Baixando o mapa da região (" + total + " peças)...", Toast.LENGTH_LONG).show()
        cm.downloadAreaAsync(this, box, 10, 15, object : CacheManager.CacheManagerCallback {
            override fun onTaskComplete() { Toast.makeText(this@MainActivity, "Mapa salvo: funciona sem internet", Toast.LENGTH_LONG).show() }
            override fun onTaskFailed(errors: Int) { Toast.makeText(this@MainActivity, "Falha ao baixar: confira a internet", Toast.LENGTH_LONG).show() }
            override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) {}
            override fun downloadStarted() {}
            override fun setPossibleTilesInArea(total: Int) {}
        })
    }

    private fun pararLocalizacao() { try { lm?.removeUpdates(ouvinte) } catch (e: Exception) {} }

    // ---------- apps, música, OBD2 ----------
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
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (requestCode == 1) escolherAdaptador() else if (requestCode == 2) iniciarLocalizacao()
        }
    }

    override fun onResume() { super.onResume(); mapa?.onResume() }
    override fun onPause() { mapa?.onPause(); super.onPause() }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() { /* launcher: não fecha */ }

    override fun onDestroy() { obd.stop(); pararLocalizacao(); mapa?.onDetach(); super.onDestroy() }
}
