package com.freenetwork.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.freenetwork.app.AppLog
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun LogsScreen() {
    val clipboard = LocalClipboardManager.current
    val core = File(LocalContext.current.filesDir, "core.log")
    var lines by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) {
        while (true) {
            val engine = runCatching {
                core.useLines { all ->
                    // Buang baris berulang agar pesan dari server VPN tetap terlihat
                    all.filterNot { "inbound DNS packet" in it || "search process" in it || "dns:" in it || "process DNS" in it }
                        .toList().takeLast(150)
                }.map { it.replace(Regex("\u001B\\[[0-9;]*m"), "") }
            }.getOrDefault(emptyList())
            lines = AppLog.snapshot() + engine
            delay(1000)
        }
    }
    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ AppLog.clear(); runCatching { core.writeText("") } }) { Text("Clear Log") }
            OutlinedButton({ clipboard.setText(AnnotatedString(lines.joinToString("\n"))) }) { Text("Copy Log") }
        }
        lines.forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
    }
}
