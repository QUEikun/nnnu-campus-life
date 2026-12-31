package com.qzc.campuslife.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 本机凭据加密（v0.43 起）。
 *
 * 以前的 `encodePass` 是固定盐异或 + Base64，盐写在公开仓库里，等于明文。
 * 现在改用 Android Keystore 里的 AES-256-GCM 密钥（密钥不导出、随系统凭据存储），
 * 存进 SharedPreferences 的格式为 `v2:<base64(iv + ciphertext)>`。
 *
 * 兼容旧数据：没有 `v2:` 前缀的值仍按旧异或算法解出，并在 [migrateLegacy] 里一次性重写成 v2。
 * 所有账号密码仍然只存本机，不上传。
 */
object SecretBox {
    private const val ALIAS = "campuslife_cred_v1"
    private const val PREFIX = "v2:"
    private const val LEGACY_SALT = "campuslife-2026"
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var cachedKey: SecretKey? = null

    /** 在 MainActivity.onCreate 调一次：初始化上下文并把旧格式凭据迁移到 v2 */
    fun init(ctx: Context) {
        migrateLegacy(ctx.applicationContext)
    }

    private fun key(): SecretKey {
        cachedKey?.let { return it }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) {
            cachedKey = existing.secretKey
            return existing.secretKey
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false)
                .build()
        )
        val created = gen.generateKey()
        cachedKey = created
        return created
    }

    fun encrypt(raw: String): String {
        if (raw.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val iv = cipher.iv
            val ct = cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.encodeToString(iv + ct, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return legacyDecode(stored)
        return runCatching {
            val blob = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
            val iv = blob.copyOfRange(0, 12)
            val ct = blob.copyOfRange(12, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    /** 把 prefs 里的旧格式密码原地迁移成 v2；已经迁移过就什么也不做 */
    fun migrateLegacy(ctx: Context) {
        val prefs = IcsStore.prefs(ctx)
        val keys = listOf("edu_pass", "net_pass")
        val editor = prefs.edit()
        var changed = false
        for (k in keys) {
            val v = prefs.getString(k, "") ?: ""
            if (v.isEmpty() || v.startsWith(PREFIX)) continue
            val plain = legacyDecode(v)
            if (plain.isEmpty()) continue
            val secured = encrypt(plain)
            // If the Keystore is unavailable, require re-entry rather than retaining a weak secret.
            if (secured.startsWith(PREFIX)) editor.putString(k, secured) else editor.remove(k)
            changed = true
        }
        val account = prefs.getString("edu_user", "").orEmpty()
        if (account.isNotEmpty() && !account.startsWith(PREFIX)) {
            val secured = encrypt(account)
            if (secured.startsWith(PREFIX)) editor.putString("edu_user", secured) else editor.remove("edu_user")
            changed = true
        }
        if (changed) editor.apply()
    }

    /** v0.42 及以前的固定盐异或（仅用于读取旧数据） */
    internal fun legacyEncode(raw: String): String {
        if (raw.isEmpty()) return ""
        val bytes = ByteArray(raw.length)
        for (i in raw.indices) bytes[i] = (raw[i].code xor LEGACY_SALT[i % LEGACY_SALT.length].code).toByte()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    internal fun legacyDecode(encoded: String): String {
        if (encoded.isEmpty()) return ""
        val bytes = runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull() ?: return ""
        val sb = StringBuilder()
        for (i in bytes.indices) sb.append((bytes[i].toInt() xor LEGACY_SALT[i % LEGACY_SALT.length].code).toChar())
        return sb.toString()
    }
}
