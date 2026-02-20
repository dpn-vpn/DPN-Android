package com.dpn.dpns

import com.google.gson.Gson
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.KeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private const val MAGIC = "DPNV2"
private const val PBKDF2_ITERATIONS = 420_000
private const val DERIVED_KEY_LENGTH_BITS = 256
private const val GCM_TAG_LENGTH_BITS = 128

object DpnsEngine {
    private val gson = Gson()
    private val secureRandom = SecureRandom()

    data class SecureProfilePayload(
        val profileName: String,
        val profileContent: String,
        val description: String = "",
        val createdAtEpochMs: Long = System.currentTimeMillis()
    )

    data class SecureBundleItem(
        val name: String,
        val content: String,
        val description: String = ""
    )

    data class SecureBundlePayload(
        val bundleName: String,
        val description: String = "",
        val profiles: List<SecureBundleItem>,
        val createdAtEpochMs: Long = System.currentTimeMillis()
    )

    data class EncryptedDpnvFile(
        val version: Int = 3,
        val kdf: String = "PBKDF2WithHmacSHA512",
        val iterations: Int = PBKDF2_ITERATIONS,
        val passwordProtected: Boolean,
        val saltInternal: String,
        val saltPassword: String? = null,
        val nonce: String,
        val ciphertext: String
    )

    private data class TypedPayloadEnvelope(
        val type: String,
        val payloadJson: String
    )

    sealed class DecryptedPayload {
        data class Profile(val payload: SecureProfilePayload) : DecryptedPayload()
        data class Bundle(val payload: SecureBundlePayload) : DecryptedPayload()
    }

