package io.github.haririan.cftunnel.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class CfApiException(msg: String, val code: Int = 0) : Exception(msg)

fun JsonObject.str(k: String): String = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
fun JsonObject.arr(k: String): List<JsonObject> = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

data class Account(val id: String, val name: String)
data class Zone(val id: String, val name: String)
data class Tunnel(
    val id: String, val name: String, val status: String, val createdAt: String,
    val configSrc: String, val connections: List<JsonObject>,
)
data class Ingress(
    val hostname: String, val path: String, val service: String,
    val noTlsVerify: Boolean = false, val httpHostHeader: String = "", val extra: JsonObject? = null,
)
data class Route(val id: String, val network: String, val comment: String, val vnetId: String, val tunnelId: String)
data class VNet(val id: String, val name: String, val comment: String, val isDefault: Boolean)
data class AccessApp(val id: String, val name: String, val domain: String, val type: String)
data class Connector(val id: String, val version: String, val arch: String, val runAt: String, val conns: List<JsonObject>)
data class PermissionCheck(val feature: String, val permission: String, val ok: Boolean, val detail: String)

/** Thin Cloudflare API v4 client covering everything the app's API section offers. */
class CfApi(private val token: String) {
    private val base = "https://api.cloudflare.com/client/v4"
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()

    private suspend fun call(method: String, path: String, body: JsonElement? = null): JsonObject = withContext(Dispatchers.IO) {
        val rb = body?.toString()?.toRequestBody(jsonType)
        val req = Request.Builder().url(base + path)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json")
            .method(method, rb ?: if (method == "POST" || method == "PUT" || method == "PATCH") "{}".toRequestBody(jsonType) else null)
            .build()
        http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: throw CfApiException("HTTP ${r.code}", r.code)
            if (!r.isSuccessful || o["success"]?.jsonPrimitive?.booleanOrNull == false) {
                val err = o.arr("errors").joinToString("; ") { "${it.str("message")} (${it.str("code")})" }
                throw CfApiException(err.ifBlank { "HTTP ${r.code}" }, r.code)
            }
            o
        }
    }

    private suspend fun list(path: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        var page = 1
        while (page < 20) {
            val sep = if (path.contains('?')) "&" else "?"
            val o = call("GET", "$path${sep}page=$page&per_page=50")
            out += (o["result"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            val info = o.obj("result_info") ?: break
            val totalPages = info.str("total_pages").toIntOrNull() ?: break
            if (page >= totalPages) break
            page++
        }
        return out
    }

    // ---- token & accounts ----
    suspend fun verify(): String {
        val r = runCatching { call("GET", "/user/tokens/verify") }.getOrElse {
            // account-owned tokens are verified on the account endpoint
            val acc = accounts().firstOrNull() ?: throw it
            call("GET", "/accounts/${acc.id}/tokens/verify")
        }
        return r.obj("result")?.str("status").orEmpty()
    }

    suspend fun accounts(): List<Account> = list("/accounts").map { Account(it.str("id"), it.str("name")) }
    suspend fun zones(accountId: String): List<Zone> =
        list("/zones?account.id=$accountId").map { Zone(it.str("id"), it.str("name")) }

    // ---- tunnels ----
    suspend fun tunnels(acc: String): List<Tunnel> =
        list("/accounts/$acc/cfd_tunnel?is_deleted=false").map(::toTunnel)

    private fun toTunnel(o: JsonObject) = Tunnel(
        o.str("id"), o.str("name"), o.str("status"), o.str("created_at"),
        o.str("config_src").ifBlank { if (o.bool("remote_config")) "cloudflare" else "local" }, o.arr("connections"),
    )

    suspend fun createTunnel(acc: String, name: String): Pair<Tunnel, String> {
        val o = call("POST", "/accounts/$acc/cfd_tunnel", buildJsonObject {
            put("name", name); put("config_src", "cloudflare")
        }).obj("result")!!
        val t = toTunnel(o)
        val token = o.str("token").ifBlank { tunnelToken(acc, t.id) }
        return t to token
    }

    suspend fun tunnelToken(acc: String, id: String): String =
        call("GET", "/accounts/$acc/cfd_tunnel/$id/token")["result"]!!.jsonPrimitive.content

    suspend fun renameTunnel(acc: String, id: String, name: String) {
        call("PATCH", "/accounts/$acc/cfd_tunnel/$id", buildJsonObject { put("name", name) })
    }

    suspend fun deleteTunnel(acc: String, id: String) {
        runCatching { cleanupConnections(acc, id) }
        call("DELETE", "/accounts/$acc/cfd_tunnel/$id")
    }

    suspend fun connectors(acc: String, id: String): List<Connector> =
        (call("GET", "/accounts/$acc/cfd_tunnel/$id/connections")["result"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .map { Connector(it.str("id"), it.str("client_version").ifBlank { it.str("version") }, it.str("arch"), it.str("run_at"), it.arr("conns")) }

    suspend fun cleanupConnections(acc: String, id: String, connectorId: String? = null) {
        call("DELETE", "/accounts/$acc/cfd_tunnel/$id/connections" + (connectorId?.let { "?client_id=$it" } ?: ""))
    }

    // ---- ingress (public hostnames) ----
    suspend fun config(acc: String, id: String): JsonObject =
        call("GET", "/accounts/$acc/cfd_tunnel/$id/configurations").obj("result")?.obj("config") ?: JsonObject(emptyMap())

    suspend fun ingress(acc: String, id: String): List<Ingress> =
        config(acc, id).arr("ingress").filter { it.str("hostname").isNotBlank() }.map {
            val or = it.obj("originRequest")
            Ingress(it.str("hostname"), it.str("path"), it.str("service"),
                or?.bool("noTLSVerify") ?: false, or?.str("httpHostHeader").orEmpty(), or)
        }

    /** Writes the full ingress list, keeping other config keys and ending with the catch-all rule. */
    suspend fun putIngress(acc: String, id: String, rules: List<Ingress>) {
        val current = config(acc, id)
        val catchAll = current.arr("ingress").lastOrNull { it.str("hostname").isBlank() && it.str("path").isBlank() }
            ?: buildJsonObject { put("service", "http_status:404") }
        val cfg = buildJsonObject {
            current.forEach { (k, v) -> if (k != "ingress") put(k, v) }
            putJsonArray("ingress") {
                rules.forEach { r ->
                    add(buildJsonObject {
                        put("hostname", r.hostname)
                        if (r.path.isNotBlank()) put("path", r.path)
                        put("service", r.service)
                        val origin = buildJsonObject {
                            r.extra?.forEach { (k, v) -> if (k != "noTLSVerify" && k != "httpHostHeader") put(k, v) }
                            if (r.noTlsVerify) put("noTLSVerify", true)
                            if (r.httpHostHeader.isNotBlank()) put("httpHostHeader", r.httpHostHeader)
                        }
                        if (origin.isNotEmpty()) put("originRequest", origin)
                    })
                }
                add(catchAll)
            }
        }
        call("PUT", "/accounts/$acc/cfd_tunnel/$id/configurations", buildJsonObject { put("config", cfg) })
    }

    // ---- DNS ----
    fun zoneFor(host: String, zones: List<Zone>): Zone? =
        zones.filter { host == it.name || host.endsWith("." + it.name) }.maxByOrNull { it.name.length }

    /** Creates or updates a proxied CNAME host -> <tunnel>.cfargotunnel.com. */
    suspend fun upsertTunnelCname(zone: Zone, host: String, tunnelId: String): String {
        val target = "$tunnelId.cfargotunnel.com"
        val existing = list("/zones/${zone.id}/dns_records?name=$host").firstOrNull()
        val body = buildJsonObject {
            put("type", "CNAME"); put("name", host); put("content", target); put("proxied", true)
            put("comment", "Cloudflare Tunnel for Android")
        }
        return if (existing == null) {
            call("POST", "/zones/${zone.id}/dns_records", body); "created"
        } else if (existing.str("type") == "CNAME" && existing.str("content") == target) {
            "already set"
        } else if (existing.str("type") == "CNAME") {
            call("PUT", "/zones/${zone.id}/dns_records/${existing.str("id")}", body); "updated"
        } else throw CfApiException("$host already has a ${existing.str("type")} record")
    }

    suspend fun deleteTunnelCname(zone: Zone, host: String, tunnelId: String) {
        list("/zones/${zone.id}/dns_records?type=CNAME&name=$host")
            .filter { it.str("content") == "$tunnelId.cfargotunnel.com" }
            .forEach { call("DELETE", "/zones/${zone.id}/dns_records/${it.str("id")}") }
    }

    // ---- private networks ----
    suspend fun routes(acc: String, tunnelId: String? = null): List<Route> =
        list("/accounts/$acc/teamnet/routes?is_deleted=false" + (tunnelId?.let { "&tunnel_id=$it" } ?: "")).map {
            Route(it.str("id"), it.str("network"), it.str("comment"), it.str("virtual_network_id"), it.str("tunnel_id"))
        }

    suspend fun addRoute(acc: String, tunnelId: String, cidr: String, comment: String, vnetId: String?) {
        call("POST", "/accounts/$acc/teamnet/routes", buildJsonObject {
            put("network", cidr); put("tunnel_id", tunnelId); put("comment", comment)
            if (!vnetId.isNullOrBlank()) put("virtual_network_id", vnetId)
        })
    }

    suspend fun deleteRoute(acc: String, routeId: String) { call("DELETE", "/accounts/$acc/teamnet/routes/$routeId") }

    suspend fun vnets(acc: String): List<VNet> =
        list("/accounts/$acc/teamnet/virtual_networks?is_deleted=false").map {
            VNet(it.str("id"), it.str("name"), it.str("comment"), it.bool("is_default_network"))
        }

    suspend fun addVnet(acc: String, name: String, comment: String) {
        call("POST", "/accounts/$acc/teamnet/virtual_networks", buildJsonObject { put("name", name); put("comment", comment) })
    }

    suspend fun deleteVnet(acc: String, id: String) { call("DELETE", "/accounts/$acc/teamnet/virtual_networks/$id") }

    // ---- Access ----
    suspend fun accessApps(acc: String): List<AccessApp> =
        list("/accounts/$acc/access/apps").map { AccessApp(it.str("id"), it.str("name"), it.str("domain"), it.str("type")) }

    /** Self-hosted Access app on a hostname, allowing the given emails and/or email domains. */
    suspend fun protectWithAccess(acc: String, host: String, emails: List<String>, domains: List<String>) {
        val app = call("POST", "/accounts/$acc/access/apps", buildJsonObject {
            put("name", host); put("domain", host); put("type", "self_hosted"); put("session_duration", "24h")
            put("app_launcher_visible", true)
        }).obj("result")!!
        call("POST", "/accounts/$acc/access/apps/${app.str("id")}/policies", buildJsonObject {
            put("name", "Allow listed users"); put("decision", "allow"); put("precedence", 1)
            putJsonArray("include") {
                emails.forEach { e -> add(buildJsonObject { putJsonObject("email") { put("email", e) } }) }
                domains.forEach { d -> add(buildJsonObject { putJsonObject("email_domain") { put("domain", d) } }) }
            }
        })
    }

    suspend fun deleteAccessApp(acc: String, id: String) { call("DELETE", "/accounts/$acc/access/apps/$id") }

    // ---- permission check ----
    suspend fun checkPermissions(acc: String): List<PermissionCheck> {
        suspend fun probe(feature: String, perm: String, block: suspend () -> Any?): PermissionCheck =
            runCatching { block(); PermissionCheck(feature, perm, true, "OK") }
                .getOrElse { PermissionCheck(feature, perm, false, it.message ?: "denied") }
        val zones = runCatching { zones(acc) }.getOrDefault(emptyList())
        return listOf(
            probe("Token is active", "—") { verify() },
            probe("List & manage tunnels", "Account · Cloudflare Tunnel · Edit") { tunnels(acc) },
            probe("Zones for hostnames", "Zone · Zone · Read") { zones(acc) },
            probe("DNS records (auto CNAME)", "Zone · DNS · Edit") {
                zones.firstOrNull()?.let { list("/zones/${it.id}/dns_records?per_page=1") } ?: error("no zones visible")
            },
            probe("Private network routes", "Account · Cloudflare Tunnel · Edit") { routes(acc) },
            probe("Virtual networks", "Account · Cloudflare Tunnel · Edit") { vnets(acc) },
            probe("Access applications", "Account · Access: Apps and Policies · Edit") { accessApps(acc) },
        )
    }

    companion object {
        val http: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
        }
        private fun JsonArray?.orEmpty(): JsonArray = this ?: JsonArray(emptyList())
        @Suppress("unused") private val keep = listOf(JsonNull, buildJsonArray { })
    }
}
