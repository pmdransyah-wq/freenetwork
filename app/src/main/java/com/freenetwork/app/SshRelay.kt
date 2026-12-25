package com.freenetwork.app

import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

/**
 * Jembatan lokal untuk SSH over TLS (SNI) dan SSH over WebSocket/payload.
 * sing-box menyambung SSH ke 127.0.0.1, lalu jembatan ini meneruskan ke server.
 * ip harus sudah di-resolve SEBELUM tunnel aktif.
 */
class SshRelay(
    private val host: String, private val ip: String, private val port: Int,
    private val tls: Boolean, private val sni: String, private val payload: String,
    private val protect: (Socket) -> Unit,
) {
    private val server = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
    private val open = mutableListOf<Socket>()
    val localPort get() = server.localPort

    fun start() {
        thread {
            while (!server.isClosed) {
                val local = try { server.accept() } catch (e: Exception) { break }
                thread { serve(local) }
            }
        }
    }

    private fun serve(local: Socket) {
        var remote: Socket? = null
        try {
            var s = Socket()
            remote = s
            s.bind(InetSocketAddress(0)) // membuat file descriptor agar bisa di-protect
            protect(s)
            s.connect(InetSocketAddress(ip, port), 10000)
            s.soTimeout = 15000
            if (tls) s = wrapTls(s).also { remote = it }
            if (payload.isNotBlank()) handshake(s)
            s.soTimeout = 0
            val target = s
            synchronized(open) { open.add(local); open.add(target) }
            thread { pipe(local.getInputStream(), target.getOutputStream(), local, target) }
            pipe(target.getInputStream(), local.getOutputStream(), local, target)
        } catch (e: Exception) {
            AppLog.add("Relay SSH: ${e.message}")
            runCatching { local.close() }
            runCatching { remote?.close() }
        }
    }

    /** Sertifikat tidak diverifikasi: SNI sering sengaja berbeda. Keamanan bergantung pada SSH (isi Host Key). */
    private fun wrapTls(plain: Socket): SSLSocket {
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>, a: String) {}
            override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {}
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), SecureRandom()) }
        val name = sni.ifBlank { host }
        val ssl = context.socketFactory.createSocket(plain, name, port, true) as SSLSocket
        if (name.any { it.isLetter() }) ssl.sslParameters = ssl.sslParameters.apply { serverNames = listOf(SNIHostName(name)) }
        ssl.startHandshake()
        return ssl
    }

    private fun handshake(s: Socket) {
        val text = payload.replace("[host_port]", "$host:$port").replace("[host]", host).replace("[port]", "$port")
            .replace("[crlf]", "\r\n").replace("[cr]", "\r").replace("[lf]", "\n")
        s.getOutputStream().write(text.toByteArray())
        s.getOutputStream().flush()
        val input = s.getInputStream()
        val header = StringBuilder()
        // Baca per byte agar banner SSH sesudah header tidak ikut terbuang
        while (!header.endsWith("\r\n\r\n")) {
            val b = input.read()
            check(b >= 0 && header.length < 8192) { "Server menutup saat handshake" }
            header.append(b.toChar())
        }
        val status = header.lineSequence().first()
        check(status.contains(" 101") || status.contains(" 200")) { "Server menolak payload: $status" }
    }

    private fun pipe(input: InputStream, output: OutputStream, a: Socket, b: Socket) {
        try {
            val buffer = ByteArray(16384)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                output.write(buffer, 0, n)
                output.flush()
            }
        } catch (_: Exception) {
        } finally {
            runCatching { a.close() }
            runCatching { b.close() }
        }
    }

    fun stop() {
        runCatching { server.close() }
        synchronized(open) { open.forEach { runCatching { it.close() } }; open.clear() }
    }
}
