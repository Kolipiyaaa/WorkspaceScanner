package com.workspace.scanner.data

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * In-app language switching (English / Indonesian).
 *
 * [AppCompatDelegate.setApplicationLocales] recreates the running activities, so every Compose
 * `stringResource` re-resolves immediately; no restart or reinstall. AppCompat persists the choice
 * (OS storage on Android 13+, AppLocalesMetadataHolderService below that) and we mirror it in [Prefs].
 */
object LocaleManager {
    const val EN = "en"
    const val ID = "id"

    fun apply(prefs: Prefs, lang: String) {
        prefs.language = lang
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
    }

    /** Re-applies the saved language if the platform lost it (e.g. after clearing AppCompat's store). */
    fun restore(prefs: Prefs) {
        val saved = prefs.language ?: return
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(saved))
        }
    }

    fun current(prefs: Prefs): String = normalize(prefs.language ?: Locale.getDefault().language)

    /** Language to pre-select on the onboarding screen: the device language if we support it. */
    fun suggested(): String = normalize(Locale.getDefault().language)

    private fun normalize(code: String): String = if (code == "in" || code == "id") ID else EN

    /**
     * The application context's resources do not follow per-app locales before Android 13, so code that
     * builds user-visible default names outside an Activity (file prefixes) uses this context instead.
     */
    fun localizedContext(base: Context, prefs: Prefs): Context {
        val lang = prefs.language ?: return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang))
        return base.createConfigurationContext(config)
    }
}
