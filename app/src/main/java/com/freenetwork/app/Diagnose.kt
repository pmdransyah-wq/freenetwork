package com.freenetwork.app

import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom

/** Mengukur tahap koneksi ke server OpenVPN, tanpa menebak. Jalankan saat VPN mati. */
object Diagnose {
    /** Paket pembuka OpenVPN (P_CONTROL_HARD_RESET_CLIENT_V2). */
    private fun hello(): ByteArray {
        val session = ByteArray(8).also { SecureRandom().nextBytes(it) }
        return byteArrayOf(0x38) + session + byteArrayOf(0, 0, 0, 0, 0)
    }

    private fun isReply(firstByte: Int) = firstByte shr 3 == 8 // HARD_RESET_SERVER_V2

    private fun reason(e: Exception) = "${e.javaClass.simpleName}: ${e.message}"

    fun tcpOpen(host: String, port: Int): String = try {
        Socket().use { it.connect(InetSocketAddress(host, port), 6000) }
        "OK"
    } catch (e: Exception) { "GAGAL (${reason(e)})" }

    fun openVpn(host: String, port: Int, tcp: Boolean): String {
        if (tcp) {
            val socket = Socket()
            return socket.use {
                try { it.connect(InetSocketAddress(host, port), 6000) }
                catch (e: Exception) { return "A. port tidak bisa dihubungi (${reason(e)})" }
                try {
                    it.soTimeout = 6000
                    val packet = hello()
                    it.getOutputStream().write(byteArrayOf(0, packet.size.toByte()) + packet)
                    val input = DataInputStream(it.getInputStream())
                    input.readUnsignedShort()
                    if (isReply(input.readUnsignedByte())) "C. server OpenVPN MENJAWAB"
                    else "B. port terbuka, balasan bukan OpenVPN"
                } catch (e: Exception) { "B. port terbuka, OpenVPN tidak menjawab (${reason(e)})" }
            }
        }
        return try {
            DatagramSocket().use { s ->
                s.soTimeout = 3000
                s.connect(InetSocketAddress(host, port))
                val packet = hello()
                val reply = DatagramPacket(ByteArray(2048), 2048)
                repeat(2) {
                    s.send(DatagramPacket(packet, packet.size))
                    try {
                        s.receive(reply)
                        return if (isReply(reply.data[0].toInt() and 255)) "C. server OpenVPN MENJAWAB"
                        else "B. balasan bukan OpenVPN"
                    } catch (_: java.net.SocketTimeoutException) {}
                }
                "A. tidak ada jawaban UDP"
            }
        } catch (e: Exception) { "A. gagal (${reason(e)})" }
    }

    /** Alamat, port, dan protokol pertama dari file .ovpn. */
    fun target(config: String): Triple<String, Int, Boolean>? {
        val lines = config.lines().map { it.trim().split(Regex("\\s+")) }
        val remote = lines.firstOrNull { it[0] == "remote" && it.size > 2 } ?: return null
        val tcp = lines.any { it[0] == "proto" && it.getOrNull(1)?.startsWith("tcp") == true }
        return Triple(remote[1], remote[2].toIntOrNull() ?: return null, tcp)
    }
}
