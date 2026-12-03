package com.base.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.base.calendar.CalendarType
import com.base.onboarding.OnboardingBranch
import com.base.onboarding.OnboardingStatus
import com.base.onboarding.TutorialState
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

/** Default length, in days, of the rolling LAST_DAYS analytics window. */
const val DEFAULT_ANALYTICS_LAST_DAYS_WINDOW = 30

interface UserSettingsRepository {
  val calendarType: Flow<CalendarType>
  val currencyType: Flow<CurrencyType>
  val endOfDayReminderEnabled: Flow<Boolean>
  val appLanguage: Flow<AppLanguage>
  val defaultCategoriesSeeded: Flow<Boolean>
  val analyticsPeriodMode: Flow<AnalyticsPeriodMode>
  val analyticsLastDaysWindow: Flow<Int>
  val storedVersionCode: Flow<Int>
  val initialOnboardingStatus: Flow<OnboardingStatus>
  val initialOnboardingBranch: Flow<OnboardingBranch>
  val onboardingValuePending: Flow<Boolean>
  val pocketsTutorialState: Flow<TutorialState>
  val analyticsTutorialState: Flow<TutorialState>
  val categoriesTutorialState: Flow<TutorialState>

  suspend fun setCalendarType(type: CalendarType)

  suspend fun setCurrencyType(type: CurrencyType)

  suspend fun setEndOfDayReminderEnabled(enabled: Boolean)

  suspend fun setAppLanguage(language: AppLanguage)

  suspend fun setDefaultCategoriesSeeded()

  suspend fun setAnalyticsPeriodMode(mode: AnalyticsPeriodMode)

  suspend fun setAnalyticsLastDaysWindow(days: Int)

  suspend fun setStoredVersionCode(versionCode: Int)

  suspend fun setInitialOnboardingStatus(status: OnboardingStatus)

  suspend fun setInitialOnboardingBranch(branch: OnboardingBranch)

  suspend fun setOnboardingValuePending(pending: Boolean)

  suspend fun setPocketsTutorialState(state: TutorialState)

  suspend fun setAnalyticsTutorialState(state: TutorialState)

  suspend fun setCategoriesTutorialState(state: TutorialState)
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
  private val analyticsLastDaysWindowKey = intPreferencesKey("analytics_last_days_window")
  private val storedVersionCodeKey = intPreferencesKey("stored_version_code")
  private val initialOnboardingStatusKey = stringPreferencesKey("initial_onboarding_status")
  private val initialOnboardingBranchKey = stringPreferencesKey("initial_onboarding_branch")
  private val onboardingValuePendingKey = booleanPreferencesKey("onboarding_value_pending")
  private val pocketsTutorialStateKey = stringPreferencesKey("pockets_tutorial_state")
  private val analyticsTutorialStateKey = stringPreferencesKey("analytics_tutorial_state")
  private val categoriesTutorialStateKey = stringPreferencesKey("categories_tutorial_state")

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

  override val analyticsLastDaysWindow: Flow<Int> =
      dataStore.data.map { preferences ->
        preferences[analyticsLastDaysWindowKey] ?: DEFAULT_ANALYTICS_LAST_DAYS_WINDOW
      }

  override suspend fun setAnalyticsLastDaysWindow(days: Int) {
    dataStore.edit { preferences -> preferences[analyticsLastDaysWindowKey] = days }
  }

  override val storedVersionCode: Flow<Int> =
      dataStore.data.map { preferences -> preferences[storedVersionCodeKey] ?: 0 }

  override suspend fun setStoredVersionCode(versionCode: Int) {
    dataStore.edit { preferences -> preferences[storedVersionCodeKey] = versionCode }
  }

  override val initialOnboardingStatus: Flow<OnboardingStatus> =
      dataStore.data.map { preferences ->
        val saved = preferences[initialOnboardingStatusKey]
        saved?.let { runCatching { OnboardingStatus.valueOf(it) }.getOrNull() }
            ?: OnboardingStatus.NOT_STARTED
      }

  override suspend fun setInitialOnboardingStatus(status: OnboardingStatus) {
    dataStore.edit { preferences -> preferences[initialOnboardingStatusKey] = status.name }
  }

  override val initialOnboardingBranch: Flow<OnboardingBranch> =
      dataStore.data.map { preferences ->
        val saved = preferences[initialOnboardingBranchKey]
        saved?.let { runCatching { OnboardingBranch.valueOf(it) }.getOrNull() }
            ?: OnboardingBranch.NONE
      }

  override suspend fun setInitialOnboardingBranch(branch: OnboardingBranch) {
    dataStore.edit { preferences -> preferences[initialOnboardingBranchKey] = branch.name }
  }

  override val onboardingValuePending: Flow<Boolean> =
      dataStore.data.map { preferences -> preferences[onboardingValuePendingKey] ?: false }

  override suspend fun setOnboardingValuePending(pending: Boolean) {
    dataStore.edit { preferences -> preferences[onboardingValuePendingKey] = pending }
  }

