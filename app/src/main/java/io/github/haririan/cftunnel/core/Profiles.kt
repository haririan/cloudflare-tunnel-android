package io.github.haririan.cftunnel.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val tokenEnc: String,
    val tunnelId: String,
    val accountTag: String,
    /** auto | quic | http2 */
    val protocol: String = "auto",
    /** auto | 4 | 6 */
    val edgeIpVersion: String = "auto",
    val autoStart: Boolean = true,
    val postQuantum: Boolean = false,
    /** debug | info | warn | error */
    val logLevel: String = "info",
    val extraArgs: String = "",
    val hue: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val shortId get() = tunnelId.take(8)
    fun token(): String = Crypto.decrypt(tokenEnc)
}

object Profiles {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val _all = MutableStateFlow<List<Profile>>(emptyList())
    val all: StateFlow<List<Profile>> = _all
    private var loaded = false

    @Synchronized
    fun load() {
        if (loaded || !Storage.isReady) return
        loaded = true
        val f = Storage.file("profiles.json")
        _all.value = runCatching { json.decodeFromString<List<Profile>>(f.readText()) }.getOrDefault(emptyList())
    }

    fun get(id: String) = _all.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsert(p: Profile) {
        val list = _all.value.toMutableList()
        val i = list.indexOfFirst { it.id == p.id }
        if (i >= 0) list[i] = p else list += p
        save(list)
    }

    @Synchronized
    fun delete(id: String) = save(_all.value.filterNot { it.id == id })

    fun create(name: String, token: TokenParser.TunnelToken, base: Profile? = null): Profile {
        val hue = base?.hue ?: (_all.value.size * 47) % 360
        return (base ?: Profile(name = name, tokenEnc = "", tunnelId = "", accountTag = "")).copy(
            name = name.ifBlank { "Tunnel ${token.tunnelId.take(8)}" },
            tokenEnc = Crypto.encrypt(token.raw),
            tunnelId = token.tunnelId,
            accountTag = token.accountTag,
            hue = hue,
        )
    }

    /** For tests / screenshots. */
    fun setForPreview(list: List<Profile>) { loaded = true; _all.value = list }

    private fun save(list: List<Profile>) {
        _all.value = list
        if (!Storage.isReady) return
        val f = Storage.file("profiles.json")
        val tmp = java.io.File(f.parentFile, "profiles.json.tmp")
        tmp.writeText(json.encodeToString(list))
        tmp.renameTo(f)
    }
}
