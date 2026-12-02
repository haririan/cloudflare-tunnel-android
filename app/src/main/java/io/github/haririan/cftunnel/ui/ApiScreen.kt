package io.github.haririan.cftunnel.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.haririan.cftunnel.api.Tunnel
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.TokenParser
import io.github.haririan.cftunnel.service.TunnelService
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra
import io.github.haririan.cftunnel.ui.theme.Mono
import kotlinx.coroutines.launch

val requiredPermissions = listOf(
    Triple("Account", "Cloudflare Tunnel · Edit", "Tunnels, connectors, private routes, virtual networks"),
    Triple("Zone", "DNS · Edit", "Automatic CNAME records for public hostnames"),
    Triple("Zone", "Zone · Read", "Pick the zone for a hostname"),
    Triple("Account", "Access: Apps and Policies · Edit", "Optional. Protect a hostname with Cloudflare Access"),
)

@Composable
fun ApiScreen(pad: PaddingValues, onOpenTunnel: (String, String) -> Unit) {
    LaunchedEffect(Unit) { ApiStore.init(); if (ApiStore.hasToken && ApiStore.tunnels.isEmpty()) ApiStore.refreshAll() }
    if (!ApiStore.hasToken) ApiConnect(pad) else ApiHome(pad, onOpenTunnel)
}

