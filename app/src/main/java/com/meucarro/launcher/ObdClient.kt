package com.meucarro.launcher

import java.io.InputStream
import java.io.OutputStream

class Dados {
    var rpm: Float? = null
    var vel: Float? = null
    var temp: Float? = null
    var volts: Float? = null
    var map: Float? = null
    var iat: Float? = null
    var maf: Float? = null
}

class Conexao(val entrada: InputStream, val saida: OutputStream, val fechar: () -> Unit)

class ObdClient(private val aoReceber: (Dados) -> Unit, private val aoMudarStatus: (String) -> Unit) {
    @Volatile private var rodando = false
    private var fecha: (() -> Unit)? = null
    private val falhas = HashMap<String, Int>()
    private val dados = Dados()

    fun start(abrir: () -> Conexao) {
        stop()
        rodando = true
        Thread {
            try {
                aoMudarStatus("Conectando...")
                val c = abrir()
                fecha = c.fechar
                for (a in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
                    cmd(c, a)
                    if (a == "ATZ") Thread.sleep(800)
                }
                aoMudarStatus("OBD2 conectado")
                var n = 0
                while (rodando) {
                    ler(c, "0C", n)?.let { if (it.size >= 2) dados.rpm = (it[0] * 256 + it[1]) / 4f }
                    ler(c, "0D", n)?.let { if (it.isNotEmpty()) dados.vel = it[0].toFloat() }
                    if (n % 3 == 0) {
                        ler(c, "05", n)?.let { if (it.isNotEmpty()) dados.temp = it[0] - 40f }
                        val v = Regex("([0-9]+\\.?[0-9]*)\\s*V").find(cmd(c, "ATRV"))
                        v?.groupValues?.get(1)?.toFloatOrNull()?.let { dados.volts = it }
                        ler(c, "0F", n)?.let { if (it.isNotEmpty()) dados.iat = it[0] - 40f }
                    }
                    ler(c, "0B", n)?.let { if (it.isNotEmpty()) dados.map = it[0].toFloat() }
                    ler(c, "10", n)?.let { if (it.size >= 2) dados.maf = (it[0] * 256 + it[1]) / 100f }
                    aoReceber(dados)
                    n++
                }
            } catch (e: Exception) {
                if (rodando) aoMudarStatus("Falha: " + (e.message ?: "sem conexão"))
            } finally {
                rodando = false
                try { fecha?.invoke() } catch (e: Exception) {}
            }
        }.also { it.isDaemon = true }.start()
    }

    fun stop() {
        rodando = false
        try { fecha?.invoke() } catch (e: Exception) {}
    }

    private fun cmd(c: Conexao, comando: String): String {
        c.saida.write((comando + "\r").toByteArray()); c.saida.flush()
        val sb = StringBuilder()
        val limite = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < limite) {
            if (c.entrada.available() > 0) {
                val ch = c.entrada.read()
                if (ch < 0 || ch == '>'.code) break
                sb.append(ch.toChar())
            } else Thread.sleep(10)
        }
        return sb.toString()
    }

    private fun ler(c: Conexao, pid: String, n: Int): IntArray? {
        if ((falhas[pid] ?: 0) > 3 && n % 25 != 0) return null
        val limpo = cmd(c, "01$pid").uppercase().replace(Regex("[^0-9A-F]"), "")
        val i = limpo.indexOf("41$pid")
        val r = if (i < 0) null else limpo.substring(i + 4).chunked(2).filter { it.length == 2 }.map { it.toInt(16) }.toIntArray()
        falhas[pid] = if (r == null) (falhas[pid] ?: 0) + 1 else 0
        return r
    }
}
