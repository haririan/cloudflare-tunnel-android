package io.github.haririan.cftunnel.service

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import io.github.haririan.cftunnel.core.Level
import io.github.haririan.cftunnel.core.LogBus
import io.github.haririan.cftunnel.core.Phase
import io.github.haririan.cftunnel.core.Profile
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.TunnelRegistry
import io.github.haririan.cftunnel.engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Supervises one cloudflared process for one profile: start, log parsing, health checks through
 * the local metrics `/ready` endpoint, and restart with exponential backoff when it dies or stalls.
 */
class TunnelRunner(
    private val ctx: Context,
    val profile: Profile,
    private val scope: CoroutineScope,
) {
    @Volatile var wanted = false; private set
    @Volatile private var process: Process? = null
    private var job: Job? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val conns = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val src = profile.name

    fun start() {
        if (wanted && job?.isActive == true) return
        wanted = true
        TunnelRegistry.update(profile.id) { it.copy(phase = Phase.STARTING, startedAt = System.currentTimeMillis(), lastError = null) }
        job = scope.launch(Dispatchers.IO) { supervise() }
    }

    /** Skip the remaining backoff (e.g. network came back). */
    fun kick() { wake.trySend(Unit) }

    /** Restart the process now (network switched, user tapped restart). */
    fun restart(reason: String) {
        LogBus.app(profile.id, src, "Restarting: $reason")
        kick(); kill()
    }

    fun stop() {
        wanted = false
        kick(); kill()
        job?.cancel()
        TunnelRegistry.update(profile.id) { stopped(it) }
    }

    private fun kill() {
        val p = process ?: return
        runCatching { p.destroy() }
        scope.launch(Dispatchers.IO) {
            delay(4000)
            if (isAlive(p)) {
                if (Build.VERSION.SDK_INT >= 26) runCatching { p.destroyForcibly() }
                else pidOf(p)?.let { runCatching { android.os.Process.killProcess(it) } }
            }
        }
    }

    private suspend fun supervise() {
        var backoff = 2_000L
        var attempt = 0
        while (wanted && coroutineContext.isActive) {
            val began = System.currentTimeMillis()
            attempt++
            val exit = runCatching { runOnce(attempt) }.getOrElse { e ->
                LogBus.app(profile.id, src, "Engine failed to start: ${e.message}", Level.ERROR); -1
            }
            conns.clear()
            if (!wanted) break
            val lived = System.currentTimeMillis() - began
            if (lived > 120_000) backoff = 2_000L
            TunnelRegistry.update(profile.id) {
                it.copy(
                    phase = Phase.RECONNECTING, connections = 0, locations = emptyList(), connectedSince = null,
                    restarts = it.restarts + 1, nextRetryAt = System.currentTimeMillis() + backoff,
                    lastError = it.lastError ?: "cloudflared exited with code $exit",
                )
            }
            LogBus.app(profile.id, src, "cloudflared exited (code $exit). Reconnecting in ${backoff / 1000}s", Level.WARN)
            withTimeoutOrNull(backoff) { wake.receive() }
            backoff = (backoff * 2).coerceAtMost(60_000L)
        }
        TunnelRegistry.update(profile.id) { stopped(it) }
    }

    private suspend fun runOnce(attempt: Int): Int {
        val bin = Engine.active(ctx)
        if (!bin.exists()) error("engine binary missing (${bin.absolutePath})")
        val port = freePort()
        val cmd = mutableListOf(
            bin.absolutePath, "tunnel", "--no-autoupdate",
            "--protocol", profile.protocol,
            "--edge-ip-version", profile.edgeIpVersion,
            "--grace-period", "3s",
            "--metrics", "127.0.0.1:$port",
            "--loglevel", profile.logLevel,
        )
        if (profile.postQuantum) cmd += "--post-quantum"
        if (profile.extraArgs.isNotBlank()) cmd += profile.extraArgs.trim().split(Regex("\\s+"))
        cmd += "run"

        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        pb.directory(ctx.filesDir)
        pb.environment().apply {
            put("TUNNEL_TOKEN", profile.token())   // keeps the token out of the process list
            put("HOME", ctx.filesDir.absolutePath)
            put("TMPDIR", ctx.cacheDir.absolutePath)
        }
        val dns = dnsServers()
        LogBus.app(profile.id, src, "Starting cloudflared ${Engine.activeVersion(ctx)} (attempt $attempt, protocol ${profile.protocol}, DNS ${dns.joinToString()})")
        val p = pb.start()
        process = p
        // cloudflared reads its resolver config from //proc/self/fd/0 (patched /etc/resolv.conf)
        runCatching {
            p.outputStream.use { out ->
                out.write(buildString {
                    dns.forEach { append("nameserver ").append(it).append('\n') }
                    append("options timeout:3 attempts:2 rotate\n")
                }.toByteArray())
            }
        }
        TunnelRegistry.update(profile.id) { it.copy(phase = Phase.STARTING, nextRetryAt = null, protocol = profile.protocol) }

        val health = scope.launch(Dispatchers.IO) { healthLoop(p, port) }
        try {
            p.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { raw -> if (raw.isNotBlank()) onLine(raw) }
            }
            return p.waitFor()
        } finally {
            health.cancel()
            process = null
        }
    }

    private fun onLine(raw: String) {
        val line = LogBus.engine(profile.id, src, raw)
        val m = line.message
        when {
            m.startsWith("Registered tunnel connection") -> {
                val idx = field(m, "connIndex") ?: conns.size.toString()
                conns[idx] = field(m, "location") ?: "?"
                val proto = field(m, "protocol")
                TunnelRegistry.update(profile.id) {
                    it.copy(
                        phase = Phase.CONNECTED, connections = conns.size, locations = conns.values.distinct().sorted(),
                        protocol = proto ?: it.protocol, connectedSince = it.connectedSince ?: System.currentTimeMillis(),
                        lastError = null,
                    )
                }
            }
            m.startsWith("Unregistered tunnel connection") || m.startsWith("Connection terminated") -> {
                field(m, "connIndex")?.let { conns.remove(it) }
                TunnelRegistry.update(profile.id) {
                    it.copy(connections = conns.size, locations = conns.values.distinct().sorted(),
                        phase = if (conns.isEmpty()) Phase.RECONNECTING else it.phase)
                }
            }
            m.startsWith("Generated Connector ID:") -> {
                val id = m.substringAfter(":").trim()
                TunnelRegistry.update(profile.id) { it.copy(connectorId = id) }
            }
            line.level == Level.ERROR && (m.contains("Unauthorized") || m.contains("token") && m.contains("invalid", true)) -> {
                TunnelRegistry.update(profile.id) { it.copy(phase = Phase.ERROR, lastError = "Token rejected by Cloudflare. Check the tunnel still exists.") }
            }
            line.level == Level.ERROR -> {
                TunnelRegistry.update(profile.id) { it.copy(lastError = m.take(200)) }
            }
        }
    }

    /** Watchdog: the process can be alive but stuck with zero edge connections; restart it then. */
    private suspend fun healthLoop(p: Process, port: Int) {
        delay(20_000)
        var zeroSince: Long? = null
        while (coroutineContext.isActive && isAlive(p)) {
            val ready = readyConnections(port)
            if (ready != null) {
                if (ready > 0) {
                    zeroSince = null
                    TunnelRegistry.update(profile.id) {
                        it.copy(phase = Phase.CONNECTED, connections = maxOf(ready, conns.size),
                            connectedSince = it.connectedSince ?: System.currentTimeMillis())
                    }
                } else {
                    val now = System.currentTimeMillis()
                    zeroSince = zeroSince ?: now
                    if (Settings.watchdog && now - zeroSince > 180_000) {
                        LogBus.app(profile.id, src, "Watchdog: no edge connection for 3 minutes, restarting engine", Level.WARN)
                        zeroSince = null
                        runCatching { p.destroy() }
                    }
                }
            }
            delay(15_000)
        }
    }

    private fun readyConnections(port: Int): Int? = runCatching {
        val c = URL("http://127.0.0.1:$port/ready").openConnection() as HttpURLConnection
        c.connectTimeout = 2000; c.readTimeout = 2000
        try {
            val body = (if (c.responseCode < 400) c.inputStream else c.errorStream).bufferedReader().readText()
            Regex(""""readyConnections"\s*:\s*(\d+)""").find(body)?.groupValues?.get(1)?.toInt()
        } finally { c.disconnect() }
    }.getOrNull()

    private fun dnsServers(): List<String> {
        val fallback = listOf("1.1.1.1", "8.8.8.8")
        val list = when (Settings.dnsMode) {
            "cloudflare" -> listOf("1.1.1.1", "1.0.0.1")
            "google" -> listOf("8.8.8.8", "8.8.4.4")
            "quad9" -> listOf("9.9.9.9", "149.112.112.112")
            "custom" -> Settings.customDns.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }
            else -> systemDns()
        }
        return (list + fallback).distinct().take(3)
    }

    private fun systemDns(): List<String> = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = if (Build.VERSION.SDK_INT >= 23) cm.activeNetwork else cm.allNetworks.firstOrNull()
        val lp = net?.let { cm.getLinkProperties(it) }
        lp?.dnsServers.orEmpty().mapNotNull { a: InetAddress -> a.hostAddress }
            .filterNot { it.startsWith("fe80") }
    }.getOrDefault(emptyList())

    companion object {
        private val fieldRegex = java.util.concurrent.ConcurrentHashMap<String, Regex>()
        fun field(msg: String, key: String): String? =
            fieldRegex.getOrPut(key) { Regex("""(?:^|\s)$key=("?)([^\s"]+)\1""") }.find(msg)?.groupValues?.get(2)

        fun freePort(): Int = ServerSocket(0).use { it.localPort }

        fun isAlive(p: Process): Boolean =
            if (Build.VERSION.SDK_INT >= 26) p.isAlive
            else try { p.exitValue(); false } catch (e: IllegalThreadStateException) { true }

        fun pidOf(p: Process): Int? = runCatching {
            val f = p.javaClass.getDeclaredField("pid"); f.isAccessible = true; f.getInt(p)
        }.getOrNull()
    }
}

fun stopped(s: io.github.haririan.cftunnel.core.TunnelStatus) = s.copy(
    phase = Phase.STOPPED, connections = 0, locations = emptyList(), connectedSince = null, startedAt = null, nextRetryAt = null,
)

