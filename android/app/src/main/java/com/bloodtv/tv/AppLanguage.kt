package com.bloodtv.tv

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** The languages BloodTV is translated into, each named in itself so its speakers can always find it. */
enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    ARABIC("ar", "العربية"),
    POLISH("pl", "Polski"),
    TURKISH("tr", "Türkçe");

    companion object {
        private const val KEY = "language"

        private fun prefs(context: Context) = context.getSharedPreferences("bloodtv_prefs", Context.MODE_PRIVATE)

        private fun of(code: String?) = entries.firstOrNull { it.code == code }

        /** The language picked in BloodTV on this device, or null to follow the system. */
        fun chosen(context: Context): AppLanguage? = of(prefs(context).getString(KEY, null))

        fun choose(context: Context, language: AppLanguage?) {
            prefs(context).edit().putString(KEY, language?.code).apply()
        }

        /** The first language we have in the system's ordered list, or English. */
        fun system(): AppLanguage {
            val locales = Resources.getSystem().configuration.locales
            for (i in 0 until locales.size()) of(locales[i].language)?.let { return it }
            return ENGLISH
        }

        fun current(context: Context): AppLanguage = chosen(context) ?: system()

        /** `base` with the current language's words and layout direction. */
        fun wrap(base: Context): Context {
            val config = Configuration(base.resources.configuration)
            config.setLocale(Locale.forLanguageTag(current(base).code))
            return base.createConfigurationContext(config)
        }
    }
}
