package io.github.haririan.cftunnel.core

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Device-protected storage, so tunnels can start before the first unlock after a reboot. */
object Storage {
    lateinit var ctx: Context
        private set

    fun init(app: Context) {
        val base = app.applicationContext
        ctx = if (Build.VERSION.SDK_INT >= 24) {
            val de = base.createDeviceProtectedStorageContext()
            // one-time migration of anything written before direct-boot support
            runCatching { de.moveSharedPreferencesFrom(base, PREFS) }
            de
        } else base
    }

    val isReady get() = ::ctx.isInitialized
    val prefs: SharedPreferences get() = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun file(name: String) = java.io.File(ctx.filesDir, name)

    private const val PREFS = "cftunnel"
}

/**
 * Secrets (tunnel tokens, API token) are encrypted with an AES-256-GCM key that lives in the
 * Android Keystore and never leaves the device. Android 5.x has no Keystore AES, so there
 * values are only stored in the app's private storage.
 */
object Crypto {
    private const val ALIAS = "cftunnel.secrets.v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        if (Build.VERSION.SDK_INT < 23) return "p0:" + Base64.encode(plain.encodeToByteArray())
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            "k1:" + Base64.encode(c.iv) + ":" + Base64.encode(c.doFinal(plain.encodeToByteArray()))
        } catch (e: Exception) {
            "p0:" + Base64.encode(plain.encodeToByteArray())
        }
    }

    fun decrypt(enc: String): String {
        if (enc.isEmpty()) return ""
        return try {
            when {
                enc.startsWith("p0:") -> Base64.decode(enc.substring(3))!!.decodeToString()
                enc.startsWith("k1:") -> {
                    val (iv, data) = enc.substring(3).split(":")
                    val c = Cipher.getInstance("AES/GCM/NoPadding")
                    c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv)!!))
                    c.doFinal(Base64.decode(data)!!).decodeToString()
                }
                else -> enc
            }
        } catch (e: Exception) { "" }
    }
}

object Settings {
    private val p get() = Storage.prefs

    var theme: String
        get() = p.getString("theme", "dark") ?: "dark"
        set(v) { p.edit().putString("theme", v).apply(); themeFlow.value = v }
    val themeFlow by lazy { kotlinx.coroutines.flow.MutableStateFlow(if (Storage.isReady) theme else "dark") }

    /** system | cloudflare | google | quad9 | custom */
    var dnsMode: String
        get() = p.getString("dns_mode", "system") ?: "system"
        set(v) = p.edit().putString("dns_mode", v).apply()
    var customDns: String
        get() = p.getString("dns_custom", "1.1.1.1, 1.0.0.1") ?: ""
        set(v) = p.edit().putString("dns_custom", v).apply()

    var watchdog: Boolean
        get() = p.getBoolean("watchdog", true)
        set(v) = p.edit().putBoolean("watchdog", v).apply()
    var wifiLock: Boolean
        get() = p.getBoolean("wifi_lock", true)
        set(v) = p.edit().putBoolean("wifi_lock", v).apply()
    var useUpdatedEngine: Boolean
        get() = p.getBoolean("engine_updated", false)
        set(v) = p.edit().putBoolean("engine_updated", v).apply()

    /** Profiles the user wants running right now; restored if Android kills and restarts the service. */
    var activeIds: Set<String>
        get() = p.getStringSet("active_ids", emptySet())?.toSet() ?: emptySet()
        set(v) = p.edit().putStringSet("active_ids", v).apply()

    var apiTokenEnc: String
        get() = p.getString("api_token", "") ?: ""
        set(v) = p.edit().putString("api_token", v).apply()
    var apiAccountId: String
        get() = p.getString("api_account", "") ?: ""
        set(v) = p.edit().putString("api_account", v).apply()
    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) = p.edit().putBoolean("onboarded", v).apply()
}
