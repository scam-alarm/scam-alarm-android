package com.scamalarm.app.settings

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSettingsTest {
    @Test fun choices_are_saved_and_cleared() = runBlocking {
        val settings = AppSettings(RuntimeEnvironment.getApplication())
        assertEquals(Settings(), settings.now())

        val saved = Settings(
            onboardingDone = true, personType = PersonType.Relative, protectedName = "Gran", teenConsentAt = null,
            guardianName = "Sarah", guardianEmail = "sarah@email.com", safeLinkBrowser = "com.android.chrome",
        )
        settings.update { saved }
        assertEquals(saved, settings.now())

        settings.update { it.copy(personType = PersonType.Teen, protectedName = null, teenConsentAt = 42L) }
        assertEquals(saved.copy(personType = PersonType.Teen, protectedName = null, teenConsentAt = 42L), settings.now())
    }
}
