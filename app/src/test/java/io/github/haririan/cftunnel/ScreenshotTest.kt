package io.github.haririan.cftunnel

import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.haririan.cftunnel.api.Account
import io.github.haririan.cftunnel.api.Connector
import io.github.haririan.cftunnel.api.Ingress
import io.github.haririan.cftunnel.api.PermissionCheck
import io.github.haririan.cftunnel.api.Route
import io.github.haririan.cftunnel.api.Tunnel
import io.github.haririan.cftunnel.api.VNet
import io.github.haririan.cftunnel.api.AccessApp
import io.github.haririan.cftunnel.core.Level
import io.github.haririan.cftunnel.core.LogBus
import io.github.haririan.cftunnel.core.Phase
import io.github.haririan.cftunnel.core.Profile
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.TunnelRegistry
import io.github.haririan.cftunnel.core.TunnelStatus
import io.github.haririan.cftunnel.ui.ApiStore
import io.github.haririan.cftunnel.ui.ApiTunnelScreen
import io.github.haririan.cftunnel.ui.AppRoot
import io.github.haririan.cftunnel.ui.EditProfileScreen
import io.github.haririan.cftunnel.ui.Route as UiRoute
import io.github.haririan.cftunnel.ui.Sys
import io.github.haririan.cftunnel.ui.TunnelDetail
import io.github.haririan.cftunnel.ui.theme.CfTheme
import io.github.haririan.cftunnel.widget.TunnelWidget
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()
    private val out = System.getProperty("shots.dir") ?: "build/shots"

    private val now = System.currentTimeMillis()
    private val p1 = Profile(id = "p1", name = "Home Server", tokenEnc = "", tunnelId = "6f1c2a9e-3b7d-4e21-9c4f-0d8a7b5e1f23", accountTag = "a".repeat(32), protocol = "quic", hue = 0)
    private val p2 = Profile(id = "p2", name = "NAS & Media", tokenEnc = "", tunnelId = "b24e7c10-91aa-4f3e-8d62-5c7f0e9a3d41", accountTag = "a".repeat(32), protocol = "http2", hue = 47)
    private val p3 = Profile(id = "p3", name = "Dev Laptop", tokenEnc = "", tunnelId = "0c9d8e7f-6a5b-4c3d-2e1f-0a9b8c7d6e5f", accountTag = "a".repeat(32), autoStart = false, hue = 94)

    @Before fun seed() {
        Sys.previewBatteryOk = true
        Settings.dnsMode = "cloudflare"
        Profiles.setForPreview(listOf(p1, p2, p3))
        TunnelRegistry.setForPreview(mapOf(
            "p1" to TunnelStatus(Phase.CONNECTED, 4, listOf("AMS", "FRA"), "quic", now - 9_000_000, now - 8_640_000, 1, connectorId = "c1"),
            "p2" to TunnelStatus(Phase.CONNECTED, 4, listOf("AMS", "CDG"), "http2", now - 3_000_000, now - 2_950_000, 0),
        ))
        val src = { id: String? -> when (id) { "p1" -> "Home Server"; "p2" -> "NAS & Media"; null -> "system"; else -> "Dev Laptop" } }
        LogBus.setForPreview(listOf(
            Triple(null, Level.EVENT, "Device booted, starting auto-start tunnels"),
            Triple("p1", Level.EVENT, "Starting cloudflared 2026.11.2 (attempt 1, protocol quic, DNS 1.1.1.1, 1.0.0.1)"),
            Triple("p1", Level.INFO, "Starting tunnel tunnelID=6f1c2a9e-3b7d-4e21-9c4f-0d8a7b5e1f23"),
            Triple("p1", Level.INFO, "Version 2026.11.2 (Checksum 9d2b…)"),
            Triple("p1", Level.INFO, "GOOS: android, GOVersion: go1.24, GoArch: arm64"),
            Triple("p1", Level.INFO, "Generated Connector ID: 8e51f0c2-77ab-4d0e-a3c1-2f9b6d4e8a10"),
            Triple("p1", Level.INFO, "Initial protocol quic"),
            Triple("p1", Level.INFO, "Starting metrics server on 127.0.0.1:41827/metrics"),
            Triple("p1", Level.INFO, "Registered tunnel connection connIndex=0 location=ams08 protocol=quic"),
            Triple("p1", Level.INFO, "Registered tunnel connection connIndex=1 location=fra12 protocol=quic"),
            Triple("p2", Level.EVENT, "Starting cloudflared 2026.11.2 (attempt 1, protocol http2, DNS 1.1.1.1)"),
            Triple("p1", Level.INFO, "Registered tunnel connection connIndex=2 location=ams17 protocol=quic"),
            Triple("p2", Level.INFO, "Registered tunnel connection connIndex=0 location=cdg03 protocol=http2"),
            Triple(null, Level.WARN, "Network lost; tunnels will reconnect when it returns"),
            Triple("p1", Level.ERROR, "Connection terminated error=\"timeout: no recent network activity\" connIndex=1"),
            Triple(null, Level.EVENT, "Network is back, reconnecting now"),
            Triple("p1", Level.INFO, "Registered tunnel connection connIndex=1 location=fra12 protocol=quic"),
            Triple("p2", Level.INFO, "Registered tunnel connection connIndex=1 location=ams08 protocol=http2"),
            Triple("p1", Level.INFO, "Registered tunnel connection connIndex=3 location=ams08 protocol=quic"),
            Triple("p2", Level.WARN, "Retrying connection in up to 2s connIndex=2 event=0 ip=198.41.200.33"),
            Triple("p2", Level.INFO, "Registered tunnel connection connIndex=2 location=cdg03 protocol=http2"),
            Triple("p2", Level.INFO, "Registered tunnel connection connIndex=3 location=ams17 protocol=http2"),
        ), src)

        ApiStore.preview = true
        ApiStore.hasToken = true
        ApiStore.accounts = listOf(Account("acc1", "Haririan's Account"))
        ApiStore.accountId = "acc1"
        val conn = { colo: String -> buildJsonObject { put("colo_name", colo) } }
        ApiStore.tunnels = listOf(
            Tunnel(p1.tunnelId, "home-server", "healthy", "2026-11-28", "cloudflare", listOf(conn("ams08"), conn("fra12"), conn("ams17"), conn("ams08"))),
            Tunnel(p2.tunnelId, "nas-media", "healthy", "2026-11-20", "cloudflare", listOf(conn("cdg03"), conn("ams08"))),
            Tunnel(p3.tunnelId, "dev-laptop", "inactive", "2026-11-02", "cloudflare", emptyList()),
            Tunnel("9a8b7c6d-1111-2222-3333-444455556666", "office-gateway", "degraded", "2026-10-11", "local", listOf(conn("lhr01"))),
        )
        ApiStore.vnets = listOf(VNet("v1", "default", "", true), VNet("v2", "home-lan", "", false))
        ApiStore.perms = listOf(
            PermissionCheck("Token is active", "—", true, "OK"),
            PermissionCheck("List & manage tunnels", "Account · Cloudflare Tunnel · Edit", true, "OK"),
            PermissionCheck("DNS records (auto CNAME)", "Zone · DNS · Edit", true, "OK"),
            PermissionCheck("Private network routes", "Account · Cloudflare Tunnel · Edit", true, "OK"),
            PermissionCheck("Access applications", "Account · Access: Apps and Policies · Edit", false, "Forbidden (10000)"),
        )
        ApiStore.details[p1.tunnelId] = TunnelDetail(
            ingress = listOf(
                Ingress("home.example.com", "", "http://localhost:8123"),
                Ingress("files.example.com", "", "http://192.168.1.20:5000"),
                Ingress("ssh.example.com", "", "ssh://localhost:22"),
                Ingress("admin.example.com", "", "https://192.168.1.1", noTlsVerify = true),
            ),
            connectors = listOf(Connector("8e51f0c2", "2026.11.2", "android_arm64", "", listOf(conn("ams08"), conn("fra12"), conn("ams17"), conn("ams08")))),
            routes = listOf(Route("r1", "192.168.1.0/24", "Home LAN", "v2", p1.tunnelId), Route("r2", "10.8.0.0/16", "Lab", "v1", p1.tunnelId)),
            access = listOf(AccessApp("ac1", "admin", "admin.example.com", "self_hosted")),
            loaded = true,
        )
    }

    private fun shot(name: String, theme: String = "dark", bg: Boolean = true, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CfTheme(theme) { if (bg) Box(Modifier.fillMaxSize().background(io.github.haririan.cftunnel.ui.theme.LocalExtra.current.bg)) { content() } else content() } }
        rule.mainClock.advanceTimeBy(2600)
        rule.onRoot().captureRoboImage("$out/$name.png")
    }

    @Test fun s1_home() = shot("1-home") { AppRoot() }
    @Test fun s2_add() = shot("2-add-token") {
        EditProfileScreen(null, "sudo cloudflared service install eyJhIjoiYTFiMmMzZDRlNWY2YTFiMmMzZDRlNWY2YTFiMmMzZDQiLCJ0IjoiNmYxYzJhOWUtM2I3ZC00ZTIxLTljNGYtMGQ4YTdiNWUxZjIzIiwicyI6Ik1UQXlNekF5TkRBeE5USXpNakF5TkRBeE5USXpNakF5TkRBeE5USXpNakF5TkRBeE5USXpNakF5TkRJPSJ9") {}
    }
    @Test fun s3_logs() = shot("3-logs") { AppRoot(initial = UiRoute.Tab(1)) }
    @Test fun s4_api() = shot("4-cloudflare-api") { AppRoot(initial = UiRoute.Tab(2)) }
    @Test fun s5_hostnames() = shot("5-public-hostnames") { ApiTunnelScreen(p1.tunnelId, "home-server") {} }
    @Test fun s6_settings() = shot("6-settings") { AppRoot(initial = UiRoute.Tab(3)) }
    @Test fun s7_light() = shot("7-home-light", "light") { AppRoot() }
    @Test fun s8_widget() = shot("8-widget", bg = false) {
        Box(Modifier.fillMaxWidth().height(300.dp).background(Brush.linearGradient(listOf(Color(0xFF1D2B53), Color(0xFF7E2553), Color(0xFFFF7A3D)))).padding(20.dp)) {
            Column {
                Text("Home-screen widget", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                AndroidView({ ctx -> FrameLayout(ctx).apply { addView(TunnelWidget.views(ctx).apply(ctx, this)) } },
                    Modifier.fillMaxWidth().height(86.dp))
                Spacer(Modifier.height(14.dp))
                AndroidView({ ctx ->
                    TunnelRegistry.setForPreview(mapOf("p1" to TunnelStatus(Phase.CONNECTED, 4, listOf("AMS", "FRA"))))
                    Settings.activeIds = setOf("p1")
                    FrameLayout(ctx).apply { addView(TunnelWidget.views(ctx).apply(ctx, this)) }
                }, Modifier.fillMaxWidth().height(86.dp))
            }
        }
    }
    @Suppress("unused") private val pv = PaddingValues(0.dp)
    @Suppress("unused") private fun fs() = Modifier.fillMaxSize()
}
