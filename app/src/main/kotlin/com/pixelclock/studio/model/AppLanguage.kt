package com.pixelclock.studio.model

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
enum class AppLanguage(
  val tag: String,
  val nativeLabel: String,
) {
  SYSTEM("", "Système"),
  FRENCH("fr", "Français"),
  ENGLISH("en", "English"),
  SPANISH("es", "Español"),
  GERMAN("de", "Deutsch");

  fun displayLabel(uiLocale: Locale): String = when (this) {
    SYSTEM -> when (uiLocale.language.lowercase()) {
      "en" -> "System"
      "es" -> "Sistema"
      "de" -> "System"
      else -> "Système"
    }
    else -> nativeLabel
  }

  companion object {
    fun fromTag(tag: String?): AppLanguage {
      val clean = tag?.trim()?.lowercase()?.substringBefore('-').orEmpty()
      return entries.firstOrNull { it.tag == clean } ?: SYSTEM
    }
  }
}

object AppLocaleHelper {

  private const val PREFS_NAME = "pixel_clock_locale_prefs"
  private const val KEY_LANG_TAG = "app_language_tag"

  fun getSavedLanguage(context: Context): AppLanguage {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val sysLocales = runCatching {
        context.getSystemService(LocaleManager::class.java)?.applicationLocales
      }.getOrNull()
      if (sysLocales != null && !sysLocales.isEmpty) {
        return AppLanguage.fromTag(sysLocales[0]?.language)
      }
    }
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_LANG_TAG, "")
    return AppLanguage.fromTag(saved)
  }

  fun setAppLanguage(context: Context, language: AppLanguage) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_LANG_TAG, language.tag)
      .apply()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      runCatching {
        val lm = context.getSystemService(LocaleManager::class.java)
        lm?.applicationLocales = if (language.tag.isEmpty()) {
          LocaleList.getEmptyLocaleList()
        } else {
          LocaleList.forLanguageTags(language.tag)
        }
      }
    }
  }

  fun resolveLocale(context: Context): Locale {
    val saved = getSavedLanguage(context)
    return if (saved.tag.isNotEmpty()) {
      Locale.forLanguageTag(saved.tag)
    } else {
      context.resources.configuration.locales[0] ?: Locale.getDefault()
    }
  }

  fun wrapContext(base: Context): Context {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
    val saved = getSavedLanguage(base)
    if (saved.tag.isEmpty()) return base
    val locale = Locale.forLanguageTag(saved.tag)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLocales(LocaleList(locale))
    return base.createConfigurationContext(config)
  }
}
