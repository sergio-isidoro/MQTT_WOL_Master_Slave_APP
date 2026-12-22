package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts sensitive MQTT credentials and security secrets using AndroidKeyStore (AES-256-GCM)
 * stored in a dedicated SharedPreferences file excluded from Auto Backup & Device Transfer.
 * Falls back gracefully to plain Base64 encoding in JVM/unit-test environments without KeyStore.
 */
class SecurePrefsHelper(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)

    fun putSecureString(key: String, value: String) {
        if (value.isEmpty()) {
            prefs.edit().remove(key).apply()
            return
        }
        val encoded = encrypt(value)
        prefs.edit().putString(key, encoded).apply()
    }

    fun getSecureString(key: String, default: String = ""): String {
        val raw = prefs.getString(key, null) ?: return default
        return decrypt(raw) ?: default
    }

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun contains(key: String): Boolean = prefs.contains(key)

    private fun getOrCreateKey(): SecretKey? {
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encrypt(plaintext: String): String {
        val key = getOrCreateKey()
        if (key != null) {
            try {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
                return "$PREFIX_ENC$ivB64:$ctB64"
            } catch (_: Exception) {
                // Fall through to non-keystore fallback below
            }
        }
        val b64 = Base64.encodeToString(plaintext.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        return "$PREFIX_RAW$b64"
    }

    private fun decrypt(encoded: String): String? {
        return try {
            when {
                encoded.startsWith(PREFIX_ENC) -> {
                    val body = encoded.removePrefix(PREFIX_ENC)
                    val parts = body.split(":", limit = 2)
                    if (parts.size != 2) return null
                    val key = getOrCreateKey() ?: return null
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val ct = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(ct), StandardCharsets.UTF_8)
                }
                encoded.startsWith(PREFIX_RAW) -> {
                    val raw = Base64.decode(encoded.removePrefix(PREFIX_RAW), Base64.NO_WRAP)
                    String(raw, StandardCharsets.UTF_8)
                }
                else -> encoded
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val PREFS_FILE_NAME = "mqtt_wol_secure_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "mqtt_wol_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFIX_ENC = "enc:v1:"
        private const val PREFIX_RAW = "raw:v1:"

        private val TOKEN_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"
        private val secureRandom = SecureRandom()

        fun generateRandomToken(length: Int = 16): String {
            val sb = StringBuilder(length)
            repeat(length) {
                sb.append(TOKEN_ALPHABET[secureRandom.nextInt(TOKEN_ALPHABET.length)])
            }
            return sb.toString()
        }

        fun hmacSha256Hex(secret: String, data: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
            val digest = mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
            val out = StringBuilder(digest.size * 2)
            for (b in digest) {
                out.append(String.format("%02x", b))
            }
            return out.toString()
        }

        fun verifyHmac(secret: String, data: String, providedHex: String): Boolean {
            if (secret.isBlank() || providedHex.isBlank()) return false
            val expected = hmacSha256Hex(secret, data).lowercase().toByteArray(StandardCharsets.UTF_8)
            val actual = providedHex.trim().lowercase().toByteArray(StandardCharsets.UTF_8)
            return MessageDigest.isEqual(expected, actual)
        }
    }
}
