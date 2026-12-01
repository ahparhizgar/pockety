package com.base.feature.expense.analytics

import com.base.calendar.CalendarDate
import com.base.calendar.CalendarType
import com.base.calendar.GregorianCalendar
import com.base.component.TestCContext
import com.base.db.ExpenseDao
import com.base.db.FakeExpenseFactory
import com.base.feature.analytics.AnalyticsComponent
import com.base.feature.analytics.AnalyticsComponentFactory
import com.base.feature.settings.AnalyticsPeriodMode
import com.base.feature.settings.UserSettingsRepository
import com.base.testValue
import com.base.util.FakeCallback1
import com.base.util.MainDispatcherExtension
import com.base.util.integrationKoin
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant

class AnalyticsPeriodTest : BehaviorSpec() {
  init {
    extensions(MainDispatcherExtension())

    Given("AnalyticsComponent in weekly mode") {
      val koin by integrationKoin()
      val userSettingsRepository by testValue { koin.get<UserSettingsRepository>() }
      val expenseDao by testValue { koin.get<ExpenseDao>() }
      val onExpenseClickCallback by testValue { FakeCallback1<Long>() }

      val timeZone = TimeZone.currentSystemDefault()
      val now = Clock.System.now()

      fun instantDaysAgo(days: Int): Instant {
        val today = GregorianCalendar.toCalendarDate(now.toEpochMilliseconds(), timeZone)
        val date = GregorianCalendar.addDays(today, -days)
        return Instant.fromEpochMilliseconds(
            GregorianCalendar.toEpochMillis(date, timeZone) + 12.hours.inWholeMilliseconds
        )
      }

      val component: AnalyticsComponent by testValue {
        koin
            .get<AnalyticsComponentFactory>()
            .create(
                cContext = TestCContext(),
                onExpenseClick = onExpenseClickCallback,
            )
      }

      beforeEach {
        userSettingsRepository.setAnalyticsPeriodMode(AnalyticsPeriodMode.WEEKLY)
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 1,
                amount = 50_000,
                description = "Today",
                createdAt = now,
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 2,
                amount = 70_000,
                description = "Last week",
                createdAt = instantDaysAgo(7),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 3,
                amount = 90_000,
                description = "Two weeks ago",
                createdAt = instantDaysAgo(14),
            )
        )
        testCoroutineScheduler.advanceUntilIdle()
      }

      When("initialized") {
        Then("period mode is weekly") {
          component.state.value.periodMode shouldBe AnalyticsPeriodMode.WEEKLY
        }

        Then("outflow sums only the current week") {
          component.state.value.monthlyOutflow shouldBe 50_000
        }

        Then("previous period outflow sums the week before") {
          component.state.value.previousMonthOutflow shouldBe 70_000
        }

        Then("the period spans exactly one week") {
          val state = component.state.value
          val startMs = GregorianCalendar.toEpochMillis(state.periodStart, timeZone)
          val endMs = GregorianCalendar.toEpochMillis(state.periodEnd, timeZone)
          (endMs - startMs) shouldBe 6 * 24 * 60 * 60 * 1000L
        }

        Then("canNavigateNext is false") { component.state.value.canNavigateNext shouldBe false }
      }

      When("user navigates to the previous period") {
        beforeEach {
          component.onPreviousPeriodClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("outflow updates to the previous week") {
          component.state.value.monthlyOutflow shouldBe 70_000
        }

        Then("previous period outflow updates to two weeks ago") {
          component.state.value.previousMonthOutflow shouldBe 90_000
        }

        Then("canNavigateNext is true") { component.state.value.canNavigateNext shouldBe true }
      }
    }