    fun encryptToDpnvBytes(
        payload: SecureProfilePayload,
        password: CharArray? = null
    ): ByteArray {
        require(payload.profileName.isNotBlank()) { "Profile name cannot be empty" }
        require(payload.profileContent.isNotBlank()) { "Profile content cannot be empty" }
        if (password != null) require(password.size >= 4) { "Password must be at least 4 chars" }

        val passwordProtected = password != null && password.isNotEmpty()
        val saltInternal = randomBytes(16)
        val saltPassword = if (passwordProtected) randomBytes(16) else null
        val nonce = randomBytes(12)
        val key = deriveAesKey(
            password = password,
            passwordProtected = passwordProtected,
            saltInternal = saltInternal,
            saltPassword = saltPassword
        )

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce)
        cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec)
        cipher.updateAAD(buildAad(3, passwordProtected))

        val encrypted = cipher.doFinal(
            wrapPayloadJson("profile", gson.toJson(payload)).toByteArray(StandardCharsets.UTF_8)
        )

        val fileModel = EncryptedDpnvFile(
            passwordProtected = passwordProtected,
            saltInternal = base64Url(saltInternal),
            saltPassword = saltPassword?.let(::base64Url),
            nonce = base64Url(nonce),
            ciphertext = base64Url(encrypted)
        )

        val envelope = "$MAGIC\n${gson.toJson(fileModel)}"
        return envelope.toByteArray(StandardCharsets.UTF_8)
    }

    fun decryptFromDpnvBytes(
        fileBytes: ByteArray,
        password: CharArray? = null
    ): SecureProfilePayload {
        require(fileBytes.isNotEmpty()) { "DPNV file is empty" }
        if (password != null) require(password.size >= 4) { "Password must be at least 4 chars" }

        val envelope = fileBytes.toString(StandardCharsets.UTF_8)
        require(envelope.startsWith("$MAGIC\n")) { "Invalid DPNV file format" }

        val jsonPart = envelope.substringAfter("$MAGIC\n")
        val fileModel = gson.fromJson(jsonPart, EncryptedDpnvFile::class.java)
        require(fileModel.version == 3) { "Unsupported DPNV version" }

        val saltInternal = base64UrlDecode(fileModel.saltInternal)
        val saltPassword = fileModel.saltPassword?.let(::base64UrlDecode)
        val nonce = base64UrlDecode(fileModel.nonce)
        val ciphertext = base64UrlDecode(fileModel.ciphertext)

        val key = deriveAesKey(
            password = password,
            passwordProtected = fileModel.passwordProtected,
            saltInternal = saltInternal,
            saltPassword = saltPassword
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce)
        cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)
        cipher.updateAAD(buildAad(fileModel.version, fileModel.passwordProtected))

        val decrypted = cipher.doFinal(ciphertext)
        val payloadJson = decrypted.toString(StandardCharsets.UTF_8)
        return when (val decoded = unwrapPayload(payloadJson)) {
            is DecryptedPayload.Profile -> decoded.payload
            is DecryptedPayload.Bundle -> {
                if (decoded.payload.profiles.isEmpty()) {
                    throw IllegalArgumentException("Bundle does not contain any profile")
                }
                val first = decoded.payload.profiles.first()
                SecureProfilePayload(
                    profileName = first.name,
                    profileContent = first.content,
                    description = first.description,
                    createdAtEpochMs = decoded.payload.createdAtEpochMs
                )
            }
        }
    }

    fun encryptBundleToDpnvBytes(
        payload: SecureBundlePayload,
        password: CharArray? = null
    ): ByteArray {
        require(payload.bundleName.isNotBlank()) { "Bundle name cannot be empty" }
        require(payload.profiles.isNotEmpty()) { "Bundle must contain at least one profile" }
        payload.profiles.forEach {
            require(it.name.isNotBlank()) { "Profile name cannot be empty in bundle" }
            require(it.content.isNotBlank()) { "Profile content cannot be empty in bundle" }
        }
        return encryptRawPayload(
            payloadType = "bundle",
            payloadJson = gson.toJson(payload),
            password = password
        )
    }

    fun decryptAnyFromDpnvBytes(
        fileBytes: ByteArray,
        password: CharArray? = null
    ): DecryptedPayload {
        val payloadJson = decryptRawPayload(fileBytes, password)
        return unwrapPayload(payloadJson)
    }

    fun looksLikeDpnv(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        return bytes.toString(StandardCharsets.UTF_8).startsWith("$MAGIC\n")
    }

    private fun encryptRawPayload(
        payloadType: String,
        payloadJson: String,
        password: CharArray? = null
    ): ByteArray {
        if (password != null) require(password.size >= 4) { "Password must be at least 4 chars" }
        val passwordProtected = password != null && password.isNotEmpty()
        val saltInternal = randomBytes(16)
        val saltPassword = if (passwordProtected) randomBytes(16) else null
        val nonce = randomBytes(12)
        val key = deriveAesKey(
            password = password,
            passwordProtected = passwordProtected,
            saltInternal = saltInternal,
            saltPassword = saltPassword
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce)
        cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec)
        cipher.updateAAD(buildAad(3, passwordProtected))
        val encrypted = cipher.doFinal(
            wrapPayloadJson(payloadType, payloadJson).toByteArray(StandardCharsets.UTF_8)
        )
        val fileModel = EncryptedDpnvFile(
            passwordProtected = passwordProtected,
            saltInternal = base64Url(saltInternal),
            saltPassword = saltPassword?.let(::base64Url),
            nonce = base64Url(nonce),
            ciphertext = base64Url(encrypted)
        )
        val envelope = "$MAGIC\n${gson.toJson(fileModel)}"
        return envelope.toByteArray(StandardCharsets.UTF_8)
    }

    private fun decryptRawPayload(
        fileBytes: ByteArray,
        password: CharArray? = null
    ): String {
        require(fileBytes.isNotEmpty()) { "DPNV file is empty" }
        if (password != null) require(password.size >= 4) { "Password must be at least 4 chars" }
        val envelope = fileBytes.toString(StandardCharsets.UTF_8)
        require(envelope.startsWith("$MAGIC\n")) { "Invalid DPNV file format" }
        val jsonPart = envelope.substringAfter("$MAGIC\n")
        val fileModel = gson.fromJson(jsonPart, EncryptedDpnvFile::class.java)
        require(fileModel.version == 3) { "Unsupported DPNV version" }
        val saltInternal = base64UrlDecode(fileModel.saltInternal)
        val saltPassword = fileModel.saltPassword?.let(::base64UrlDecode)
        val nonce = base64UrlDecode(fileModel.nonce)
        val ciphertext = base64UrlDecode(fileModel.ciphertext)
        val key = deriveAesKey(
            password = password,
            passwordProtected = fileModel.passwordProtected,
            saltInternal = saltInternal,
            saltPassword = saltPassword
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce)
        cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)
        cipher.updateAAD(buildAad(fileModel.version, fileModel.passwordProtected))
        return cipher.doFinal(ciphertext).toString(StandardCharsets.UTF_8)
    }

    private fun wrapPayloadJson(type: String, payloadJson: String): String {
        return gson.toJson(TypedPayloadEnvelope(type = type, payloadJson = payloadJson))
    }

    private fun unwrapPayload(raw: String): DecryptedPayload {
        val typed = gson.fromJson(raw, TypedPayloadEnvelope::class.java)
        return when (typed.type) {
            "profile" -> DecryptedPayload.Profile(
                gson.fromJson(typed.payloadJson, SecureProfilePayload::class.java)
            )
            "bundle" -> DecryptedPayload.Bundle(
                gson.fromJson(typed.payloadJson, SecureBundlePayload::class.java)
            )
            else -> throw IllegalArgumentException("Unsupported payload type")
        }
    }

    private fun deriveAesKey(
        password: CharArray?,
        passwordProtected: Boolean,
        saltInternal: ByteArray,
        saltPassword: ByteArray?
    ): SecretKeySpec {
        val internalPattern = resolveInternalPattern()
        val internalKey = derivePbkdf2(internalPattern.toCharArray(), saltInternal)
        val joined = if (passwordProtected) {
            require(password != null && password.size >= 4) { "Password is required for this file" }
            require(saltPassword != null) { "Missing password salt" }
            val passwordKey = derivePbkdf2(password, saltPassword)
            internalKey + passwordKey + saltInternal + saltPassword
        } else {
            internalKey + saltInternal + MAGIC.toByteArray(StandardCharsets.UTF_8)
        }
        val mixed = MessageDigest.getInstance("SHA-256").digest(joined)
        return SecretKeySpec(mixed, "AES")
    }

    private fun resolveInternalPattern(): String {
        val runtimePattern = System.getProperty("dpn.core.pattern")?.trim().orEmpty()
        require(runtimePattern.isNotBlank()) { "DPNS pattern is not configured" }
        return runtimePattern
    }

    private fun buildAad(version: Int, passwordProtected: Boolean): ByteArray {
        return "$MAGIC|$version|${if (passwordProtected) 1 else 0}"
            .toByteArray(StandardCharsets.UTF_8)
    }

    private fun derivePbkdf2(secret: CharArray, salt: ByteArray): ByteArray {
        val spec: KeySpec = PBEKeySpec(secret, salt, PBKDF2_ITERATIONS, DERIVED_KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512")
        return factory.generateSecret(spec).encoded
    }

    private fun randomBytes(size: Int): ByteArray = ByteArray(size).also(secureRandom::nextBytes)

    private fun base64Url(value: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value)

    private fun base64UrlDecode(value: String): ByteArray =
        Base64.getUrlDecoder().decode(value)
}
