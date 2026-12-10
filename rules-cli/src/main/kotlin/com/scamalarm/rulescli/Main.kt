package com.scamalarm.rulescli

import com.scamalarm.core.Category
import com.scamalarm.core.MiniJson
import com.scamalarm.core.MobileProfile
import com.scamalarm.core.Proposal
import com.scamalarm.core.RiskLevel
import com.scamalarm.core.FileRulesStorage
import com.scamalarm.core.RuleSet
import com.scamalarm.core.RuleUpdater
import com.scamalarm.core.RulesSource
import com.scamalarm.core.RuleUpdateValidator
import com.scamalarm.core.RulesSignature
import com.scamalarm.core.ScamScorer
import com.scamalarm.core.ScoringMode
import com.scamalarm.core.SenderInfo
import java.io.File
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import kotlin.system.exitProcess

/**
 * The rules tool. Run from the repo root:
 *   gradle -q :rules-cli:run --args="evaluate rules/scam_rules_v2.json testset/testset.json proposals/example.json"
 * See docs/rules-backend.md for every command.
 */
fun main(args: Array<String>) {
    val code = try {
        Cli(System.out::println).run(args.toList())
    } catch (e: IllegalArgumentException) {
        System.err.println("Error: ${e.message}")
        2
    }
    exitProcess(code)
}

class Cli(private val out: (String) -> Unit) {

    fun run(args: List<String>): Int {
        val cmd = args.firstOrNull() ?: return usage()
        val rest = args.drop(1)
        return when (cmd) {
            "evaluate" -> evaluate(rest)
            "compare" -> compare(rest)
            "explain" -> explain(rest)
            "explain-all" -> explainAll(rest)
            "validate" -> validate(rest)
            "apply" -> apply(rest)
            "keygen" -> keygen(rest)
            "sign" -> sign(rest)
            "verify" -> verify(rest)
            "migrate-v1" -> migrateV1(rest)
            "check-download" -> checkDownload(rest)
            else -> usage()
        }
    }

    private fun usage(): Int {
        out(
            """
            Scam Alarm rules tool
              evaluate <rules.json> <testset.json> [proposal.json]   score the test set; with a proposal, show what changes
              compare <a.json> <b.json> <testset.json>                score the test set with two rules files and show what changes
              explain <rules.json> <text>                             show every keyword and check that a message sets off
              explain-all <rules.json> <messages.json>                explain every message in a test set (parity check)
              validate <new.json> [current.json]                      run the phone's update checks (not the signature)
              apply <rules.json> <proposal.json> <out.json> [version] apply a proposal; sets the version (default current + 1)
              keygen <private-key-out> <public-key-out>               make a P-256 key pair (keep the private key secret)
              sign <rules.json> <private-key> [sig-out]               sign a file (raw r||s, base64)
              verify <rules.json> <sig> <public-key>                  check a signature
              migrate-v1 <legacy.json> <out.json>                     turn the extension's rules into format 2
              check-download <bucket-dir> <public-key>                run the phone's rules download against a copy of the bucket
            """.trimIndent()
        )
        return 2
    }

    private fun arg(args: List<String>, i: Int, name: String) =
        args.getOrNull(i) ?: throw IllegalArgumentException("Missing $name")

    private fun readRules(path: String) = RuleSet.parse(File(path).readText())

    // ---- evaluate ------------------------------------------------------------------------

    data class TestMessage(val id: String, val text: String, val isScam: Boolean, val note: String)

    data class Outcome(val message: TestMessage, val score: Int, val level: RiskLevel) {
        val flagged get() = level != RiskLevel.LOW
        val correct get() = flagged == message.isScam
    }

    fun loadTestSet(path: String): List<TestMessage> {
        val root = MiniJson.parse(File(path).readText()) as? Map<*, *>
            ?: throw IllegalArgumentException("A test set is an object with a 'messages' list")
        return (root["messages"] as? List<*> ?: throw IllegalArgumentException("'messages' is missing")).map {
            val m = it as Map<*, *>
            val kind = m["kind"] as? String
            require(kind == "scam" || kind == "harmless") { "Message ${m["id"]}: kind must be scam or harmless" }
            TestMessage(m["id"] as String, m["text"] as String, kind == "scam", m["note"] as? String ?: "")
        }
    }

    fun score(rules: RuleSet, messages: List<TestMessage>): List<Outcome> {
        val scorer = ScamScorer(rules, ScoringMode.MOBILE)
        return messages.map { m -> scorer.score(m.text).let { Outcome(m, it.displayScore, it.level) } }
    }

    private fun summary(label: String, outcomes: List<Outcome>) {
        val scams = outcomes.filter { it.message.isScam }
        val harmless = outcomes.filterNot { it.message.isScam }
        out("$label: found ${scams.count { it.flagged }} of ${scams.size} scams; " +
            "flagged ${harmless.count { it.flagged }} of ${harmless.size} everyday messages by mistake")
    }

