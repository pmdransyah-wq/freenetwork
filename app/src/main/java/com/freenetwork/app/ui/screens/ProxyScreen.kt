package com.freenetwork.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import androidx.compose.ui.unit.dp
import com.freenetwork.app.*
import kotlinx.coroutines.launch

@Composable
fun ProxyScreen(prefs: PreferencesManager) {
    var host by remember { mutableStateOf(prefs.get("proxy_host")) }
    var port by remember { mutableStateOf(prefs.get("proxy_port", "8080")) }
    var socks by remember { mutableStateOf(prefs.get("proxy_type") == "socks") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(prefs.get("proxy_user")) }
    var password by remember { mutableStateOf("") }
    val context = LocalContext.current
    val start = rememberStarter()

    ScreenColumn {
        Field("Host proxy", host) { host = it }
        Field("Port", port, number = true) { port = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!socks, { socks = false }, { Text("HTTP") })
            FilterChip(socks, { socks = true }, { Text("SOCKS5") })
        }
        Field("Username (opsional)", user) { user = it }
        Field("Password (opsional)", password, secret = true) { password = it }
        Button({
            val p = port.toIntOrNull()
            if (host.isBlank() || p == null || p !in 1..65535) { status = "Host/port tidak valid"; return@Button }
            prefs.set("proxy_host", host); prefs.set("proxy_port", port); prefs.set("proxy_user", user)
            prefs.set("proxy_type", if (socks) "socks" else "http")
            start("proxy", listOf(JSONObject().put("kind", "proxy").put("label", "Proxy $host").put("host", host.trim())
                .put("port", p).put("socks", socks).put("user", user).put("password", password)), true)
        }) { Text("Connect lewat proxy") }
        OutlinedButton({ FreeVpnService.stop(context) }) { Text("Disconnect") }
        StatusLine()
        OutlinedButton(enabled = !busy, onClick = {
            val p = port.toIntOrNull()
            if (host.isBlank() || p == null || p !in 1..65535) { status = "Host/port tidak valid"; return@OutlinedButton }
            prefs.set("proxy_host", host); prefs.set("proxy_port", port); prefs.set("proxy_type", if (socks) "socks" else "http")
            busy = true
            status = "Mengecek…"
            scope.launch {
                status = runCatching { NetTools.checkProxy(host.trim(), p, socks) }
                    .fold({ "ALIVE · $it ms" }, { "DEAD · ${it.message}" })
                AppLog.add("Proxy $host:$p $status")
                busy = false
            }
        }) { Text("Cek Status Proxy (tanpa password)") }
        Text(status)
    }
}
