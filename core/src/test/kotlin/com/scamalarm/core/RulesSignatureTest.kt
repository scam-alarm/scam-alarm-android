package com.scamalarm.core

import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RulesSignatureTest {

    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val file = RuleSet.loadBundledV2().toV2Json().toByteArray()
    private val b64 = Base64.getEncoder()

    @Test fun `a raw r-s signature verifies`() {
        val sig = RulesSignature.signRawBase64(file, pair.private)
        assertTrue(RulesSignature.verify(file, sig, pair.public))
    }

    @Test fun `a DER signature verifies`() {
        val der = Signature.getInstance("SHA256withECDSA").run { initSign(pair.private); update(file); sign() }
        assertTrue(RulesSignature.verify(file, b64.encodeToString(der), pair.public))
    }

    @Test fun `changing one byte of the file breaks the signature`() {
        val sig = RulesSignature.signRawBase64(file, pair.private)
        val changed = file.copyOf().also { it[100] = (it[100] + 1).toByte() }
        assertFalse(RulesSignature.verify(changed, sig, pair.public))
    }

    @Test fun `another key's signature is refused`() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        assertFalse(RulesSignature.verify(file, RulesSignature.signRawBase64(file, other.private), pair.public))
    }

    @Test fun `junk signatures are refused without throwing`() {
        assertFalse(RulesSignature.verify(file, "not base64 !!", pair.public))
        assertFalse(RulesSignature.verify(file, "", pair.public))
        assertFalse(RulesSignature.verify(file, b64.encodeToString(ByteArray(64)), pair.public))
    }

    @Test fun `public keys load from base64 SPKI`() {
        val key = RulesSignature.publicKeyFromBase64(b64.encodeToString(pair.public.encoded))
        assertTrue(RulesSignature.verify(file, RulesSignature.signRawBase64(file, pair.private), key))
    }

    @Test fun `raw to DER and back keeps the numbers, including leading zero and high bit`() {
        val raw = ByteArray(64).also { it[0] = 0; it[1] = 5; it[32] = 0x80.toByte(); it[63] = 1 }
        assertContentEquals(raw, RulesSignature.derToRaw(RulesSignature.rawToDer(raw)))
    }

    @Test fun `many signatures round-trip`() {
        repeat(50) { i ->
            val data = "file $i".toByteArray()
            assertTrue(RulesSignature.verify(data, RulesSignature.signRawBase64(data, pair.private), pair.public))
        }
    }
}
