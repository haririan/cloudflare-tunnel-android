package io.github.haririan.cftunnel.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.ui.theme.CfTheme
import io.github.haririan.cftunnel.ui.theme.LocalExtra

sealed class Route {
    data class Tab(val index: Int) : Route()
    data class Edit(val profileId: String?, val prefill: String = "") : Route()
    data class ApiTunnel(val tunnelId: String, val name: String) : Route()
}

class MainActivity : ComponentActivity() {
    private var sharedText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        sharedText = intent?.sharedText()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent {
            val theme by Settings.themeFlow.collectAsState()
            CfTheme(theme) { AppRoot(sharedText) { sharedText = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.sharedText()?.let { sharedText = it }
    }

    private fun Intent.sharedText(): String? =
        if (action == Intent.ACTION_SEND) getStringExtra(Intent.EXTRA_TEXT) else null
}

private data class TabDef(val label: String, val icon: ImageVector)
private val tabs = listOf(
    TabDef("Tunnels", Icons.Rounded.Hub),
    TabDef("Logs", Icons.Rounded.Terminal),
    TabDef("Cloudflare", Icons.Rounded.Cloud),
    TabDef("Settings", Icons.Rounded.Tune),
)

@Composable
fun AppRoot(shared: String? = null, initial: Route = Route.Tab(0), onSharedConsumed: () -> Unit = {}) {
    var stack by rememberSaveable(stateSaver = RouteSaver) { mutableStateOf(listOf(initial)) }
    if (shared != null) {
        stack = stack + Route.Edit(null, shared); onSharedConsumed()
    }
    val route = stack.last()
    fun push(r: Route) { stack = stack + r }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    BackHandler(stack.size > 1) { pop() }
    val x = LocalExtra.current
    val tabIndex = (stack.lastOrNull { it is Route.Tab } as? Route.Tab)?.index ?: 0

    Scaffold(
        containerColor = x.bg,
        bottomBar = {
            if (route is Route.Tab) NavigationBar(containerColor = x.card, tonalElevation = 0.dp) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tabIndex == i,
                        onClick = { stack = listOf(Route.Tab(i)) },
                        icon = { Icon(t.icon, t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                            selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                            unselectedIconColor = x.textFaint, unselectedTextColor = x.textFaint,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().background(x.bg)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    val forward = targetState !is Route.Tab
                    if (initialState is Route.Tab && targetState is Route.Tab) {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                    } else if (forward) {
                        (slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(320))) togetherWith fadeOut(tween(200))
                    } else {
                        fadeIn(tween(260)) togetherWith (slideOutHorizontally(tween(280)) { it / 3 } + fadeOut(tween(220)))
                    }
                },
                label = "route",
            ) { r ->
                when (r) {
                    is Route.Tab -> when (r.index) {
                        0 -> HomeScreen(pad, onAdd = { push(Route.Edit(null)) }, onEdit = { push(Route.Edit(it)) })
                        1 -> LogsScreen(pad)
                        2 -> ApiScreen(pad, onOpenTunnel = { id, name -> push(Route.ApiTunnel(id, name)) })
                        else -> SettingsScreen(pad)
                    }
                    is Route.Edit -> EditProfileScreen(r.profileId, r.prefill, onDone = { pop() })
                    is Route.ApiTunnel -> ApiTunnelScreen(r.tunnelId, r.name, onBack = { pop() })
                }
            }
        }
    }
}


private val RouteSaver = androidx.compose.runtime.saveable.listSaver<List<Route>, String>(
    save = { list -> list.map { r ->
        when (r) {
            is Route.Tab -> "T|${r.index}"
            is Route.Edit -> "E|${r.profileId ?: ""}|${r.prefill}"
            is Route.ApiTunnel -> "A|${r.tunnelId}|${r.name}"
        }
    } },
    restore = { list -> list.map { s ->
        val p = s.split("|", limit = 3)
        when (p[0]) {
            "E" -> Route.Edit(p.getOrNull(1)?.ifEmpty { null }, p.getOrNull(2).orEmpty())
            "A" -> Route.ApiTunnel(p[1], p.getOrNull(2).orEmpty())
            else -> Route.Tab(p.getOrNull(1)?.toIntOrNull() ?: 0)
        }
    } },
)