@Composable
private fun ApiConnect(pad: PaddingValues) {
    val ctx = LocalContext.current
    val x = LocalExtra.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = pad.calculateBottomPadding() + 24.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp, start = 4.dp)) {
                Text("Cloudflare API", style = MaterialTheme.typography.headlineSmall)
                Text("Optional · manage tunnels, hostnames and routes", style = MaterialTheme.typography.labelMedium, color = x.textFaint)
            }
            Spacer(Modifier.height(14.dp))
            GlowCard(accent = Brand.Sky) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Brand.Sky.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.VpnKey, null, tint = Brand.Sky)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Connect an API token", style = MaterialTheme.typography.titleMedium)
                        Text("Unlocks the full dashboard from your phone", style = MaterialTheme.typography.bodySmall, color = x.textDim)
                    }
                }
                Spacer(Modifier.height(14.dp))
                listOf("Create, rename and delete tunnels", "Public hostnames with automatic DNS", "Private network routes & virtual networks",
                    "Connector health and stale-connection cleanup", "Protect hostnames with Cloudflare Access").forEach {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Brand.Mint, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("API token") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), textStyle = TextStyle(fontFamily = Mono))
                Spacer(Modifier.height(10.dp))
                Row {
                    Button(onClick = { scope.launch { ApiStore.saveToken(token) } }, enabled = token.length >= 30, shape = RoundedCornerShape(12.dp)) { Text("Connect") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { Sys.open(ctx, "https://dash.cloudflare.com/profile/api-tokens") }) {
                        Text("Create token"); Spacer(Modifier.width(4.dp)); Icon(Icons.Rounded.OpenInNew, null, Modifier.size(16.dp))
                    }
                }
                ApiStore.error?.let { Text(it, color = Brand.Rose, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        item { SectionTitle("Token permissions") }
        item {
            GlowCard {
                requiredPermissions.forEachIndexed { i, (scope_, perm, why) ->
                    if (i > 0) Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Pill(scope_, if (scope_ == "Zone") Brand.Violet else Brand.Orange)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(perm, style = MaterialTheme.typography.titleSmall)
                            Text(why, style = MaterialTheme.typography.bodySmall, color = x.textDim)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("The token is encrypted with the Android Keystore and only sent to api.cloudflare.com.",
                    style = MaterialTheme.typography.bodySmall, color = x.textFaint)
            }
        }
    }
}

@Composable
private fun ApiHome(pad: PaddingValues, onOpenTunnel: (String, String) -> Unit) {
    val x = LocalExtra.current
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var pickAccount by remember { mutableStateOf(false) }
    val account = ApiStore.accounts.firstOrNull { it.id == ApiStore.accountId }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.statusBarsPadding().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text("Cloudflare API", style = MaterialTheme.typography.headlineSmall)
                    Text(account?.name ?: "Loading account…", style = MaterialTheme.typography.labelMedium, color = x.textFaint)
                }
                IconButton(onClick = { scope.launch { ApiStore.refreshAll() } }) { Icon(Icons.Rounded.Refresh, "Refresh") }
                IconButton(onClick = { ApiStore.forget() }) { Icon(Icons.AutoMirrored.Rounded.Logout, "Remove token") }
            }
            if (ApiStore.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape))
            ApiStore.error?.let { Spacer(Modifier.height(8.dp)); Banner(it, Brand.Rose, Icons.Rounded.ErrorOutline) }
        }
        if (ApiStore.accounts.size > 1) item {
            SettingRow(Icons.Rounded.Business, "Account", account?.name, Brand.Violet, onClick = { pickAccount = true })
        }
        item {
            GlowCard(Modifier.animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, null, tint = Brand.Mint); Spacer(Modifier.width(10.dp))
                    Text("Token permissions", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { ApiStore.checkPerms() } }) { Text(if (ApiStore.perms.isEmpty()) "Check" else "Re-check") }
                }
                ApiStore.perms.forEach { p ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (p.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, tint = if (p.ok) Brand.Mint else Brand.Rose, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.feature, style = MaterialTheme.typography.bodyMedium)
                            Text(if (p.ok) p.permission else "${p.permission} · ${p.detail}", style = MaterialTheme.typography.labelSmall,
                                color = x.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("Tunnels · ${ApiStore.tunnels.size}") {
                TextButton(onClick = { creating = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("New") }
            }
        }
        items(ApiStore.tunnels, key = { it.id }) { t -> RemoteTunnelRow(t) { onOpenTunnel(t.id, t.name) } }
        if (ApiStore.vnets.isNotEmpty()) {
            item { SectionTitle("Virtual networks · ${ApiStore.vnets.size}") }
            item {
                GlowCard {
                    ApiStore.vnets.forEach { v ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Dot(if (v.isDefault) Brand.Mint else Brand.Sky); Spacer(Modifier.width(10.dp))
                            Text(v.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (v.isDefault) Pill("default", Brand.Mint)
                        }
                    }
                }
            }
        }
    }

    if (creating) NameDialog("New tunnel", "Name", "", onDismiss = { creating = false }) { name ->
        creating = false
        scope.launch {
            ApiStore.run { api ->
                val (t, token) = api.createTunnel(ApiStore.accountId, name)
                (TokenParser.parse(token) as? TokenParser.Result.Ok)?.let { Profiles.upsert(Profiles.create(t.name, it.token)) }
            }
            ApiStore.refreshAll()
        }
    }
    if (pickAccount) AlertDialog(
        onDismissRequest = { pickAccount = false }, title = { Text("Choose account") },
        text = { Column { ApiStore.accounts.forEach { a ->
            Text(a.name, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                pickAccount = false; scope.launch { ApiStore.selectAccount(a.id) }
            }.padding(12.dp))
        } } },
        confirmButton = {}, containerColor = x.card,
    )
}

fun tunnelStatusColor(s: String) = when (s) {
    "healthy" -> Brand.Mint; "degraded" -> Brand.Amber; "down" -> Brand.Rose; else -> Color(0xFF6E7A92)
}

@Composable
private fun RemoteTunnelRow(t: Tunnel, onClick: () -> Unit) {
    val x = LocalExtra.current
    val onPhone = Profiles.all.value.any { it.tunnelId == t.id }
    GlowCard(onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(tunnelStatusColor(t.status), 10.dp, pulse = t.status == "healthy")
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${t.status.ifBlank { "inactive" }} · ${t.connections.size} conns · ${t.id.take(8)}", style = MaterialTheme.typography.labelSmall,
                    color = x.textFaint, fontFamily = Mono)
            }
            if (onPhone) { Pill("on phone", Brand.Orange); Spacer(Modifier.width(6.dp)) }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = x.textFaint)
        }
    }
}

@Composable
fun NameDialog(title: String, label: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { OutlinedTextField(v, { v = it }, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors()) },
        confirmButton = { TextButton(onClick = { onOk(v.trim()) }, enabled = v.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = LocalExtra.current.card,
    )
}

@Composable
fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange); Text(text, style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp)
    }
}

@Suppress("unused") private fun keepSvc() = TunnelService.Companion
