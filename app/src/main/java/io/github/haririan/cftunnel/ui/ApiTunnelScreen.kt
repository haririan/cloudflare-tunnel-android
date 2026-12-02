package io.github.haririan.cftunnel.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.haririan.cftunnel.api.Ingress
import io.github.haririan.cftunnel.api.str
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.TokenParser
import io.github.haririan.cftunnel.service.TunnelService
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra
import io.github.haririan.cftunnel.ui.theme.Mono
import kotlinx.coroutines.launch

@Composable
fun ApiTunnelScreen(tunnelId: String, name: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val x = LocalExtra.current
    val scope = rememberCoroutineScope()
    val tunnel = ApiStore.tunnels.firstOrNull { it.id == tunnelId }
    val d = ApiStore.details[tunnelId] ?: TunnelDetail()
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var addHost by remember { mutableStateOf<Ingress?>(null) }
    var addRoute by remember { mutableStateOf(false) }
    var protect by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tunnelId) { if (!d.loaded) ApiStore.loadDetail(tunnelId) }
    val acc = ApiStore.accountId

    Column(Modifier.fillMaxSize()) {
        TopBar(tunnel?.name ?: name, onBack) {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Run on this phone") }, leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, null) }, onClick = {
                    menu = false
                    scope.launch {
                        ApiStore.run { api ->
                            val tok = api.tunnelToken(acc, tunnelId)
                            (TokenParser.parse(tok) as? TokenParser.Result.Ok)?.let { ok ->
                                val existing = Profiles.all.value.firstOrNull { it.tunnelId == tunnelId }
                                val p = Profiles.create(tunnel?.name ?: name, ok.token, existing)
                                Profiles.upsert(p); TunnelService.start(ctx, p.id)
                            }
                        }
                    }
                })
                DropdownMenuItem({ Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, onClick = { menu = false; renaming = true })
                DropdownMenuItem({ Text("Delete tunnel", color = Brand.Rose) }, leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = Brand.Rose) },
                    onClick = { menu = false; deleting = true })
            }
        }
        if (ApiStore.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 18.dp))
        Column(Modifier.padding(horizontal = 18.dp)) {
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill((tunnel?.status ?: "unknown").ifBlank { "inactive" }, tunnelStatusColor(tunnel?.status.orEmpty()))
                Pill(tunnelId.take(13) + "…", x.textDim)
                Pill(if (tunnel?.configSrc == "local") "local config" else "remote config", Brand.Sky)
            }
            Spacer(Modifier.height(8.dp))
            Segmented(listOf(0 to "Hostnames", 1 to "Routes", 2 to "Connectors", 3 to "Access"), tab, { tab = it })
        }
        AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab", modifier = Modifier.weight(1f)) { t ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (t) {
                    0 -> {
                        if (d.ingress.isEmpty() && d.loaded) Empty("No public hostnames yet.")
                        d.ingress.forEach { r ->
                            GlowCard(onClick = { addHost = r }, padding = 16.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Language, null, tint = Brand.Orange); Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(r.hostname + r.path.let { if (it.isBlank()) "" else "/$it" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("→ ${r.service}", style = MaterialTheme.typography.bodySmall, fontFamily = Mono, color = x.textDim)
                                    }
                                    if (d.access.any { it.domain.substringBefore('/') == r.hostname }) Icon(Icons.Rounded.Lock, "Protected", tint = Brand.Mint, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        TextButton(onClick = { addHost = Ingress("", "", "http://localhost:8080") }) {
                            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Add public hostname")
                        }
                    }
                    1 -> {
                        if (d.routes.isEmpty() && d.loaded) Empty("No private network routes. Add a CIDR to reach devices behind this phone with WARP.")
                        d.routes.forEach { r ->
                            GlowCard(padding = 16.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lan, null, tint = Brand.Violet); Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(r.network, style = MaterialTheme.typography.titleSmall, fontFamily = Mono)
                                        val vn = ApiStore.vnets.firstOrNull { it.id == r.vnetId }?.name
                                        Text(listOfNotNull(r.comment.ifBlank { null }, vn).joinToString(" · ").ifBlank { "default network" },
                                            style = MaterialTheme.typography.bodySmall, color = x.textDim)
                                    }
                                    IconButton(onClick = { scope.launch { ApiStore.run { it.deleteRoute(acc, r.id) }; ApiStore.loadDetail(tunnelId) } }) {
                                        Icon(Icons.Rounded.DeleteOutline, "Delete", tint = x.textFaint)
                                    }
                                }
                            }
                        }
                        TextButton(onClick = { addRoute = true }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Add route") }
                    }
                    2 -> {
                        if (d.connectors.isEmpty() && d.loaded) Empty("No connector is running for this tunnel.")
                        d.connectors.forEach { c ->
                            GlowCard(padding = 16.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Router, null, tint = Brand.Sky); Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("${c.arch.ifBlank { "connector" }} · ${c.version}", style = MaterialTheme.typography.titleSmall)
                                        Text(c.conns.joinToString(" ") { it.str("colo_name") }.ifBlank { c.id.take(8) },
                                            style = MaterialTheme.typography.bodySmall, color = x.textDim, fontFamily = Mono)
                                    }
                                    Pill("${c.conns.size} links", if (c.conns.isNotEmpty()) Brand.Mint else Brand.Amber)
                                }
                            }
                        }
                        TextButton(onClick = { scope.launch { ApiStore.run { it.cleanupConnections(acc, tunnelId) }; ApiStore.loadDetail(tunnelId) } }) {
                            Icon(Icons.Rounded.CleaningServices, null); Spacer(Modifier.width(6.dp)); Text("Clean up stale connections")
                        }
                    }
                    else -> {
                        Text("Put Cloudflare Access login in front of a hostname. Only the emails or domains you allow can open it.",
                            style = MaterialTheme.typography.bodySmall, color = x.textDim)
                        d.ingress.forEach { r ->
                            val app = d.access.firstOrNull { it.domain.substringBefore('/') == r.hostname }
                            GlowCard(padding = 16.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lock, null, tint = if (app != null) Brand.Mint else x.textFaint); Spacer(Modifier.width(12.dp))
                                    Text(r.hostname, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    if (app != null) TextButton(onClick = { scope.launch { ApiStore.run { it.deleteAccessApp(acc, app.id) }; ApiStore.loadDetail(tunnelId) } }) { Text("Remove", color = Brand.Rose) }
                                    else TextButton(onClick = { protect = r.hostname }) { Text("Protect") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    addHost?.let { init ->
        HostDialog(init, onDismiss = { addHost = null }, onDelete = if (init.hostname.isNotBlank()) ({
            addHost = null
            scope.launch {
                ApiStore.run { api ->
                    api.putIngress(acc, tunnelId, d.ingress.filterNot { it.hostname == init.hostname && it.path == init.path })
                    api.zoneFor(init.hostname, ApiStore.zones)?.let { z -> api.deleteTunnelCname(z, init.hostname, tunnelId) }
                }
                ApiStore.loadDetail(tunnelId)
            }
        }) else null) { rule, dns ->
            addHost = null
            scope.launch {
                ApiStore.run { api ->
                    val others = d.ingress.filterNot { it.hostname == init.hostname && it.path == init.path }
                    api.putIngress(acc, tunnelId, others + rule.copy(extra = init.extra))
                    if (dns) {
                        val z = api.zoneFor(rule.hostname, ApiStore.zones) ?: error("No zone in this account matches ${rule.hostname}")
                        api.upsertTunnelCname(z, rule.hostname, tunnelId)
                    }
                }
                ApiStore.loadDetail(tunnelId)
            }
        }
    }
    if (addRoute) RouteDialog(onDismiss = { addRoute = false }) { cidr, comment, vnet ->
        addRoute = false
        scope.launch { ApiStore.run { it.addRoute(acc, tunnelId, cidr, comment, vnet) }; ApiStore.loadDetail(tunnelId) }
    }
    protect?.let { host ->
        NameDialog("Protect $host", "Allowed emails or @domains, comma separated", "", onDismiss = { protect = null }) { v ->
            protect = null
            val items = v.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            scope.launch {
                ApiStore.run { it.protectWithAccess(acc, host, items.filter { s -> !s.startsWith("@") }, items.filter { s -> s.startsWith("@") }.map { s -> s.drop(1) }) }
                ApiStore.loadDetail(tunnelId)
            }
        }
    }
    if (renaming) NameDialog("Rename tunnel", "Name", tunnel?.name ?: name, onDismiss = { renaming = false }) { n ->
        renaming = false
        scope.launch { ApiStore.run { it.renameTunnel(acc, tunnelId, n) }; ApiStore.refreshAll() }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete tunnel?") },
        text = { Text("This permanently deletes the tunnel from your Cloudflare account and cleans up its connections. DNS records are not removed.") },
        confirmButton = { TextButton(onClick = {
            deleting = false
            scope.launch {
                Profiles.all.value.filter { it.tunnelId == tunnelId }.forEach { TunnelService.stop(ctx, it.id); Profiles.delete(it.id) }
                ApiStore.run { it.deleteTunnel(acc, tunnelId) }; ApiStore.refreshAll(); onBack()
            }
        }) { Text("Delete", color = Brand.Rose) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        containerColor = x.card,
    )
}

@Composable
private fun Empty(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.textFaint, modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
private fun HostDialog(init: Ingress, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Ingress, Boolean) -> Unit) {
    var host by remember { mutableStateOf(init.hostname) }
    var path by remember { mutableStateOf(init.path) }
    var service by remember { mutableStateOf(init.service) }
    var noTls by remember { mutableStateOf(init.noTlsVerify) }
    var hostHeader by remember { mutableStateOf(init.httpHostHeader) }
    var dns by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (init.hostname.isBlank()) "Public hostname" else "Edit hostname") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(host, { host = it.trim() }, label = { Text("Hostname") }, placeholder = { Text("app.example.com") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(path, { path = it.trim() }, label = { Text("Path (optional)") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(service, { service = it.trim() }, label = { Text("Service") }, placeholder = { Text("http://localhost:8080") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(hostHeader, { hostHeader = it.trim() }, label = { Text("HTTP Host header (optional)") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                CheckRow("No TLS verify (self-signed origin)", noTls) { noTls = it }
                CheckRow("Create / update DNS CNAME", dns) { dns = it }
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete hostname", color = Brand.Rose) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(Ingress(host, path, service, noTls, hostHeader), dns) }, enabled = host.contains('.') && service.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = LocalExtra.current.card,
    )
}

@Composable
private fun RouteDialog(onDismiss: () -> Unit, onSave: (String, String, String?) -> Unit) {
    var cidr by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var vnet by remember { mutableStateOf<String?>(ApiStore.vnets.firstOrNull { it.isDefault }?.id) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Private network route") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(cidr, { cidr = it.trim() }, label = { Text("CIDR") }, placeholder = { Text("192.168.1.0/24") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(comment, { comment = it }, label = { Text("Comment") }, singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp))
                if (ApiStore.vnets.size > 1) {
                    Text("Virtual network", style = MaterialTheme.typography.labelLarge)
                    ApiStore.vnets.forEach { v -> CheckRow(v.name, vnet == v.id) { vnet = v.id } }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(cidr, comment, vnet) }, enabled = cidr.contains('/')) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = LocalExtra.current.card,
    )
}
