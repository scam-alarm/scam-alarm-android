package com.scamalarm.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class TextNormaliserTest {

    @Test fun `extension - lowercases, removes tags, turns other characters into spaces`() {
        assertEquals("final notice : pay 1.45 now", TextNormaliser.extension("<b>FINAL notice</b>: pay £1.45 now!"))
    }

    @Test fun `extension - apostrophes and percent become spaces`() {
        assertEquals("don t tell 300 match", TextNormaliser.extension("Don't tell 300% match"))
    }

    @Test fun `extension - accented letters become spaces`() {
        assertEquals("informaci n", TextNormaliser.extension("información"))
    }

    @Test fun `extension - keeps the characters links need`() {
        assertEquals("http://a-b.com/x_y user@mail.com", TextNormaliser.extension("http://a-b.com/x_y user@mail.com"))
    }

    @Test fun `extension - collapses no-break and other Unicode spaces`() {
        assertEquals("a b c d", TextNormaliser.extension(" a\u00a0b\u2003c\n\td "))
    }

    @Test fun `mobile - keeps apostrophes and percent, folds accents and curly apostrophes`() {
        assertEquals("don't tell 300% match informacion", TextNormaliser.mobile("Don\u2019t tell 300% match información"))
    }

    @Test fun `mobile - still removes tags and other punctuation`() {
        assertEquals("final notice : pay 1.45 now", TextNormaliser.mobile("<b>FINAL notice</b>: pay £1.45 now!"))
    }

    @Test fun `null becomes empty`() {
        assertEquals("", TextNormaliser.extension(null))
        assertEquals("", TextNormaliser.mobile(null))
    }
}
