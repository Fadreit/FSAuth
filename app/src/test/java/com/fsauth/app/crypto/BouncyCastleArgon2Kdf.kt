package com.fsauth.app.crypto

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

/**
 * Pure-JVM RFC 9106 Argon2id implementation backed by BouncyCastle,
 * producing byte-for-byte identical hashes to Android's native `argon2kt`.
 */
class BouncyCastleArgon2Kdf : PasswordKdf {

    override fun deriveKey(
        password: CharArray,
        salt: ByteArray,
        params: KdfParams
    ): ByteArray {
        require(params.algorithm.equals(KdfParams.ALGORITHM_ARGON2ID, ignoreCase = true)) {
            "Unsupported algorithm: ${params.algorithm}"
        }
        val passwordBytes = MemoryWiper.charArrayToUtf8Bytes(password)
        return try {
            val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(params.iterations)
                .withMemoryAsKB(params.memoryKiB)
                .withParallelism(params.parallelism)
                .withSalt(salt)

            val generator = Argon2BytesGenerator()
            generator.init(builder.build())
            val output = ByteArray(params.hashLengthBytes)
            generator.generateBytes(passwordBytes, output, 0, output.size)
            output
        } finally {
            MemoryWiper.wipe(passwordBytes)
        }
    }
}
