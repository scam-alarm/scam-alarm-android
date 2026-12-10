package com.scamalarm.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/** Who uses this phone (onboarding step 1). */
enum class PersonType { Me, Relative, Teen }

/** The app's settings, kept on the phone only (spec, Tech tab: DataStore). Never backed up (data_extraction_rules). */
data class Settings(
    val onboardingDone: Boolean = false,
    val personType: PersonType? = null,
    /** "Mum", "Grandad" or a typed name, for an older relative. */
    val protectedName: String? = null,
    /** When the teenager agreed (epoch ms). Protection on a teen's phone starts only after this. */
    val teenConsentAt: Long? = null,
    val guardianName: String? = null,
    val guardianEmail: String? = null,
    /** The browser safe web links open in, when Scam Alarm is the web link checker. */
    val safeLinkBrowser: String? = null,
) {
    /** A teen's phone is only checked once the teen has agreed (spec, Product tab). */
    val protectionAllowed: Boolean get() = personType != PersonType.Teen || teenConsentAt != null
}

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "settings")

class AppSettings(context: Context) {
    private val store = context.applicationContext.store

    val flow: Flow<Settings> = store.data.map { it.toSettings() }

    /** For background threads (the listener's worker): reads the current settings once. */
    fun now(): Settings = runBlocking { flow.first() }

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { prefs ->
            val next = change(prefs.toSettings())
            prefs[ONBOARDING_DONE] = next.onboardingDone
            prefs.put(PERSON_TYPE, next.personType?.name)
            prefs.put(PROTECTED_NAME, next.protectedName)
            prefs.put(TEEN_CONSENT_AT, next.teenConsentAt)
            prefs.put(GUARDIAN_NAME, next.guardianName)
            prefs.put(GUARDIAN_EMAIL, next.guardianEmail)
            prefs.put(SAFE_LINK_BROWSER, next.safeLinkBrowser)
        }
    }

    private companion object {
        val ONBOARDING_DONE = booleanPreferencesKey("onboardingDone")
        val PERSON_TYPE = stringPreferencesKey("personType")
        val PROTECTED_NAME = stringPreferencesKey("protectedName")
        val TEEN_CONSENT_AT = longPreferencesKey("teenConsentAt")
        val GUARDIAN_NAME = stringPreferencesKey("guardianName")
        val GUARDIAN_EMAIL = stringPreferencesKey("guardianEmail")
        val SAFE_LINK_BROWSER = stringPreferencesKey("safeLinkBrowser")

        fun Preferences.toSettings() = Settings(
            onboardingDone = this[ONBOARDING_DONE] ?: false,
            personType = this[PERSON_TYPE]?.let { name -> PersonType.entries.firstOrNull { it.name == name } },
            protectedName = this[PROTECTED_NAME],
            teenConsentAt = this[TEEN_CONSENT_AT],
            guardianName = this[GUARDIAN_NAME],
            guardianEmail = this[GUARDIAN_EMAIL],
            safeLinkBrowser = this[SAFE_LINK_BROWSER],
        )

        fun <T> androidx.datastore.preferences.core.MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
            if (value == null) remove(key) else set(key, value)
        }
    }
}
