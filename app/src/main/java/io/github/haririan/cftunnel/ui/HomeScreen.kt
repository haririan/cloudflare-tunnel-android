package io.github.haririan.cftunnel.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.haririan.cftunnel.core.Phase
import io.github.haririan.cftunnel.core.Profile
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.TunnelRegistry
import io.github.haririan.cftunnel.core.TunnelStatus
import io.github.haririan.cftunnel.service.TunnelService
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra
import io.github.haririan.cftunnel.ui.theme.Mono
import kotlinx.coroutines.delay

object Sys {
    var previewBatteryOk: Boolean? = null

    fun batteryOptimized(ctx: Context): Boolean {
        previewBatteryOk?.let { return !it }
        if (Build.VERSION.SDK_INT < 23) return false
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return !pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    @SuppressLint("BatteryLife")
    fun requestBatteryExemption(ctx: Context) {
        if (Build.VERSION.SDK_INT < 23) return
        runCatching {
            ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
        }.onFailure {
            runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    fun open(ctx: Context, url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun share(ctx: Context, text: String, subject: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject)
        runCatching { ctx.startActivity(Intent.createChooser(i, subject)) }
    }
}

@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val inspection = LocalInspectionMode.current
    LaunchedEffect(Unit) { if (!inspection) while (true) { delay(1000); now = System.currentTimeMillis() } }
    return now
}

@Composable
fun HomeScreen(pad: PaddingValues, onAdd: () -> Unit, onEdit: (String) -> Unit) {
    val ctx = LocalContext.current
    val profiles by Profiles.all.collectAsState()
    val states by TunnelRegistry.states.collectAsState()
    val now = rememberNow()
    var batteryWarn by remember { mutableStateOf(Sys.batteryOptimized(ctx)) }

    val running = profiles.filter { (states[it.id]?.phase ?: Phase.STOPPED) != Phase.STOPPED }
    val up = running.count { states[it.id]?.phase == Phase.CONNECTED }
    val overall = when {
        running.isEmpty() -> Phase.STOPPED
        running.any { states[it.id]?.phase == Phase.ERROR } && up == 0 -> Phase.ERROR
        up == running.size -> Phase.CONNECTED
        else -> Phase.RECONNECTING
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 0.dp, bottom = pad.calculateBottomPadding() + 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo(42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Cloudflare Tunnel", style = MaterialTheme.typography.titleLarge)
                        Text("for Android", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.textFaint)
                    }
                    if (running.isNotEmpty()) IconButton(onClick = { TunnelService.stopAll(ctx) }) {
                        Icon(Icons.Rounded.PowerSettingsNew, "Disconnect all", tint = LocalExtra.current.textDim)
                    }
                }
            }
            item { HeroCard(overall, up, running.size, profiles.size, running.sumOf { states[it.id]?.connections ?: 0 },
                running.flatMap { states[it.id]?.locations.orEmpty() }.distinct(),
                running.mapNotNull { states[it.id]?.connectedSince }.minOrNull()?.let { now - it },
                onToggle = { if (profiles.isEmpty()) onAdd() else TunnelService.toggleAll(ctx) }) }
            if (batteryWarn) item {
                Banner("Battery optimization can stop tunnels in the background. Allow the app to run unrestricted.",
                    Brand.Amber, Icons.Rounded.BatteryAlert, "Allow") { Sys.requestBatteryExemption(ctx); batteryWarn = false }
            }
            if (profiles.isEmpty()) item { EmptyState(onAdd) }
            else {
                item { SectionTitle("Tunnels · ${profiles.size}") }
                itemsIndexed(profiles, key = { _, p -> p.id }) { i, p ->
                    var shown by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { delay(60L * i); shown = true }
                    val a by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow), label = "in")
                    Box(Modifier.graphicsLayer { alpha = a; translationY = (1 - a) * 60f }) {
                        TunnelCard(p, states[p.id] ?: TunnelStatus(), now, onEdit = { onEdit(p.id) })
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd,
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text("Add tunnel") },
            containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = pad.calculateBottomPadding() + 18.dp),
        )
    }
}