    private fun evaluate(args: List<String>): Int {
        val rules = readRules(arg(args, 0, "rules file"))
        val messages = loadTestSet(arg(args, 1, "test set"))
        val now = score(rules, messages)
        summary("Current rules", now)
        val proposalPath = args.getOrNull(2)
        if (proposalPath == null) {
            out("")
            out("Missed scams:")
            now.filter { it.message.isScam && !it.flagged }.forEach { out("  ${it.message.id} (${it.score})") }
            out("Everyday messages flagged by mistake:")
            now.filter { !it.message.isScam && it.flagged }.forEach { out("  ${it.message.id} (${it.score}, ${it.level.name.lowercase()})") }
            return 0
        }
        val proposal = Proposal.parse(File(proposalPath).readText())
        val proposed = proposal.applyTo(rules)
        val problems = RuleUpdateValidator.contentProblems(proposed.copy(version = rules.version + 1), rules)
        out("")
        out("Proposal ${proposal.id}: ${proposal.summary}")
        val regressions = changes("With proposal", now, score(proposed, messages))
        out("")
        if (problems.isEmpty()) out("Update checks: pass") else {
            out("Update checks: FAIL")
            problems.forEach { out("  - $it") }
        }
        return if (problems.isEmpty() && regressions == 0) 0 else 1
    }

    private fun explain(args: List<String>): Int {
        val rules = readRules(arg(args, 0, "rules file"))
        val text = args.drop(1).joinToString(" ").ifBlank { throw IllegalArgumentException("Missing text") }
        explainResult(ScamScorer(rules, ScoringMode.MOBILE).score(text))
        return 0
    }

    /** Every message of a test set; optional sender_domain, display_name and address are used too. */
    private fun explainAll(args: List<String>): Int {
        val scorer = ScamScorer(readRules(arg(args, 0, "rules file")), ScoringMode.MOBILE)
        val root = MiniJson.parse(File(arg(args, 1, "messages file")).readText()) as Map<*, *>
        (root["messages"] as List<*>).forEach {
            val m = it as Map<*, *>
            out("== ${m["id"]}")
            explainResult(scorer.score(m["text"] as String,
                SenderInfo(m["sender_domain"] as String?, m["display_name"] as String?, m["address"] as String?)))
        }
        return 0
    }

    private fun explainResult(r: com.scamalarm.core.ScoreResult) {
        out("Score ${r.score} (shown as ${r.displayScore}), ${r.level.name.lowercase()}, hard signal: ${r.hardSignal}")
        r.findings.forEach { f ->
            when (f) {
                is com.scamalarm.core.KeywordMatch ->
                    out("  +${f.weight}  ${f.category}: \"${f.phrase}\"${if (f.loose) " (loose)" else ""}")
                is com.scamalarm.core.HeuristicMatch -> out("  +${f.weight}  ${f.id}")
            }
        }
    }

    private fun compare(args: List<String>): Int {
        val a = readRules(arg(args, 0, "first rules file"))
        val b = readRules(arg(args, 1, "second rules file"))
        val messages = loadTestSet(arg(args, 2, "test set"))
        val now = score(a, messages)
        summary("First rules", now)
        changes("Second rules", now, score(b, messages))
        return 0
    }

    /** Prints what changes between two runs; returns how many messages got worse. */
    private fun changes(label: String, now: List<Outcome>, after: List<Outcome>): Int {
        summary(label, after)
        val pairs = now.zip(after)
        fun section(title: String, list: List<Pair<Outcome, Outcome>>) {
            out("")
            out("$title (${list.size}):")
            if (list.isEmpty()) out("  none")
            list.forEach { (a, b) -> out("  ${a.message.id}: ${a.score} ${a.level.name.lowercase()} -> ${b.score} ${b.level.name.lowercase()}") }
        }
        section("Newly found scams", pairs.filter { (a, b) -> a.message.isScam && !a.flagged && b.flagged })
        section("Newly flagged by mistake", pairs.filter { (a, b) -> !a.message.isScam && !a.flagged && b.flagged })
        section("Scams no longer found", pairs.filter { (a, b) -> a.message.isScam && a.flagged && !b.flagged })
        section("Mistakes fixed", pairs.filter { (a, b) -> !a.message.isScam && a.flagged && !b.flagged })
        section("Still missed", pairs.filter { (_, b) -> b.message.isScam && !b.flagged })
        section("Score changed, same result", pairs.filter { (a, b) -> a.flagged == b.flagged && a.score != b.score })
        return pairs.count { (a, b) -> a.correct && !b.correct }
    }

    // ---- validate / apply ----------------------------------------------------------------

    private fun validate(args: List<String>): Int {
        val rules = readRules(arg(args, 0, "rules file"))
        val current = args.getOrNull(1)?.let(::readRules)
        val problems = RuleUpdateValidator.contentProblems(rules, current)
        if (problems.isEmpty()) {
            out("OK: version ${rules.version}, ${rules.categories.size} categories, ${rules.keywordCount} keywords")
            return 0
        }
        problems.forEach { out("FAIL: $it") }
        return 1
    }

