package com.scamalarm.core

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinkAnalyserTest {

    /** Expected hosts come from JavaScript's own URL parser (see tools/node-parity). */
    @TestFactory
    fun `host names match JavaScript's URL parser`(): List<DynamicTest> {
        val fixture = MiniJson.parse(resource("/expected_hosts.json")) as Map<*, *>
        return (fixture["cases"] as List<*>).map { raw ->
            val case = raw as Map<*, *>
            DynamicTest.dynamicTest(case["url"] as String) {
                assertEquals(case["host"] as String?, LinkAnalyser.hostOf(case["url"] as String))
            }
        }
    }

    @Test fun `finds unique hosts in order`() {
        assertEquals(
            listOf("evil.com", "www.monzo.com", "secure-paypa1.com"),
            LinkAnalyser.hostNames("go to evil.com/a then www.monzo.com/b and evil.com again or https://secure-paypa1.com/login"),
        )
    }

    @Test fun `finds no hosts in plain text`() {
        assertEquals(emptyList(), LinkAnalyser.hostNames("see you at lunch on sunday"))
    }

    @Test fun `detects IP addresses`() {
        assertTrue(LinkAnalyser.containsIpAddress("http://185.23.44.10/upgrade"))
        assertFalse(LinkAnalyser.containsIpAddress("call 0203 555 0199"))
        assertFalse(LinkAnalyser.containsIpAddress("v1.2.3"))
    }
}
