package com.scamalarm.core

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.PublicKey

/**
 * Downloads new rules (Jon, 10 Dec 2026). The publisher writes, in the public "rules" bucket:
 *   manifest.json     {"version", "rules": "v<N>/rules.json", "signature", "sha256"}
 *   v<N>/rules.json   the signed file, never changed
 *
 * Every [CHECK_INTERVAL_HOURS] the phone reads the manifest. Only when it names a newer
 * version does it download the file, check its SHA-256 and run [RuleUpdateValidator]
 * (signature, version, required categories, keyword drop and the rest). It saves the file and
 * signature, then switches. On any problem it keeps the rules it has and says why.
 *
 * With no public key in the app ([publicKey] null) it never downloads: unsigned rules are
 * never trusted (Jon, 10 Dec 2026).
 *
 * Pure JVM: the Android app supplies [RulesSource] (HTTPS) and runs [checkNow] in the background.
 */
class RuleUpdater(
    private val source: RulesSource,
    private val storage: RulesStorage,
    private val publicKey: PublicKey?,
    private val bundled: RuleSet = RuleSet.loadBundledV2(),
) {
    sealed interface Outcome {
        /** No public key in the app yet: updates are off. */
        data object UpdatesOff : Outcome
        data class UpToDate(val version: Long) : Outcome
        data class Updated(val rules: RuleSet) : Outcome
        /** Nothing changed; the phone keeps [current]. */
        data class Failed(val reasons: List<String>) : Outcome
    }

    /**
     * The rules to score with when the app starts: the saved download if it still passes the
     * signature and content checks and is at least as new as the built-in rules, else the
     * built-in rules. (An app update can bring built-in rules newer than an old download.)
     */
    fun loadCurrent(): RuleSet {
        val key = publicKey ?: return bundled
        val saved = try { storage.read() } catch (e: IOException) { null } ?: return bundled
        return when (val r = RuleUpdateValidator(key).check(saved.rules, saved.signature, null)) {
            is RuleUpdateValidator.Result.Accepted -> if (r.rules.version >= bundled.version) r.rules else bundled
            is RuleUpdateValidator.Result.Rejected -> bundled
        }
    }

    /** One check. Never throws: network and file problems come back as [Outcome.Failed]. */
    fun checkNow(current: RuleSet): Outcome {
        val key = publicKey ?: return Outcome.UpdatesOff
        val manifest = try {
            RulesManifest.parse(source.fetch(MANIFEST_PATH, MAX_MANIFEST_BYTES))
        } catch (e: IOException) {
            return Outcome.Failed(listOf("Couldn't read the manifest: ${e.message}"))
        } catch (e: IllegalArgumentException) {
            return Outcome.Failed(listOf("The manifest is not valid: ${e.message}"))
        }
        if (manifest.version <= current.version) return Outcome.UpToDate(current.version)

        val bytes = try {
            source.fetch(manifest.rulesPath, MAX_RULES_BYTES)
        } catch (e: IOException) {
            return Outcome.Failed(listOf("Couldn't download version ${manifest.version}: ${e.message}"))
        }
        if (sha256Hex(bytes) != manifest.sha256) {
            return Outcome.Failed(listOf("Version ${manifest.version} doesn't match the manifest (SHA-256 differs)"))
        }
        val rules = when (val r = RuleUpdateValidator(key).check(bytes, manifest.signature, current)) {
            is RuleUpdateValidator.Result.Rejected -> return Outcome.Failed(r.reasons)
            is RuleUpdateValidator.Result.Accepted -> r.rules
        }
        if (rules.version != manifest.version) {
            return Outcome.Failed(listOf("The manifest says version ${manifest.version} but the file is version ${rules.version}"))
        }
        try {
            storage.write(SavedRules(bytes, manifest.signature))
        } catch (e: IOException) {
            return Outcome.Failed(listOf("Couldn't save version ${rules.version}: ${e.message}"))
        }
        return Outcome.Updated(rules)
    }

    companion object {
        const val CHECK_INTERVAL_HOURS = 6L
        const val MANIFEST_PATH = "manifest.json"
        const val MAX_MANIFEST_BYTES = 16 * 1024
        /** Today's file is about 70 KB. */
        const val MAX_RULES_BYTES = 4 * 1024 * 1024

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

/** What manifest.json says. */
data class RulesManifest(val version: Long, val rulesPath: String, val signature: String, val sha256: String) {
    companion object {
        private val PATH = Regex("v[1-9][0-9]{0,8}/rules\\.json")
        private val HEX64 = Regex("[0-9a-f]{64}")

        /** Throws [IllegalArgumentException] when anything is missing or odd. */
        fun parse(bytes: ByteArray): RulesManifest {
            val root = try {
                MiniJson.parse(bytes.toString(Charsets.UTF_8)) as? Map<*, *>
            } catch (e: Exception) {
                null
            } ?: throw IllegalArgumentException("not a JSON object")
            val version = (root["version"] as? Number)?.toDouble()
                ?.takeIf { it >= 1 && it <= 999_999_999 && it == Math.floor(it) }?.toLong()
                ?: throw IllegalArgumentException("no whole-number version")
            val path = root["rules"] as? String ?: throw IllegalArgumentException("no rules path")
            // Only the publisher's own path shape, and it must match the version: no other files.
            require(PATH.matches(path) && path == "v$version/rules.json") { "unexpected rules path" }
            val signature = (root["signature"] as? String)?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("no signature")
            val sha = (root["sha256"] as? String)?.lowercase()?.takeIf { HEX64.matches(it) } ?: throw IllegalArgumentException("no SHA-256")
            return RulesManifest(version, path, signature, sha)
        }
    }
}

/** Reads a file from the rules bucket, relative to its base web address. */
fun interface RulesSource {
    /** Throws [IOException] on any network problem, a non-200 answer or more than [maxBytes]. */
    @Throws(IOException::class)
    fun fetch(path: String, maxBytes: Int): ByteArray
}

class SavedRules(val rules: ByteArray, val signature: String)

/** Where the last accepted download is kept. */
interface RulesStorage {
    @Throws(IOException::class)
    fun read(): SavedRules?

    @Throws(IOException::class)
    fun write(saved: SavedRules)
}

/**
 * Keeps the file and its signature together in one file in [dir] (app-private storage on the
 * phone), written to a temporary file and renamed, so a crash never leaves half a file.
 * Layout: signature line, newline, then the exact rules bytes.
 */
class FileRulesStorage(private val dir: File) : RulesStorage {
    private val file get() = File(dir, "downloaded_rules.bin")

    override fun read(): SavedRules? {
        val f = file
        if (!f.exists()) return null
        val all = f.readBytes()
        val nl = all.indexOf('\n'.code.toByte())
        if (nl <= 0) return null
        return SavedRules(all.copyOfRange(nl + 1, all.size), String(all, 0, nl, Charsets.US_ASCII))
    }

    override fun write(saved: SavedRules) {
        require(saved.signature.none { it == '\n' || it == '\r' }) { "signature has a line break" }
        dir.mkdirs()
        val tmp = File(dir, "downloaded_rules.bin.tmp")
        tmp.outputStream().use { out ->
            out.write(saved.signature.toByteArray(Charsets.US_ASCII))
            out.write('\n'.code)
            out.write(saved.rules)
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            // Some file systems won't rename over an existing file.
            file.delete()
            if (!tmp.renameTo(file)) throw IOException("could not replace the saved rules")
        }
    }
}

/**
 * The publisher's public key (base64 SPKI). Null until Jon makes the key pair and sends the
 * public half: until then the app keeps its built-in rules and never downloads.
 */
object RulesPublicKey {
    val BASE64: String? = null

    fun load(): PublicKey? = BASE64?.let { RulesSignature.publicKeyFromBase64(it) }
}