    private fun apply(args: List<String>): Int {
        val rules = readRules(arg(args, 0, "rules file"))
        val proposal = Proposal.parse(File(arg(args, 1, "proposal")).readText())
        val version = args.getOrNull(3)?.toLong() ?: (rules.version + 1)
        val result = proposal.applyTo(rules).copy(version = version, publishedAt = null)
        val problems = RuleUpdateValidator.contentProblems(result, rules)
        if (problems.isNotEmpty()) {
            problems.forEach { out("FAIL: $it") }
            return 1
        }
        File(arg(args, 2, "output file")).writeText(result.toV2Json())
        out("Wrote version $version with ${result.keywordCount} keywords")
        return 0
    }

    // ---- keys and signatures -------------------------------------------------------------

    private fun keygen(args: List<String>): Int {
        val privateOut = File(arg(args, 0, "private key output"))
        val publicOut = File(arg(args, 1, "public key output"))
        require(!privateOut.exists()) { "${privateOut.path} already exists: not overwriting a key" }
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val enc = Base64.getEncoder()
        privateOut.writeText(enc.encodeToString(pair.private.encoded) + "\n")
        privateOut.setReadable(false, false); privateOut.setReadable(true, true)
        publicOut.writeText(enc.encodeToString(pair.public.encoded) + "\n")
        out("Private key (PKCS#8, keep secret, never commit): ${privateOut.path}")
        out("Public key (SPKI, goes in the app): ${publicOut.path}")
        return 0
    }

    private fun sign(args: List<String>): Int {
        val file = File(arg(args, 0, "rules file"))
        val keyBytes = Base64.getDecoder().decode(File(arg(args, 1, "private key")).readText().trim())
        val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(keyBytes))
        val sig = RulesSignature.signRawBase64(file.readBytes(), key)
        val outPath = args.getOrNull(2) ?: (file.path + ".sig")
        File(outPath).writeText(sig + "\n")
        out("Signed ${file.path} -> $outPath")
        return 0
    }

    private fun verify(args: List<String>): Int {
        val file = File(arg(args, 0, "rules file"))
        val sig = File(arg(args, 1, "signature")).readText()
        val key = RulesSignature.publicKeyFromBase64(File(arg(args, 2, "public key")).readText())
        val ok = RulesSignature.verify(file.readBytes(), sig, key)
        out(if (ok) "Signature OK" else "Signature WRONG")
        return if (ok) 0 else 1
    }

    // ---- migrate -------------------------------------------------------------------------

    /** What a phone with the bundled rules would do with this bucket (a local folder copy). */
    private fun checkDownload(args: List<String>): Int {
        val dir = File(arg(args, 0, "bucket folder"))
        val key = RulesSignature.publicKeyFromBase64(File(arg(args, 1, "public key")).readText().trim())
        val source = RulesSource { path, max ->
            val f = File(dir, path)
            if (!f.isFile) throw java.io.IOException("no $path")
            f.readBytes().also { if (it.size > max) throw java.io.IOException("$path is too big") }
        }
        val saved = File(dir, ".phone").apply { deleteRecursively() }
        val updater = RuleUpdater(source, FileRulesStorage(saved), key)
        val outcome = updater.checkNow(updater.loadCurrent())
        saved.deleteRecursively()
        return when (outcome) {
            is RuleUpdater.Outcome.Updated -> { out("Updated to version ${outcome.rules.version}"); 0 }
            is RuleUpdater.Outcome.UpToDate -> { out("Up to date at version ${outcome.version}"); 0 }
            is RuleUpdater.Outcome.UpdatesOff -> { out("Updates are off"); 1 }
            is RuleUpdater.Outcome.Failed -> { out("Refused:"); outcome.reasons.forEach { out("  - $it") }; 1 }
        }
    }

    private fun migrateV1(args: List<String>): Int {
        val legacy = readRules(arg(args, 0, "legacy rules file"))
        require(legacy.version == 0L) { "That file is already format 2" }
        File(arg(args, 1, "output file")).writeText(migrate(legacy).toV2Json())
        out("Wrote format 2 rules, version 1")
        return 0
    }

    companion object {
        /**
         * Categories that count as a hard signal (money, codes, logins). Proposed by Claude,
         * to be confirmed by Jon.
         */
        val DEFAULT_HARD_SIGNAL_CATEGORIES = setOf(
            "financial_high_risk",
            "payment_request_tactics",
            "fake_invoice_scam",
            "credential_phishing",
            "gift_card_scam",
            "crypto_investment_scam",
            "document_sharing_phishing",
        )

        /** Chat-noisy phrases named in the spec. 0 means ignored on the phone. */
        val DEFAULT_DEMOTED = linkedMapOf("can you help" to 0, "wedding" to 0)

        fun migrate(legacy: RuleSet): RuleSet = RuleSet(
            categories = legacy.categories.map { c: Category ->
                c.copy(hardSignal = c.id in DEFAULT_HARD_SIGNAL_CATEGORIES)
            },
            version = 1,
            publishedAt = null,
            thresholds = legacy.thresholds,
            mobileProfile = MobileProfile(demotedPhrases = DEFAULT_DEMOTED),
        )
    }
}
