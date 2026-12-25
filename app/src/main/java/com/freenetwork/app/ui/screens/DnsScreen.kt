package com.freenetwork.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.freenetwork.app.*

@Composable
fun DnsScreen(prefs: PreferencesManager) {
    var dns by remember { mutableStateOf(prefs.get("dns", "1.1.1.1")) }
    var custom by remember { mutableStateOf(prefs.get("dns_custom") == "1") }
    var url by remember { mutableStateOf(prefs.get("dns_url")) }
    fun save(key: String, value: String) { prefs.set(key, value); AppLog.add("DNS $key = $value") }

    val context = LocalContext.current
    val start = rememberStarter()

    ScreenColumn {
        Text("Pilihan ini juga dipakai saat VPN, SSH, atau Proxy tersambung. Sambungkan ulang setelah menggantinya.")
        Button({ start("dns", emptyList(), false) }) { Text("Aktifkan DNS saja") }
        OutlinedButton({ FreeVpnService.stop(context) }) { Text("Matikan") }
        StatusLine()
        listOf("Cloudflare" to "1.1.1.1", "Google" to "8.8.8.8", "Quad9" to "9.9.9.9", "AdGuard" to "94.140.14.14")
            .forEach { (name, ip) ->
                Card(onClick = { dns = ip; save("dns", ip) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(dns == ip, null)
                        Text("$name · $ip", Modifier.padding(start = 12.dp))
                    }
                }
            }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Custom DoH / DoT", Modifier.weight(1f))
            Switch(custom, { custom = it; save("dns_custom", if (it) "1" else "0") })
        }
        if (custom) Field("https://… atau tls://…", url) { url = it; prefs.set("dns_url", it) }
    }
}
