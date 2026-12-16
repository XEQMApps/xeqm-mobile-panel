package com.xeqm.panel.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeqm.panel.data.Health
import com.xeqm.panel.data.Node
import com.xeqm.panel.data.PairingLink
import com.xeqm.panel.data.Server
import com.xeqm.panel.data.Summary
import com.xeqm.panel.data.blocksToTime
import com.xeqm.panel.data.health
import com.xeqm.panel.data.networkText
import com.xeqm.panel.data.problems
import com.xeqm.panel.data.shortStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private sealed interface Screen {
    data object List : Screen
    data class Detail(val id: String) : Screen
    data object Add : Screen
}

@Composable
fun App(vm: MainViewModel) {
    XeqmTheme {
        var screen by remember { mutableStateOf<Screen>(Screen.List) }
        val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Refresh every minute while the app is open.
        LaunchedEffect(Unit) {
            while (true) {
                vm.refreshAll()
                delay(60_000)
            }
        }
        LaunchedEffect(vm.pendingLink) { if (vm.pendingLink != null) screen = Screen.Add }

        when (val s = screen) {
            Screen.List -> ServerList(vm, open = { screen = Screen.Detail(it.id) }, add = { screen = Screen.Add })
            is Screen.Detail -> {
                val server = vm.servers.firstOrNull { it.id == s.id }
                if (server == null) LaunchedEffect(s.id) { screen = Screen.List }
                else ServerDetail(vm, server, back = { screen = Screen.List })
            }
            Screen.Add -> AddServer(vm, back = { vm.pendingLink = null; screen = Screen.List })
        }
        if (screen != Screen.List) BackHandler { vm.pendingLink = null; screen = Screen.List }
    }
}

/* ------------------------------------------------------------------ server list */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerList(vm: MainViewModel, open: (Server) -> Unit, add: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("XEQM Panel") }, actions = {
            TextButton(onClick = add) { Text("Add server") }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Background checks") },
                        trailingIcon = { Switch(checked = vm.backgroundChecks, onCheckedChange = { vm.setBackground(it) }) },
                        onClick = { vm.setBackground(!vm.backgroundChecks) })
                }
            }
        })
    }) { pad ->
        PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = { vm.refreshAll() }, modifier = Modifier.padding(pad).fillMaxSize()) {
            if (vm.servers.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No servers yet", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("In your XEQM Node Panel, open Server > App access and make a key. Then scan its QR code with this phone's camera, or tap Add server and paste the link.",
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = add) { Text("Add server") }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                    items(vm.servers, key = { it.id }) { s -> ServerCard(s, vm.loaded[s.id], onClick = { open(s) }) }
                }
            }
        }
    }
}

@Composable
private fun ServerCard(server: Server, l: Loaded?, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(server.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sum = l?.summary
                val bad = sum?.problems()?.size ?: 0
                when {
                    l == null -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    l.error != null && sum == null -> Pill("Unreachable", Health.BAD)
                    bad > 0 -> Pill("$bad problem${if (bad > 1) "s" else ""}", Health.BAD)
                    else -> Pill("OK", Health.OK)
                }
            }
            l?.summary?.let { s ->
                Spacer(Modifier.height(10.dp))
                MiniGrid(s.nodes)
                Spacer(Modifier.height(8.dp))
                val running = s.nodes.count { it.container == "running" }
                val active = s.nodes.count { it.network == "ACTIVE" }
                val lowest = s.nodes.mapNotNull { if (it.network == "ACTIVE") it.downtimeBlocks else null }.minOrNull()
                Text("$running running · $active active" + (lowest?.let { " · lowest downtime %,d".format(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            l?.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = Health.BAD.color())
            }
        }
    }
}

@Composable
private fun MiniGrid(nodes: List<Node>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        nodes.forEach { Box(Modifier.size(14.dp).clip(CircleShape).background(it.health().color())) }
    }
}

@Composable
private fun Pill(text: String, h: Health) {
    Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(h.color()).padding(horizontal = 10.dp, vertical = 3.dp))
}

