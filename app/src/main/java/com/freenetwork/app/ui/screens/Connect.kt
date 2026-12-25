package com.freenetwork.app.ui.screens

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.freenetwork.app.*
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class Status(val phase: VpnState.Phase, val text: String)

@Composable
fun vpnStatus(): Status {
    var status by remember { mutableStateOf(Status(VpnState.phase, VpnState.text)) }
    LaunchedEffect(Unit) {
        while (true) {
            status = Status(VpnState.phase, VpnState.text)
            delay(500)
        }
    }
    return status
}

/** Minta izin VPN bila perlu, lalu jalankan service. */
@Composable
fun rememberStarter(): (String, List<JSONObject>, Boolean) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val request = pending
        pending = null
        if (it.resultCode == Activity.RESULT_OK && request != null) FreeVpnService.start(context, request)
        else AppLog.add("Izin VPN ditolak")
    }
    return { mode, nodes, chosen ->
        val request = JSONObject().put("chosen", chosen).put("mode", mode).put("nodes", JSONArray(nodes))
        val ask = VpnService.prepare(context)
        if (ask == null) FreeVpnService.start(context, request)
        else { pending = request; launcher.launch(ask) }
    }
}

@Composable
fun StatusLine() {
    Text(vpnStatus().text)
}
