package com.scamalarm.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals

class MiniJsonTest {

    @Test fun `parses all value types`() {
        assertEquals(
            mapOf("s" to "x", "i" to 42L, "neg" to -3L, "d" to 1.5, "e" to 2e3, "t" to true, "f" to false, "n" to null, "a" to listOf(1L, "b")),
            MiniJson.parse("""{"s":"x","i":42,"neg":-3,"d":1.5,"e":2e3,"t":true,"f":false,"n":null,"a":[1,"b"]}"""),
        )
    }

    @Test fun `keeps object key order`() {
        val m = MiniJson.parse("""{"z":1,"a":2,"m":3}""") as Map<*, *>
        assertEquals(listOf("z", "a", "m"), m.keys.toList())
    }

    @Test fun `decodes escapes, unicode and surrogate pairs`() {
        assertEquals("a\"b\\c/d\n\t\u00e9\uD83D\uDE00", MiniJson.parse("\"a\\\"b\\\\c\\/d\\n\\t\\u00e9\\ud83d\\ude00\""))
        assertEquals("— dash", MiniJson.parse("\"— dash\""))
    }

    @Test fun `handles whitespace and empty containers`() {
        assertEquals(mapOf("a" to emptyList<Any>(), "b" to emptyMap<String, Any>()), MiniJson.parse(" {\n \"a\" : [ ] ,\r\n\t\"b\":{} } "))
    }

    @Test fun `rejects malformed JSON`() {
        for (bad in listOf("", "{", "[1,]", "{\"a\" 1}", "\"open", "tru", "01", "1.", "{\"a\":1} x", "\"\\x\"", "\"a\nb\"", "{a:1}")) {
            assertThrows<MiniJson.ParseException>(bad) { MiniJson.parse(bad) }
        }
    }
}

class MiniJsonStringifyTest {
    @Test fun `writes and reads back nested values`() {
        val value = linkedMapOf<String, Any?>("a" to 1L, "b" to listOf("x", true, null, 2.5), "c" to emptyMap<String, Any>(), "d" to emptyList<Any>())
        val compact = MiniJson.stringify(value)
        assertEquals("""{"a":1,"b":["x",true,null,2.5],"c":{},"d":[]}""", compact)
        assertEquals(value, MiniJson.parse(compact))
        assertEquals(value, MiniJson.parse(MiniJson.stringify(value, indent = 2)))
    }

    @Test fun `escapes quotes, backslashes and control characters`() {
        val s = "say \"hi\"\\ \n\t\u0001 £ é"
        val json = MiniJson.stringify(s)
        assertEquals("\"say \\\"hi\\\"\\\\ \\n\\t\\u0001 £ é\"", json)
        assertEquals(s, MiniJson.parse(json))
    }

    @Test fun `whole doubles are written without a decimal point`() {
        assertEquals("2", MiniJson.stringify(2.0))
    }
}
