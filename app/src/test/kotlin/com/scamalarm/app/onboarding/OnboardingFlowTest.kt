package com.scamalarm.app.onboarding

import com.scamalarm.app.links.Browser
import com.scamalarm.app.links.Browsers
import com.scamalarm.app.settings.PersonType
import com.scamalarm.app.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingFlowTest {
    private fun walk(person: PersonType): List<Page> {
        val pages = mutableListOf(Page.Who)
        while (pages.last() != Page.Done) pages += OnboardingFlow.next(pages.last(), person)
        return pages
    }

    @Test fun teen_sees_the_consent_screen_others_do_not() {
        val all = listOf(Page.Who, Page.Privacy, Page.Access, Page.Links, Page.Guardian, Page.Premium, Page.Done)
        assertEquals(all, walk(PersonType.Me))
        assertEquals(all, walk(PersonType.Relative))
        assertEquals(listOf(Page.Who, Page.Teen) + all.drop(1), walk(PersonType.Teen))
    }

    @Test fun back_retraces_the_way_forward() {
        for (person in PersonType.entries) {
            val pages = walk(person)
            for (i in 1 until pages.lastIndex) assertEquals("$person ${pages[i]}", pages[i - 1], OnboardingFlow.back(pages[i], person))
        }
    }

    @Test fun no_back_on_the_first_screen_or_all_set() {
        assertNull(OnboardingFlow.back(Page.Who, null))
        assertNull(OnboardingFlow.back(Page.Done, PersonType.Me))
    }

    @Test fun steps_are_numbered_1_to_5_and_the_extra_screens_are_not() {
        assertEquals((1..OnboardingFlow.STEPS).toList(), walk(PersonType.Teen).mapNotNull(OnboardingFlow::step))
        assertNull(OnboardingFlow.step(Page.Teen))
        assertNull(OnboardingFlow.step(Page.Premium))
        assertNull(OnboardingFlow.step(Page.Done))
    }

    @Test fun step_1_needs_a_choice_and_a_name_for_a_relative() {
        assertFalse(WhoState().complete)
        assertTrue(WhoState(PersonType.Me).complete)
        assertTrue(WhoState(PersonType.Teen).complete)
        assertFalse(WhoState(PersonType.Relative).complete)
        assertTrue(WhoState(PersonType.Relative, relative = "Gran").complete)
        assertFalse(WhoState(PersonType.Relative, relative = "Gran", typing = true, typedName = "  ").complete)
        assertEquals("Auntie Jo", WhoState(PersonType.Relative, typing = true, typedName = " Auntie Jo ").relativeName)
    }

    @Test fun guardian_needs_a_name_and_a_real_looking_email() {
        assertTrue(OnboardingFlow.guardianComplete("Sarah", "sarah@email.com"))
        assertTrue(OnboardingFlow.guardianComplete("Sarah", " sarah.jones@mail.co.uk "))
        assertFalse(OnboardingFlow.guardianComplete(" ", "sarah@email.com"))
        for (bad in listOf("", "sarah", "sarah@", "sarah@email", "sarah @email.com", "@email.com", "sarah@email.c")) {
            assertFalse(bad, OnboardingFlow.validEmail(bad))
        }
    }

    @Test fun a_teens_phone_is_checked_only_after_the_teen_agrees() {
        assertTrue(Settings().protectionAllowed)
        assertTrue(Settings(personType = PersonType.Relative).protectionAllowed)
        assertFalse(Settings(personType = PersonType.Teen).protectionAllowed)
        assertTrue(Settings(personType = PersonType.Teen, teenConsentAt = 1L).protectionAllowed)
    }

    @Test fun safe_web_links_open_in_the_saved_browser_then_chrome_then_any() {
        val firefox = Browser("org.mozilla.firefox", "Firefox")
        val chrome = Browser(Browsers.CHROME, "Chrome")
        val list = listOf(firefox, chrome)
        assertEquals(firefox, Browsers.choose("org.mozilla.firefox", list))
        assertEquals(chrome, Browsers.choose(null, list))
        assertEquals(chrome, Browsers.choose("uninstalled.browser", list))
        assertEquals(firefox, Browsers.choose(null, listOf(firefox)))
        assertNull(Browsers.choose(null, emptyList()))
    }
}