/* ------------------------------------------------------------------ one server */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerDetail(vm: MainViewModel, server: Server, back: () -> Unit) {
    val l = vm.loaded[server.id]
    var node by remember { mutableStateOf<Node?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(server.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { TextButton(onClick = back) { Text("←", fontSize = 22.sp) } },
            actions = {
                Box {
                    TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 20.sp) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Remove server") }, onClick = { menu = false; confirmRemove = true })
                    }
                }
            })
    }) { pad ->
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = {
            refreshing = true
            vm.refresh(server).invokeOnCompletion { refreshing = false }
        }, modifier = Modifier.padding(pad).fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                val s = l?.summary
                if (l?.error != null) item { Banner(l.error, Health.BAD) }
                if (s == null) {
                    item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { if (l?.error == null) CircularProgressIndicator() } }
                    return@LazyColumn
                }
                item { Header(s, l.at) }
                if (s.alertsNow.isNotEmpty()) item { ListCard("Alerts now", s.alertsNow, Health.BAD) }
                if (!s.networkOk && s.networkError.isNotBlank()) item { Banner(s.networkError, Health.WARN) }
                item { NodeGrid(s.nodes, onTap = { node = it }) }
                s.master?.let { m -> item { MasterCard(m.container, m.height, m.target, m.synced, m.peers) } }
                s.rewards?.let { r -> if (r.perNodeDay != null) item { RewardsCard(r.perNodeDay, s.nodes.count { it.network == "ACTIVE" }, r.activeNodes) } }
                if (s.alertsRecent.isNotEmpty()) item { ListCard("Alerts in the last 24 hours", s.alertsRecent.sortedDescending().map(::alertLine), null) }
            }
        }
    }
    node?.let { NodeDialog(it) { node = null } }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("Remove ${server.name}?") },
        text = { Text("The app forgets this server and its key. Also revoke the key in the panel (Server > App access) so it cannot be used again.") },
        confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removeServer(server); back() }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } })
}

