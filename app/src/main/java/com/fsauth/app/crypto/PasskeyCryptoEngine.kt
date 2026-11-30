package com.fsauth.app.crypto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

data class ParsedPasskeyCreateOptions(
    val rpId: String,
    val rpName: String,
    val userId: ByteArray,
    val userName: String,
    val userDisplayName: String,
    val challenge: String,
    val excludedCredentialIds: Set<String>
)

data class ParsedPasskeyGetOptions(
    val rpId: String,
    val challenge: String,
    val allowedCredentialIds: Set<String>
)

data class GeneratedPasskeyMaterial(
    val credentialIdBytes: ByteArray,
    val credentialIdBase64Url: String,
    val privateKeyPkcs8: ByteArray,
    val publicKeySpki: ByteArray,
    val publicKeyX: ByteArray,
    val publicKeyY: ByteArray
)

data class PasskeyRegistrationOutput(
    val material: GeneratedPasskeyMaterial,
    val registrationResponseJson: String
)

/**
 * Pure-Kotlin / standard JCA WebAuthn (FIDO2) ES256 (ECDSA P-256 / COSE alg -7) cryptographic engine
 * with a minimal canonical RFC 8949 CBOR encoder. Zero network dependencies, zero GMS.
 */
object PasskeyCryptoEngine {

    private val json = Json { ignoreUnknownKeys = true }
    private val secureRandom = SecureRandom()

    // Fixed FSAuth v1.1 AAGUID (16 bytes, RFC 4122 UUID)
    private val FSAUTH_AAGUID = byteArrayOf(
        0x46, 0x53, 0x41, 0x75, 0x74, 0x68, 0x4B, 0x65,
        0x79, 0x50, 0x61, 0x73, 0x73, 0x31, 0x31, 0x30
    )

    // AuthenticatorData flags per WebAuthn Level 3:
    // UP (0x01) | UV (0x04) | BE (0x08, backup eligible via .fsauth) | AT (0x40, attested cred data)
    private const val FLAGS_CREATE: Byte = 0x4D // UP + UV + BE + AT
    private const val FLAGS_GET: Byte = 0x0D    // UP + UV + BE

    const val COSE_ALG_ES256 = -7

    fun passkeyAad(rpId: String, credentialIdBase64Url: String): ByteArray =
        "fsauth-passkey:v1:$rpId:$credentialIdBase64Url".toByteArray(StandardCharsets.UTF_8)

