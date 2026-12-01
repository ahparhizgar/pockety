package com.base.feature.analytics

import androidx.compose.runtime.Immutable
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.base.Fake
import com.base.calendar.Calendar
import com.base.calendar.CalendarDate
import com.base.calendar.CalendarType
import com.base.calendar.GregorianCalendar
import com.base.calendar.PersianCalendar
import com.base.component.CContext
import com.base.component.componentScope
import com.base.db.CategoryEntity
import com.base.db.CategoryRepository
import com.base.db.ExpenseEntity
import com.base.db.ExpenseRepository
import com.base.feature.settings.AnalyticsPeriodMode
import com.base.feature.settings.AppLanguage
import com.base.feature.settings.DEFAULT_ANALYTICS_LAST_DAYS_WINDOW
import com.base.feature.settings.UserSettingsRepository
import com.base.ui.money.localizeDigits
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private const val PERCENT_WHOLE = 100.0

private const val DAYS_IN_WEEK = 7

enum class AnalyticsRelativeDate {
  TODAY,
  YESTERDAY,
  OTHER,
}

data class AnalyticsExpenseUiModel(
    val id: Long,
    val amount: Long,
    val description: String,
    val categoryName: String? = null,
    val categoryIcon: String? = null,
    val categoryColor: Long? = null,
    val formattedTime: String = "",
    val createdAt: Instant,
)

data class AnalyticsDateGroupUiModel(
    val date: CalendarDate,
    val relativeDate: AnalyticsRelativeDate,
    val totalAmount: Long,
    val expenses: List<AnalyticsExpenseUiModel>,
)

@Immutable
data class AnalyticsCategorySpendingUiModel(
    val categoryId: Long? = null,
    val categoryName: String? = null,
    val categoryIcon: String? = null,
    val categoryColor: Long? = null,
    val amount: Long,
    val percentage: Int,
)

@Suppress("MagicNumber")
data class AnalyticsState(
    val calendarType: CalendarType = CalendarType.GREGORIAN,
    val periodMode: AnalyticsPeriodMode = AnalyticsPeriodMode.MONTHLY,
    /** Length, in days, of the rolling window used in LAST_DAYS mode. */
    val lastDaysWindow: Int = DEFAULT_ANALYTICS_LAST_DAYS_WINDOW,
    /** First day of the selected period (inclusive). */
    val periodStart: CalendarDate = CalendarDate(2026, 1, 1, CalendarType.GREGORIAN),
    /** Last day of the selected period (inclusive). */
    val periodEnd: CalendarDate = CalendarDate(2026, 1, 31, CalendarType.GREGORIAN),
    /** First day of the period right before the selected one. */
    val previousPeriodStart: CalendarDate = CalendarDate(2025, 12, 1, CalendarType.GREGORIAN),
    /** First day of the period right after the selected one. */
    val nextPeriodStart: CalendarDate = CalendarDate(2026, 2, 1, CalendarType.GREGORIAN),
    val selectedYear: Int = 2026,
    val selectedMonth: Int = 1,
    val canNavigateNext: Boolean = false,
    /** Outflow of the selected period; the name predates the non-monthly period modes. */
    val monthlyOutflow: Long = 0L,
    /** Outflow of the period right before the selected one, in the same mode. */
    val previousMonthOutflow: Long = 0L,
    val categorySpending: List<AnalyticsCategorySpendingUiModel> = emptyList(),
    val dateGroups: List<AnalyticsDateGroupUiModel> = emptyList(),
    val isLoading: Boolean = false,
) {
  val allExpenses: List<AnalyticsExpenseUiModel>
    get() = dateGroups.flatMap { it.expenses }
}

interface AnalyticsComponent {
  val state: Value<AnalyticsState>

  fun onPreviousPeriodClicked()

  fun onNextPeriodClicked()

  fun onPeriodModeSelected(mode: AnalyticsPeriodMode, lastDaysWindow: Int)

  fun onExpenseClicked(id: Long)
}

interface AnalyticsComponentFactory {
  fun create(
      cContext: CContext,
      onExpenseClick: (Long) -> Unit,
  ): AnalyticsComponent
}

