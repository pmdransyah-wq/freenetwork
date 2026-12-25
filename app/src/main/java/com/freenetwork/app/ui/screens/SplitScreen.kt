package com.freenetwork.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.freenetwork.app.PreferencesManager

@Composable
fun SplitScreen(prefs: PreferencesManager) {
    val pm = LocalContext.current.packageManager
    val apps = remember {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != "com.freenetwork.app" }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    var bypass by remember { mutableStateOf(prefs.bypass) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item { Text("Aktif = lewat tunnel, mati = bypass. Sambungkan ulang setelah mengubah.") }
        items(apps, key = { it.first }) { (id, name) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Switch(id !in bypass, { on -> bypass = if (on) bypass - id else bypass + id; prefs.bypass = bypass })
            }
        }
    }
}