@Composable
private fun HeroCard(phase: Phase, up: Int, running: Int, total: Int, conns: Int, locations: List<String>, uptime: Long?, onToggle: () -> Unit) {
    val x = LocalExtra.current
    GlowCard(accent = phaseColor(phase), padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusOrb(phase, 118.dp, Modifier.clip(CircleShape).clickable(onClick = onToggle)) {
                Icon(Icons.Rounded.PowerSettingsNew, "Toggle", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                AnimatedContent(phase, transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith fadeOut()
                }, label = "phase") { p ->
                    Text(
                        when (p) {
                            Phase.STOPPED -> if (total == 0) "No tunnels yet" else "Disconnected"
                            Phase.CONNECTED -> if (running == 1) "Connected" else "All connected"
                            Phase.ERROR -> "Needs attention"
                            else -> "Connecting…"
                        },
                        style = MaterialTheme.typography.headlineSmall, color = if (p == Phase.STOPPED) MaterialTheme.colorScheme.onSurface else phaseColor(p),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        total == 0 -> "Paste a tunnel token to get started"
                        running == 0 -> "Tap the orb to start ${if (total == 1) "your tunnel" else "auto-start tunnels"}"
                        else -> "$up of $running running tunnel${if (running > 1) "s" else ""} online"
                    },
                    style = MaterialTheme.typography.bodySmall, color = x.textDim,
                )
            }
        }
        if (running > 0) {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(x.cardHi.copy(alpha = 0.7f)).padding(14.dp)) {
                Stat("Uptime", uptime?.let { fmtDuration(it) } ?: "—", Modifier.weight(1f))
                Stat("Edge links", "$conns", Modifier.weight(1f), color = if (conns > 0) Brand.Mint else MaterialTheme.colorScheme.onSurface)
                Stat("Locations", locations.take(4).joinToString(" ").ifEmpty { "—" }, Modifier.weight(1.3f))
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    val x = LocalExtra.current
    GlowCard(padding = 24.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ContentPaste, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("Add your first tunnel", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("In Cloudflare Zero Trust → Networks → Tunnels, open a tunnel and copy the install command. Paste it here, the token is extracted automatically.",
                style = MaterialTheme.typography.bodySmall, color = x.textDim, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = onAdd, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Paste token")
            }
        }
    }
}

@Composable
fun TunnelCard(p: Profile, s: TunnelStatus, now: Long, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val x = LocalExtra.current
    val accent = profileAccent(p.hue)
    val color = phaseColor(s.phase)
    val on = s.phase != Phase.STOPPED
    GlowCard(Modifier.animateContentSize(tween(300)), accent = if (on) color else null, onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.55f)))),
                contentAlignment = Alignment.Center) {
                Text(p.name.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(color, 7.dp, pulse = s.phase == Phase.STARTING || s.phase == Phase.RECONNECTING)
                    Spacer(Modifier.width(6.dp))
                    Text(phaseLabel(s.phase) + if (s.phase == Phase.CONNECTED && s.connections > 0) " · ${s.connections} links" else "",
                        style = MaterialTheme.typography.labelMedium, color = if (on) color else x.textFaint)
                }
            }
            PowerToggle(on, color) { if (on) TunnelService.stop(ctx, p.id) else TunnelService.start(ctx, p.id) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(p.shortId, x.textDim)
            Pill(p.protocol.uppercase(), Brand.Sky, icon = Icons.Rounded.Bolt)
            if (p.autoStart) Pill("Boot", Brand.Violet, icon = Icons.Rounded.RestartAlt)
            if (s.locations.isNotEmpty()) Pill(s.locations.joinToString(" "), Brand.Mint, icon = Icons.Rounded.Public)
        }
        Expandable(on) {
            Column {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(x.cardHi.copy(alpha = 0.7f)).padding(12.dp)) {
                    Stat("Uptime", s.connectedSince?.let { fmtDuration(now - it) } ?: "—", Modifier.weight(1f))
                    Stat("Protocol", (s.protocol ?: p.protocol).uppercase(), Modifier.weight(1f))
                    Stat("Restarts", "${s.restarts}", Modifier.weight(1f), color = if (s.restarts > 0) Brand.Amber else MaterialTheme.colorScheme.onSurface)
                }
                if (s.nextRetryAt != null && s.nextRetryAt > now) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = Brand.Amber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retrying in ${((s.nextRetryAt - now) / 1000) + 1}s", style = MaterialTheme.typography.labelMedium, color = Brand.Amber)
                    }
                }
                if (s.lastError != null && s.phase != Phase.CONNECTED) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = Brand.Rose, modifier = Modifier.size(14.dp).padding(top = 2.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.lastError, style = MaterialTheme.typography.bodySmall, color = Brand.Rose, fontFamily = Mono, maxLines = 3)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    androidx.compose.material3.TextButton(onClick = { TunnelService.restart(ctx, p.id) }) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Restart")
                    }
                    androidx.compose.material3.TextButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Edit")
                    }
                }
            }
        }
    }
}

@Composable
fun PowerToggle(on: Boolean, color: Color, onClick: () -> Unit) {
    val x = LocalExtra.current
    val bg = androidx.compose.animation.animateColorAsState(if (on) color else x.cardHi, tween(400), label = "pt").value
    val rot by animateFloatAsState(if (on) 0f else -90f, spring(dampingRatio = 0.5f), label = "rot")
    Box(Modifier.size(48.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.PowerSettingsNew, if (on) "Stop" else "Start", tint = if (on) Color.White else x.textDim,
            modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = rot })
    }
}

@Suppress("unused") private val keep = scaleIn()
