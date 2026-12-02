package io.github.haririan.cftunnel.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Level(val tag: String) { DEBUG("DBG"), INFO("INF"), WARN("WRN"), ERROR("ERR"), EVENT("APP") }

data class LogLine(
    val seq: Long,
    val time: Long,
    val profileId: String?,
    val source: String,
    val level: Level,
    val message: String,
)

/** In-memory ring buffer of cloudflared + app logs, mirrored to a rotating file for export. */
object LogBus {
    private const val MAX = 4000
    private val buf = ArrayDeque<LogLine>(MAX)
    private var seq = 0L
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val levelRegex = Regex("""(?:^|\s)(DBG|INF|WRN|ERR|FTL)\s+(.*)$""")

    fun app(profileId: String?, source: String, msg: String, level: Level = Level.EVENT) =
        add(profileId, source, level, msg)

    /** Parses a raw cloudflared line (`2026-12-01T20:00:00Z INF Registered tunnel connection ...`). */
    fun engine(profileId: String, source: String, raw: String): LogLine {
        val m = levelRegex.find(raw.trim())
        val (level, msg) = if (m != null) {
            val lv = when (m.groupValues[1]) {
                "DBG" -> Level.DEBUG; "INF" -> Level.INFO; "WRN" -> Level.WARN; else -> Level.ERROR
            }
            lv to m.groupValues[2]
        } else Level.INFO to raw.trim()
        return add(profileId, source, level, msg)
    }

    @Synchronized
    fun add(profileId: String?, source: String, level: Level, msg: String): LogLine {
        val line = LogLine(++seq, System.currentTimeMillis(), profileId, source, level, msg)
        if (buf.size >= MAX) buf.removeFirst()
        buf.addLast(line)
        _version.value = seq
        persist(line)
        return line
    }

    @Synchronized
    fun snapshot(): List<LogLine> = buf.toList()

    @Synchronized
    fun clear() {
        buf.clear(); _version.value = ++seq
        runCatching { logFile()?.delete() }
    }

    fun format(l: LogLine) = "${fmt.format(Date(l.time))} ${l.level.tag} [${l.source}] ${l.message}"

    private fun logFile(): File? = if (Storage.isReady) File(Storage.ctx.filesDir, "logs/tunnel.log") else null

    private fun persist(l: LogLine) {
        val f = logFile() ?: return
        runCatching {
            f.parentFile?.mkdirs()
            if (f.length() > 2_000_000) {
                val old = File(f.parentFile, "tunnel.1.log"); old.delete(); f.renameTo(old)
            }
            f.appendText(format(l) + "\n")
        }
    }

    /** Full log (previous + current file) for sharing. */
    fun exportText(): String {
        val f = logFile() ?: return snapshot().joinToString("\n") { format(it) }
        val old = File(f.parentFile, "tunnel.1.log")
        return buildString {
            if (old.exists()) append(old.readText())
            if (f.exists()) append(f.readText())
        }.ifEmpty { snapshot().joinToString("\n") { format(it) } }
    }

    fun setForPreview(lines: List<Triple<String?, Level, String>>, sourceOf: (String?) -> String) {
        synchronized(this) { buf.clear() }
        val now = System.currentTimeMillis()
        lines.forEachIndexed { i, (pid, lv, msg) ->
            synchronized(this) {
                val line = LogLine(++seq, now - (lines.size - i) * 1700L, pid, sourceOf(pid), lv, msg)
                buf.addLast(line)
            }
        }
        _version.value = seq
    }
}

enum class Phase { STOPPED, STARTING, CONNECTED, RECONNECTING, ERROR }

data class TunnelStatus(
    val phase: Phase = Phase.STOPPED,
    val connections: Int = 0,
    val locations: List<String> = emptyList(),
    val protocol: String? = null,
    val startedAt: Long? = null,
    val connectedSince: Long? = null,
    val restarts: Int = 0,
    val lastError: String? = null,
    val connectorId: String? = null,
    val nextRetryAt: Long? = null,
)

object TunnelRegistry {
    private val _states = MutableStateFlow<Map<String, TunnelStatus>>(emptyMap())
    val states: StateFlow<Map<String, TunnelStatus>> = _states

    fun get(id: String) = _states.value[id] ?: TunnelStatus()

    @Synchronized
    fun update(id: String, f: (TunnelStatus) -> TunnelStatus) {
        _states.value = _states.value + (id to f(get(id)))
    }

    @Synchronized
    fun remove(id: String) { _states.value = _states.value - id }

    fun setForPreview(map: Map<String, TunnelStatus>) { _states.value = map }

    val anyActive get() = _states.value.values.any { it.phase != Phase.STOPPED }
}
