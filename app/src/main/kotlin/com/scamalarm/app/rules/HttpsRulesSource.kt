package com.scamalarm.app.rules

import com.scamalarm.core.RulesSource
import java.io.IOException
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Reads rule files from the public Supabase bucket over HTTPS only. Sends nothing about the
 * phone or its messages: a plain GET of a public file.
 */
class HttpsRulesSource(baseUrl: String) : RulesSource {
    private val base = baseUrl.trimEnd('/') + "/"

    init {
        require(base.startsWith("https://")) { "Rules must come over HTTPS" }
    }

    override fun fetch(path: String, maxBytes: Int): ByteArray {
        val conn = URL(base + path).openConnection() as? HttpsURLConnection
            ?: throw IOException("Not an HTTPS connection")
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            val code = conn.responseCode
            if (code != 200) throw IOException("HTTP $code for $path")
            if (conn.contentLengthLong > maxBytes) throw IOException("$path is larger than $maxBytes bytes")
            return conn.inputStream.use { readLimited(it, maxBytes) }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Reads the whole stream, but fails once it passes [maxBytes]. */
        fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) return out.toByteArray()
                if (out.size() + n > maxBytes) throw IOException("File is larger than $maxBytes bytes")
                out.write(buf, 0, n)
            }
        }
    }
}
