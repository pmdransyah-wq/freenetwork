package com.freenetwork.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import io.nekohasekai.libbox.*
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * request = {"mode":"vpn|ssh|proxy|dns","nodes":[...]} disimpan sementara di filesDir.
 * Semua pekerjaan berjalan berurutan di satu thread.
 */
class FreeVpnService : VpnService() {
    companion object {
        const val STOP = "com.freenetwork.app.STOP"

        fun start(context: Context, request: JSONObject) {
            File(context.filesDir, "request.json").writeText(request.toString())
            context.startForegroundService(Intent(context, FreeVpnService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, FreeVpnService::class.java).setAction(STOP))
        }
    }

    private val worker = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var cancelled = false
    @Volatile private var generation = 0
    private var server: CommandServer? = null
    private var tun: ParcelFileDescriptor? = null
    private var relay: SshRelay? = null
    private var failures = 0

    private val platform by lazy {
        object : LibboxPlatform(this) {
            override fun autoDetectInterfaceControl(fd: Int) { protect(fd) }
            override fun openTun(options: TunOptions): Int = establish(options)
        }
    }

    private val handler = object : CommandServerHandler {
        override fun serviceStop() { shutdown("Dihentikan") }
        override fun serviceReload() {}
        override fun getSystemProxyStatus() = SystemProxyStatus()
        override fun setSystemProxyEnabled(enabled: Boolean) {}
        override fun triggerNativeCrash() {}
        override fun writeDebugMessage(message: String) { AppLog.add(message) }
        override fun connectSSHAgent(): Int = error("tidak didukung")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            shutdown("Tidak terhubung")
            return START_NOT_STICKY
        }
        showNotification()
        val file = File(filesDir, "request.json")
        val request = runCatching { JSONObject(file.readText()) }.getOrNull()
        file.delete() // berisi password
        if (request == null) { stopSelf(); return START_NOT_STICKY }
        cancelled = false
        val id = ++generation
        VpnState.set(VpnState.Phase.CONNECTING, "Menghubungkan…")
        worker.execute { connect(request, id) }
        return START_NOT_STICKY
    }

    private fun stale(id: Int) = cancelled || id != generation

    private fun connect(request: JSONObject, id: Int) {
        try {
            closeTunnel()
            if (server == null) {
                Libbox.setup(SetupOptions().apply {
                    basePath = filesDir.path
                    workingPath = filesDir.path
                    tempPath = cacheDir.path
                    fixAndroidStack = true
                    logMaxLines = 500
                })
                server = CommandServer(handler, platform).also { it.start() }
            }
            val prefs = PreferencesManager(this)
            val log = File(filesDir, "core.log").also { it.delete() }
            val settings = ConfigBuilder.Settings(
                prefs.get("dns", "1.1.1.1"),
                if (prefs.get("dns_custom") == "1") prefs.get("dns_url") else "",
                prefs.bypass.filter { it != packageName },
                log.path,
            )
            val dnsOnly = request.getString("mode") == "dns"
            var nodes = if (dnsOnly) JSONArray().put(JSONObject()) else request.getJSONArray("nodes")
            // Server yang terakhir berhasil dicoba lebih dulu
            val last = prefs.get("last_server")
            if (request.getString("mode") == "vpn") {
                val sorted = (0 until nodes.length()).map { nodes.getJSONObject(it) }
                    .sortedBy {
                        val config = it.optString("config")
                        // Lalu TCP 443, yang paling jarang diblokir operator seluler
                        val tcp = Regex("(?m)^proto\\s+tcp").containsMatchIn(config)
                        when {
                            config.hashCode().toString() == last -> 0
                            tcp && Regex("(?m)^remote\\s+\\S+\\s+443\\b").containsMatchIn(config) -> 1
                            tcp -> 2
                            else -> 3
                        }
                    }
                // Jika pengguna memilih server sendiri, pilihan itu tetap pertama
                if (!request.optBoolean("chosen")) nodes = JSONArray(sorted)
            }
            var lastError = "Tidak ada server"
            for (i in 0 until nodes.length()) {
                if (stale(id)) return
                val item = nodes.getJSONObject(i)
                val label = item.optString("label", "DNS")
                VpnState.set(VpnState.Phase.CONNECTING, "Mencoba $label (${i + 1}/${nodes.length()})…")
                try {
                    val node = if (dnsOnly) null else prepare(item)
                    server!!.startOrReloadService(ConfigBuilder.build(node, settings), OverrideOptions())
                    val info = verify(id) ?: error("tidak ada respons lewat tunnel")
                    if (stale(id)) return
                    failures = 0
                    if (request.getString("mode") == "vpn") prefs.set("last_server", item.optString("config").hashCode().toString())
                    VpnState.set(VpnState.Phase.ON, "Terhubung · $label · IP $info")
                    scheduleHealthCheck(request, id)
                    return
                } catch (e: Exception) {
                    lastError = e.message ?: e.javaClass.simpleName
                    AppLog.add("$label gagal: $lastError")
                    closeTunnel()
                }
            }
            if (!stale(id)) shutdown("Gagal: $lastError")
        } catch (e: Throwable) {
            if (!stale(id)) shutdown("Gagal: ${e.message}")
        }
    }

    /** Mengubah item request menjadi outbound/endpoint sing-box. */
    private fun prepare(item: JSONObject): JSONObject = when (item.getString("kind")) {
        "openvpn" -> ConfigBuilder.openVpn(item.getString("config"), item.optString("user"), item.optString("password"))
        "wireguard" -> ConfigBuilder.wireGuard(item.getString("config"))
        "proxy" -> ConfigBuilder.proxy(item.getString("host"), item.getInt("port"), item.getBoolean("socks"),
            item.optString("user"), item.optString("password"))
        else -> {
            var host = item.getString("host")
            var port = item.getInt("port")
            val method = item.getString("method")
            val useTls = method.contains("SNI")
            var payload = item.optString("payload")
            if (method.contains("WebSocket") && payload.isBlank()) {
                payload = "GET / HTTP/1.1[crlf]Host: [host][crlf]Upgrade: websocket[crlf]Connection: Upgrade[crlf][crlf]"
            }
            if (useTls || payload.isNotBlank()) {
                val ip = InetAddress.getByName(host).hostAddress!! // sebelum tunnel aktif
                relay = SshRelay(host, ip, port, useTls, item.optString("sni"), payload) { protect(it) }.also { it.start() }
                port = relay!!.localPort
                host = "127.0.0.1"
            }
            ConfigBuilder.ssh(host, port, item.getString("user"), item.getString("password"), item.optString("hostKey"))
        }
    }

    /** Aplikasi ini ikut lewat tunnel, jadi respons = tunnel benar-benar jalan. */
    private fun trace(): String? = runCatching {
        val c = URL("https://www.cloudflare.com/cdn-cgi/trace").openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        c.useCaches = false
        c.setRequestProperty("Connection", "close")
        try {
            c.inputStream.bufferedReader().readLines().first { it.startsWith("ip=") }.substring(3)
        } finally { c.disconnect() }
    }.getOrNull()

    private fun verify(id: Int): String? {
        val deadline = System.currentTimeMillis() + 20000
        Thread.sleep(1500)
        while (!stale(id) && System.currentTimeMillis() < deadline) {
            trace()?.let { return it }
            Thread.sleep(1500)
        }
        return null
    }

    private fun scheduleHealthCheck(request: JSONObject, id: Int) {
        worker.schedule({
            if (!stale(id)) {
                if (trace() != null) {
                    failures = 0
                    if (VpnState.text.startsWith("Koneksi bermasalah")) VpnState.set(VpnState.Phase.ON, "Terhubung kembali")
                    scheduleHealthCheck(request, id)
                } else if (++failures >= 3 && PreferencesManager(this).get("auto") == "1") {
                    VpnState.set(VpnState.Phase.CONNECTING, "Menyambung ulang…")
                    connect(request, id)
                } else {
                    if (failures == 3) VpnState.set(VpnState.Phase.ON, "Koneksi bermasalah, internet lewat tunnel tidak merespons")
                    else server?.resetNetwork()
                    scheduleHealthCheck(request, id)
                }
            }
        }, 20, TimeUnit.SECONDS)
    }

    private fun establish(options: TunOptions): Int {
        check(VpnService.prepare(this) == null) { "Izin VPN belum diberikan" }
        val builder = Builder().setSession("FreeNetwork").setMtu(options.mtu)
        if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false)
        val v4 = options.inet4Address.toList()
        val v6 = options.inet6Address.toList()
        (v4 + v6).forEach { builder.addAddress(it.address(), it.prefix()) }
        if (options.autoRoute) {
            if (options.dnsMode.value != Libbox.DNSModeDisabled) options.dnsServerAddress.toList().forEach { builder.addDnsServer(it) }
            if (v4.isNotEmpty()) builder.addRoute("0.0.0.0", 0)
            if (v6.isNotEmpty()) builder.addRoute("::", 0)
            options.excludePackage.toList().forEach { runCatching { builder.addDisallowedApplication(it) } }
        }
        val fd = builder.establish() ?: error("Android menolak membuat VPN")
        tun = fd
        return fd.fd
    }

    private fun closeTunnel() {
        runCatching { server?.closeService() }
        runCatching { tun?.close() }
        tun = null
        relay?.stop()
        relay = null
    }

    private fun shutdown(message: String) {
        cancelled = true
        VpnState.set(VpnState.Phase.OFF, message)
        if (!worker.isShutdown) worker.execute {
            if (!cancelled) return@execute
            closeTunnel()
            server?.close()
            server = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onRevoke() = shutdown("Izin VPN dicabut")

    override fun onDestroy() {
        cancelled = true
        VpnState.phase = VpnState.Phase.OFF
        worker.execute { closeTunnel(); server?.close(); server = null }
        worker.shutdown()
        super.onDestroy()
    }

    private fun showNotification() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("vpn", "Status koneksi", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, FreeVpnService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "vpn")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("FreeNetwork aktif")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Putuskan", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, notification)
    }
}
