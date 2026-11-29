package com.fsauth.app.crypto

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import com.lambdapioneer.argon2kt.Argon2Version
import java.security.SecureRandom

/**
 * Versioned Argon2id parameters persisted alongside ciphertext headers
 * so parameters can be upgraded cleanly in future releases.
 */
data class KdfParams(
    val version: Int = CURRENT_VERSION,
    val algorithm: String = ALGORITHM_ARGON2ID,
    val memoryKiB: Int = DEFAULT_MEMORY_KIB,
    val iterations: Int = DEFAULT_ITERATIONS,
    val parallelism: Int = DEFAULT_PARALLELISM,
    val hashLengthBytes: Int = DEFAULT_HASH_LENGTH_BYTES,
    val saltLengthBytes: Int = DEFAULT_SALT_LENGTH_BYTES
) {
    init {
        require(memoryKiB >= 8) { "Argon2 memoryKiB must be >= 8" }
        require(iterations >= 1) { "Argon2 iterations must be >= 1" }
        require(parallelism >= 1) { "Argon2 parallelism must be >= 1" }
        require(hashLengthBytes >= 16) { "Argon2 hashLengthBytes must be >= 16" }
        require(saltLengthBytes >= 8) { "Argon2 saltLengthBytes must be >= 8" }
    }

    companion object {
        const val CURRENT_VERSION = 1
        const val ALGORITHM_ARGON2ID = "argon2id"
        const val DEFAULT_MEMORY_KIB = 65_536 // 64 MiB
        const val DEFAULT_ITERATIONS = 3
        const val DEFAULT_PARALLELISM = 1
        const val DEFAULT_HASH_LENGTH_BYTES = 32 // 256-bit
        const val DEFAULT_SALT_LENGTH_BYTES = 16 // 128-bit

        val DEFAULT = KdfParams()
    }
}

/**
 * Abstraction for Argon2id key derivation:
 * - Android production runtime uses [Argon2KtPasswordKdf] (native JNI).
 * - Pure JVM unit tests plug in standard RFC 9106 BouncyCastle Argon2id.
 */
interface PasswordKdf {
    fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        params: KdfParams = KdfParams.DEFAULT
    ): ByteArray
}

class Argon2KtPasswordKdf(
    private val argon2Kt: Argon2Kt = Argon2Kt()
) : PasswordKdf {

    override fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        params: KdfParams
    ): ByteArray {
        require(params.algorithm.equals(KdfParams.ALGORITHM_ARGON2ID, ignoreCase = true)) {
            "Unsupported KDF algorithm: ${params.algorithm}"
        }
        val passwordBytes = MemoryWiper.charArrayToUtf8Bytes(password)
        return try {
            val result = argon2Kt.hash(
                mode = Argon2Mode.ARGON2_ID,
                password = passwordBytes,
                salt = salt,
                tCostInIterations = params.iterations,
                mCostInKibibyte = params.memoryKiB,
                parallelism = params.parallelism,
                hashLengthInBytes = params.hashLengthBytes,
                version = Argon2Version.V13
            )
            result.rawHashAsByteArray().copyOf()
        } finally {
            MemoryWiper.wipe(passwordBytes)
        }
    }
}

object CryptoRandom {
    private val secureRandom = SecureRandom()

    fun nextBytes(length: Int): ByteArray {
        require(length > 0) { "Random byte length must be positive" }
        return ByteArray(length).also { secureRandom.nextBytes(it) }
    }
}