class DefaultAnalyticsComponent(
    cContext: CContext,
    private val expenseRepository: ExpenseRepository,
    private val categoryRepository: CategoryRepository,
    private val userSettingsRepository: UserSettingsRepository,
    private val onExpenseClick: (Long) -> Unit,
) : AnalyticsComponent, CContext by cContext {
  private val scope = componentScope()

  private var calendarType: CalendarType = CalendarType.GREGORIAN
  private var appLanguage: AppLanguage = AppLanguage.ENGLISH
  private var activeCalendar: Calendar = GregorianCalendar

  private val timeZone = TimeZone.currentSystemDefault()
  private var periodMode: AnalyticsPeriodMode = AnalyticsPeriodMode.MONTHLY
  private var lastDaysWindow: Int = DEFAULT_ANALYTICS_LAST_DAYS_WINDOW

  /** A date inside the selected period; the period range is derived from it and [periodMode]. */
  private var anchorDate: CalendarDate =
      activeCalendar.toCalendarDate(Clock.System.now().toEpochMilliseconds(), timeZone)

  private var rawExpenses: List<ExpenseEntity> = emptyList()
  private var rawCategories: List<CategoryEntity> = emptyList()

  private val _state = MutableValue(buildState())
  override val state: Value<AnalyticsState> = _state

  init {
    combine(
            expenseRepository.observeExpenses(),
            categoryRepository.observeCategories(),
            userSettingsRepository.calendarType,
            userSettingsRepository.appLanguage,
            combine(
                userSettingsRepository.analyticsPeriodMode,
                userSettingsRepository.analyticsLastDaysWindow,
            ) { mode, window ->
              mode to window
            },
        ) { expenses, categories, type, language, periodSettings ->
          appLanguage = language
          periodMode = periodSettings.first
          lastDaysWindow = periodSettings.second
          rawExpenses = expenses
          rawCategories = categories
          if (calendarType != type) {
            calendarType = type
            activeCalendar =
                when (type) {
                  CalendarType.GREGORIAN -> GregorianCalendar
                  CalendarType.PERSIAN -> PersianCalendar
                }
            anchorDate =
                activeCalendar.toCalendarDate(Clock.System.now().toEpochMilliseconds(), timeZone)
          }
          buildState()
        }
        .onEach { newState -> _state.value = newState }
        .launchIn(scope)
  }

  override fun onPreviousPeriodClicked() {
    anchorDate = shiftPeriod(anchorDate, -1)
    _state.value = buildState()
  }

  override fun onNextPeriodClicked() {
    if (!canNavigateNext()) return
    anchorDate = shiftPeriod(anchorDate, 1)
    _state.value = buildState()
  }

  override fun onPeriodModeSelected(mode: AnalyticsPeriodMode, lastDaysWindow: Int) {
    if (mode == periodMode && lastDaysWindow == this.lastDaysWindow) return
    periodMode = mode
    this.lastDaysWindow = lastDaysWindow
    anchorDate = today()
    scope.launch {
      userSettingsRepository.setAnalyticsPeriodMode(mode)
      userSettingsRepository.setAnalyticsLastDaysWindow(lastDaysWindow)
    }
    _state.value = buildState()
  }

  override fun onExpenseClicked(id: Long) {
    onExpenseClick(id)
  }

  private fun today(): CalendarDate =
      activeCalendar.toCalendarDate(Clock.System.now().toEpochMilliseconds(), timeZone)

  private fun canNavigateNext(): Boolean =
      periodRange(periodMode, anchorDate).start < periodRange(periodMode, today()).start

  /** The [start, endExclusive) calendar range of the period containing [anchor] in [mode]. */
  private fun periodRange(mode: AnalyticsPeriodMode, anchor: CalendarDate): PeriodRange =
      when (mode) {
        AnalyticsPeriodMode.MONTHLY -> {
          val start = CalendarDate(anchor.year, anchor.month, 1, calendarType)
          PeriodRange(start, activeCalendar.addMonths(start, 1))
        }
        AnalyticsPeriodMode.YEARLY -> {
          val start = CalendarDate(anchor.year, 1, 1, calendarType)
          PeriodRange(start, activeCalendar.addYears(start, 1))
        }
        AnalyticsPeriodMode.WEEKLY -> {
          val start = weekStart(anchor)
          PeriodRange(start, activeCalendar.addDays(start, DAYS_IN_WEEK))
        }
        AnalyticsPeriodMode.LAST_DAYS -> {
          val end = activeCalendar.addDays(anchor, 1)
          PeriodRange(activeCalendar.addDays(end, -lastDaysWindow), end)
        }
      }

  private fun previousPeriodRange(mode: AnalyticsPeriodMode, range: PeriodRange): PeriodRange {
    val end = range.start
    val start =
        when (mode) {
          AnalyticsPeriodMode.MONTHLY -> activeCalendar.addMonths(end, -1)
          AnalyticsPeriodMode.YEARLY -> activeCalendar.addYears(end, -1)
          AnalyticsPeriodMode.WEEKLY -> activeCalendar.addDays(end, -DAYS_IN_WEEK)
          AnalyticsPeriodMode.LAST_DAYS -> activeCalendar.addDays(end, -lastDaysWindow)
        }
    return PeriodRange(start, end)
  }

  private fun shiftPeriod(anchor: CalendarDate, delta: Int): CalendarDate =
      when (periodMode) {
        AnalyticsPeriodMode.MONTHLY -> activeCalendar.addMonths(anchor, delta)
        AnalyticsPeriodMode.YEARLY -> activeCalendar.addYears(anchor, delta)
        AnalyticsPeriodMode.WEEKLY -> activeCalendar.addDays(anchor, delta * DAYS_IN_WEEK)
        AnalyticsPeriodMode.LAST_DAYS ->
            activeCalendar.addDays(anchor, delta * lastDaysWindow)
      }

  private fun weekStart(date: CalendarDate): CalendarDate {
    val dayOfWeek = activeCalendar.getDayOfWeek(date)
    val offset =
        (dayOfWeek.ordinal - activeCalendar.firstDayOfWeek.ordinal + DAYS_IN_WEEK) % DAYS_IN_WEEK
    return activeCalendar.addDays(date, -offset)
  }

  private fun expensesIn(range: PeriodRange): List<ExpenseEntity> {
    val startMs = activeCalendar.toEpochMillis(range.start, timeZone)
    val endMs = activeCalendar.toEpochMillis(range.endExclusive, timeZone)
    return rawExpenses.filter { expense ->
      val ms = expense.createdAt.toEpochMilliseconds()
      ms >= startMs && ms < endMs
    }
  }

  private fun buildState(): AnalyticsState {
    val range = periodRange(periodMode, anchorDate)
    val previousRange = previousPeriodRange(periodMode, range)

    val periodExpenses = expensesIn(range)
    val periodOutflow = periodExpenses.sumOf { it.amount }
    val previousPeriodOutflow = expensesIn(previousRange).sumOf { it.amount }

    val categoriesMap = rawCategories.associateBy { it.id }
    val categorySpending = buildCategorySpending(periodExpenses, categoriesMap, periodOutflow)
    val dateGroups = buildDateGroups(periodExpenses, categoriesMap, timeZone, today())

    return AnalyticsState(
        calendarType = calendarType,
        periodMode = periodMode,
        lastDaysWindow = lastDaysWindow,
        periodStart = range.start,
        periodEnd = activeCalendar.addDays(range.endExclusive, -1),
        previousPeriodStart = previousRange.start,
        nextPeriodStart = periodRange(periodMode, shiftPeriod(anchorDate, 1)).start,
        selectedYear = range.start.year,
        selectedMonth = range.start.month,
        canNavigateNext = canNavigateNext(),
        monthlyOutflow = periodOutflow,
        previousMonthOutflow = previousPeriodOutflow,
        categorySpending = categorySpending,
        dateGroups = dateGroups,
        isLoading = false,
    )
  }

  private fun buildCategorySpending(
      periodExpenses: List<ExpenseEntity>,
      categoriesMap: Map<Long, CategoryEntity>,
      monthlyOutflow: Long,
  ): List<AnalyticsCategorySpendingUiModel> {
    if (periodExpenses.isEmpty() || monthlyOutflow <= 0L) return emptyList()
    return periodExpenses
        .groupBy { it.categoryId }
        .map { (categoryId, expenses) ->
          val category = categoryId?.let { categoriesMap[it] }
          val amount = expenses.sumOf { it.amount }
          AnalyticsCategorySpendingUiModel(
              categoryId = categoryId,
              categoryName = category?.name,
              categoryIcon = category?.icon,
              categoryColor = category?.color,
              amount = amount,
              percentage = (amount.toDouble() * PERCENT_WHOLE / monthlyOutflow).roundToInt(),
          )
        }
        .sortedByDescending { it.amount }
  }

  private fun buildDateGroups(
      periodExpenses: List<ExpenseEntity>,
      categoriesMap: Map<Long, CategoryEntity>,
      timeZone: TimeZone,
      today: CalendarDate,
  ): List<AnalyticsDateGroupUiModel> =
      periodExpenses
          .groupBy { activeCalendar.toCalendarDate(it.createdAt.toEpochMilliseconds(), timeZone) }
          .entries
          .sortedByDescending { it.key }
          .map { (date, expensesForDate) ->
            val sortedExpenses = expensesForDate.sortedByDescending { it.createdAt }
            val groupTotal = sortedExpenses.sumOf { it.amount }
            val relativeDate = classifyRelativeDate(date, today)
            AnalyticsDateGroupUiModel(
                date = date,
                relativeDate = relativeDate,
                totalAmount = groupTotal,
                expenses =
                    sortedExpenses.map { expense ->
                      toExpenseUiModel(expense, categoriesMap, timeZone)
                    },
            )
          }

  private fun classifyRelativeDate(date: CalendarDate, today: CalendarDate): AnalyticsRelativeDate {
    if (date.year == today.year && date.month == today.month && date.day == today.day) {
      return AnalyticsRelativeDate.TODAY
    }
    val yesterday = activeCalendar.addDays(today, -1)
    return if (
        date.year == yesterday.year && date.month == yesterday.month && date.day == yesterday.day
    ) {
      AnalyticsRelativeDate.YESTERDAY
    } else {
      AnalyticsRelativeDate.OTHER
    }
  }

  private fun toExpenseUiModel(
      expense: ExpenseEntity,
      categoriesMap: Map<Long, CategoryEntity>,
      timeZone: TimeZone,
  ): AnalyticsExpenseUiModel {
    val localTime = expense.createdAt.toLocalDateTime(timeZone)
    val hour = localTime.hour.toString().padStart(2, '0')
    val minute = localTime.minute.toString().padStart(2, '0')
    val category = categoriesMap[expense.categoryId]
    return AnalyticsExpenseUiModel(
        id = expense.id,
        amount = expense.amount,
        description = expense.description,
        categoryName = category?.name,
        categoryIcon = category?.icon,
        categoryColor = category?.color,
        formattedTime = localizeDigits("$hour:$minute", appLanguage),
        createdAt = expense.createdAt,
    )
  }
}

