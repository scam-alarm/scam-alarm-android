package com.scamalarm.core

/**
 * Link checks from content.js: the IP-address check and the host names found in
 * text, used for the link-domain mismatch check. The spec's mobile link checks
 * (lookalike brands, punycode, shorteners and so on) are added in a later step.
 */
object LinkAnalyser {

    // content.js: /\b\d{1,3}(?:\.\d{1,3}){3}\b/ with ASCII word boundaries written out,
    // so it behaves the same on the JVM and on Android's regex engine.
    private val IP_ADDRESS = Regex("(?<![A-Za-z0-9_])[0-9]{1,3}(?:\\.[0-9]{1,3}){3}(?![A-Za-z0-9_])")

    // content.js: /(?:https?:\/\/|www\.)[\w\-@:%._\+~#=]{2,256}\/[^\s"']*|(?:https?:\/\/)?([a-z0-9\-]+\.)+[a-z]{2,6}(?:\/[^\s"']*)?/gi
    private val LINK = Regex(
        "(?:https?://|www\\.)[A-Za-z0-9_\\-@:%._+~#=]{2,256}/[^\\s\"']*|(?:https?://)?([a-z0-9\\-]+\\.)+[a-z]{2,6}(?:/[^\\s\"']*)?",
        RegexOption.IGNORE_CASE,
    )

    fun containsIpAddress(normalisedText: String): Boolean = IP_ADDRESS.containsMatchIn(normalisedText)

    /** Unique host names of links in the text, in the order found (content.js's domain extractor). */
    fun hostNames(normalisedText: String): List<String> {
        val hosts = LinkedHashSet<String>()
        for (m in LINK.findAll(normalisedText)) {
            var candidate = m.value
            if (!candidate.startsWith("http")) candidate = "http://$candidate"
            hostOf(candidate)?.let { hosts.add(it) }
        }
        return hosts.toList()
    }

    /**
     * The host name the WHATWG URL parser (JavaScript's `new URL(u).hostname`) gives
     * for an http(s) link, or null where it would throw. Covers the characters that
     * can reach it from normalised text.
     */
    internal fun hostOf(url: String): String? {
        val lower = url.lowercase()
        // http and https are "special" schemes: any run of / or \ after "scheme:" is skipped.
        val afterScheme = when {
            lower.startsWith("http:") -> url.substring(5)
            lower.startsWith("https:") -> url.substring(6)
            else -> return null
        }
        if (!afterScheme.startsWith("//")) return null
        val rest = afterScheme.trimStart('/', '\\')
        val authority = rest.substring(0, rest.indexOfAny(charArrayOf('/', '?', '#', '\\')).let { if (it < 0) rest.length else it })
        var host = authority.substringAfterLast('@')
        val colon = host.lastIndexOf(':')
        if (colon >= 0) {
            val port = host.substring(colon + 1)
            if (port.any { it !in '0'..'9' }) return null
            if (port.isNotEmpty() && port.trimStart('0').length > 5) return null
            if (port.isNotEmpty() && port.toInt() > 65535) return null
            host = host.substring(0, colon)
        }
        host = percentDecode(host)?.lowercase() ?: return null
        if (host.isEmpty() || host.any { it in FORBIDDEN_DOMAIN_CHARS || it < ' ' || it == '\u007F' }) return null
        return ipv4OrNull(host) ?: if (endsInNumber(host)) null else host
    }

    private const val FORBIDDEN_DOMAIN_CHARS = " #%/:<>?@[\\]^|"

    /** %XX sequences decoded as UTF-8; null if the result is not valid UTF-8. */
    private fun percentDecode(s: String): String? {
        if (!s.contains('%')) return s
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val hex = if (c == '%' && i + 2 < s.length && isHex(s[i + 1]) && isHex(s[i + 2])) s.substring(i + 1, i + 3).toInt(16) else null
            if (hex != null) {
                bytes.write(hex); i += 3
            } else {
                bytes.write(c.toString().toByteArray(Charsets.UTF_8)); i++
            }
        }
        val decoder = Charsets.UTF_8.newDecoder()
        return try { decoder.decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString() } catch (e: java.nio.charset.CharacterCodingException) { null }
    }

    private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    private fun endsInNumber(host: String): Boolean {
        val labels = host.split('.').let { if (it.size > 1 && it.last().isEmpty()) it.dropLast(1) else it }
        val last = labels.last()
        if (last.isNotEmpty() && last.all { it in '0'..'9' }) return true
        return parseIpv4Part(last) != null
    }

    /** WHATWG IPv4 parsing ("http://1.2.3/" becomes "1.2.0.3"); null when the host is not an IPv4 address. */
    private fun ipv4OrNull(host: String): String? {
        if (!endsInNumber(host)) return null
        var parts = host.split('.')
        if (parts.size > 1 && parts.last().isEmpty()) parts = parts.dropLast(1)
        if (parts.size > 4) return null
        val numbers = parts.map { parseIpv4Part(it) ?: return null }
        if (numbers.dropLast(1).any { it > 255 }) return null
        val limit = 1L shl (8 * (5 - numbers.size))
        if (numbers.last() >= limit) return null
        var ipv4 = numbers.last()
        numbers.dropLast(1).forEachIndexed { i, n -> ipv4 += n shl (8 * (3 - i)) }
        return (3 downTo 0).joinToString(".") { ((ipv4 shr (8 * it)) and 0xFF).toString() }
    }

    private fun parseIpv4Part(part: String): Long? {
        if (part.isEmpty()) return null
        var s = part
        var radix = 10
        if (s.length >= 2 && (s.startsWith("0x") || s.startsWith("0X"))) { s = s.substring(2); radix = 16 }
        else if (s.length >= 2 && s.startsWith("0")) { s = s.substring(1); radix = 8 }
        if (s.isEmpty()) return 0
        return s.toBigIntegerOrNull(radix)?.let { if (it.bitLength() > 40) Long.MAX_VALUE else it.toLong() }
    }
}
