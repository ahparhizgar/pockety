package com.base.feature.settings

import com.base.calendar.CalendarType
import com.base.onboarding.OnboardingBranch
import com.base.onboarding.OnboardingStatus
import com.base.onboarding.PersistedOnboardingState
import com.base.onboarding.TutorialState
import com.base.util.FakePreferencesDataStore
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class UserSettingsRepositoryTest {

  @Test
  fun `default preferences have expected values`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.calendarType.first() shouldBe CalendarType.GREGORIAN
    repository.currencyType.first() shouldBe CurrencyType.TOMANS
    repository.endOfDayReminderEnabled.first() shouldBe true
    repository.appLanguage.first() shouldBe AppLanguage.ENGLISH
  }

  @Test
  fun `setting language to persian updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setAppLanguage(AppLanguage.PERSIAN)
    repository.appLanguage.first() shouldBe AppLanguage.PERSIAN
  }

  @Test
  fun `setting calendar type to persian updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setCalendarType(CalendarType.PERSIAN)
    repository.calendarType.first() shouldBe CalendarType.PERSIAN
  }

  @Test
  fun `setting currency type to rials updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setCurrencyType(CurrencyType.RIALS)
    repository.currencyType.first() shouldBe CurrencyType.RIALS
  }

  @Test
  fun `toggling end of day reminder updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setEndOfDayReminderEnabled(false)
    repository.endOfDayReminderEnabled.first() shouldBe false
  }

  @Test
  fun `analytics period mode defaults to monthly`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.analyticsPeriodMode.first() shouldBe AnalyticsPeriodMode.MONTHLY
  }

  @Test
  fun `setting analytics period mode updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setAnalyticsPeriodMode(AnalyticsPeriodMode.LAST_DAYS)
    repository.analyticsPeriodMode.first() shouldBe AnalyticsPeriodMode.LAST_DAYS
  }

  @Test
  fun `analytics last days window defaults to 30`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.analyticsLastDaysWindow.first() shouldBe 30
  }

  @Test
  fun `setting analytics last days window updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setAnalyticsLastDaysWindow(7)
    repository.analyticsLastDaysWindow.first() shouldBe 7
  }

  @Test
  fun `datastore repository defaults analytics last days window to 30`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.analyticsLastDaysWindow.first() shouldBe 30
  }

  @Test
  fun `datastore repository keeps the analytics last days window the user picked`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.setAnalyticsLastDaysWindow(14)
    repository.analyticsLastDaysWindow.first() shouldBe 14
  }

  @Test
  fun `stored version code defaults to zero`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.storedVersionCode.first() shouldBe 0
  }

  @Test
  fun `setting stored version code updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.setStoredVersionCode(2)
    repository.storedVersionCode.first() shouldBe 2
  }

  @Test
  fun `datastore repository defaults stored version code to zero`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.storedVersionCode.first() shouldBe 0
  }

  @Test
  fun `datastore repository keeps the stored version code`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.setStoredVersionCode(3)
    repository.storedVersionCode.first() shouldBe 3
  }

  @Test
  fun `datastore repository defaults analytics period mode to monthly`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.analyticsPeriodMode.first() shouldBe AnalyticsPeriodMode.MONTHLY
  }

  @Test
  fun `datastore repository keeps the analytics period mode the user picked`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.setAnalyticsPeriodMode(AnalyticsPeriodMode.WEEKLY)
    repository.analyticsPeriodMode.first() shouldBe AnalyticsPeriodMode.WEEKLY
  }

  @Test
  fun `datastore repository defaults to persian language`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.appLanguage.first() shouldBe AppLanguage.PERSIAN
  }

  @Test
  fun `datastore repository keeps the language the user picked`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.setAppLanguage(AppLanguage.ENGLISH)
    repository.appLanguage.first() shouldBe AppLanguage.ENGLISH
  }

  @Test
  fun `onboarding state defaults to not started with no branch`() = runTest {
    val repository = FakeUserSettingsRepository()
    repository.onboardingState.first() shouldBe PersistedOnboardingState()
  }

  @Test
  fun `setting onboarding state updates flow`() = runTest {
    val repository = FakeUserSettingsRepository()
    val state =
        PersistedOnboardingState(
            status = OnboardingStatus.IN_PROGRESS,
            branch = OnboardingBranch.MANUAL,
            valuePending = true,
            pocketsTutorialState = TutorialState.COMPLETED,
        )
    repository.setOnboardingState(state)
    repository.onboardingState.first() shouldBe state
  }

  @Test
  fun `datastore repository defaults onboarding state to not started`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.onboardingState.first() shouldBe PersistedOnboardingState()
  }

  @Test
  fun `datastore repository keeps the onboarding state`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    val state =
        PersistedOnboardingState(
            status = OnboardingStatus.DISMISSED,
            categoriesTutorialState = TutorialState.DISMISSED,
        )
    repository.setOnboardingState(state)
    repository.onboardingState.first() shouldBe state
  }

  @Test
  fun `datastore repository defaults to the persian calendar`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.calendarType.first() shouldBe CalendarType.PERSIAN
  }

  @Test
  fun `datastore repository keeps the calendar the user picked`() = runTest {
    val repository = DataStoreUserSettingsRepository(FakePreferencesDataStore())
    repository.setCalendarType(CalendarType.GREGORIAN)
    repository.calendarType.first() shouldBe CalendarType.GREGORIAN
  }
}
