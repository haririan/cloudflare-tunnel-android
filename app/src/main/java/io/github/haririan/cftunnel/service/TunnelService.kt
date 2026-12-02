package io.github.haririan.cftunnel.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import io.github.haririan.cftunnel.R
import io.github.haririan.cftunnel.core.Level
import io.github.haririan.cftunnel.core.LogBus
import io.github.haririan.cftunnel.core.Phase
import io.github.haririan.cftunnel.core.Profiles
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.Storage
import io.github.haririan.cftunnel.core.TunnelRegistry
import io.github.haririan.cftunnel.ui.MainActivity
import io.github.haririan.cftunnel.widget.TunnelWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Foreground service that owns every running tunnel. Designed to stay up: START_STICKY,
 * partial wake lock, optional Wi-Fi lock, network callbacks, and an alarm-based watchdog that
 * brings it back if the system kills it.
 */
class TunnelService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val runners = linkedMapOf<String, TunnelRunner>()
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNetwork: Network? = null
    private var hadLoss = false

    override fun onBind(intent: Intent?): IBinder? = null

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        Storage.init(this); Profiles.load()
        createChannel(this)
        startForeground(NOTIF_ID, buildNotification())
        TunnelRegistry.states.debounce(600).onEach {
            notify(buildNotification())
            TunnelWidget.refresh(this)
        }.launchIn(scope)
        registerNetwork()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildNotification())
        val id = intent?.getStringExtra(EXTRA_ID)
        when (intent?.action) {
            ACTION_START -> id?.let { startTunnel(it) }
            ACTION_STOP -> id?.let { stopTunnel(it) }
            ACTION_RESTART -> id?.let { runners[it]?.restart("requested by user") ?: startTunnel(it) }
            ACTION_STOP_ALL -> runners.keys.toList().forEach { stopTunnel(it) }
            ACTION_TOGGLE_ALL -> if (runners.isNotEmpty()) runners.keys.toList().forEach { stopTunnel(it) } else startDefault()
            ACTION_BOOT -> {
                LogBus.app(null, "system", "Device booted, starting auto-start tunnels")
                Profiles.all.value.filter { it.autoStart }.forEach { startTunnel(it.id) }
            }
            ACTION_WATCHDOG, null -> {
                // restarted by the system or by the alarm watchdog: bring back what the user wanted
                Settings.activeIds.forEach { if (runners[it]?.wanted != true) startTunnel(it) }
            }
        }
        if (runners.isEmpty()) shutdown() else scheduleWatchdog(this)
        return START_STICKY
    }

    private fun startDefault() {
        val ps = Profiles.all.value
        (ps.filter { it.autoStart }.ifEmpty { ps }).forEach { startTunnel(it.id) }
    }

    private fun startTunnel(id: String) {
        val p = Profiles.get(id) ?: return
        if (runners[id]?.wanted == true) return
        runners[id] = TunnelRunner(this, p, scope).also { it.start() }
        Settings.activeIds = Settings.activeIds + id
        acquireLocks()
    }

    private fun stopTunnel(id: String) {
        runners.remove(id)?.stop()
        Settings.activeIds = Settings.activeIds - id
        LogBus.app(id, Profiles.get(id)?.name ?: "tunnel", "Stopped by user")
        if (runners.isEmpty()) shutdown()
    }

    private fun shutdown() {
        cancelWatchdog(this)
        releaseLocks()
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        runners.values.forEach { it.stop() }
        runners.clear()
        netCallback?.let { runCatching { cm().unregisterNetworkCallback(it) } }
        releaseLocks()
        TunnelWidget.refresh(this)
        scope.cancel()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // swiping the app away must not stop tunnels
        if (Settings.activeIds.isNotEmpty()) scheduleWatchdog(this, 5_000)
        super.onTaskRemoved(rootIntent)
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cftunnel:tunnel").apply {
                setReferenceCounted(false); acquire()
            }
        }
        if (Settings.wifiLock && wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wifiLock = wm.createWifiLock(
                if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "cftunnel:wifi",
            ).apply { setReferenceCounted(false); acquire() }
        }
    }

    private fun releaseLocks() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }; wakeLock = null
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }; wifiLock = null
    }

    private fun cm() = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private fun registerNetwork() {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val changed = lastNetwork != null && lastNetwork != network
                lastNetwork = network
                if (hadLoss || changed) {
                    LogBus.app(null, "network", if (changed) "Network changed, refreshing tunnels" else "Network is back, reconnecting now")
                    runners.values.forEach { r ->
                        val st = TunnelRegistry.get(r.profile.id)
                        if (st.phase == Phase.CONNECTED && changed && !hadLoss) r.kick() else r.kick()
                    }
                }
                hadLoss = false
            }
            override fun onLost(network: Network) {
                if (network == lastNetwork) {
                    hadLoss = true
                    LogBus.app(null, "network", "Network lost; tunnels will reconnect when it returns", Level.WARN)
                }
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 24) cm().registerDefaultNetworkCallback(cb)
            else cm().registerNetworkCallback(NetworkRequest.Builder().build(), cb)
            netCallback = cb
        }
    }

    private fun notify(n: Notification) {
        if (runners.isEmpty()) return
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, n)
    }

    private fun buildNotification(): Notification {
        val states = TunnelRegistry.states.value
        val active = runners.keys.map { states[it] }
        val up = active.count { it?.phase == Phase.CONNECTED }
        val conns = active.sumOf { it?.connections ?: 0 }
        val title = when {
            runners.isEmpty() -> "Starting…"
            up == runners.size -> if (up == 1) "Tunnel connected" else "$up tunnels connected"
            up > 0 -> "$up of ${runners.size} tunnels connected"
            else -> "Connecting to Cloudflare…"
        }
        val names = runners.values.joinToString(" · ") { r ->
            val s = states[r.profile.id]
            val dot = when (s?.phase) { Phase.CONNECTED -> "●"; Phase.ERROR -> "✕"; else -> "○" }
            "$dot ${r.profile.name}"
        }
        val text = if (conns > 0) "$conns edge connections · $names" else names
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), piFlags())
        val stopAll = PendingIntent.getService(this, 1, Intent(this, TunnelService::class.java).setAction(ACTION_STOP_ALL), piFlags())
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(R.drawable.ic_stat_tunnel)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .setColor(0xFFF6821F.toInt())
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(Notification.Action.Builder(null, "Disconnect all", stopAll).build())
        if (Build.VERSION.SDK_INT < 26) @Suppress("DEPRECATION") b.setPriority(Notification.PRIORITY_LOW)
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b.build()
    }

    companion object {
        const val CHANNEL = "tunnel"
        const val NOTIF_ID = 42
        const val EXTRA_ID = "id"
        const val ACTION_START = "cftunnel.START"
        const val ACTION_STOP = "cftunnel.STOP"
        const val ACTION_RESTART = "cftunnel.RESTART"
        const val ACTION_STOP_ALL = "cftunnel.STOP_ALL"
        const val ACTION_TOGGLE_ALL = "cftunnel.TOGGLE_ALL"
        const val ACTION_BOOT = "cftunnel.BOOT"
        const val ACTION_WATCHDOG = "cftunnel.WATCHDOG"

        fun piFlags() = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)

        fun intent(ctx: Context, action: String, id: String? = null) =
            Intent(ctx, TunnelService::class.java).setAction(action).apply { id?.let { putExtra(EXTRA_ID, it) } }

        fun send(ctx: Context, action: String, id: String? = null) {
            val i = intent(ctx, action, id)
            runCatching {
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            }.onFailure { LogBus.app(id, "system", "Could not start service: ${it.message}", Level.ERROR) }
        }

        fun start(ctx: Context, id: String) = send(ctx, ACTION_START, id)
        fun stop(ctx: Context, id: String) = send(ctx, ACTION_STOP, id)
        fun restart(ctx: Context, id: String) = send(ctx, ACTION_RESTART, id)
        fun stopAll(ctx: Context) = send(ctx, ACTION_STOP_ALL)
        fun toggleAll(ctx: Context) = send(ctx, ACTION_TOGGLE_ALL)
        fun isRunning(id: String) = TunnelRegistry.get(id).phase != Phase.STOPPED

        fun createChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Tunnel status", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Keeps tunnels running and shows their status"
                    setShowBadge(false)
                })
            }
        }

        private fun watchdogPi(ctx: Context) = PendingIntent.getBroadcast(
            ctx, 7, Intent(ctx, WatchdogReceiver::class.java), piFlags(),
        )

        fun scheduleWatchdog(ctx: Context, delayMs: Long = 15 * 60_000L) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val at = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, watchdogPi(ctx))
            else am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, watchdogPi(ctx))
        }

        fun cancelWatchdog(ctx: Context) {
            (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(watchdogPi(ctx))
        }
    }
}

class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Storage.init(ctx)
        if (Settings.activeIds.isNotEmpty()) TunnelService.send(ctx, TunnelService.ACTION_WATCHDOG)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Storage.init(ctx); Profiles.load()
        val action = intent.action ?: return
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (Settings.activeIds.isNotEmpty()) TunnelService.send(ctx, TunnelService.ACTION_WATCHDOG)
            return
        }
        // LOCKED_BOOT_COMPLETED arrives first (before unlock); BOOT_COMPLETED later. Starting twice is harmless.
        if (Profiles.all.value.any { it.autoStart }) TunnelService.send(ctx, TunnelService.ACTION_BOOT)
    }
}
