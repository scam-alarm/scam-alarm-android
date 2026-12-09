package com.scamalarm.core

/**
 * Looser keyword matching for the phone (Jon, 10 Dec 2026): scammers reword, so a
 * keyword also matches when its main words appear in any order, close together,
 * with simple word endings ignored.
 *
 * - Text and keywords are split into words; small words ([STOP_WORDS]) are skipped.
 * - Each word is reduced to a rough stem ([stem]): "codes", "coded" -> "cod"; "paid" -> "pay".
 * - A keyword with 2+ main words matches when all of them appear within
 *   (main words + [extraWindow]) words of each other, in any order.
 * - A one-word keyword matches when that word's stem appears ("codes" for "code").
 * - A phrase with only one main word ("help me with"), with fewer than two words besides
 *   me/my/you/your/us/our ("you will get"), or only small words never matches loosely.
 *
 * Exact matching (the extension's) is checked first; this is only for what it misses.
 */
class LooseMatcher(private val extraWindow: Int) {

    /** A keyword's stems, ready to look up. [signature] is the same for "gift card" and "gift cards". */
    class Pattern internal constructor(val stems: List<String>) {
        val signature: String = stems.sorted().joinToString(" ")
    }

    /** A message, split and stemmed once. */
    class Text internal constructor(
        val words: List<String>,
        val stems: List<String>,
        internal val sentence: IntArray,
    ) {
        internal val positions: Map<String, List<Int>> =
            stems.withIndex().filter { it.value.isNotEmpty() }.groupBy({ it.value }, { it.index })
    }

    /**
     * Null when the keyword can't match loosely: only small words, or a phrase that boils
     * down to one main word ("help me with" -> "help" would match far too much).
     */
    fun pattern(keyword: String): Pattern? {
        val all = words(keyword)
        val stems = all.filterNot { it in STOP_WORDS }.map(::stem)
        if (stems.isEmpty() || (stems.size == 1 && all.size > 1)) return null
        // A phrase needs 2+ words that aren't "me", "you" and the like: "you will get" is too weak.
        if (stems.size > 1 && stems.count { it !in PRONOUNS } < 2) return null
        return Pattern(stems)
    }

    /**
     * Splits normalised text. Small words keep their place (as "") so distances stay true.
     * A full stop followed by a space or the end starts a new sentence.
     */
    fun text(normalised: String): Text {
        val words = ArrayList<String>()
        val sentences = ArrayList<Int>()
        var sentence = 0
        for (part in SENTENCE_END.split(normalised)) {
            for (w in words(part)) { words += w; sentences += sentence }
            sentence++
        }
        return Text(words, words.map { if (it in STOP_WORDS) "" else stem(it) }, sentences.toIntArray())
    }

    fun matches(p: Pattern, t: Text): Boolean {
        // Cheap check first: every stem must be somewhere in the text.
        val lists = p.stems.map { t.positions[it] ?: return false }
        if (p.stems.size == 1) return lists[0].any { !negated(t, it) }
        val window = p.stems.size + extraWindow
        // Need counts per stem (a keyword can repeat a word).
        val need = p.stems.groupingBy { it }.eachCount()
        // Slide over the positions of the keyword's words, in text order.
        val hits = lists.flatten().distinct().sorted()
        val have = HashMap<String, Int>()
        var left = 0
        var satisfied = 0
        for (right in hits.indices) {
            val s = t.stems[hits[right]]
            have[s] = (have[s] ?: 0) + 1
            if (have[s] == need[s]) satisfied++
            while (hits[right] - hits[left] + 1 > window || t.sentence[hits[right]] != t.sentence[hits[left]]) {
                val ls = t.stems[hits[left]]
                if (have[ls] == need[ls]) satisfied--
                have[ls] = have[ls]!! - 1
                left++
            }
            if (satisfied == need.size && !negated(t, hits[left])) return true
        }
        return false
    }

    /** "don't share this code": a negation word in the 3 words before. */
    private fun negated(t: Text, start: Int): Boolean {
        for (i in maxOf(0, start - 3) until start) {
            if (t.sentence[i] == t.sentence[start] && t.words[i] in NEGATIONS) return true
        }
        return false
    }

    companion object {
        private val WORD = Regex("[a-z0-9]+(?:'[a-z]+)?")
        private val SENTENCE_END = Regex("\\.(?:\\s+|$)")
        private val PRONOUNS = setOf("me", "my", "you", "your", "us", "our")
        private val NEGATIONS = setOf("dont", "never", "not", "no", "nobody", "cant", "wont", "doesnt", "didnt")

        internal fun words(s: String): List<String> =
            WORD.findAll(s.lowercase()).map { it.value.replace("'", "") }.toList()

        /** Small words skipped when matching loosely. Kept short on purpose. */
        val STOP_WORDS: Set<String> = setOf(
            // "me", "my", "you", "your", "us", "our" are NOT here: "send it to me" vs "don't send it" matters.
            "a", "an", "the", "to", "of", "for", "and", "or", "is", "are", "be", "been", "was",
            "this", "that", "it", "its", "i", "im", "we",
            "on", "in", "at", "by", "with", "from", "them", "him", "her", "his", "they", "their",
            "please", "just", "so", "as", "do", "will", "can", "have", "has",
        )

        private val IRREGULAR = mapOf(
            "paid" to "pay", "sent" to "send", "bought" to "buy", "won" to "win", "gave" to "give",
            "given" to "give", "told" to "tell", "said" to "say", "lost" to "lose", "sold" to "sell",
        )

        private fun isVowel(c: Char) = c in "aeiou"

        /** A light stemmer: plurals, -ed, -ing, then a final -e. Both sides use it, so it only has to be consistent. */
        fun stem(word: String): String {
            IRREGULAR[word]?.let { return stem2(it) }
            return stem2(word)
        }

        private fun stem2(input: String): String {
            var w = input
            if (w.length <= 3 || w.any { it.isDigit() }) return w
            when {
                w.endsWith("ies") && w.length > 4 -> w = w.dropLast(3) + "y"
                w.endsWith("sses") -> w = w.dropLast(2)
                w.endsWith("es") && (w.dropLast(2).endsWith("s") || w.dropLast(2).endsWith("x") ||
                    w.dropLast(2).endsWith("z") || w.dropLast(2).endsWith("ch") || w.dropLast(2).endsWith("sh")) -> w = w.dropLast(2)
                w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is") -> w = w.dropLast(1)
            }
            if (w.endsWith("ing") && w.length > 5 && w.dropLast(3).any(::isVowel)) w = undouble(w.dropLast(3))
            else if (w.endsWith("ed") && w.length > 4 && w.dropLast(2).any(::isVowel)) w = undouble(w.dropLast(2))
            if (w.endsWith("e") && w.length > 3) w = w.dropLast(1)
            return w
        }

        private fun undouble(w: String): String =
            if (w.length > 2 && w.last() == w[w.length - 2] && w.last() !in "lsz" && !isVowel(w.last())) w.dropLast(1) else w
    }
}
