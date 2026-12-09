package com.scamalarm.core

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import kotlin.test.assertEquals

/**
 * The Kotlin scorer must give exactly what the Chrome extension's own scorer gives.
 * Expected values come from tools/node-parity/generate_expected.js, which runs
 * content.js's function K in Node on tools/node-parity/samples.json.
 */
class ExtensionParityTest {

    private val scorer = ScamScorer(RuleSet.loadBundled(), ScoringMode.EXTENSION_COMPATIBLE)

    @TestFactory
    fun `same score, level and findings as the extension`(): List<DynamicTest> {
        val fixture = MiniJson.parse(resource("/expected_scores.json")) as Map<*, *>
        return (fixture["cases"] as List<*>).map { raw ->
            val case = raw as Map<*, *>
            DynamicTest.dynamicTest("${case["kind"]}: ${case["id"]}") {
                val options = case["options"] as Map<*, *>
                val result = scorer.score(
                    case["text"] as String,
                    SenderInfo(options["senderDomain"] as String?, options["displayName"] as String?),
                )
                val expectedFindings = (case["matches"] as List<*>).map { m ->
                    m as Map<*, *>
                    if (m.containsKey("heuristic")) "heuristic ${m["heuristic"]} +${m["weight"]}"
                    else "${m["category"]} '${m["phrase"]}' +${m["weight"]}"
                }
                val actualFindings = result.findings.map {
                    when (it) {
                        is HeuristicMatch -> "heuristic ${it.id} +${it.weight}"
                        is KeywordMatch -> "${it.category} '${it.phrase}' +${it.weight}"
                    }
                }
                assertEquals(expectedFindings, actualFindings, "findings")
                assertEquals((case["score"] as Long).toInt(), result.score, "score")
                assertEquals((case["level"] as String).uppercase(), result.level.name, "level")
            }
        }
    }
}

internal fun resource(path: String): String =
    (ExtensionParityTest::class.java.getResourceAsStream(path) ?: error("missing test resource $path"))
        .use { it.readBytes().toString(Charsets.UTF_8) }
