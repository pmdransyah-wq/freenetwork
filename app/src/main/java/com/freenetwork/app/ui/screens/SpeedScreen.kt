package com.freenetwork.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.freenetwork.app.*
import com.freenetwork.app.ui.Red
import kotlinx.coroutines.launch

@Composable
fun SpeedScreen() {
    var value by remember { mutableStateOf(0f) }
    var stage by remember { mutableStateOf("Siap") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sweep by animateFloatAsState((value / 100f).coerceIn(0f, 1f) * 270f, label = "gauge")

    ScreenColumn {
        Box(Modifier.size(240.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                val line = Stroke(18.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color(0xFFE2E8F0), 135f, 270f, false, style = line)
                drawArc(Red, 135f, sweep, false, style = line)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%.1f".format(value), style = MaterialTheme.typography.displayMedium)
                Text("Mbps")
                Text(stage)
            }
        }
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true
            value = 0f
            result = ""
            scope.launch {
                runCatching {
                    stage = "Ping & Jitter"
                    val (ping, jitter) = NetTools.ping()
                    result = "Ping $ping ms · Jitter $jitter ms"
                    stage = "Download"
                    val down = NetTools.download()
                    value = down.toFloat()
                    result += "\nDownload %.1f Mbps".format(down)
                    stage = "Upload"
                    val up = NetTools.upload()
                    value = up.toFloat()
                    result += "\nUpload %.1f Mbps".format(up)
                }.onSuccess { stage = "Selesai" }.onFailure { stage = "Gagal"; result += "\n${it.message}" }
                AppLog.add("Speed test: ${result.replace("\n", ", ")}")
                busy = false
            }
        }) { Text("Mulai Tes Kecepatan") }
        Text(result)
        Text("Satu tes memakai sekitar 14 MB kuota.", style = MaterialTheme.typography.bodySmall)
    }
}