    Given("AnalyticsComponent in yearly mode") {
      val koin by integrationKoin()
      val userSettingsRepository by testValue { koin.get<UserSettingsRepository>() }
      val expenseDao by testValue { koin.get<ExpenseDao>() }
      val onExpenseClickCallback by testValue { FakeCallback1<Long>() }

      val timeZone = TimeZone.currentSystemDefault()
      val currentYear =
          Clock.System.now().toEpochMilliseconds().let {
            GregorianCalendar.toCalendarDate(it, timeZone).year
          }

      fun midYearInstant(year: Int): Instant =
          LocalDate(year, 6, 15).atTime(12, 0).toInstant(timeZone)

      val component: AnalyticsComponent by testValue {
        koin
            .get<AnalyticsComponentFactory>()
            .create(
                cContext = TestCContext(),
                onExpenseClick = onExpenseClickCallback,
            )
      }

      beforeEach {
        userSettingsRepository.setAnalyticsPeriodMode(AnalyticsPeriodMode.YEARLY)
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 1,
                amount = 50_000,
                description = "This year",
                createdAt = midYearInstant(currentYear),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 2,
                amount = 70_000,
                description = "Last year",
                createdAt = midYearInstant(currentYear - 1),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 3,
                amount = 90_000,
                description = "Two years ago",
                createdAt = midYearInstant(currentYear - 2),
            )
        )
        testCoroutineScheduler.advanceUntilIdle()
      }

      When("initialized") {
        Then("period mode is yearly") {
          component.state.value.periodMode shouldBe AnalyticsPeriodMode.YEARLY
        }

        Then("the period spans the whole current year") {
          val state = component.state.value
          state.periodStart shouldBe CalendarDate(currentYear, 1, 1, CalendarType.GREGORIAN)
          state.periodEnd shouldBe CalendarDate(currentYear, 12, 31, CalendarType.GREGORIAN)
        }

        Then("outflow sums only the current year") {
          component.state.value.monthlyOutflow shouldBe 50_000
        }

        Then("previous period outflow sums the year before") {
          component.state.value.previousMonthOutflow shouldBe 70_000
        }
      }

      When("user navigates to the previous period") {
        beforeEach {
          component.onPreviousPeriodClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("outflow updates to the previous year") {
          component.state.value.monthlyOutflow shouldBe 70_000
        }

        Then("canNavigateNext is true") { component.state.value.canNavigateNext shouldBe true }
      }
    }

    Given("AnalyticsComponent in last days mode") {
      val koin by integrationKoin()
      val userSettingsRepository by testValue { koin.get<UserSettingsRepository>() }
      val expenseDao by testValue { koin.get<ExpenseDao>() }
      val onExpenseClickCallback by testValue { FakeCallback1<Long>() }

      val timeZone = TimeZone.currentSystemDefault()
      val now = Clock.System.now()

      fun instantDaysAgo(days: Int): Instant {
        val today = GregorianCalendar.toCalendarDate(now.toEpochMilliseconds(), timeZone)
        val date = GregorianCalendar.addDays(today, -days)
        return Instant.fromEpochMilliseconds(
            GregorianCalendar.toEpochMillis(date, timeZone) + 12.hours.inWholeMilliseconds
        )
      }

      val component: AnalyticsComponent by testValue {
        koin
            .get<AnalyticsComponentFactory>()
            .create(
                cContext = TestCContext(),
                onExpenseClick = onExpenseClickCallback,
            )
      }

      beforeEach {
        userSettingsRepository.setAnalyticsPeriodMode(AnalyticsPeriodMode.LAST_DAYS)
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 1,
                amount = 50_000,
                description = "Today",
                createdAt = now,
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 2,
                amount = 70_000,
                description = "Ten days ago",
                createdAt = instantDaysAgo(10),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 3,
                amount = 10_000,
                description = "Twenty nine days ago",
                createdAt = instantDaysAgo(29),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 4,
                amount = 20_000,
                description = "Thirty days ago",
                createdAt = instantDaysAgo(30),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 5,
                amount = 30_000,
                description = "Forty five days ago",
                createdAt = instantDaysAgo(45),
            )
        )
        testCoroutineScheduler.advanceUntilIdle()
      }

      When("initialized") {
        Then("period mode is last days") {
          component.state.value.periodMode shouldBe AnalyticsPeriodMode.LAST_DAYS
        }

        Then("outflow sums the last 30 days including today") {
          component.state.value.monthlyOutflow shouldBe 130_000
        }

        Then("previous period outflow sums the 30 days before the window") {
          component.state.value.previousMonthOutflow shouldBe 50_000
        }

        Then("the window spans 30 days ending today") {
          val state = component.state.value
          val today = GregorianCalendar.toCalendarDate(now.toEpochMilliseconds(), timeZone)
          state.periodEnd shouldBe today
          val startMs = GregorianCalendar.toEpochMillis(state.periodStart, timeZone)
          val endMs = GregorianCalendar.toEpochMillis(state.periodEnd, timeZone)
          (endMs - startMs) shouldBe 29 * 24 * 60 * 60 * 1000L
        }

        Then("canNavigateNext is false") { component.state.value.canNavigateNext shouldBe false }
      }

      When("user navigates to the previous period") {
        beforeEach {
          component.onPreviousPeriodClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the window shifts back by 30 days") {
          component.state.value.monthlyOutflow shouldBe 50_000
        }

        Then("canNavigateNext is true") { component.state.value.canNavigateNext shouldBe true }
      }

      When("user navigates back to the next period") {
        beforeEach {
          component.onPreviousPeriodClicked()
          component.onNextPeriodClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the current window is shown again") {
          component.state.value.monthlyOutflow shouldBe 130_000
        }

        Then("canNavigateNext is false") { component.state.value.canNavigateNext shouldBe false }
      }
    }

    Given("AnalyticsComponent in monthly mode") {
      val koin by integrationKoin()
      val userSettingsRepository by testValue { koin.get<UserSettingsRepository>() }
      val onExpenseClickCallback by testValue { FakeCallback1<Long>() }

      val component: AnalyticsComponent by testValue {
        koin
            .get<AnalyticsComponentFactory>()
            .create(
                cContext = TestCContext(),
                onExpenseClick = onExpenseClickCallback,
            )
      }

      beforeEach {
        userSettingsRepository.setAnalyticsPeriodMode(AnalyticsPeriodMode.MONTHLY)
        testCoroutineScheduler.advanceUntilIdle()
      }

      When("user selects the weekly period mode") {
        beforeEach {
          component.onPeriodModeSelected(AnalyticsPeriodMode.WEEKLY, 30)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the state switches to weekly") {
          component.state.value.periodMode shouldBe AnalyticsPeriodMode.WEEKLY
        }

        Then("a newly created component starts in weekly mode") {
          val recreated =
              koin
                  .get<AnalyticsComponentFactory>()
                  .create(
                      cContext = TestCContext(),
                      onExpenseClick = onExpenseClickCallback,
                  )
          testCoroutineScheduler.advanceUntilIdle()
          recreated.state.value.periodMode shouldBe AnalyticsPeriodMode.WEEKLY
        }
      }

      When("user selects the last days mode with a custom window") {
        beforeEach {
          component.onPeriodModeSelected(AnalyticsPeriodMode.LAST_DAYS, 7)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the state uses the custom window") {
          component.state.value.periodMode shouldBe AnalyticsPeriodMode.LAST_DAYS
          component.state.value.lastDaysWindow shouldBe 7
        }

        Then("a newly created component starts with the same mode and window") {
          val recreated =
              koin
                  .get<AnalyticsComponentFactory>()
                  .create(
                      cContext = TestCContext(),
                      onExpenseClick = onExpenseClickCallback,
                  )
          testCoroutineScheduler.advanceUntilIdle()
          recreated.state.value.periodMode shouldBe AnalyticsPeriodMode.LAST_DAYS
          recreated.state.value.lastDaysWindow shouldBe 7
        }
      }
    }

    Given("AnalyticsComponent in last days mode with a custom 7 day window") {
      val koin by integrationKoin()
      val userSettingsRepository by testValue { koin.get<UserSettingsRepository>() }
      val expenseDao by testValue { koin.get<ExpenseDao>() }
      val onExpenseClickCallback by testValue { FakeCallback1<Long>() }

      val timeZone = TimeZone.currentSystemDefault()
      val now = Clock.System.now()

      fun instantDaysAgo(days: Int): Instant {
        val today = GregorianCalendar.toCalendarDate(now.toEpochMilliseconds(), timeZone)
        val date = GregorianCalendar.addDays(today, -days)
        return Instant.fromEpochMilliseconds(
            GregorianCalendar.toEpochMillis(date, timeZone) + 12.hours.inWholeMilliseconds
        )
      }

      val component: AnalyticsComponent by testValue {
        koin
            .get<AnalyticsComponentFactory>()
            .create(
                cContext = TestCContext(),
                onExpenseClick = onExpenseClickCallback,
            )
      }

      beforeEach {
        userSettingsRepository.setAnalyticsPeriodMode(AnalyticsPeriodMode.LAST_DAYS)
        userSettingsRepository.setAnalyticsLastDaysWindow(7)
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 1,
                amount = 50_000,
                description = "Today",
                createdAt = now,
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 2,
                amount = 70_000,
                description = "Five days ago",
                createdAt = instantDaysAgo(5),
            )
        )
        expenseDao.insertExpense(
            FakeExpenseFactory.create(
                id = 3,
                amount = 90_000,
                description = "Ten days ago",
                createdAt = instantDaysAgo(10),
            )
        )
        testCoroutineScheduler.advanceUntilIdle()
      }

      When("initialized") {
        Then("outflow sums only the last 7 days") {
          component.state.value.monthlyOutflow shouldBe 120_000
        }

        Then("previous period outflow sums the 7 days before the window") {
          component.state.value.previousMonthOutflow shouldBe 90_000
        }

        Then("the window spans 7 days ending today") {
          val state = component.state.value
          state.lastDaysWindow shouldBe 7
          val startMs = GregorianCalendar.toEpochMillis(state.periodStart, timeZone)
          val endMs = GregorianCalendar.toEpochMillis(state.periodEnd, timeZone)
          (endMs - startMs) shouldBe 6 * 24 * 60 * 60 * 1000L
        }
      }

      When("user navigates to the previous period") {
        beforeEach {
          component.onPreviousPeriodClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the window shifts back by 7 days") {
          component.state.value.monthlyOutflow shouldBe 90_000
        }
      }
    }
  }
}
