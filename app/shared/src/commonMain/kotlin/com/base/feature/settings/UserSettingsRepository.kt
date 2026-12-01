package com.base.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.base.calendar.CalendarType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

enum class CurrencyType {
  TOMANS,
  KILO_TOMANS,
  RIALS,
}

/**
 * The time window the analytics page aggregates over. LAST_DAYS is a rolling window of the most
 * recent days.
 */
enum class AnalyticsPeriodMode {
  MONTHLY,
  WEEKLY,
  YEARLY,
  LAST_DAYS,
}

interface UserSettingsRepository {
  val calendarType: Flow<CalendarType>
  val currencyType: Flow<CurrencyType>
  val endOfDayReminderEnabled: Flow<Boolean>
  val appLanguage: Flow<AppLanguage>
  val defaultCategoriesSeeded: Flow<Boolean>
  val analyticsPeriodMode: Flow<AnalyticsPeriodMode>

  suspend fun setCalendarType(type: CalendarType)

  suspend fun setCurrencyType(type: CurrencyType)

  suspend fun setEndOfDayReminderEnabled(enabled: Boolean)

  suspend fun setAppLanguage(language: AppLanguage)

  suspend fun setDefaultCategoriesSeeded()

  suspend fun setAnalyticsPeriodMode(mode: AnalyticsPeriodMode)
}

class DataStoreUserSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : UserSettingsRepository {
  private val calendarTypeKey = stringPreferencesKey("calendar_system")
  private val currencyTypeKey = stringPreferencesKey("currency_type")
  private val endOfDayReminderKey = booleanPreferencesKey("end_of_day_reminder")
  private val appLanguageKey = stringPreferencesKey("app_language")
  private val defaultCategoriesSeededKey = booleanPreferencesKey("default_categories_seeded")
  private val analyticsPeriodModeKey = stringPreferencesKey("analytics_period_mode")

  override val calendarType: Flow<CalendarType> =
      dataStore.data.map { preferences ->
        val saved = preferences[calendarTypeKey]
        saved?.let { runCatching { CalendarType.valueOf(it) }.getOrNull() } ?: CalendarType.PERSIAN
      }

  override val currencyType: Flow<CurrencyType> =
      dataStore.data.map { preferences ->
        val saved = preferences[currencyTypeKey]
        saved?.let { runCatching { CurrencyType.valueOf(it) }.getOrNull() } ?: CurrencyType.TOMANS
      }

  override val endOfDayReminderEnabled: Flow<Boolean> =
      dataStore.data.map { preferences -> preferences[endOfDayReminderKey] ?: true }

  override val appLanguage: Flow<AppLanguage> =
      dataStore.data.map { preferences ->
        val saved = preferences[appLanguageKey]
        saved?.let { AppLanguage.fromCode(it) } ?: AppLanguage.PERSIAN
      }

  override suspend fun setCalendarType(type: CalendarType) {
    dataStore.edit { preferences -> preferences[calendarTypeKey] = type.name }
  }

  override suspend fun setCurrencyType(type: CurrencyType) {
    dataStore.edit { preferences -> preferences[currencyTypeKey] = type.name }
  }

  override suspend fun setEndOfDayReminderEnabled(enabled: Boolean) {
    dataStore.edit { preferences -> preferences[endOfDayReminderKey] = enabled }
  }

  override suspend fun setAppLanguage(language: AppLanguage) {
    dataStore.edit { preferences -> preferences[appLanguageKey] = language.code }
  }

  override val defaultCategoriesSeeded: Flow<Boolean> =
      dataStore.data.map { preferences -> preferences[defaultCategoriesSeededKey] ?: false }

  override suspend fun setDefaultCategoriesSeeded() {
    dataStore.edit { preferences -> preferences[defaultCategoriesSeededKey] = true }
  }

  override val analyticsPeriodMode: Flow<AnalyticsPeriodMode> =
      dataStore.data.map { preferences ->
        val saved = preferences[analyticsPeriodModeKey]
        saved?.let { runCatching { AnalyticsPeriodMode.valueOf(it) }.getOrNull() }
            ?: AnalyticsPeriodMode.MONTHLY
      }

  override suspend fun setAnalyticsPeriodMode(mode: AnalyticsPeriodMode) {
    dataStore.edit { preferences -> preferences[analyticsPeriodModeKey] = mode.name }
  }
}

class FakeUserSettingsRepository(
    initialCalendarType: CalendarType = CalendarType.GREGORIAN,
    initialCurrencyType: CurrencyType = CurrencyType.TOMANS,
    initialEndOfDayReminderEnabled: Boolean = true,
    initialAppLanguage: AppLanguage = AppLanguage.ENGLISH,
    initialDefaultCategoriesSeeded: Boolean = false,
    initialAnalyticsPeriodMode: AnalyticsPeriodMode = AnalyticsPeriodMode.MONTHLY,
) : UserSettingsRepository {
  private val _calendarType = MutableStateFlow(initialCalendarType)
  override val calendarType: Flow<CalendarType> = _calendarType

  private val _currencyType = MutableStateFlow(initialCurrencyType)
  override val currencyType: Flow<CurrencyType> = _currencyType

  private val _endOfDayReminderEnabled = MutableStateFlow(initialEndOfDayReminderEnabled)
  override val endOfDayReminderEnabled: Flow<Boolean> = _endOfDayReminderEnabled

  private val _appLanguage = MutableStateFlow(initialAppLanguage)
  override val appLanguage: Flow<AppLanguage> = _appLanguage

  private val _defaultCategoriesSeeded = MutableStateFlow(initialDefaultCategoriesSeeded)
  override val defaultCategoriesSeeded: Flow<Boolean> = _defaultCategoriesSeeded

  private val _analyticsPeriodMode = MutableStateFlow(initialAnalyticsPeriodMode)
  override val analyticsPeriodMode: Flow<AnalyticsPeriodMode> = _analyticsPeriodMode

  override suspend fun setCalendarType(type: CalendarType) {
    _calendarType.value = type
  }

  override suspend fun setCurrencyType(type: CurrencyType) {
    _currencyType.value = type
  }

  override suspend fun setEndOfDayReminderEnabled(enabled: Boolean) {
    _endOfDayReminderEnabled.value = enabled
  }

  override suspend fun setAppLanguage(language: AppLanguage) {
    _appLanguage.value = language
  }

  override suspend fun setDefaultCategoriesSeeded() {
    _defaultCategoriesSeeded.value = true
  }

  override suspend fun setAnalyticsPeriodMode(mode: AnalyticsPeriodMode) {
    _analyticsPeriodMode.value = mode
  }
}
