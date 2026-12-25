package com.freenetwork.app

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

/** Membuat konfigurasi sing-box. Tanpa API Android agar mudah diuji. */
object ConfigBuilder {
    data class Settings(val dns: String, val customDns: String, val bypass: List<String>, val logPath: String)

    private fun obj(vararg pairs: Pair<String, Any>) = JSONObject().apply { pairs.forEach { put(it.first, it.second) } }
    private fun arr(items: List<Any>) = JSONArray().apply { items.forEach { put(it) } }
    private fun isIp(host: String) = host.contains(':') || host.matches(Regex("[0-9.]+"))

    private fun block(text: String, tag: String): String? =
        Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)?.trim()

    /** File .ovpn (format VPN Gate dan sejenisnya) -> endpoint openvpn-client. */
    fun openVpn(text: String, username: String = "", password: String = ""): JSONObject {
        val options = text.replace(Regex("<([a-z-]+)>.*?</\\1>", RegexOption.DOT_MATCHES_ALL), "")
            .lines().map { it.trim() }.filter { it.isNotEmpty() && it[0] != '#' && it[0] != ';' }
            .map { it.split(Regex("\\s+")) }
        fun first(name: String) = options.firstOrNull { it[0] == name }?.getOrNull(1)
        val network = if (first("proto")?.startsWith("tcp") == true) "tcp" else "udp"
        val servers = options.filter { it[0] == "remote" && it.size > 1 }.map {
            obj("server" to it[1], "server_port" to (it.getOrNull(2)?.toInt() ?: 1194),
                "network" to (it.getOrNull(3)?.let { p -> if (p.startsWith("tcp")) "tcp" else "udp" } ?: network))
        }
        require(servers.isNotEmpty()) { "Baris 'remote' tidak ada di file .ovpn" }
        val tls = obj("certificate" to requireNotNull(block(text, "ca")) { "Blok <ca> tidak ada" },
            "certificate_profile" to "insecure", "version_min" to "1.0")
        // Samakan dengan OpenVPN: jenis sertifikat server hanya diperiksa bila file .ovpn memintanya
        if (options.none { it[0] == "remote-cert-tls" }) tls.put("remote_certificate_tls", "none")
        block(text, "cert")?.let { tls.put("client_certificate", it) }
        block(text, "key")?.let { tls.put("client_key", it) }
        block(text, "tls-crypt")?.let { tls.put("control_wrap", obj("type" to "tls-crypt", "key" to it)) }
        block(text, "tls-auth")?.let {
            val wrap = obj("type" to "tls-auth", "key" to it)
            when (first("key-direction")) { "1" -> wrap.put("direction", "client"); "0" -> wrap.put("direction", "server") }
            tls.put("control_wrap", wrap)
        }
        val endpoint = obj("type" to "openvpn-client", "tag" to "proxy", "servers" to arr(servers), "tls" to tls, "mtu" to 1400)
        first("cipher")?.let {
            endpoint.put("data_ciphers", arr(listOf("AES-256-GCM", "AES-128-GCM", it).distinct()))
            endpoint.put("data_ciphers_fallback", it)
        }
        first("auth")?.let { endpoint.put("auth", it) }
        val needsLogin = options.any { it[0] == "auth-user-pass" }
        if (username.isNotEmpty() || needsLogin) {
            endpoint.put("username", username.ifEmpty { "vpn" })
            endpoint.put("password", password.ifEmpty { "vpn" })
        }
        return endpoint
    }

    /** File .conf WireGuard -> endpoint wireguard. */
    fun wireGuard(text: String): JSONObject {
        val values = mutableMapOf<String, String>()
        var section = ""
        text.lines().map { it.substringBefore('#').trim() }.forEach {
            if (it.startsWith("[")) section = it.lowercase()
            else if (it.contains('=')) {
                val key = "$section${it.substringBefore('=').trim().lowercase()}"
                val value = it.substringAfter('=').trim()
                values[key] = values[key]?.let { old -> "$old,$value" } ?: value
            }
        }
        fun need(key: String) = requireNotNull(values[key]) { "Config WireGuard kurang: $key" }
        fun list(value: String) = arr(value.split(',').map { it.trim() }.filter { it.isNotEmpty() })
        val endpoint = need("[peer]endpoint")
        val peer = obj("address" to endpoint.substringBeforeLast(':').trim('[', ']'),
            "port" to endpoint.substringAfterLast(':').toInt(), "public_key" to need("[peer]publickey"),
            "allowed_ips" to list(values["[peer]allowedips"] ?: "0.0.0.0/0"), "persistent_keepalive_interval" to 25)
        values["[peer]presharedkey"]?.let { peer.put("pre_shared_key", it) }
        return obj("type" to "wireguard", "tag" to "proxy", "address" to list(need("[interface]address")),
            "private_key" to need("[interface]privatekey"), "mtu" to (values["[interface]mtu"]?.toInt() ?: 1408),
            "peers" to arr(listOf(peer)))
    }

    fun ssh(host: String, port: Int, user: String, password: String, hostKey: String): JSONObject {
        val o = obj("type" to "ssh", "tag" to "proxy", "server" to host, "server_port" to port, "user" to user, "password" to password)
        if (hostKey.isNotBlank()) o.put("host_key", hostKey.trim())
        return o
    }

    fun proxy(host: String, port: Int, socks: Boolean, user: String, password: String): JSONObject {
        val o = obj("type" to if (socks) "socks" else "http", "tag" to "proxy", "server" to host, "server_port" to port)
        if (socks) o.put("version", "5")
        if (user.isNotEmpty()) { o.put("username", user); o.put("password", password) }
        return o
    }

    private fun dnsServer(s: Settings, tunnel: Boolean): JSONObject {
        val server: JSONObject
        if (s.customDns.isNotBlank()) {
            val uri = URI(s.customDns.trim())
            require(uri.scheme in listOf("https", "tls") && uri.host != null) { "Custom DNS harus https://… atau tls://…" }
            server = obj("type" to uri.scheme, "server" to uri.host)
            if (uri.port > 0) server.put("server_port", uri.port)
            if (uri.scheme == "https" && uri.path.length > 1) server.put("path", uri.path)
        } else {
            // Lewat tunnel dipakai TCP: UDP sering hilang di server gratis
            server = obj("type" to if (tunnel) "tcp" else "udp", "server" to s.dns)
        }
        server.put("tag", "remote")
        if (tunnel) server.put("detour", "proxy")
        if (!isIp(server.getString("server"))) server.put("domain_resolver", "local")
        return server
    }

    /** node = outbound/endpoint bertag "proxy"; null berarti mode DNS saja. */
    fun build(node: JSONObject?, s: Settings): String {
        val type = node?.getString("type")
        val endpoint = type == "openvpn-client" || type == "wireguard"
        val rules = mutableListOf<Any>(obj("action" to "sniff"), obj("protocol" to "dns", "action" to "hijack-dns"), obj("port" to 53, "action" to "hijack-dns"),
            // Private DNS otomatis Android: tolak cepat agar kembali ke DNS biasa
            obj("ip_cidr" to arr(listOf("172.19.0.0/30")), "port" to 853, "action" to "reject"),
            obj("ip_is_private" to true, "outbound" to "direct"))
        if (node != null) rules.add(obj("network" to "udp", "port" to 443, "action" to "reject"))
        if (type == "ssh" || type == "http") rules.add(obj("network" to "udp", "action" to "reject"))

        val outbounds = mutableListOf<Any>(obj("type" to "direct", "tag" to "direct"))
        if (node != null && !endpoint) outbounds.add(0, node)

        val tun = obj("type" to "tun", "tag" to "tun-in", "mtu" to 1400, "auto_route" to true,
            // Saat VPN aktif hanya IPv4. Tanpa alamat IPv6, Android membuat aplikasi langsung memakai IPv4
            "address" to arr(if (node != null) listOf("172.19.0.1/30") else listOf("172.19.0.1/30", "fdfe:dcba:9876::1/126")))
        if (s.bypass.isNotEmpty()) tun.put("exclude_package", arr(s.bypass))

        val dns = obj("servers" to arr(listOf(obj("type" to "local", "tag" to "local"), dnsServer(s, node != null))), "final" to "remote")
        if (node != null) dns.put("strategy", "ipv4_only")

        val config = obj(
            "log" to obj("level" to "info", "output" to s.logPath, "timestamp" to true),
            "dns" to dns,
            "inbounds" to arr(listOf(tun)),
            "outbounds" to arr(outbounds),
            "route" to obj("rules" to arr(rules), "final" to if (node != null) "proxy" else "direct",
                "auto_detect_interface" to true, "default_domain_resolver" to "local"),
        )
        if (node != null && endpoint) config.put("endpoints", arr(listOf(node)))
        return config.toString()
    }
}
