package com.base

import android.content.Context
import android.content.res.Configuration
import com.base.feature.settings.AppLanguage
import java.util.Locale

/**
 * Returns a context whose resources resolve in [language] instead of the system locale. Used from
 * `attachBaseContext`, so the very first frame already renders in the app language on every Android
 * version.
 */
fun Context.withAppLanguage(language: AppLanguage): Context {
  val configuration =
      Configuration(resources.configuration).apply {
        setLocale(Locale.forLanguageTag(language.code))
      }
  return createConfigurationContext(configuration)
}
