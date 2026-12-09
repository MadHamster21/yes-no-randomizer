package com.sblashkov.yesnorandomizer

import android.app.LocaleManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.app.LocaleManagerCompat
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import java.util.Locale

internal const val APP_PREFS_NAME = "yesnorandomizer_prefs"
internal const val LANGUAGE_PREF_KEY = "language_code_pref"
private const val PLATFORM_LANGUAGE_MIGRATED = "platform_language_migrated"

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
  val prefs = getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
  val saved = prefs.getString(LANGUAGE_PREF_KEY, null)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    val manager = getSystemService(LocaleManager::class.java)
    if (!prefs.getBoolean(PLATFORM_LANGUAGE_MIGRATED, false)) {
      val configured = manager.applicationLocales
      if (configured.isEmpty && saved in SUPPORTED_LANGUAGES) {
        manager.applicationLocales = LocaleList.forLanguageTags(saved)
      } else if (saved == null && !configured.isEmpty) {
        // Older builds also wrote the automatic match to Android. Release that synthetic
        // override on upgrade so users who followed the device continue to do so.
        val automatic = resolveAppLanguage(
          null,
          LocaleListCompat.wrap(manager.systemLocales),
          SUPPORTED_LANGUAGES.keys
        )
        val info = packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        if (info.firstInstallTime < info.lastUpdateTime && configured == LocaleList.forLanguageTags(
            automatic
          )
        ) {
          manager.applicationLocales = LocaleList.getEmptyLocaleList()
        }
      }
      prefs.edit {
        remove(LANGUAGE_PREF_KEY)
        putBoolean(PLATFORM_LANGUAGE_MIGRATED, true)
      }
    }
    val preferred = manager.applicationLocales
    return resolveAppLanguage(
      null,
      LocaleListCompat.wrap(if (preferred.isEmpty) manager.systemLocales else preferred),
      SUPPORTED_LANGUAGES.keys
    )
  }
  return resolveAppLanguage(
    savedLanguage = saved,
    systemLocales = LocaleManagerCompat.getSystemLocales(this),
    supportedLanguages = SUPPORTED_LANGUAGES.keys
  )
}

internal fun Context.appLanguageOverride(): String? =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    getSystemService(LocaleManager::class.java).applicationLocales[0]?.toLanguageTag()
      ?.takeIf { it in SUPPORTED_LANGUAGES }
  } else {
    getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
      .getString(LANGUAGE_PREF_KEY, null)?.takeIf { it in SUPPORTED_LANGUAGES }
  }

internal fun Context.selectAppLanguage(language: String?) {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    getSystemService(LocaleManager::class.java).applicationLocales =
      LocaleList.forLanguageTags(language.orEmpty())
  } else {
    getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(
        LANGUAGE_PREF_KEY,
        language
      )
    }
  }
}

@Suppress("DEPRECATION")
internal fun Context.applySavedAppLanguage() {
  val language = resolveSavedAppLanguage()
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
    val locale = Locale.forLanguageTag(language)
    Locale.setDefault(locale)
    val config = Configuration(resources.configuration).apply { setLocale(locale) }
    resources.updateConfiguration(config, resources.displayMetrics)
  }
}

internal fun Context.localizedAppContext(): Context {
  val locale = Locale.forLanguageTag(resolveSavedAppLanguage())
  val config = Configuration(resources.configuration).apply {
    setLocale(locale)
    setLayoutDirection(locale)
  }
  return createConfigurationContext(config)
}