/** A half-open calendar range: [start] inclusive, [endExclusive) exclusive. */
private data class PeriodRange(
    val start: CalendarDate,
    val endExclusive: CalendarDate,
)

class DefaultAnalyticsComponentFactory(
    private val expenseRepository: ExpenseRepository,
    private val categoryRepository: CategoryRepository,
    private val userSettingsRepository: UserSettingsRepository,
) : AnalyticsComponentFactory {
  override fun create(
      cContext: CContext,
      onExpenseClick: (Long) -> Unit,
  ): AnalyticsComponent =
      DefaultAnalyticsComponent(
          cContext = cContext,
          expenseRepository = expenseRepository,
          categoryRepository = categoryRepository,
          userSettingsRepository = userSettingsRepository,
          onExpenseClick = onExpenseClick,
      )
}

object FakeAnalyticsExpenseUiModelFactory {
  fun create(
      id: Long = 1,
      amount: Long = 50_000,
      description: String = "Coffee",
      categoryName: String? = "Cafe",
      createdAt: Instant = Clock.System.now(),
  ): AnalyticsExpenseUiModel =
      AnalyticsExpenseUiModel(
          id = id,
          amount = amount,
          description = description,
          categoryName = categoryName,
          categoryIcon = "local_cafe",
          categoryColor = 0xFF4CAF50,
          formattedTime = "12:30",
          createdAt = createdAt,
      )
}

