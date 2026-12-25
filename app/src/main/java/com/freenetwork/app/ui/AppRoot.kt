package com.freenetwork.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.freenetwork.app.PreferencesManager
import com.freenetwork.app.ui.screens.*
import kotlinx.coroutines.launch

/** Lima yang pertama tampil di bottom bar. */
enum class Page(val title: String, val short: String, val icon: ImageVector) {
    VPN("VPN", "VPN", Icons.Default.Shield),
    SSH("SSH", "SSH", Icons.Default.Terminal),
    PROXY("Proxy", "Proxy", Icons.Default.Hub),
    DNS("DNS", "DNS", Icons.Default.Dns),
    SPEED("Speed Test", "Speed", Icons.Default.Speed),
    SPLIT("Split Tunneling", "Split", Icons.Default.CallSplit),
    LOGS("Logs", "Logs", Icons.Default.Article),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(prefs: PreferencesManager) {
    var page by rememberSaveable { mutableStateOf(Page.VPN) }
    var auto by remember { mutableStateOf(prefs.get("auto") == "1") }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(280.dp)) {
                Text("FreeNetwork", Modifier.padding(24.dp), color = Red, style = MaterialTheme.typography.headlineSmall)
                Page.entries.forEach { item ->
                    NavigationDrawerItem(
                        label = { Text(item.title) },
                        icon = { Icon(item.icon, null) },
                        selected = item == page,
                        onClick = { page = item; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.padding(24.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-Reconnect")
                        Text("Sambung ulang jika putus", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(auto, { auto = it; prefs.set("auto", if (it) "1" else "0") })
                }
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("FreeNetwork · ${page.title}") },
                    navigationIcon = {
                        IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Menu") }
                    },
                )
            },
            bottomBar = { GlassBottomBar(page) { page = it } },
        ) { padding ->
            Box(Modifier.padding(padding).imePadding().fillMaxSize()) {
                when (page) {
                    Page.VPN -> VpnScreen()
                    Page.SSH -> SshScreen(prefs)
                    Page.PROXY -> ProxyScreen(prefs)
                    Page.DNS -> DnsScreen(prefs)
                    Page.SPEED -> SpeedScreen()
                    Page.SPLIT -> SplitScreen(prefs)
                    Page.LOGS -> LogsScreen()
                }
            }
        }
    }
}
