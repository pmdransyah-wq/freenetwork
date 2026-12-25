package com.freenetwork.app.ui.screens

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import com.freenetwork.app.*

@Composable
fun SshScreen(prefs: PreferencesManager) {
    var host by remember { mutableStateOf(prefs.get("ssh_host")) }
    var port by remember { mutableStateOf(prefs.get("ssh_port", "22")) }
    var user by remember { mutableStateOf(prefs.get("ssh_user")) }
    var password by remember { mutableStateOf("") } // sengaja tidak disimpan
    var method by remember { mutableStateOf(prefs.get("ssh_method", "SSH Direct")) }
    var sni by remember { mutableStateOf(prefs.get("ssh_sni")) }
    var payload by remember { mutableStateOf(prefs.get("ssh_payload")) }
    var hostKey by remember { mutableStateOf(prefs.get("ssh_hostkey")) }
    var error by remember { mutableStateOf("") }
    val context = LocalContext.current
    val start = rememberStarter()

    ScreenColumn {
        Field("Host / IP", host) { host = it }
        Field("Port (22/443/80)", port, number = true) { port = it }
        Field("Username", user) { user = it }
        Field("Password", password, secret = true) { password = it }
        listOf("SSH Direct", "SSH + SSL/TLS (SNI)", "SSH + WebSocket").forEach {
            FilterChip(method == it, { method = it }, { Text(it) })
        }
        if (method.contains("SNI")) Field("SNI", sni) { sni = it }
        OutlinedTextField(payload, { payload = it }, label = { Text("Payload kustom") }, minLines = 3)
        Field("Host Key (opsional, disarankan)", hostKey) { hostKey = it }
        Button({
            val number = port.toIntOrNull()
            if (host.isBlank() || user.isBlank() || number == null || number !in 1..65535) {
                error = "Isi host, port, dan username dengan benar"
                return@Button
            }
            error = ""
            listOf("ssh_host" to host, "ssh_port" to port, "ssh_user" to user, "ssh_method" to method,
                "ssh_sni" to sni, "ssh_payload" to payload, "ssh_hostkey" to hostKey).forEach { prefs.set(it.first, it.second) }
            start("ssh", listOf(JSONObject().put("kind", "ssh").put("label", "SSH $host").put("host", host.trim())
                .put("port", number).put("user", user).put("password", password).put("method", method)
                .put("sni", sni).put("payload", payload).put("hostKey", hostKey)), true)
        }) { Text("Simpan & Connect") }
        OutlinedButton({ FreeVpnService.stop(context) }) { Text("Disconnect") }
        if (error.isNotEmpty()) Text(error)
        StatusLine()
    }
}
