package com.example.data.apk

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import java.util.Locale
import javax.security.auth.x500.X500Principal
import kotlin.math.abs

data class SigningKeyMaterial(
    val alias: String,
    val privateKey: PrivateKey,
    val certificate: X509Certificate,
    val sha256Fingerprint: String,
)

data class ManagedSigningKey(
    val alias: String,
    val sha256Fingerprint: String,
    val subject: String,
    val createdAtMillis: Long,
)

interface SigningKeyProvider {
    fun getOrCreateKey(alias: String, displayName: String): SigningKeyMaterial
    fun listManagedKeys(): List<ManagedSigningKey>
}

/**
 * Generates and reuses permanent per-game RSA-2048 signing keys inside Android Keystore.
 * Private keys never leave Android Keystore and are never exported or logged.
 */
class AndroidKeyStoreSigningKeyProvider : SigningKeyProvider {
    override fun getOrCreateKey(alias: String, displayName: String): SigningKeyMaterial {
        val safeAlias = normalizeAlias(alias)
        val ks = KeyStore.getInstance(KEYSTORE_TYPE).apply { load(null) }
        if (!ks.containsAlias(safeAlias)) {
            val safeCn = displayName
                .replace(Regex("[^\\p{L}\\p{N} ._-]"), "")
                .trim()
                .ifEmpty { "APKade Game" }
                .take(40)
            val now = System.currentTimeMillis()
            val notBefore = Date(now - 86_400_000L)
            val notAfter = Date(now + 25L * 365L * 86_400_000L)
            val serial = BigInteger.valueOf(abs(safeAlias.hashCode().toLong()) + 1_000L)
            val spec = KeyGenParameterSpec.Builder(safeAlias, KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048)
                .setDigests(
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA512,
                )
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(X500Principal("CN=$safeCn, O=APKade"))
                .setCertificateSerialNumber(serial)
                .setCertificateNotBefore(notBefore)
                .setCertificateNotAfter(notAfter)
                .build()
            val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE_TYPE)
            kpg.initialize(spec)
            kpg.generateKeyPair()
        }
        val entry = ks.getEntry(safeAlias, null) as KeyStore.PrivateKeyEntry
        val cert = entry.certificate as X509Certificate
        return SigningKeyMaterial(
            alias = safeAlias,
            privateKey = entry.privateKey,
            certificate = cert,
            sha256Fingerprint = sha256Fingerprint(cert),
        )
    }

    override fun listManagedKeys(): List<ManagedSigningKey> {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_TYPE).apply { load(null) }
            val result = mutableListOf<ManagedSigningKey>()
            val aliases = ks.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                if (!alias.startsWith(ALIAS_PREFIX)) continue
                val cert = ks.getCertificate(alias) as? X509Certificate ?: continue
                val created = runCatching { ks.getCreationDate(alias)?.time }.getOrNull()
                    ?: cert.notBefore?.time ?: 0L
                result += ManagedSigningKey(
                    alias = alias,
                    sha256Fingerprint = sha256Fingerprint(cert),
                    subject = cert.subjectX500Principal?.name ?: alias,
                    createdAtMillis = created,
                )
            }
            result.sortedByDescending { it.createdAtMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val KEYSTORE_TYPE = "AndroidKeyStore"
        const val ALIAS_PREFIX = "apkade_game_"

        fun aliasForGame(gameId: String): String {
            val clean = gameId.lowercase(Locale.US).replace(Regex("[^a-z0-9_]"), "_").take(40)
            return "$ALIAS_PREFIX$clean"
        }

        private fun normalizeAlias(alias: String): String =
            if (alias.startsWith(ALIAS_PREFIX)) alias else aliasForGame(alias)

        fun sha256Fingerprint(cert: X509Certificate): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            return digest.joinToString(":") { "%02X".format(it) }
        }
    }
}
