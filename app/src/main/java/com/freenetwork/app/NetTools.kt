package com.freenetwork.app

import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object NetTools {
    private const val BASE = "https://speed.cloudflare.com"

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000
        readTimeout = 15000
        useCaches = false
    }

    /** Uji proxy sungguhan: handshake SOCKS5 atau HTTP CONNECT. Hasil = latensi ms. */
    suspend fun checkProxy(host: String, port: Int, socks: Boolean): Long = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), 6000)
            s.soTimeout = 6000
            val out = s.getOutputStream()
            val input = s.getInputStream()
            if (socks) {
                out.write(byteArrayOf(5, 1, 0))
                check(input.read() == 5 && input.read() == 0) { "Bukan SOCKS5 tanpa password" }
            } else {
                out.write("CONNECT www.google.com:443 HTTP/1.1\r\nHost: www.google.com:443\r\n\r\n".toByteArray())
                val status = input.bufferedReader().readLine() ?: ""
                check(status.split(" ").getOrNull(1) == "200") { "Ditolak: $status" }
            }
        }
        (System.nanoTime() - start) / 1_000_000
    }

    /** Hasil = (ping rata-rata, jitter) dalam ms. */
    suspend fun ping(): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val times = (1..6).map {
            val t = System.nanoTime()
            open("$BASE/__down?bytes=0").inputStream.use { it.readBytes() }
            (System.nanoTime() - t) / 1_000_000
        }.drop(1) // percobaan pertama memuat waktu TLS
        times.average().toLong() to times.zipWithNext { a, b -> abs(a - b) }.average().toLong()
    }

    suspend fun download(): Double = withContext(Dispatchers.IO) {
        val t = System.nanoTime()
        var total = 0L
        val buf = ByteArray(65536)
        open("$BASE/__down?bytes=10000000").inputStream.use {
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                total += n
            }
        }
        total * 8 / ((System.nanoTime() - t) / 1e9) / 1e6
    }

    suspend fun upload(): Double = withContext(Dispatchers.IO) {
        val data = ByteArray(4_000_000)
        val c = open("$BASE/__up")
        c.requestMethod = "POST"
        c.doOutput = true
        c.setFixedLengthStreamingMode(data.size)
        val t = System.nanoTime()
        c.outputStream.use { it.write(data) }
        check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
        data.size * 8 / ((System.nanoTime() - t) / 1e9) / 1e6
    }
}