object FakeAnalyticsDateGroupUiModelFactory {
  @Suppress("MagicNumber")
  fun create(
      date: CalendarDate = CalendarDate(2026, 10, 24, CalendarType.GREGORIAN),
      relativeDate: AnalyticsRelativeDate = AnalyticsRelativeDate.TODAY,
      totalAmount: Long = 50_000,
      expenses: List<AnalyticsExpenseUiModel> = listOf(FakeAnalyticsExpenseUiModelFactory.create()),
  ): AnalyticsDateGroupUiModel =
      AnalyticsDateGroupUiModel(
          date = date,
          relativeDate = relativeDate,
          totalAmount = totalAmount,
          expenses = expenses,
      )
}

object FakeAnalyticsCategorySpendingUiModelFactory {
  fun create(
      categoryId: Long? = 1,
      categoryName: String? = "Cafe",
      amount: Long = 50_000,
      percentage: Int = 100,
  ): AnalyticsCategorySpendingUiModel =
      AnalyticsCategorySpendingUiModel(
          categoryId = categoryId,
          categoryName = categoryName,
          categoryIcon = "local_cafe",
          categoryColor = 0xFF4CAF50,
          amount = amount,
          percentage = percentage,
      )
}

object FakeAnalyticsStateFactory {
  @Suppress("LongParameterList", "MagicNumber")
  fun create(
      calendarType: CalendarType = CalendarType.GREGORIAN,
      periodMode: AnalyticsPeriodMode = AnalyticsPeriodMode.MONTHLY,
      lastDaysWindow: Int = DEFAULT_ANALYTICS_LAST_DAYS_WINDOW,
      periodStart: CalendarDate = CalendarDate(2026, 10, 1, CalendarType.GREGORIAN),
      periodEnd: CalendarDate = CalendarDate(2026, 10, 31, CalendarType.GREGORIAN),
      previousPeriodStart: CalendarDate = CalendarDate(2026, 9, 1, CalendarType.GREGORIAN),
      nextPeriodStart: CalendarDate = CalendarDate(2026, 11, 1, CalendarType.GREGORIAN),
      selectedMonth: Int = 10,
      canNavigateNext: Boolean = false,
      monthlyOutflow: Long = 50_000,
      previousMonthOutflow: Long = 40_000,
      categorySpending: List<AnalyticsCategorySpendingUiModel> =
          listOf(FakeAnalyticsCategorySpendingUiModelFactory.create()),
      dateGroups: List<AnalyticsDateGroupUiModel> =
          listOf(FakeAnalyticsDateGroupUiModelFactory.create()),
  ): AnalyticsState {
    return AnalyticsState(
        calendarType = calendarType,
        periodMode = periodMode,
        lastDaysWindow = lastDaysWindow,
        periodStart = periodStart,
        periodEnd = periodEnd,
        previousPeriodStart = previousPeriodStart,
        nextPeriodStart = nextPeriodStart,
        selectedMonth = selectedMonth,
        canNavigateNext = canNavigateNext,
        monthlyOutflow = monthlyOutflow,
        previousMonthOutflow = previousMonthOutflow,
        categorySpending = categorySpending,
        dateGroups = dateGroups,
        isLoading = false,
    )
  }
}

@Fake
class FakeAnalyticsComponent(
    initialState: AnalyticsState = FakeAnalyticsStateFactory.create(),
    private val onExpenseClick: (Long) -> Unit = {},
) : AnalyticsComponent {
  private val _state = MutableValue(initialState)
  override val state: Value<AnalyticsState> = _state

  override fun onPreviousPeriodClicked() {}

  override fun onNextPeriodClicked() {}

  override fun onPeriodModeSelected(mode: AnalyticsPeriodMode, lastDaysWindow: Int) {}

  override fun onExpenseClicked(id: Long) {
    onExpenseClick(id)
  }
}

class FakeAnalyticsComponentFactory : AnalyticsComponentFactory {
  override fun create(
      cContext: CContext,
      onExpenseClick: (Long) -> Unit,
  ): AnalyticsComponent =
      FakeAnalyticsComponent(
          onExpenseClick = onExpenseClick,
      )
}
