package com.freenetwork.app.ui.screens

import android.util.Base64
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.freenetwork.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DiagnoseSection(servers: List<Server>) {
    var report by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    OutlinedButton(enabled = !busy, onClick = {
        if (VpnState.phase != VpnState.Phase.OFF) { report = "Putuskan VPN dulu, lalu ulangi."; return@OutlinedButton }
        busy = true
        report = "Memeriksa ${servers.size} server, tunggu sekitar 1 menit…"
        scope.launch {
            report = withContext(Dispatchers.IO) {
                val control = "Internet (google.com:443): " + Diagnose.tcpOpen("www.google.com", 443)
                val results = servers.map { s ->
                    async {
                        val t = runCatching { Diagnose.target(String(Base64.decode(s.config, Base64.DEFAULT))) }.getOrNull()
                        if (t == null) "${s.country}: config tidak terbaca"
                        else "${s.country} ${t.first}:${t.second} ${if (t.third) "TCP" else "UDP"} -> " +
                            Diagnose.openVpn(t.first, t.second, t.third)
                    }
                }.awaitAll()
                (listOf("FreeNetwork ${BuildConfig.VERSION_NAME}, ${servers.size} server", control) + results).joinToString("\n")
            }
            busy = false
        }
    }) { Text("Diagnosa koneksi") }
    if (report.isNotEmpty()) {
        Text(report, style = MaterialTheme.typography.bodySmall)
        TextButton({ clipboard.setText(AnnotatedString(report)) }) { Text("Salin hasil") }
    }
}
