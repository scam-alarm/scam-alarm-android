package com.scamalarm.core

enum class ScoringMode {
    /**
     * Gives the same score as the Chrome extension's content.js (v22 rules).
     * Keeps its quirks on purpose: apostrophes, % and accented letters become spaces,
     * and a keyword listed twice in one category counts twice.
     */
    EXTENSION_COMPATIBLE,

    /**
     * For phone messages. Keeps apostrophes and %, folds accents (é to e), treats
     * curly apostrophes as straight ones, and counts each keyword once per category.
     * The mobile weighting rules from the spec are not here yet (step 2).
     */
    MOBILE,
}
