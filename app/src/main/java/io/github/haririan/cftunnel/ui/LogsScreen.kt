package io.github.haririan.cftunnel.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.haririan.cftunnel.core.Level
import io.github.haririan.cftunnel.core.LogBus
import io.github.haririan.cftunnel.core.LogLine
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.TunnelRegistry
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra
import io.github.haririan.cftunnel.ui.theme.Mono
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun levelColor(l: Level) = when (l) {
    Level.DEBUG -> Color(0xFF7D879C)
    Level.INFO -> Brand.Sky
    Level.WARN -> Brand.Amber
    Level.ERROR -> Brand.Rose
    Level.EVENT -> Brand.Orange
}

@Composable
fun LogsScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    val x = LocalExtra.current
    val version by LogBus.version.collectAsState()
    val profiles by Profiles.all.collectAsState()
    val states by TunnelRegistry.states.collectAsState()
    var levels by remember { mutableStateOf(setOf(Level.INFO, Level.WARN, Level.ERROR, Level.EVENT)) }
    var profileFilter by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val all = remember(version) { LogBus.snapshot() }
    val lines = remember(all, levels, profileFilter, query) {
        all.filter { it.level in levels && (profileFilter == null || it.profileId == profileFilter || it.profileId == null) &&
            (query.isBlank() || it.message.contains(query, true)) }
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val atBottom by remember { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= list.layoutInfo.totalItemsCount - 2 } ?: true } }
    LaunchedEffect(lines.size) { if (atBottom && lines.isNotEmpty()) list.scrollToItem(lines.size - 1) }

    val restarts = states.values.sumOf { it.restarts }
    val errors = all.count { it.level == Level.ERROR }
    val warns = all.count { it.level == Level.WARN }

    Column(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Logs & reports", style = MaterialTheme.typography.headlineSmall)
                Text("${all.size} lines · live", style = MaterialTheme.typography.labelMedium, color = x.textFaint)
            }
            IconButton(onClick = { searching = !searching }) { Icon(Icons.Rounded.Search, "Search") }
            IconButton(onClick = { Sys.share(ctx, LogBus.exportText(), "Cloudflare Tunnel logs") }) { Icon(Icons.Rounded.Share, "Share") }
            IconButton(onClick = { LogBus.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Clear") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ReportTile("Errors", "$errors", Brand.Rose, Modifier.weight(1f))
            ReportTile("Warnings", "$warns", Brand.Amber, Modifier.weight(1f))
            ReportTile("Reconnects", "$restarts", Brand.Sky, Modifier.weight(1f))
        }
        Expandable(searching) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                placeholder = { Text("Filter text") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                leadingIcon = { Icon(Icons.Rounded.Search, null) })
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Level.ERROR, Level.WARN, Level.INFO, Level.EVENT, Level.DEBUG).forEach { l ->
                Chip(l.name.lowercase().replaceFirstChar { it.uppercase() }.let { if (l == Level.EVENT) "App" else it }, l in levels, levelColor(l)) {
                    levels = if (l in levels) levels - l else levels + l
                }
            }
            if (profiles.size > 1) {
                Spacer(Modifier.width(6.dp))
                Chip("All tunnels", profileFilter == null, MaterialTheme.colorScheme.primary) { profileFilter = null }
                profiles.forEach { p -> Chip(p.name, profileFilter == p.id, profileAccent(p.hue)) { profileFilter = if (profileFilter == p.id) null else p.id } }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(x.console)) {
            if (lines.isEmpty()) {
                Text("No log lines yet. Start a tunnel to see cloudflared output here.", color = Color(0xFF6E7A92),
                    fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center).padding(24.dp))
            }
            LazyColumn(state = list, contentPadding = PaddingValues(12.dp), modifier = Modifier.fillMaxSize()) {
                items(lines, key = { it.seq }) { LogRow(it) }
            }
            androidx.compose.animation.AnimatedVisibility(visible = !atBottom, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                SmallFloatingActionButton(onClick = { scope.launch { list.animateScrollToItem((lines.size - 1).coerceAtLeast(0)) } },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White) {
                    Icon(Icons.Rounded.KeyboardDoubleArrowDown, "Latest")
                }
            }
        }
    }
}

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

@Composable
private fun LogRow(l: LogLine) {
    val c = levelColor(l.level)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Color(0xFF5B667D))) { append(timeFmt.format(Date(l.time))); append(' ') }
            withStyle(SpanStyle(color = c)) { append(l.level.tag); append(' ') }
            withStyle(SpanStyle(color = Color(0xFF8E9AB3))) { append(l.source); append(" › ") }
            withStyle(SpanStyle(color = if (l.level == Level.ERROR) Color(0xFFFFB3BA) else Color(0xFFD9DFEA))) { append(l.message) }
        },
        fontFamily = Mono, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 2.dp),
    )
}

@Composable
private fun ReportTile(label: String, value: String, color: Color, modifier: Modifier) {
    val x = LocalExtra.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(x.card).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = x.textFaint)
        }
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = color)
    }
}

@Composable
fun Chip(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val x = LocalExtra.current
    val bg = androidx.compose.animation.animateColorAsState(if (selected) color.copy(alpha = 0.18f) else x.card, label = "chip").value
    Row(Modifier.clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (selected) color else x.textFaint)); Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) color else x.textDim, maxLines = 1)
    }
}
