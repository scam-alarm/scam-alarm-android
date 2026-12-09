package com.scamalarm.core

import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Checks the signature on a published rules file: ECDSA P-256 with SHA-256 over the
 * file's exact bytes. P-256 rather than Ed25519 because Android only has Ed25519 from
 * API 33 and the app supports API 26.
 *
 * - The public key is base64 X.509 SubjectPublicKeyInfo (WebCrypto `exportKey("spki")`).
 * - The signature is base64, either raw r||s (64 bytes, what WebCrypto in the Supabase
 *   publisher gives) or DER (what Java gives).
 */
object RulesSignature {
    private const val ALGORITHM = "SHA256withECDSA"

    fun publicKeyFromBase64(spkiBase64: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(spkiBase64)))

    /** True only when [signatureBase64] is a valid signature of [fileBytes] by [publicKey]. Never throws. */
    fun verify(fileBytes: ByteArray, signatureBase64: String, publicKey: PublicKey): Boolean = try {
        val raw = decode(signatureBase64.trim())
        val der = if (raw.size == 64) rawToDer(raw) else raw
        Signature.getInstance(ALGORITHM).run {
            initVerify(publicKey)
            update(fileBytes)
            verify(der)
        }
    } catch (e: Exception) {
        false
    }

    private fun decode(s: String): ByteArray = Base64.getDecoder().decode(s.filterNot { it.isWhitespace() })

    /** IEEE P1363 r||s (32 + 32 bytes) to an ASN.1 DER SEQUENCE of two INTEGERs. */
    internal fun rawToDer(raw: ByteArray): ByteArray {
        require(raw.size == 64) { "A raw P-256 signature is 64 bytes" }
        fun integer(part: ByteArray): ByteArray {
            var i = 0
            while (i < part.size - 1 && part[i] == 0.toByte()) i++
            var v = part.copyOfRange(i, part.size)
            if (v[0].toInt() and 0x80 != 0) v = byteArrayOf(0) + v
            return byteArrayOf(0x02, v.size.toByte()) + v
        }
        val body = integer(raw.copyOfRange(0, 32)) + integer(raw.copyOfRange(32, 64))
        return byteArrayOf(0x30, body.size.toByte()) + body
    }

    /** DER to raw r||s. Used by the rules CLI so its signatures look like the publisher's. */
    internal fun derToRaw(der: ByteArray): ByteArray {
        require(der[0] == 0x30.toByte()) { "Not a DER signature" }
        var pos = 2
        fun next(): ByteArray {
            require(der[pos] == 0x02.toByte()) { "Not a DER integer" }
            val len = der[pos + 1].toInt()
            val v = der.copyOfRange(pos + 2, pos + 2 + len)
            pos += 2 + len
            val trimmed = v.dropWhile { it == 0.toByte() }.toByteArray()
            require(trimmed.size <= 32) { "Integer too long for P-256" }
            return ByteArray(32 - trimmed.size) + trimmed
        }
        return next() + next()
    }

    /** Raw r||s base64 signature of [fileBytes] (for tools and tests; the phone never signs). */
    fun signRawBase64(fileBytes: ByteArray, privateKey: java.security.PrivateKey): String {
        val der = Signature.getInstance(ALGORITHM).run {
            initSign(privateKey)
            update(fileBytes)
            sign()
        }
        return Base64.getEncoder().encodeToString(derToRaw(der))
    }
}
