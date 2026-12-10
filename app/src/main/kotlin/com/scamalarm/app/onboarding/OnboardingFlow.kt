package com.scamalarm.app.onboarding

import com.scamalarm.app.settings.PersonType

/** The onboarding screens, in order (handoff: screens list; canvas: Onboard*). */
enum class Page { Who, Teen, Privacy, Access, Links, Guardian, Premium, Done }

/** Which screen comes next or before, and the "STEP x OF 5" numbers. No Android here, so it is easy to test. */
object OnboardingFlow {
    const val STEPS = 5

    fun next(page: Page, person: PersonType?): Page = when (page) {
        Page.Who -> if (person == PersonType.Teen) Page.Teen else Page.Privacy
        Page.Teen -> Page.Privacy
        Page.Privacy -> Page.Access
        Page.Access -> Page.Links
        Page.Links -> Page.Guardian
        Page.Guardian -> Page.Premium
        Page.Premium -> Page.Done
        Page.Done -> Page.Done
    }

    /** Null where the canvas has no Back button (the first screen and All set). */
    fun back(page: Page, person: PersonType?): Page? = when (page) {
        Page.Who, Page.Done -> null
        Page.Teen -> Page.Who
        Page.Privacy -> if (person == PersonType.Teen) Page.Teen else Page.Who
        Page.Access -> Page.Privacy
        Page.Links -> Page.Access
        Page.Guardian -> Page.Links
        Page.Premium -> Page.Guardian
    }

    /** The teen screen, Premium and All set are not numbered steps. */
    fun step(page: Page): Int? = when (page) {
        Page.Who -> 1
        Page.Privacy -> 2
        Page.Access -> 3
        Page.Links -> 4
        Page.Guardian -> 5
        Page.Teen, Page.Premium, Page.Done -> null
    }

    /** The chips under "An older relative". "Type a name" opens a text box. */
    val RELATIVES = listOf("Mum", "Dad", "Gran", "Grandad")

    fun whoComplete(person: PersonType?, relative: String?): Boolean = when (person) {
        null -> false
        PersonType.Relative -> !relative.isNullOrBlank()
        else -> true
    }

    private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

    fun validEmail(email: String): Boolean = EMAIL.matches(email.trim())

    fun guardianComplete(name: String, email: String): Boolean = name.isNotBlank() && validEmail(email)
}
