package io.github.haririan.cftunnel.engine

import android.content.Context
import android.os.Build
import io.github.haririan.cftunnel.BuildConfig
import io.github.haririan.cftunnel.core.Settings
import io.github.haririan.cftunnel.core.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The cloudflared engine. The bundled binary is built from github.com/cloudflare/cloudflared and
 * shipped as lib/<abi>/libcloudflared.so. Updates are downloaded from the official GitHub release,
 * patched in place (/etc/resolv.conf -> //proc/self/fd/0, same length) and stored in app storage.
 */
object Engine {
    const val RESOLV = "/etc/resolv.conf"
    const val RESOLV_PATCH = "//proc/self/fd/0"

    data class Release(val tag: String, val url: String, val size: Long, val notes: String, val htmlUrl: String)

    fun bundled(ctx: Context) = File(ctx.applicationInfo.nativeLibraryDir, "libcloudflared.so")
    private fun updatedFile() = File(Storage.ctx.filesDir, "engine/cloudflared")

    fun active(ctx: Context): File {
        val up = updatedFile()
        return if (Settings.useUpdatedEngine && up.canExecute()) up else bundled(ctx)
    }

    val bundledVersion: String get() = BuildConfig.ENGINE_VERSION

    fun activeVersion(ctx: Context): String {
        if (Settings.useUpdatedEngine && updatedFile().canExecute()) {
            return Storage.prefs.getString("engine_updated_version", null) ?: "updated"
        }
        return bundledVersion
    }

    fun hasUpdatedEngine() = updatedFile().canExecute()

    /** Asks the binary itself: `cloudflared --version`. */
    suspend fun probeVersion(file: File): String? = withContext(Dispatchers.IO) {
        runCatching {
            val p = ProcessBuilder(file.absolutePath, "--version").redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            Regex("""version\s+(\S+)""").find(out)?.groupValues?.get(1)
        }.getOrNull()
    }

    fun assetName(): String? {
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.startsWith("arm64") -> "cloudflared-linux-arm64"
            abi.startsWith("armeabi") -> "cloudflared-linux-arm"
            abi == "x86_64" -> "cloudflared-linux-amd64"
            abi == "x86" -> "cloudflared-linux-386"
            else -> null
        }
    }

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    }

    suspend fun latest(): Release = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://api.github.com/repos/cloudflare/cloudflared/releases/latest")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("GitHub answered HTTP ${r.code}")
            val o = Json.parseToJsonElement(r.body!!.string()).jsonObject
            val tag = o["tag_name"]!!.jsonPrimitive.content
            val name = assetName() ?: error("Unsupported CPU: ${Build.SUPPORTED_ABIS.joinToString()}")
            val asset = o["assets"]!!.jsonArray.map { it.jsonObject }
                .firstOrNull { it["name"]?.jsonPrimitive?.content == name } ?: error("Release $tag has no $name")
            Release(
                tag = tag,
                url = asset["browser_download_url"]!!.jsonPrimitive.content,
                size = asset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
                notes = o["body"]?.jsonPrimitive?.content.orEmpty(),
                htmlUrl = o["html_url"]?.jsonPrimitive?.content.orEmpty(),
            )
        }
    }

    fun isNewer(remote: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v').split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(remote); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Downloads, patches, verifies and activates a release. */
    suspend fun install(release: Release, progress: (Float) -> Unit): String = withContext(Dispatchers.IO) {
        val dir = File(Storage.ctx.filesDir, "engine").apply { mkdirs() }
        val tmp = File(dir, "cloudflared.download")
        http.newCall(Request.Builder().url(release.url).build()).execute().use { r ->
            if (!r.isSuccessful) error("Download failed: HTTP ${r.code}")
            val body = r.body!!
            val total = body.contentLength().takeIf { it > 0 } ?: release.size
            body.byteStream().use { input ->
                tmp.outputStream().use { out ->
                    val b = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        val n = input.read(b); if (n < 0) break
                        out.write(b, 0, n); done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        }
        val patched = patchResolv(tmp)
        if (patched == 0) error("Could not find the DNS config path in the binary; refusing to install")
        tmp.setExecutable(true, false); tmp.setReadable(true, false)
        val v = probeVersion(tmp) ?: error("Downloaded engine does not run on this device")
        val target = updatedFile()
        target.delete()
        if (!tmp.renameTo(target)) error("Could not activate the new engine")
        target.setExecutable(true, false)
        Storage.prefs.edit().putString("engine_updated_version", v).apply()
        Settings.useUpdatedEngine = true
        v
    }

    fun revertToBundled() {
        Settings.useUpdatedEngine = false
        updatedFile().delete()
    }

    /** Same-length in-place replacement of every "/etc/resolv.conf" occurrence. Returns the count. */
    fun patchResolv(f: File): Int {
        val bytes = f.readBytes()
        val needle = RESOLV.toByteArray(); val repl = RESOLV_PATCH.toByteArray()
        var count = 0; var i = 0
        outer@ while (i <= bytes.size - needle.size) {
            for (j in needle.indices) if (bytes[i + j] != needle[j]) { i++; continue@outer }
            System.arraycopy(repl, 0, bytes, i, repl.size); count++; i += needle.size
        }
        if (count > 0) f.writeBytes(bytes)
        return count
    }
}
