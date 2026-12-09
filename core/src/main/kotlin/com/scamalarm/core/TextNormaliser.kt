package com.scamalarm.core

import java.text.Normalizer
import java.util.Locale

/** Turns raw message text into the form the keyword patterns are matched against. */
object TextNormaliser {

    private val TAG = Regex("<[^>]*>")

    // content.js: /[^\w@.\-\s:/]/g with JavaScript's ASCII \w. Every other character,
    // apostrophes, %, £, $ and accented letters included, becomes a space.
    private val EXTENSION_DISALLOWED = Regex("[^A-Za-z0-9_@.\\-\\s:/]")

    // Mobile also keeps ' and %, so keywords like "don't tell anyone" and "300% match" can match.
    private val MOBILE_DISALLOWED = Regex("[^a-z0-9_@.\\-\\s:/'%]")

    // JavaScript's \s covers Unicode spaces (no-break space and so on); Java's \s is ASCII only.
    private val UNICODE_SPACE = Regex("[\\s\\p{Z}\\u0085\\uFEFF]+")
    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val CURLY_APOSTROPHES = Regex("[\\u2018\\u2019\\u02BC\\u0060\\u00B4]")

    fun normalise(text: String?, mode: ScoringMode): String = when (mode) {
        ScoringMode.EXTENSION_COMPATIBLE -> extension(text)
        ScoringMode.MOBILE -> mobile(text)
    }

    /** Same steps as content.js: lowercase, tags to spaces, other characters to spaces, collapse, trim. */
    fun extension(text: String?): String {
        var s = (text ?: "").lowercase(Locale.ROOT)
        s = TAG.replace(s, " ")
        s = EXTENSION_DISALLOWED.replace(s, " ")
        s = UNICODE_SPACE.replace(s, " ")
        return s.trim()
    }

    fun mobile(text: String?): String {
        var s = (text ?: "").lowercase(Locale.ROOT)
        s = TAG.replace(s, " ")
        s = CURLY_APOSTROPHES.replace(s, "'")
        s = COMBINING_MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "")
        s = UNICODE_SPACE.replace(s, " ")
        s = MOBILE_DISALLOWED.replace(s, " ")
        s = UNICODE_SPACE.replace(s, " ")
        return s.trim()
    }
}
