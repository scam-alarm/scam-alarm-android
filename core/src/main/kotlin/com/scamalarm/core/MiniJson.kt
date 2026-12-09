package com.scamalarm.core

/**
 * A small, dependency-free JSON reader (RFC 8259) for the rules file.
 *
 * Objects become [LinkedHashMap] (key order is kept, which the scorer relies on),
 * arrays become [List], numbers become [Long] when integral and [Double] otherwise,
 * plus [String], [Boolean] and null.
 */
object MiniJson {

    class ParseException(message: String, val position: Int) :
        IllegalArgumentException("$message at position $position")

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWhitespace()
        val value = p.readValue()
        p.skipWhitespace()
        if (!p.atEnd()) throw ParseException("Unexpected trailing content", p.pos)
        return value
    }

    private class Parser(val s: String) {
        var pos = 0

        fun atEnd() = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\n' || s[pos] == '\r' || s[pos] == '\t')) pos++
        }

        fun readValue(): Any? {
            if (atEnd()) throw ParseException("Unexpected end of input", pos)
            return when (val c = s[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> if (c == '-' || c in '0'..'9') readNumber() else throw ParseException("Unexpected character '$c'", pos)
            }
        }

        fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWhitespace()
            if (peek() == '}') { pos++; return map }
            while (true) {
                skipWhitespace()
                if (peek() != '"') throw ParseException("Expected a string key", pos)
                val key = readString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                map[key] = readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw ParseException("Expected ',' or '}'", pos)
                }
            }
        }

        fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // [
            skipWhitespace()
            if (peek() == ']') { pos++; return list }
            while (true) {
                skipWhitespace()
                list.add(readValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw ParseException("Expected ',' or ']'", pos)
                }
            }
        }

        fun readString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw ParseException("Unterminated string", pos)
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (atEnd()) throw ParseException("Unterminated escape", pos)
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw ParseException("Bad \\u escape", pos)
                                val hex = s.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw ParseException("Bad \\u escape", pos)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw ParseException("Unknown escape '\\$e'", pos - 1)
                        }
                    }
                    c < ' ' -> throw ParseException("Control character in string", pos - 1)
                    else -> sb.append(c)
                }
            }
        }

        fun readNumber(): Any {
            val start = pos
            if (peek() == '-') pos++
            if (peek() == '0') pos++ else readDigits()
            var integral = true
            if (peek() == '.') { integral = false; pos++; readDigits() }
            if (peek() == 'e' || peek() == 'E') {
                integral = false
                pos++
                if (peek() == '+' || peek() == '-') pos++
                readDigits()
            }
            val text = s.substring(start, pos)
            if (integral) text.toLongOrNull()?.let { return it }
            return text.toDoubleOrNull() ?: throw ParseException("Bad number '$text'", start)
        }

        fun readDigits() {
            val start = pos
            while (pos < s.length && s[pos] in '0'..'9') pos++
            if (pos == start) throw ParseException("Expected a digit", pos)
        }

        fun readLiteral(word: String, value: Any?): Any? {
            if (!s.startsWith(word, pos)) throw ParseException("Expected '$word'", pos)
            pos += word.length
            return value
        }

        fun peek(): Char? = if (pos < s.length) s[pos] else null

        fun expect(c: Char) {
            if (peek() != c) throw ParseException("Expected '$c'", pos)
            pos++
        }
    }
}