  override val pocketsTutorialState: Flow<TutorialState> =
      dataStore.data.map { preferences ->
        val saved = preferences[pocketsTutorialStateKey]
        saved?.let { runCatching { TutorialState.valueOf(it) }.getOrNull() }
            ?: TutorialState.NOT_SHOWN
      }

  override suspend fun setPocketsTutorialState(state: TutorialState) {
    dataStore.edit { preferences -> preferences[pocketsTutorialStateKey] = state.name }
  }

  override val analyticsTutorialState: Flow<TutorialState> =
      dataStore.data.map { preferences ->
        val saved = preferences[analyticsTutorialStateKey]
        saved?.let { runCatching { TutorialState.valueOf(it) }.getOrNull() }
            ?: TutorialState.NOT_SHOWN
      }

  override suspend fun setAnalyticsTutorialState(state: TutorialState) {
    dataStore.edit { preferences -> preferences[analyticsTutorialStateKey] = state.name }
  }

  override val categoriesTutorialState: Flow<TutorialState> =
      dataStore.data.map { preferences ->
        val saved = preferences[categoriesTutorialStateKey]
        saved?.let { runCatching { TutorialState.valueOf(it) }.getOrNull() }
            ?: TutorialState.NOT_SHOWN
      }

  override suspend fun setCategoriesTutorialState(state: TutorialState) {
    dataStore.edit { preferences -> preferences[categoriesTutorialStateKey] = state.name }
  }
}

@Suppress("LongParameterList")
class FakeUserSettingsRepository(
    initialCalendarType: CalendarType = CalendarType.GREGORIAN,
    initialCurrencyType: CurrencyType = CurrencyType.TOMANS,
    initialEndOfDayReminderEnabled: Boolean = true,
    initialAppLanguage: AppLanguage = AppLanguage.ENGLISH,
    initialDefaultCategoriesSeeded: Boolean = false,
    initialAnalyticsPeriodMode: AnalyticsPeriodMode = AnalyticsPeriodMode.MONTHLY,
    initialAnalyticsLastDaysWindow: Int = DEFAULT_ANALYTICS_LAST_DAYS_WINDOW,
    initialStoredVersionCode: Int = 0,
    initialInitialOnboardingStatus: OnboardingStatus = OnboardingStatus.NOT_STARTED,
    initialInitialOnboardingBranch: OnboardingBranch = OnboardingBranch.NONE,
    initialOnboardingValuePending: Boolean = false,
    initialPocketsTutorialState: TutorialState = TutorialState.NOT_SHOWN,
    initialAnalyticsTutorialState: TutorialState = TutorialState.NOT_SHOWN,
    initialCategoriesTutorialState: TutorialState = TutorialState.NOT_SHOWN,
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

  private val _analyticsLastDaysWindow = MutableStateFlow(initialAnalyticsLastDaysWindow)
  override val analyticsLastDaysWindow: Flow<Int> = _analyticsLastDaysWindow

  private val _storedVersionCode = MutableStateFlow(initialStoredVersionCode)
  override val storedVersionCode: Flow<Int> = _storedVersionCode

  private val _initialOnboardingStatus = MutableStateFlow(initialInitialOnboardingStatus)
  override val initialOnboardingStatus: Flow<OnboardingStatus> = _initialOnboardingStatus

  private val _initialOnboardingBranch = MutableStateFlow(initialInitialOnboardingBranch)
  override val initialOnboardingBranch: Flow<OnboardingBranch> = _initialOnboardingBranch

  private val _onboardingValuePending = MutableStateFlow(initialOnboardingValuePending)
  override val onboardingValuePending: Flow<Boolean> = _onboardingValuePending

  private val _pocketsTutorialState = MutableStateFlow(initialPocketsTutorialState)
  override val pocketsTutorialState: Flow<TutorialState> = _pocketsTutorialState

  private val _analyticsTutorialState = MutableStateFlow(initialAnalyticsTutorialState)
  override val analyticsTutorialState: Flow<TutorialState> = _analyticsTutorialState

  private val _categoriesTutorialState = MutableStateFlow(initialCategoriesTutorialState)
  override val categoriesTutorialState: Flow<TutorialState> = _categoriesTutorialState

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

  override suspend fun setAnalyticsLastDaysWindow(days: Int) {
    _analyticsLastDaysWindow.value = days
  }

  override suspend fun setStoredVersionCode(versionCode: Int) {
    _storedVersionCode.value = versionCode
  }

  override suspend fun setInitialOnboardingStatus(status: OnboardingStatus) {
    _initialOnboardingStatus.value = status
  }

  override suspend fun setInitialOnboardingBranch(branch: OnboardingBranch) {
    _initialOnboardingBranch.value = branch
  }

  override suspend fun setOnboardingValuePending(pending: Boolean) {
    _onboardingValuePending.value = pending
  }

  override suspend fun setPocketsTutorialState(state: TutorialState) {
    _pocketsTutorialState.value = state
  }

  override suspend fun setAnalyticsTutorialState(state: TutorialState) {
    _analyticsTutorialState.value = state
  }

  override suspend fun setCategoriesTutorialState(state: TutorialState) {
    _categoriesTutorialState.value = state
  }
}