    fun parseCreateOptions(requestJson: String): ParsedPasskeyCreateOptions {
        val root = json.parseToJsonElement(requestJson).jsonObject
        val rpObj = root["rp"]?.jsonObject ?: throw IllegalArgumentException("缺少 rp 信息")
        val rpId = rpObj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(rpId.isNotEmpty()) { "缺少 rp.id" }
        val rpName = rpObj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { rpId } ?: rpId

        val userObj = root["user"]?.jsonObject ?: throw IllegalArgumentException("缺少 user 信息")
        val userIdB64 = userObj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(userIdB64.isNotEmpty()) { "缺少 user.id" }
        val userIdBytes = decodeBase64Url(userIdB64)
        val userName = userObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val userDisplayName = userObj["displayName"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.ifEmpty { userName } ?: userName

        val challenge = root["challenge"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(challenge.isNotEmpty()) { "缺少 challenge" }

        // Check pubKeyCredParams allows ES256 (-7) when specified
        val pubParams = root["pubKeyCredParams"] as? JsonArray
        if (pubParams != null && pubParams.isNotEmpty()) {
            val supportsEs256 = pubParams.any { elem ->
                (elem as? JsonObject)?.get("alg")?.jsonPrimitive?.intOrNull == COSE_ALG_ES256
            }
            require(supportsEs256) { "目标站点不支持 ES256 (P-256) 通行密钥算法" }
        }

        val excluded = (root["excludeCredentials"] as? JsonArray).orEmpty().mapNotNull { elem ->
            (elem as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull?.trim()
        }.toSet()

        return ParsedPasskeyCreateOptions(
            rpId = rpId,
            rpName = rpName,
            userId = userIdBytes,
            userName = userName.ifEmpty { userDisplayName.ifEmpty { "Passkey 用户" } },
            userDisplayName = userDisplayName.ifEmpty { userName.ifEmpty { "Passkey 用户" } },
            challenge = challenge,
            excludedCredentialIds = excluded
        )
    }

    fun parseGetOptions(requestJson: String): ParsedPasskeyGetOptions {
        val root = json.parseToJsonElement(requestJson).jsonObject
        val rpId = root["rpId"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(rpId.isNotEmpty()) { "缺少 rpId" }
        val challenge = root["challenge"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(challenge.isNotEmpty()) { "缺少 challenge" }

        val allowed = (root["allowCredentials"] as? JsonArray).orEmpty().mapNotNull { elem ->
            (elem as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull?.trim()
        }.toSet()

        return ParsedPasskeyGetOptions(
            rpId = rpId,
            challenge = challenge,
            allowedCredentialIds = allowed
        )
    }

    fun generateEs256Credential(): GeneratedPasskeyMaterial {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val keyPair = kpg.generateKeyPair()
        val ecPub = keyPair.public as ECPublicKey

        val xBytes = unsignedFixed32(ecPub.w.affineX)
        val yBytes = unsignedFixed32(ecPub.w.affineY)
        val credIdBytes = CryptoRandom.nextBytes(32)
        val credIdB64 = encodeBase64Url(credIdBytes)

        return GeneratedPasskeyMaterial(
            credentialIdBytes = credIdBytes,
            credentialIdBase64Url = credIdB64,
            privateKeyPkcs8 = keyPair.private.encoded,
            publicKeySpki = keyPair.public.encoded,
            publicKeyX = xBytes,
            publicKeyY = yBytes
        )
    }

    /**
     * Generates a fresh ES256 Passkey and builds the complete WebAuthn registration response JSON.
     */
    fun createRegistrationResponse(
        options: ParsedPasskeyCreateOptions,
        origin: String,
        clientDataHashOverride: ByteArray? = null,
        androidPackageName: String? = null
    ): PasskeyRegistrationOutput {
        val material = generateEs256Credential()
        val clientDataBytes = buildClientDataJson(
            type = "webauthn.create",
            challenge = options.challenge,
            origin = origin,
            androidPackageName = androidPackageName
        )

        val cosePublicKey = encodeCoseEc2PublicKey(material.publicKeyX, material.publicKeyY)
        val authData = buildRegistrationAuthData(
            rpId = options.rpId,
            signCount = 0L,
            credentialId = material.credentialIdBytes,
            cosePublicKey = cosePublicKey
        )
        val attestationObject = encodeNoneAttestationObject(authData)

        val responseJson = buildJsonObject {
            put("id", material.credentialIdBase64Url)
            put("rawId", material.credentialIdBase64Url)
            put("type", "public-key")
            put("authenticatorAttachment", "platform")
            put("response", buildJsonObject {
                if (clientDataHashOverride == null) {
                    put("clientDataJSON", encodeBase64Url(clientDataBytes))
                } else {
                    // Android Credential Manager privileged callers supply clientDataHash;
                    // still include valid clientDataJSON fallback for strict parsers.
                    put("clientDataJSON", encodeBase64Url(clientDataBytes))
                }
                put("attestationObject", encodeBase64Url(attestationObject))
                put("authenticatorData", encodeBase64Url(authData))
                put("publicKey", encodeBase64Url(material.publicKeySpki))
                put("publicKeyAlgorithm", COSE_ALG_ES256)
                put("transports", buildJsonArray {
                    add(JsonPrimitive("internal"))
                    add(JsonPrimitive("hybrid"))
                })
            })
            put("clientExtensionResults", buildJsonObject {})
        }.toString()

        return PasskeyRegistrationOutput(
            material = material,
            registrationResponseJson = responseJson
        )
    }

    /**
     * Signs a WebAuthn assertion using the decrypted PKCS#8 EC P-256 private key and returns
     * the complete WebAuthn authentication response JSON.
     */
    fun createAssertionResponse(
        credentialIdBase64Url: String,
        rpId: String,
        userIdBytes: ByteArray,
        privateKeyPkcs8: ByteArray,
        nextSignCount: Long,
        challenge: String,
        origin: String,
        clientDataHashOverride: ByteArray? = null,
        androidPackageName: String? = null
    ): String {
        val clientDataBytes = buildClientDataJson(
            type = "webauthn.get",
            challenge = challenge,
            origin = origin,
            androidPackageName = androidPackageName
        )
        val clientDataHash = clientDataHashOverride ?: sha256(clientDataBytes)
        val authData = buildAssertionAuthData(rpId = rpId, signCount = nextSignCount)

        val signingInput = ByteArray(authData.size + clientDataHash.size)
        System.arraycopy(authData, 0, signingInput, 0, authData.size)
        System.arraycopy(clientDataHash, 0, signingInput, authData.size, clientDataHash.size)

        val privateKey = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(privateKeyPkcs8))
        val signatureBytes = Signature.getInstance("SHA256withECDSA").run {
            initSign(privateKey, secureRandom)
            update(signingInput)
            sign()
        }

        return buildJsonObject {
            put("id", credentialIdBase64Url)
            put("rawId", credentialIdBase64Url)
            put("type", "public-key")
            put("authenticatorAttachment", "platform")
            put("response", buildJsonObject {
                put("clientDataJSON", encodeBase64Url(clientDataBytes))
                put("authenticatorData", encodeBase64Url(authData))
                put("signature", encodeBase64Url(signatureBytes))
                if (userIdBytes.isNotEmpty()) {
                    put("userHandle", encodeBase64Url(userIdBytes))
                }
            })
            put("clientExtensionResults", buildJsonObject {})
        }.toString()
    }

    fun buildAndroidApkKeyHashOrigin(signingCertDer: ByteArray): String {
        return "android:apk-key-hash:${encodeBase64Url(sha256(signingCertDer))}"
    }

    fun encodeBase64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun decodeBase64Url(value: String): ByteArray {
        val normalized = value.trim()
        return try {
            Base64.getUrlDecoder().decode(normalized)
        } catch (_: IllegalArgumentException) {
            Base64.getDecoder().decode(normalized)
        }
    }

    internal fun buildClientDataJson(
        type: String,
        challenge: String,
        origin: String,
        androidPackageName: String? = null
    ): ByteArray {
        val obj = buildJsonObject {
            put("type", type)
            put("challenge", challenge)
            put("origin", origin)
            put("crossOrigin", false)
            if (!androidPackageName.isNullOrBlank()) {
                put("androidPackageName", androidPackageName)
            }
        }
        return obj.toString().toByteArray(StandardCharsets.UTF_8)
    }

    internal fun buildRegistrationAuthData(
        rpId: String,
        signCount: Long,
        credentialId: ByteArray,
        cosePublicKey: ByteArray
    ): ByteArray {
        val rpHash = sha256(rpId.toByteArray(StandardCharsets.UTF_8))
        val out = ByteArrayOutputStream()
        out.write(rpHash)
        out.write(FLAGS_CREATE.toInt())
        out.write(uint32BigEndian(signCount))
        out.write(FSAUTH_AAGUID)
        out.write(uint16BigEndian(credentialId.size))
        out.write(credentialId)
        out.write(cosePublicKey)
        return out.toByteArray()
    }

    internal fun buildAssertionAuthData(rpId: String, signCount: Long): ByteArray {
        val rpHash = sha256(rpId.toByteArray(StandardCharsets.UTF_8))
        val out = ByteArrayOutputStream(37)
        out.write(rpHash)
        out.write(FLAGS_GET.toInt())
        out.write(uint32BigEndian(signCount))
        return out.toByteArray()
    }

    /**
     * Canonical CBOR encoding of COSE_Key for ES256 (P-256):
     * { 1: 2 (EC2), 3: -7 (ES256), -1: 1 (P-256), -2: x(32), -3: y(32) }
     * Canonical RFC 8949 key order for ints: positive ints ascending (1, 3), then negative ints (-1, -2, -3).
     */
    internal fun encodeCoseEc2PublicKey(x: ByteArray, y: ByteArray): ByteArray {
        require(x.size == 32 && y.size == 32) { "EC P-256 坐标必须为 32 字节" }
        val out = ByteArrayOutputStream(80)
        CborEncoder.writeMapHeader(out, 5)
        CborEncoder.writeInt(out, 1); CborEncoder.writeInt(out, 2)
        CborEncoder.writeInt(out, 3); CborEncoder.writeInt(out, COSE_ALG_ES256)
        CborEncoder.writeInt(out, -1); CborEncoder.writeInt(out, 1)
        CborEncoder.writeInt(out, -2); CborEncoder.writeBytes(out, x)
        CborEncoder.writeInt(out, -3); CborEncoder.writeBytes(out, y)
        return out.toByteArray()
    }

    /**
     * Canonical CBOR encoding of WebAuthn `none` attestationObject:
     * { "fmt": "none", "attStmt": {}, "authData": <bytes> }
     * Canonical map key order by length then lexicographical: "fmt"(3), "attStmt"(7), "authData"(8).
     */
    internal fun encodeNoneAttestationObject(authData: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(authData.size + 48)
        CborEncoder.writeMapHeader(out, 3)
        CborEncoder.writeText(out, "fmt"); CborEncoder.writeText(out, "none")
        CborEncoder.writeText(out, "attStmt"); CborEncoder.writeMapHeader(out, 0)
        CborEncoder.writeText(out, "authData"); CborEncoder.writeBytes(out, authData)
        return out.toByteArray()
    }

    private fun unsignedFixed32(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val result = ByteArray(32)
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> {
                System.arraycopy(raw, raw.size - 32, result, 0, 32)
                result
            }
            else -> {
                System.arraycopy(raw, 0, result, 32 - raw.size, raw.size)
                result
            }
        }
    }

    private fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    private fun uint16BigEndian(v: Int): ByteArray = byteArrayOf(
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte()
    )

    private fun uint32BigEndian(v: Long): ByteArray =
        ByteBuffer.allocate(4).putInt(v.toInt()).array()
}

/**
 * Minimal canonical RFC 8949 CBOR encoder covering types needed by WebAuthn / CTAP2.
 */
internal object CborEncoder {
    private const val MAJOR_UNSIGNED = 0
    private const val MAJOR_NEGATIVE = 1
    private const val MAJOR_BYTES = 2
    private const val MAJOR_TEXT = 3
    private const val MAJOR_MAP = 5

    fun writeInt(out: ByteArrayOutputStream, value: Int) {
        if (value >= 0) {
            writeHead(out, MAJOR_UNSIGNED, value.toLong())
        } else {
            writeHead(out, MAJOR_NEGATIVE, (-1L - value.toLong()))
        }
    }

    fun writeBytes(out: ByteArrayOutputStream, bytes: ByteArray) {
        writeHead(out, MAJOR_BYTES, bytes.size.toLong())
        out.write(bytes)
    }

    fun writeText(out: ByteArrayOutputStream, text: String) {
        val utf8 = text.toByteArray(StandardCharsets.UTF_8)
        writeHead(out, MAJOR_TEXT, utf8.size.toLong())
        out.write(utf8)
    }

    fun writeMapHeader(out: ByteArrayOutputStream, entryCount: Int) {
        writeHead(out, MAJOR_MAP, entryCount.toLong())
    }

    private fun writeHead(out: ByteArrayOutputStream, majorType: Int, value: Long) {
        val prefix = majorType shl 5
        when {
            value < 24 -> out.write(prefix or value.toInt())
            value <= 0xFF -> {
                out.write(prefix or 24)
                out.write(value.toInt() and 0xFF)
            }
            value <= 0xFFFF -> {
                out.write(prefix or 25)
                out.write(((value ushr 8) and 0xFF).toInt())
                out.write((value and 0xFF).toInt())
            }
            else -> {
                out.write(prefix or 26)
                out.write(((value ushr 24) and 0xFF).toInt())
                out.write(((value ushr 16) and 0xFF).toInt())
                out.write(((value ushr 8) and 0xFF).toInt())
                out.write((value and 0xFF).toInt())
            }
        }
    }
}
