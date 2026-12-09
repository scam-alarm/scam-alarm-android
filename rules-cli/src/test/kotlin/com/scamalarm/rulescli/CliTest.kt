package com.scamalarm.rulescli

import com.scamalarm.core.RuleSet
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CliTest {
    @TempDir lateinit var dir: File

    private val root = File("..").canonicalFile
    private val v2 = File(root, "core/src/main/resources/scam_rules_v2.json").path
    private val testset = File(root, "testset/testset.json").path
    private val v1 = File(root, "core/src/main/resources/scam_rules.json").path
    private val approved = File(root, "proposals/applied/0002-mobile-categories.json").path

    private fun run(vararg args: String): Pair<Int, String> {
        val lines = ArrayList<String>()
        val code = Cli { lines += it }.run(args.toList())
        return code to lines.joinToString("\n")
    }

    @Test fun `migrate-v1 then the approved proposals in order rebuild exactly the bundled rules file`() {
        val first = File(dir, "v1-migrated.json")
        assertEquals(0, run("migrate-v1", v1, first.path).first)
        var current = first
        File(approved).parentFile.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.forEach { p ->
            val next = File(dir, "after-${p.name}")
            assertEquals(0, run("apply", current.path, p.path, next.path).first)
            current = next
        }
        assertEquals(File(v2).readText(), current.readText())
    }

    @Test fun `keygen, sign and verify work together, and a changed file fails`() {
        val priv = File(dir, "private.key"); val pub = File(dir, "public.key")
        assertEquals(0, run("keygen", priv.path, pub.path).first)
        val file = File(dir, "rules.json").apply { writeText(File(v2).readText()) }
        assertEquals(0, run("sign", file.path, priv.path).first)
        assertEquals(0, run("verify", file.path, file.path + ".sig", pub.path).first)
        file.appendText(" ")
        assertEquals(1, run("verify", file.path, file.path + ".sig", pub.path).first)
    }

    @Test fun `keygen never overwrites a key`() {
        val priv = File(dir, "private.key").apply { writeText("keep me") }
        try { run("keygen", priv.path, File(dir, "p.pub").path) } catch (e: IllegalArgumentException) { }
        assertEquals("keep me", priv.readText())
    }

    @Test fun `evaluate with the approved proposal on the migrated rules reports what changes and passes`() {
        val first = File(dir, "v1-migrated.json")
        run("migrate-v1", v1, first.path)
        val (_, text) = run("evaluate", first.path, testset, approved)
        for (section in listOf("Newly found scams", "Newly flagged by mistake", "Scams no longer found", "Mistakes fixed", "Still missed")) {
            assertTrue(section in text, text)
        }
        assertTrue("Scams no longer found (0)" in text, text)
        assertTrue("Update checks: pass" in text, text)
    }

    @Test fun `evaluate fails a proposal that makes things worse`() {
        val bad = File(dir, "bad.json").apply {
            writeText("""{"id":"bad","summary":"","changes":[{"op":"add_keywords","category":"gift_card_scam","keywords":["dinner"]}]}""")
        }
        val (code, text) = run("evaluate", v2, testset, bad.path)
        assertTrue("Newly flagged by mistake (0)" !in text, text)
        assertTrue("dinner-tonight" in text, text)
        assertEquals(1, code)
    }

    @Test fun `apply writes the next version and validate accepts it`() {
        val small = File(dir, "small.json").apply {
            writeText("""{"id":"s","changes":[{"op":"add_keywords","category":"gift_card_scam","keywords":["steam card codes"]}]}""")
        }
        val out = File(dir, "v2-next.json")
        assertEquals(0, run("apply", v2, small.path, out.path).first)
        assertEquals(RuleSet.parse(File(v2).readText()).version + 1, RuleSet.parse(out.readText()).version)
        assertEquals(0, run("validate", out.path, v2).first)
        assertEquals(1, run("validate", v2, out.path).first)
    }

    @Test fun `every message in the test set has a unique id and a kind`() {
        val messages = Cli {}.loadTestSet(testset)
        assertEquals(messages.size, messages.map { it.id }.toSet().size)
        assertTrue(messages.count { it.isScam } >= 30 && messages.count { !it.isScam } >= 30)
    }
}
