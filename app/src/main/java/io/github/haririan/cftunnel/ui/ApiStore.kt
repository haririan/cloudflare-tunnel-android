package io.github.haririan.cftunnel.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.haririan.cftunnel.api.Account
import io.github.haririan.cftunnel.api.AccessApp
import io.github.haririan.cftunnel.api.CfApi
import io.github.haririan.cftunnel.api.Connector
import io.github.haririan.cftunnel.api.Ingress
import io.github.haririan.cftunnel.api.PermissionCheck
import io.github.haririan.cftunnel.api.Route as NetRoute
import io.github.haririan.cftunnel.api.Tunnel
import io.github.haririan.cftunnel.api.VNet
import io.github.haririan.cftunnel.api.Zone
import io.github.haririan.cftunnel.core.Crypto
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.Storage

data class TunnelDetail(
    val ingress: List<Ingress> = emptyList(),
    val connectors: List<Connector> = emptyList(),
    val routes: List<NetRoute> = emptyList(),
    val access: List<AccessApp> = emptyList(),
    val loaded: Boolean = false,
)

/** UI state for the optional Cloudflare API section. */
object ApiStore {
    var hasToken by mutableStateOf(false)
    var accounts by mutableStateOf<List<Account>>(emptyList())
    var accountId by mutableStateOf("")
    var tunnels by mutableStateOf<List<Tunnel>>(emptyList())
    var zones by mutableStateOf<List<Zone>>(emptyList())
    var vnets by mutableStateOf<List<VNet>>(emptyList())
    var perms by mutableStateOf<List<PermissionCheck>>(emptyList())
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val details = mutableStateMapOf<String, TunnelDetail>()
    var preview = false

    fun init() {
        if (preview || !Storage.isReady) return
        hasToken = Settings.apiTokenEnc.isNotEmpty()
        accountId = Settings.apiAccountId
    }

    fun api(): CfApi? = if (!Storage.isReady) null else Crypto.decrypt(Settings.apiTokenEnc).takeIf { it.isNotBlank() }?.let { CfApi(it) }

    suspend fun <T> run(block: suspend (CfApi) -> T): T? {
        if (preview) return null
        val a = api() ?: return null
        busy = true; error = null
        return try { block(a) } catch (e: Exception) { error = e.message ?: e.javaClass.simpleName; null } finally { busy = false }
    }

    suspend fun saveToken(token: String) {
        Settings.apiTokenEnc = Crypto.encrypt(token.trim())
        hasToken = true
        refreshAll()
        if (accounts.isEmpty()) { /* keep error visible */ }
    }

    fun forget() {
        Settings.apiTokenEnc = ""; Settings.apiAccountId = ""
        hasToken = false; accounts = emptyList(); tunnels = emptyList(); perms = emptyList(); zones = emptyList(); vnets = emptyList()
        details.clear(); accountId = ""; error = null
    }

    suspend fun refreshAll() {
        run { api ->
            val accs = api.accounts()
            accounts = accs
            if (accountId.isBlank() || accs.none { it.id == accountId }) {
                accountId = accs.firstOrNull()?.id.orEmpty(); Settings.apiAccountId = accountId
            }
            if (accountId.isNotBlank()) {
                tunnels = api.tunnels(accountId).sortedByDescending { it.createdAt }
                zones = runCatching { api.zones(accountId) }.getOrDefault(emptyList())
                vnets = runCatching { api.vnets(accountId) }.getOrDefault(emptyList())
            }
        }
    }

    suspend fun selectAccount(id: String) { accountId = id; Settings.apiAccountId = id; tunnels = emptyList(); details.clear(); refreshAll() }

    suspend fun checkPerms() { run { perms = it.checkPermissions(accountId) } }

    suspend fun loadDetail(id: String) {
        run { api ->
            val ing = runCatching { api.ingress(accountId, id) }.getOrDefault(emptyList())
            val cons = runCatching { api.connectors(accountId, id) }.getOrDefault(emptyList())
            val rts = runCatching { api.routes(accountId, id) }.getOrDefault(emptyList())
            val hosts = ing.map { it.hostname }.toSet()
            val acc = runCatching { api.accessApps(accountId) }.getOrDefault(emptyList()).filter { it.domain.substringBefore('/') in hosts }
            details[id] = TunnelDetail(ing, cons, rts, acc, true)
        }
    }
}
