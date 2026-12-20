package ai.enternalrev.ultron.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores secrets encrypted with an AES-GCM key that lives in the Android
 * Keystore and never leaves it. Every write is verified by decrypting it again
 * and [save] returns false if the value could not be sealed, so the UI never
 * claims a key is stored when it is not.
 */
class SecretStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        val ks = keyStore()
        val alias = KEY_ALIAS
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ct = Base64.encodeToString(
            cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP,
        )
        return "$iv:$ct"
    }

    private fun decrypt(stored: String): String {
        val parts = stored.split(":", limit = 2)
        require(parts.size == 2) { "Malformed secret" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
        )
        return String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }

    /** Encrypts, persists synchronously and verifies the value can be read back. */
    @Synchronized
    fun save(name: String, value: String): Boolean {
        if (value.isEmpty()) {
            return prefs.edit().remove(name).commit()
        }
        return try {
            val encoded = encrypt(value)
            if (!prefs.edit().putString(name, encoded).commit()) return false
            // Read-back verification: catches any keystore/decryption mismatch immediately.
            get(name) == value
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun get(name: String): String {
        val stored = prefs.getString(name, null) ?: return ""
        return try {
            decrypt(stored)
        } catch (_: Exception) {
            // Stale ciphertext (for example after a keystore reset or a backup restore):
            // drop it so the user can enter the secret again cleanly.
            prefs.edit().remove(name).commit()
            ""
        }
    }

    /** A non-reversible hint such as "AIza••••7f3c" for showing a sealed key in the UI. */
    fun masked(name: String): String {
        val v = get(name)
        if (v.isBlank()) return ""
        return if (v.length <= 8) "••••••" else "${v.take(4)}••••${v.takeLast(4)}"
    }

    companion object {
        private const val KEY_ALIAS = "ultron_mobile_secrets"
    }
}
