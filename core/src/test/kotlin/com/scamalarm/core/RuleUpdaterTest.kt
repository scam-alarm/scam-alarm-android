package com.scamalarm.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RuleUpdaterTest {

    private fun keyPair() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val pair = keyPair()
    private val bundled = RuleSet.loadBundledV2()
    private val next = bundled.version + 1

    /** A pretend bucket: path -> bytes. Counts fetches. */
    private class Bucket : RulesSource {
        val files = HashMap<String, ByteArray>()
        val fetched = ArrayList<String>()
        var down = false
        override fun fetch(path: String, maxBytes: Int): ByteArray {
            fetched += path
            if (down) throw IOException("no connection")
            val b = files[path] ?: throw IOException("404")
            if (b.size > maxBytes) throw IOException("too big")
            return b
        }
    }

    private class Memory : RulesStorage {
        var saved: SavedRules? = null
        var failWrites = false
        override fun read() = saved
        override fun write(saved: SavedRules) { if (failWrites) throw IOException("disk full"); this.saved = saved }
    }

    /** Publishes like the Supabase publisher: the file, then the manifest (same JSON layout). */
    private fun Bucket.publish(rules: RuleSet, key: java.security.PrivateKey = pair.private, manifestVersion: Long = rules.version,
                               sha: String? = null, path: String = "v${rules.version}/rules.json") {
        val bytes = rules.toV2Json().toByteArray()
        files["v${rules.version}/rules.json"] = bytes
        val sig = RulesSignature.signRawBase64(bytes, key)
        files["manifest.json"] = """
            {
              "version": $manifestVersion,
              "rules": "$path",
              "signature": "$sig",
              "sha256": "${sha ?: RuleUpdater.sha256Hex(bytes)}"
            }
        """.trimIndent().plus("\n").toByteArray()
    }

    private val bucket = Bucket()
    private val storage = Memory()
    private fun updater(key: java.security.PublicKey? = pair.public) = RuleUpdater(bucket, storage, key, bundled)

    @Test fun `a newer signed version is downloaded, saved and used next start`() {
        bucket.publish(bundled.copy(version = next))
        val out = updater().checkNow(bundled)
        assertIs<RuleUpdater.Outcome.Updated>(out)
        assertEquals(next, out.rules.version)
        assertEquals(next, updater().loadCurrent().version)
    }

    @Test fun `no public key means no download at all`() {
        bucket.publish(bundled.copy(version = next))
        assertIs<RuleUpdater.Outcome.UpdatesOff>(updater(key = null).checkNow(bundled))
        assertTrue(bucket.fetched.isEmpty())
        assertSame(bundled, updater(key = null).loadCurrent())
    }

    @Test fun `the app ships with no key until Jon sends his`() {
        assertNull(RulesPublicKey.load())
    }

    @Test fun `same version only reads the small manifest`() {
        bucket.publish(bundled)
        assertEquals(RuleUpdater.Outcome.UpToDate(bundled.version), updater().checkNow(bundled))
        assertEquals(listOf("manifest.json"), bucket.fetched)
    }

    @Test fun `signed by another key is refused and nothing is saved`() {
        bucket.publish(bundled.copy(version = next), key = keyPair().private)
        val out = updater().checkNow(bundled)
        assertIs<RuleUpdater.Outcome.Failed>(out)
        assertTrue(out.reasons.single().contains("signature"))
        assertNull(storage.saved)
    }

    @Test fun `a file changed after the manifest was written is refused`() {
        bucket.publish(bundled.copy(version = next))
        bucket.files["v$next/rules.json"] = bucket.files["v$next/rules.json"]!! + " ".toByteArray()
        assertTrue((updater().checkNow(bundled) as RuleUpdater.Outcome.Failed).reasons.single().contains("SHA-256"))
    }

    @Test fun `the phone's update checks still apply`() {
        val missing = bundled.copy(version = next, categories = bundled.categories.filterNot { it.id == "gift_card_scam" })
        bucket.publish(missing)
        val out = updater().checkNow(bundled)
        assertIs<RuleUpdater.Outcome.Failed>(out)
        assertTrue(out.reasons.any { "gift_card_scam" in it })
        assertNull(storage.saved)
    }

    @Test fun `a manifest claiming a newer version than the file is refused`() {
        // The file is the current version, signed; the manifest says it's newer.
        bucket.publish(bundled, manifestVersion = next, path = "v$next/rules.json")
        bucket.files["v$next/rules.json"] = bucket.files["v${bundled.version}/rules.json"]!!
        val out = updater().checkNow(bundled)
        assertIs<RuleUpdater.Outcome.Failed>(out)
    }

    @Test fun `odd manifests are refused before any download`() {
        val good = """{"version":$next,"rules":"v$next/rules.json","signature":"x","sha256":"${"a".repeat(64)}"}"""
        val bad = listOf(
            "not json", "[]", "{}",
            good.replace("\"v$next/rules.json\"", "\"../secret\""),
            good.replace("\"v$next/rules.json\"", "\"v${next + 1}/rules.json\""),
            good.replace("\"v$next/rules.json\"", "\"https://evil.example/rules.json\""),
            good.replace("${"a".repeat(64)}", "abc"),
            good.replace("\"version\":$next", "\"version\":$next.5"),
            good.replace("\"signature\":\"x\"", "\"signature\":\"\""),
        )
        for (m in bad) {
            bucket.files["manifest.json"] = m.toByteArray()
            bucket.fetched.clear()
            assertIs<RuleUpdater.Outcome.Failed>(updater().checkNow(bundled), m)
            assertEquals(listOf("manifest.json"), bucket.fetched, m)
        }
        assertEquals(next, RulesManifest.parse(good.toByteArray()).version)
    }

    @Test fun `no connection or a failed save keeps the current rules`() {
        bucket.publish(bundled.copy(version = next))
        bucket.down = true
        assertIs<RuleUpdater.Outcome.Failed>(updater().checkNow(bundled))
        bucket.down = false
        storage.failWrites = true
        assertIs<RuleUpdater.Outcome.Failed>(updater().checkNow(bundled))
        assertSame(bundled, updater().loadCurrent())
    }

    @Test fun `a saved file that was tampered with is ignored at start`() {
        bucket.publish(bundled.copy(version = next))
        updater().checkNow(bundled)
        val s = storage.saved!!
        storage.saved = SavedRules(s.rules.copyOf().also { it[it.size - 3] = 'x'.code.toByte() }, s.signature)
        assertSame(bundled, updater().loadCurrent())
    }

    @Test fun `built-in rules newer than an old download win after an app update`() {
        val older = bundled.copy(version = bundled.version - 1L)
        val bytes = older.toV2Json().toByteArray()
        storage.saved = SavedRules(bytes, RulesSignature.signRawBase64(bytes, pair.private))
        assertSame(bundled, updater().loadCurrent())
    }

    @Test fun `file storage round-trips exact bytes and replaces the old file`(@TempDir dir: File) {
        val store = FileRulesStorage(File(dir, "rules"))
        assertNull(store.read())
        val bytes = "{\n \"a\": \"é\"\n}\n".toByteArray()
        store.write(SavedRules(bytes, "c2ln"))
        store.write(SavedRules(bytes + 1, "c2lnMg=="))
        val back = store.read()!!
        assertTrue((bytes + 1).contentEquals(back.rules))
        assertEquals("c2lnMg==", back.signature)
        assertEquals(listOf("downloaded_rules.bin"), File(dir, "rules").list()!!.toList())
    }

    @Test fun `works end to end with file storage`(@TempDir dir: File) {
        bucket.publish(bundled.copy(version = next))
        val disk = FileRulesStorage(dir)
        assertIs<RuleUpdater.Outcome.Updated>(RuleUpdater(bucket, disk, pair.public, bundled).checkNow(bundled))
        assertEquals(next, RuleUpdater(bucket, disk, pair.public, bundled).loadCurrent().version)
    }
}
