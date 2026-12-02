package io.github.haririan.cftunnel.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.haririan.cftunnel.BuildConfig
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.engine.Engine
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra
import io.github.haririan.cftunnel.ui.theme.Mono
import kotlinx.coroutines.launch

private sealed class Upd {
    data object Idle : Upd()
    data object Checking : Upd()
    data class UpToDate(val tag: String) : Upd()
    data class Available(val r: Engine.Release) : Upd()
    data class Installing(val r: Engine.Release) : Upd()
    data class Done(val v: String) : Upd()
    data class Failed(val msg: String) : Upd()
}

@Composable
fun SettingsScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    val x = LocalExtra.current
    val scope = rememberCoroutineScope()
    val theme by Settings.themeFlow.collectAsState()
    var dnsMode by remember { mutableStateOf(Settings.dnsMode) }
    var customDns by remember { mutableStateOf(Settings.customDns) }
    var watchdog by remember { mutableStateOf(Settings.watchdog) }
    var wifiLock by remember { mutableStateOf(Settings.wifiLock) }
    var upd by remember { mutableStateOf<Upd>(Upd.Idle) }
    var progress by remember { mutableFloatStateOf(0f) }
    var engineVer by remember { mutableStateOf(Engine.activeVersion(ctx)) }
    val batteryOk = !Sys.batteryOptimized(ctx)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = pad.calculateBottomPadding() + 24.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.statusBarsPadding().padding(top = 14.dp, start = 4.dp))

        SectionTitle("Engine")
        GlowCard(accent = Brand.Orange) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("cloudflared $engineVer", style = MaterialTheme.typography.titleMedium)
                    Text(if (Settings.useUpdatedEngine && Engine.hasUpdatedEngine()) "Updated engine · bundled ${Engine.bundledVersion}" else "Bundled official build",
                        style = MaterialTheme.typography.bodySmall, color = x.textDim)
                }
            }
            Spacer(Modifier.height(14.dp))
            AnimatedContent(upd, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "upd") { u ->
                Column {
                    when (u) {
                        Upd.Idle -> {}
                        Upd.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        is Upd.UpToDate -> Text("You have the latest release (${u.tag}).", color = Brand.Mint, style = MaterialTheme.typography.bodySmall)
                        is Upd.Available -> Text("New release ${u.r.tag} is available (${u.r.size / 1_048_576} MB).", color = Brand.Amber, style = MaterialTheme.typography.bodySmall)
                        is Upd.Installing -> {
                            val p by animateFloatAsState(progress, label = "p")
                            Text("Downloading ${u.r.tag}… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp)); LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        }
                        is Upd.Done -> Text("Installed cloudflared ${u.v}. Restart tunnels to use it.", color = Brand.Mint, style = MaterialTheme.typography.bodySmall)
                        is Upd.Failed -> Text(u.msg, color = Brand.Rose, style = MaterialTheme.typography.bodySmall)
                    }
                    if (u != Upd.Idle) Spacer(Modifier.height(10.dp))
                }
            }
            Row {
                val cur = upd
                if (cur is Upd.Available) {
                    Button(onClick = {
                        upd = Upd.Installing(cur.r); progress = 0f
                        scope.launch {
                            upd = runCatching { Engine.install(cur.r) { progress = it } }
                                .fold({ engineVer = it; Upd.Done(it) }, { Upd.Failed(it.message ?: "Install failed") })
                        }
                    }, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Install ${cur.r.tag}") }
                } else {
                    Button(onClick = {
                        upd = Upd.Checking
                        scope.launch {
                            upd = runCatching { Engine.latest() }.fold(
                                { r -> if (Engine.isNewer(r.tag, Engine.activeVersion(ctx))) Upd.Available(r) else Upd.UpToDate(r.tag) },
                                { Upd.Failed(it.message ?: "Check failed") })
                        }
                    }, enabled = upd !is Upd.Checking && upd !is Upd.Installing, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.NewReleases, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Check for updates")
                    }
                }
                if (Engine.hasUpdatedEngine()) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { Engine.revertToBundled(); engineVer = Engine.activeVersion(ctx); upd = Upd.Idle }, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.SettingsBackupRestore, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Use bundled")
                    }
                }
            }
        }

        SectionTitle("Stability")
        GlowCard {
            SettingRow(Icons.Rounded.BatteryChargingFull, "Battery optimization",
                if (batteryOk) "Unrestricted. Tunnels can run in the background" else "Restricted. Tap to allow background running",
                if (batteryOk) Brand.Mint else Brand.Amber, onClick = { Sys.requestBatteryExemption(ctx) })
            SwitchRow(Icons.Rounded.MonitorHeart, "Watchdog", "Restart the engine if it has no edge connection for 3 minutes", watchdog, Brand.Rose) {
                watchdog = it; Settings.watchdog = it
            }
            SwitchRow(Icons.Rounded.Wifi, "Keep Wi-Fi awake", "Holds a Wi-Fi lock while tunnels run", wifiLock, Brand.Sky) {
                wifiLock = it; Settings.wifiLock = it
            }
            SettingRow(Icons.Rounded.Settings, "App system settings", "Autostart, background and data permissions (Xiaomi, Huawei…)", Brand.Violet, onClick = {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
            })
        }

        SectionTitle("DNS for cloudflared")
        GlowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Dns, null, tint = Brand.Sky); Spacer(Modifier.width(10.dp))
                Text("Resolver used to find Cloudflare's edge", style = MaterialTheme.typography.bodySmall, color = x.textDim)
            }
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("system" to "System", "cloudflare" to "1.1.1.1", "google" to "Google", "quad9" to "Quad9", "custom" to "Custom"),
                dnsMode, { dnsMode = it; Settings.dnsMode = it })
            Expandable(dnsMode == "custom") {
                OutlinedTextField(customDns, { customDns = it; Settings.customDns = it }, Modifier.fillMaxWidth().padding(top = 10.dp),
                    label = { Text("Nameservers, comma separated") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono))
            }
        }

        SectionTitle("Appearance")
        GlowCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DarkMode, null, tint = Brand.Violet); Spacer(Modifier.width(10.dp))
                Text("Theme", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("dark" to "Dark", "light" to "Light", "system" to "System"), theme, { Settings.theme = it })
        }

        SectionTitle("About")
        GlowCard {
            SettingRow(Icons.Rounded.Code, "Source code & releases", "github.com/${BuildConfig.REPO}", Brand.Orange,
                onClick = { Sys.open(ctx, "https://github.com/${BuildConfig.REPO}") })
            SettingRow(Icons.Rounded.Memory, "Version ${BuildConfig.VERSION_NAME}", "Engine: cloudflared (Apache-2.0) by Cloudflare. Not affiliated with Cloudflare, Inc.", x.textDim)
        }
    }
}
