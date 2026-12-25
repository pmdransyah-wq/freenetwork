package com.freenetwork.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.freenetwork.app.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun VpnScreen() {
    var servers by remember { mutableStateOf(emptyList<Server>()) }
    var selected by remember { mutableStateOf<Server?>(null) }
    var note by remember { mutableStateOf("Memuat server…") }
    var query by remember { mutableStateOf("") }
    var fastest by remember { mutableStateOf(false) }
    var imported by remember { mutableStateOf<String?>(null) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val status = vpnStatus()
    val start = rememberStarter()
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    fun load() = scope.launch {
        note = "Memuat server…"
        runCatching { ServerRepository.fetch() }
            .onSuccess { servers = it; note = if (it.isEmpty()) "Daftar masih kosong. Jalankan Actions > Update Server." else "${it.size} server" }
            .onFailure { note = "Gagal memuat server"; AppLog.add("Gagal memuat server: ${it.message}") }
    }
    LaunchedEffect(Unit) { load() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        }.onSuccess { imported = it; selected = null; AppLog.add("Config diimpor") }
            .onFailure { AppLog.add("Gagal impor: ${it.message}") }
    }

    /** Server pilihan dicoba dulu, lalu cadangan otomatis. */
    fun nodes(): List<JSONObject> {
        imported?.let {
            val kind = if (it.contains("[Interface]", true)) "wireguard" else "openvpn"
            return listOf(JSONObject().put("kind", kind).put("label", "config impor").put("config", it)
                .put("user", user).put("password", password))
        }
        return (listOfNotNull(selected) + servers.filter { it != selected }).take(8).mapNotNull { s ->
            runCatching {
                JSONObject().put("kind", "openvpn").put("label", s.country)
                    .put("config", String(android.util.Base64.decode(s.config, android.util.Base64.DEFAULT)))
            }.getOrNull()
        }
    }

    ScreenColumn {
        val off = status.phase == VpnState.Phase.OFF
        Button(
            onClick = {
                if (!off) FreeVpnService.stop(context)
                else nodes().let { if (it.isEmpty()) note = "Belum ada server. Muat ulang atau impor config." else start("vpn", it, selected != null) }
            },
            modifier = Modifier.size(140.dp).align(Alignment.CenterHorizontally),
            shape = CircleShape,
        ) { Icon(if (off) Icons.Default.PowerSettingsNew else Icons.Default.Stop, "Connect", Modifier.size(56.dp)) }
        Text(status.text, Modifier.align(Alignment.CenterHorizontally))
        if (status.phase == VpnState.Phase.ON) {
            val s = (now - VpnState.since).coerceAtLeast(0) / 1000
            Text("%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), Modifier.align(Alignment.CenterHorizontally))
        }
        Text("Dipilih: " + (selected?.let { "${it.country} (${it.ip})" } ?: if (imported != null) "config impor" else "otomatis"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ picker.launch(arrayOf("*/*")) }) { Text("Impor .ovpn/.conf") }
            OutlinedButton({ load() }) { Text("Muat ulang") }
        }
        if (imported != null) {
            Field("Username (jika diminta)", user) { user = it }
            Field("Password (jika diminta)", password, secret = true) { password = it }
            TextButton({ imported = null }) { Text("Hapus config impor") }
        }
        DiagnoseSection(servers)
        Field("Cari negara", query) { query = it }
        FilterChip(fastest, { fastest = !fastest }, { Text("Urutkan: kecepatan tertinggi") })
        Text(note)
        servers.filter { it.country.contains(query, true) }
            .sortedBy { if (fastest) -it.speed else it.ping.toDouble() }
            .forEach { s ->
                Card(onClick = { selected = if (selected == s) null else s; imported = null }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected == s, null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(s.country)
                            Text("${s.speed} Mbps · ping ${s.ping} ms · ${s.host}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
    }
}
