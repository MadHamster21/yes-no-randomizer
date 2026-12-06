package com.sblashkov.yesnorandomizer

import android.content.Context
import android.content.res.Configuration
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import java.util.Locale

internal const val APP_PREFS_NAME = "yesnorandomizer_prefs"
internal const val LANGUAGE_PREF_KEY = "language_code_pref"

internal val SUPPORTED_LANGUAGES = mapOf(
  "en" to "🇺🇸 English (US)",
  "es" to "🇪🇸 Español",
  "fr" to "🇫🇷 Français",
  "ar" to "🇸🇦العربية ",
  "es-419" to "🇲🇽 Español (Latinoamérica)",
  "de" to "🇩🇪 Deutsch",
  "hi" to "🇮🇳 हिन्दी",
  "id" to "🇮🇩 Indonesia",
  "it" to "🇮🇹 Italiano",
  "ja" to "🇯🇵 日本語",
  "ko" to "🇰🇷 한국어",
  "pl" to "🇵🇱 Polski",
  "pt" to "🇵🇹 Português",
  "ru" to "🇷🇺 Русский",
  "th" to "🇹🇭 ไทย",
  "tr" to "🇹🇷 Türkçe",
  "vi" to "🇻🇳 Tiếng Việt",
  "zh-CN" to "🇨🇳 简体中文"
)

internal fun resolveAppLanguage(
  savedLanguage: String?,
  systemLocales: LocaleListCompat,
  supportedLanguages: Set<String>
): String {
  if (savedLanguage in supportedLanguages) return checkNotNull(savedLanguage)

  val supportedLocales = supportedLanguages.associateWith(Locale::forLanguageTag)
  for (index in 0 until systemLocales.size()) {
    val preferred = systemLocales[index] ?: continue
    // Preserve an exact variant, such as es-419, before trying its language.
    val exact = preferred.toLanguageTag()
    if (exact in supportedLanguages) return exact
    supportedLocales.entries.firstOrNull { [_, supported] ->
      LocaleListCompat.matchesLanguageAndScript(supported, preferred)
    }?.let { return it.key }
  }
  return "en"
}

internal fun Context.resolveSavedAppLanguage(): String {
  val saved = getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
    .getString(LANGUAGE_PREF_KEY, null)
  return resolveAppLanguage(
    savedLanguage = saved,
    systemLocales = LocaleManagerCompat.getSystemLocales(this),
    supportedLanguages = SUPPORTED_LANGUAGES.keys
  )
}

internal fun Context.localizedAppContext(): Context {
  val locale = Locale.forLanguageTag(resolveSavedAppLanguage())
  val config = Configuration(resources.configuration).apply {
    setLocale(locale)
    setLayoutDirection(locale)
  }
  return createConfigurationContext(config)
}
