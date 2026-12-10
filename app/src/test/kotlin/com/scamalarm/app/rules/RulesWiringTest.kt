package com.scamalarm.app.rules

import com.scamalarm.core.RuleSet
import com.scamalarm.core.RuleUpdater
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException

/** Plain JVM tests (no Robolectric) for the Android side of the rules download. */
class RulesWiringTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun readLimited_reads_up_to_the_limit() {
        val bytes = ByteArray(20_000) { it.toByte() }
        assertArrayEquals(bytes, HttpsRulesSource.readLimited(ByteArrayInputStream(bytes), 20_000))
    }

    @Test fun readLimited_refuses_one_byte_over() {
        assertThrows(IOException::class.java) { HttpsRulesSource.readLimited(ByteArrayInputStream(ByteArray(20_001)), 20_000) }
    }

    @Test fun plain_http_is_refused() {
        assertThrows(IllegalArgumentException::class.java) { HttpsRulesSource("http://example.com/rules/") }
    }

    @Test fun no_address_means_updates_off_and_built_in_rules() {
        val u = Rules.buildUpdater(tmp.newFolder(), baseUrl = null)
        val bundled = RuleSet.loadBundledV2()
        assertEquals(bundled.version, u.loadCurrent().version)
        assertEquals(RuleUpdater.Outcome.UpdatesOff, u.checkNow(bundled))
    }

    @Test fun no_public_key_yet_means_updates_off_even_with_an_address() {
        // RulesPublicKey.BASE64 is null until Jon sends his key.
        val u = Rules.buildUpdater(tmp.newFolder(), "https://example.supabase.co/storage/v1/object/public/rules/")
        assertEquals(RuleUpdater.Outcome.UpdatesOff, u.checkNow(RuleSet.loadBundledV2()))
    }
}
