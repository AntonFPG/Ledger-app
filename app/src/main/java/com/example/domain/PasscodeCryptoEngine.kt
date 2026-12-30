package com.example.domain

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic engine for the Owner Master Passcode and Immutable Final Verdict Seal.
 * Uses PBKDF2-HMAC-SHA256 (60,000 iterations) with random 16-byte salts, constant-time
 * digest verification, and SHA-256 verdict commitments. Plaintext passcodes are never persisted.
 */
object PasscodeCryptoEngine {

    const val DEFAULT_ITERATIONS: Int = 60_000
    private const val SALT_BYTES: Int = 16
    private const val HASH_BITS: Int = 256
    private const val KDF_ALGORITHM: String = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    data class HashedPasscode(
        val hashBase64: String,
        val saltBase64: String,
        val iterations: Int,
    )

    fun createPasscodeHash(passcode: String, iterations: Int = DEFAULT_ITERATIONS): HashedPasscode {
        require(passcode.length == 6 && passcode.all { it.isDigit() }) {
            "Master Passcode must be exactly 6 digits"
        }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashBase64 = deriveHashBase64(passcode, salt, iterations)
        return HashedPasscode(
            hashBase64 = hashBase64,
            saltBase64 = saltBase64,
            iterations = iterations,
        )
    }

    fun verifyPasscode(
        candidatePasscode: String,
        storedHashBase64: String,
        storedSaltBase64: String,
        iterations: Int,
    ): Boolean {
        if (candidatePasscode.length != 6 || !candidatePasscode.all { it.isDigit() }) {
            return false
        }
        return try {
            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val expectedBytes = Base64.decode(storedHashBase64, Base64.NO_WRAP)
            val spec = PBEKeySpec(candidatePasscode.toCharArray(), salt, iterations, HASH_BITS)
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val derivedBytes = try {
                factory.generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
            MessageDigest.isEqual(derivedBytes, expectedBytes)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Generates a 64-character lowercase hex SHA-256 commitment sealing a finalized loan verdict.
     */
    fun computeVerdictSignatureHash(
        loanId: String,
        userId: String,
        verdictType: String,
        finalSettlementCents: Long,
        timestampMillis: Long,
        saltBase64: String,
    ): String {
        val canonicalPayload = listOf(
            "INKLEDGER_VERDICT_V1",
            userId,
            loanId,
            verdictType,
            finalSettlementCents.toString(),
            timestampMillis.toString(),
            saltBase64,
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalPayload.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun deriveHashBase64(passcode: String, salt: ByteArray, iterations: Int): String {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, iterations, HASH_BITS)
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val bytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