@Composable
private fun Header(s: Summary, at: Long) {
    Column {
        Text("Panel ${s.version} · updated ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (s.busy.isNotBlank()) Text("Busy: ${s.busy}", style = MaterialTheme.typography.bodySmall, color = Health.WARN.color())
    }
}

@Composable
private fun Banner(text: String, h: Health) {
    Card(colors = CardDefaults.cardColors(containerColor = h.color().copy(alpha = 0.15f))) {
        Text(text, Modifier.padding(12.dp).fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun NodeGrid(nodes: List<Node>, onTap: (Node) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        nodes.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { n -> NodeTile(n, Modifier.weight(1f)) { onTap(n) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text("Numbers are the allowed downtime in blocks (1 block = 1 minute, 2,880 = 48 hours). Tap a node for details.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NodeTile(n: Node, modifier: Modifier, onClick: () -> Unit) {
    val h = n.health()
    Card(modifier.aspectRatio(1.25f).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = h.color().copy(alpha = if (h == Health.IDLE) 0.10f else 0.18f))) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(h.color()))
                Spacer(Modifier.size(6.dp))
                Text("%02d".format(n.n), fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            Text(n.shortStatus(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NodeDialog(n: Node, close: () -> Unit) {
    AlertDialog(onDismissRequest = close, confirmButton = { TextButton(onClick = close) { Text("Close") } },
        title = { Text("Node ${"%02d".format(n.n)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Fact("Container", n.container)
                Fact("Network", networkText(n.network))
                n.downtimeBlocks?.let { Fact("Allowed downtime", "%,d blocks (%s)".format(it, blocksToTime(it))) }
                Fact("Synced", if (n.synced) "Yes" else if (n.syncNote.isNotBlank()) "No: ${n.syncNote}" else "No")
                if (n.height != null) Fact("Height", "%,d".format(n.height) + (n.target?.let { " of %,d".format(it) } ?: ""))
                n.peers?.let { Fact("Peers", it.toString()) }
                Fact("Session Router", n.sessionRouter)
                if (n.container == "running" && !n.answering) Fact("Note", "The node is busy and did not answer; the height shown is the last one seen.")
            }
        })
}

@Composable
private fun Fact(label: String, value: String) {
    Row {
        Text(label, Modifier.weight(0.45f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.55f))
    }
}

@Composable
private fun MasterCard(container: String, height: Long?, target: Long?, synced: Boolean, peers: Int?) {
    val h = when {
        container != "running" -> Health.IDLE
        synced -> Health.OK
        else -> Health.WARN
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Master", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Pill(if (container != "running") container.replaceFirstChar { it.uppercase() } else if (synced) "Synced" else "Syncing", h)
            }
            if (height != null) Fact("Height", "%,d".format(height) + (target?.let { " of %,d".format(it) } ?: ""))
            peers?.let { Fact("Peers", it.toString()) }
        }
    }
}

@Composable
private fun RewardsCard(perNodeDay: Double, activeHere: Int, activeNetwork: Double?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Rewards (estimate)", style = MaterialTheme.typography.titleMedium)
            Fact("Per node per day", "%,.2f XEQM".format(perNodeDay))
            Fact("This server per day", "%,.2f XEQM".format(perNodeDay * activeHere) + " ($activeHere active)")
            Fact("This server per 30 days", "%,.0f XEQM".format(perNodeDay * activeHere * 30))
            activeNetwork?.let { Fact("Active nodes on the network", "%,.0f".format(it)) }
        }
    }
}

@Composable
private fun ListCard(title: String, lines: List<String>, h: Health?) {
    Card(Modifier.fillMaxWidth(), colors = if (h != null) CardDefaults.cardColors(containerColor = h.color().copy(alpha = 0.15f)) else CardDefaults.cardColors()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            lines.forEachIndexed { i, line ->
                if (i > 0) HorizontalDivider()
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** "2026-12-15T09:41:55 sn05 was restarted." -> "2026-12-15 09:41  sn05 was restarted." (newest first, sorted by the time) */
private fun alertLine(line: String): String =
    Regex("""^(\d{4}-\d\d-\d\d)T(\d\d:\d\d):\d\d\s+(.*)$""").find(line)?.destructured?.let { (d, t, text) -> "$d $t  $text" } ?: line

/* ------------------------------------------------------------------ add a server */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddServer(vm: MainViewModel, back: () -> Unit) {
    var link by rememberSaveable { mutableStateOf(vm.pendingLink ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val clip = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val fromCamera = vm.pendingLink != null
    Scaffold(topBar = {
        TopAppBar(title = { Text("Add server") }, navigationIcon = { TextButton(onClick = back) { Text("←", fontSize = 22.sp) } })
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (fromCamera) {
                // From the camera: show where the key goes, not the key itself.
                val p = remember(link) { runCatching { PairingLink.parse(link) }.getOrNull() }
                Text("Add this server from the QR code you scanned?", style = MaterialTheme.typography.titleMedium)
                if (p != null) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(p.url, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("The QR code is not a pairing link from the XEQM Node Panel.", color = Health.BAD.color())
                }
            } else {
                Text("1. In your XEQM Node Panel, open Server > App access and make a key for this phone.")
                Text("2. Scan the QR code with this phone's camera app: it opens here. Or copy the pairing link and paste it below.")
                OutlinedTextField(value = link, onValueChange = { link = it; error = null }, label = { Text("Pairing link") },
                    placeholder = { Text("xeqmpanel://pair?…") }, singleLine = false, maxLines = 4,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!fromCamera) OutlinedButton(onClick = {
                    scope.launch {
                        clip.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.let { link = it.toString().trim(); error = null }
                    }
                }) { Text("Paste") }
                Button(enabled = !busy && link.isNotBlank(), onClick = {
                    busy = true; error = null
                    vm.addServer(link) { e -> busy = false; if (e == null) back() else error = e }
                }) { Text(if (busy) "Checking…" else "Add server") }
            }
            error?.let { Text(it, color = Health.BAD.color()) }
            Text("The key can only read this server's status. It cannot start or stop nodes, change settings, or see keys.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
