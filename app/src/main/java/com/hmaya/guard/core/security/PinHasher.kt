package com.hmaya.guard.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Hashes the parent PIN with PBKDF2 so it is never stored in clear. */
object PinHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8

    data class HashedPin(val hash: String, val salt: String)

    fun isValidFormat(pin: String): Boolean = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    fun hash(pin: String, salt: ByteArray = newSalt()): HashedPin {
        val encoder = Base64.getEncoder()
        return HashedPin(hash = encoder.encodeToString(derive(pin, salt)), salt = encoder.encodeToString(salt))
    }

    fun verify(pin: String, stored: HashedPin): Boolean {
        val decoder = Base64.getDecoder()
        val expected = runCatching { decoder.decode(stored.hash) }.getOrNull() ?: return false
        val salt = runCatching { decoder.decode(stored.salt) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, derive(pin, salt))
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
}
