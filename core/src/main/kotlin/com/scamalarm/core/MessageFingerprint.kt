package com.scamalarm.core

import java.security.MessageDigest

/**
 * SHA-256 of app, sender and normalised text (spec, Tech tab). The same message posted
 * again (chat apps repeat earlier messages in every update) gets the same fingerprint.
 */
object MessageFingerprint {
    fun of(packageName: String, sender: String, text: String): String {
        val input = packageName + "\u0000" + sender.trim().lowercase() + "\u0000" + TextNormaliser.mobile(text)
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
