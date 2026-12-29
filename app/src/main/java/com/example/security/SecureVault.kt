package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive local credentials (such as the user's personal Telegram bot token)
 * with an AES-256-GCM key stored in AndroidKeyStore. Encrypted blobs are kept strictly
 * in app-private SharedPreferences excluded from Auto Backup and device transfer.
 */
class SecureVault(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val secureRandom = SecureRandom()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun saveTelegramToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            clearTelegramToken()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
        val encodedData = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        prefs.edit()
            .putString(KEY_BOT_TOKEN_IV, encodedIv)
            .putString(KEY_BOT_TOKEN_DATA, encodedData)
            .apply()
    }

    fun readTelegramToken(): String? {
        val encodedIv = prefs.getString(KEY_BOT_TOKEN_IV, null) ?: return null
        val encodedData = prefs.getString(KEY_BOT_TOKEN_DATA, null) ?: return null
        return try {
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encodedData, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun hasTelegramToken(): Boolean = !prefs.getString(KEY_BOT_TOKEN_DATA, null).isNullOrEmpty()

    fun clearTelegramToken() {
        prefs.edit()
            .remove(KEY_BOT_TOKEN_IV)
            .remove(KEY_BOT_TOKEN_DATA)
            .apply()
    }

    fun saveLastTelegramUpdateId(updateId: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_ID, updateId).apply()
    }

    fun readLastTelegramUpdateId(): Long = prefs.getLong(KEY_LAST_UPDATE_ID, 0L)

    fun saveRemoteControlConsent(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMOTE_CONSENT, enabled).apply()
    }

    fun readRemoteControlConsent(): Boolean = prefs.getBoolean(KEY_REMOTE_CONSENT, false)

    fun saveLocalDeviceId(deviceId: String) {
        prefs.edit().putString(KEY_LOCAL_DEVICE_ID, deviceId).apply()
    }

    fun getOrCreateLocalDeviceId(): String {
        val existing = prefs.getString(KEY_LOCAL_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(8)
        secureRandom.nextBytes(bytes)
        val generated = "dev_" + bytes.joinToString("") { "%02x".format(it) }
        saveLocalDeviceId(generated)
        return generated
    }

    fun generatePairingCode(): String {
        val value = secureRandom.nextInt(900_000) + 100_000
        return value.toString()
    }

    fun generateSessionFingerprint(seed: String): String {
        val nonce = ByteArray(16)
        secureRandom.nextBytes(nonce)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((seed + ":" + Base64.encodeToString(nonce, Base64.NO_WRAP)).toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02X".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "xvideo_secure_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "xvideo_vault_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val KEY_BOT_TOKEN_IV = "tg_token_iv"
        private const val KEY_BOT_TOKEN_DATA = "tg_token_ct"
        private const val KEY_LAST_UPDATE_ID = "tg_last_update_id"
        private const val KEY_REMOTE_CONSENT = "remote_ctrl_owner_consent"
        private const val KEY_LOCAL_DEVICE_ID = "local_device_id"
    }
}
