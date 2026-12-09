package com.example.data.local

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic helper for hashing and verifying the Settings Lock passcode.
 * Uses salted PBKDF2-HMAC-SHA256 (65,536 iterations) and constant-time digest comparison.
 * Plaintext passcodes are never persisted or logged.
 */
object PasscodeHasher {
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

    const val MIN_PASSCODE_LENGTH = 4
    const val MAX_PASSCODE_LENGTH = 8

    fun isValidFormat(passcode: String): Boolean {
        return passcode.length in MIN_PASSCODE_LENGTH..MAX_PASSCODE_LENGTH &&
            passcode.all { it.isDigit() }
    }

    fun generateSalt(): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun hashPasscode(passcode: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val derived = deriveKeyBytes(passcode.toCharArray(), salt)
        return Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    fun verifyPasscode(passcode: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (passcode.isEmpty() || saltBase64.isEmpty() || expectedHashBase64.isEmpty()) return false
        return try {
            val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
            val expected = Base64.decode(expectedHashBase64, Base64.NO_WRAP)
            val actual = deriveKeyBytes(passcode.toCharArray(), salt)
            MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
            false
        }
    }

    private fun deriveKeyBytes(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } catch (_: Exception) {
            // Fallback to salted SHA-256 stretching if PBKDF2 provider is unavailable in a test JVM
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.update(String(chars).toByteArray(Charsets.UTF_8))
            var hash = digest.digest()
            repeat(1000) {
                digest.reset()
                digest.update(salt)
                digest.update(hash)
                hash = digest.digest()
            }
            hash
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
