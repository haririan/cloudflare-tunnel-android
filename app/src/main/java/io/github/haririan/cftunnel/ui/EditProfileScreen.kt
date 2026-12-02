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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.haririan.cftunnel.core.Profile
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.TokenParser
import io.github.haririan.cftunnel.service.TunnelService
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra
import io.github.haririan.cftunnel.ui.theme.Mono

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = LocalExtra.current.stroke,
    focusedContainerColor = LocalExtra.current.cardHi, unfocusedContainerColor = LocalExtra.current.cardHi,
)

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun EditProfileScreen(profileId: String?, prefill: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val existing = remember(profileId) { profileId?.let { Profiles.get(it) } }
    var tokenText by remember { mutableStateOf(prefill) }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var protocol by remember { mutableStateOf(existing?.protocol ?: "auto") }
    var ipv by remember { mutableStateOf(existing?.edgeIpVersion ?: "auto") }
    var level by remember { mutableStateOf(existing?.logLevel ?: "info") }
    var autoStart by remember { mutableStateOf(existing?.autoStart ?: true) }
    var pq by remember { mutableStateOf(existing?.postQuantum ?: false) }
    var extra by remember { mutableStateOf(existing?.extraArgs.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val parsed = remember(tokenText) { TokenParser.parse(tokenText) }
    val canSave = parsed is TokenParser.Result.Ok || (existing != null && parsed is TokenParser.Result.Empty)

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (existing == null) "New tunnel" else "Edit tunnel", onDone) {
            if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = Brand.Rose) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            GlowCard(accent = MaterialTheme.colorScheme.primary) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(if (existing == null) "Tunnel token" else "Replace token (optional)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { clip.getText()?.text?.let { tokenText = it } }) {
                        Icon(Icons.Rounded.ContentPaste, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Paste")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    tokenText, { tokenText = it }, Modifier.fillMaxWidth().height(120.dp),
                    placeholder = { Text("cloudflared service install eyJhIjoi…", fontFamily = Mono, fontSize = 13.sp) },
                    textStyle = TextStyle(fontFamily = Mono, fontSize = 12.sp),
                    shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                Spacer(Modifier.height(10.dp))
                AnimatedContent(parsed, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "parse") { r ->
                    when (r) {
                        is TokenParser.Result.Ok -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = Brand.Mint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Valid token", color = Brand.Mint, style = MaterialTheme.typography.labelLarge)
                                Text("Tunnel ${r.token.tunnelId}", style = MaterialTheme.typography.bodySmall, fontFamily = Mono, color = LocalExtra.current.textDim)
                            }
                        }
                        is TokenParser.Result.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = Brand.Rose, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp)); Text(r.message, color = Brand.Rose, style = MaterialTheme.typography.bodySmall)
                        }
                        TokenParser.Result.Empty -> Text(
                            if (existing != null) "Current token is kept. Tunnel ${existing.tunnelId}"
                            else "Paste the whole command from the dashboard (Windows, Linux, Docker…) or just the token.",
                            style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.textDim,
                        )
                    }
                }
            }

            SectionTitle("General")
            GlowCard {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
                    placeholder = { Text("Home server") }, shape = RoundedCornerShape(14.dp), colors = fieldColors())
                Spacer(Modifier.height(8.dp))
                SwitchRow(Icons.Rounded.RestartAlt, "Start on boot", "Connect automatically after the phone restarts", autoStart, Brand.Violet) { autoStart = it }
            }

            SectionTitle("Connection")
            GlowCard {
                Text("Transport protocol", style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.textDim)
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("auto" to "Auto", "quic" to "QUIC", "http2" to "HTTP/2"), protocol, { protocol = it })
                Text("Use HTTP/2 on networks that block UDP 7844.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.textFaint, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(16.dp))
                Text("Edge IP version", style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.textDim)
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("auto" to "Auto", "4" to "IPv4", "6" to "IPv6"), ipv, { ipv = it })
                Spacer(Modifier.height(16.dp))
                Text("Log level", style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.textDim)
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("debug" to "Debug", "info" to "Info", "warn" to "Warn", "error" to "Error"), level, { level = it })
                Spacer(Modifier.height(8.dp))
                SwitchRow(Icons.Rounded.Security, "Post-quantum encryption", "Requires QUIC", pq, Brand.Sky) { pq = it }
            }

            SectionTitle("Advanced")
            GlowCard {
                OutlinedTextField(extra, { extra = it }, Modifier.fillMaxWidth(), label = { Text("Extra cloudflared arguments") },
                    placeholder = { Text("--region us", fontFamily = Mono) }, textStyle = TextStyle(fontFamily = Mono, fontSize = 13.sp),
                    singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors())
            }
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    val base = existing ?: Profile(name = "", tokenEnc = "", tunnelId = "", accountTag = "")
                    var p = base.copy(protocol = protocol, edgeIpVersion = ipv, logLevel = level, autoStart = autoStart, postQuantum = pq, extraArgs = extra.trim())
                    p = when (val r = parsed) {
                        is TokenParser.Result.Ok -> Profiles.create(name, r.token, p)
                        else -> p.copy(name = name.ifBlank { p.name })
                    }
                    Profiles.upsert(p)
                    if (existing == null) TunnelService.start(ctx, p.id)
                    else if (TunnelService.isRunning(p.id)) TunnelService.restart(ctx, p.id)
                    onDone()
                },
                enabled = canSave, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp),
            ) { Text(if (existing == null) "Save & connect" else "Save", style = MaterialTheme.typography.titleSmall) }
        }
    }

    if (confirmDelete && existing != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${existing.name}?") },
        text = { Text("The tunnel stops on this phone and its token is removed. The tunnel itself stays in your Cloudflare account.") },
        confirmButton = { TextButton(onClick = {
            TunnelService.stop(ctx, existing.id); Profiles.delete(existing.id); confirmDelete = false; onDone()
        }) { Text("Delete", color = Brand.Rose) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        containerColor = LocalExtra.current.card,
    )
}

@Suppress("unused") private val keepColor = Color.Unspecified
