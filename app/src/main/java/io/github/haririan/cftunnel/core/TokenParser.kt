package io.github.haririan.cftunnel.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pulls a Cloudflare Tunnel token out of anything the dashboard shows:
 *  - `cloudflared.exe service install eyJ...`
 *  - `sudo cloudflared service install eyJ...`
 *  - `cloudflared tunnel run --token eyJ...`
 *  - `docker run cloudflare/cloudflared:latest tunnel --no-autoupdate run --token eyJ...`
 *  - `TUNNEL_TOKEN=eyJ...` or the bare token
 * and validates it (base64 JSON `{"a": accountTag, "t": tunnelId, "s": secret}`).
 */
object TokenParser {

    data class TunnelToken(val accountTag: String, val tunnelId: String, val secret: String, val raw: String)

    sealed class Result {
        data class Ok(val token: TunnelToken) : Result()
        data class Error(val message: String) : Result()
        data object Empty : Result()
    }

    private val flagRegex = Regex("""(?:--token(?:=|\s+)|TUNNEL_TOKEN=)["']?([A-Za-z0-9_\-+/=]{20,})""")
    private val jwtLike = Regex("""eyJ[A-Za-z0-9_\-+/=]{30,}""")
    private val uuid = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    private val json = Json { ignoreUnknownKeys = true }

    fun extract(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        flagRegex.find(text)?.let { return it.groupValues[1] }
        jwtLike.findAll(text).maxByOrNull { it.value.length }?.let { return it.value }
        val words = text.split(Regex("\\s+")).filter { it.length >= 40 }
        return words.maxByOrNull { it.length }?.trim('"', '\'')
    }

    fun parse(input: String): Result {
        if (input.isBlank()) return Result.Empty
        val raw = extract(input) ?: return Result.Error("No token found in the pasted text")
        val bytes = Base64.decode(raw) ?: return Result.Error("Token is not valid base64")
        val obj = try {
            json.parseToJsonElement(bytes.decodeToString()).jsonObject
        } catch (e: Exception) {
            return Result.Error("Token does not contain tunnel credentials")
        }
        val a = obj["a"]?.jsonPrimitive?.content.orEmpty()
        val t = obj["t"]?.jsonPrimitive?.content.orEmpty()
        val s = obj["s"]?.jsonPrimitive?.content.orEmpty()
        if (a.length < 16) return Result.Error("Account tag missing in token")
        if (!uuid.matches(t)) return Result.Error("Tunnel ID missing or malformed")
        val secret = Base64.decode(s)
        if (secret == null || secret.size < 32) return Result.Error("Tunnel secret missing or too short")
        return Result.Ok(TunnelToken(a, t.lowercase(), s, raw))
    }
}

/** Minimal base64 decoder that accepts both standard and URL-safe alphabets, with or without padding. */
object Base64 {
    private val table = IntArray(256) { -1 }.apply {
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".forEachIndexed { i, c -> this[c.code] = i }
        this['-'.code] = 62; this['_'.code] = 63
    }
    private const val ENC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun decode(s: String): ByteArray? {
        val clean = s.trim().trimEnd('=')
        if (clean.isEmpty()) return null
        val out = java.io.ByteArrayOutputStream(clean.length * 3 / 4)
        var buf = 0; var bits = 0
        for (ch in clean) {
            if (ch.code > 255) return null
            val v = table[ch.code]
            if (v < 0) { if (ch.isWhitespace()) continue else return null }
            buf = (buf shl 6) or v; bits += 6
            if (bits >= 8) { bits -= 8; out.write((buf shr bits) and 0xFF) }
        }
        return out.toByteArray()
    }

    fun encode(b: ByteArray): String {
        val sb = StringBuilder((b.size + 2) / 3 * 4)
        var i = 0
        while (i < b.size) {
            val n = (b[i].toInt() and 0xFF shl 16) or
                ((if (i + 1 < b.size) b[i + 1].toInt() and 0xFF else 0) shl 8) or
                (if (i + 2 < b.size) b[i + 2].toInt() and 0xFF else 0)
            sb.append(ENC[n shr 18 and 63]).append(ENC[n shr 12 and 63])
            sb.append(if (i + 1 < b.size) ENC[n shr 6 and 63] else '=')
            sb.append(if (i + 2 < b.size) ENC[n and 63] else '=')
            i += 3
        }
        return sb.toString()
    }
}
