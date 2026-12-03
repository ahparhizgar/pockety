package com.base.onboarding

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.LayoutCoordinates
import com.base.Fake
import com.base.db.CandidateExpenseRepository
import com.base.db.ExpenseRepository
import com.base.feature.settings.UserSettingsRepository
import com.base.permission.PermissionController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lifecycle of the initial (first-expense) onboarding flow. */
enum class OnboardingStatus {
  NOT_STARTED,
  IN_PROGRESS,
  COMPLETED,
  DISMISSED,
}

/** Which path the initial flow is on: undecided yet, the SMS path, or manual entry. */
enum class OnboardingBranch {
  NONE,
  SMS,
  MANUAL,
}

/** Lifecycle of an independent secondary tutorial. */
enum class TutorialState {
  NOT_SHOWN,
  COMPLETED,
  DISMISSED,
}

/** Which surface of the app is currently in front of the user. */
enum class OnboardingSurface {
  MAIN_HOME,
  MAIN_POCKETS,
  MAIN_ANALYTICS,
  MAIN_OTHER,
  INBOX,
  ADD_EXPENSE,
  CATEGORY_SELECTION,
}

/** Stable identifiers for the UI elements a coach mark can point at. */
enum class OnboardingTargetId {
  SMS_BANNER,
  UNDECIDED_BANNER,
  CANDIDATE_OPEN,
  ADD_EXPENSE_FAB,
  AMOUNT_FIELD,
  CATEGORY_CARD,
  SAVE_BUTTON,
  MONTHLY_SUMMARY,
  ADD_POCKET_BUTTON,
  ANALYTICS_SUMMARY,
  CREATE_CATEGORY_BUTTON,
}

/**
 * Steps of the initial onboarding. Each step points at a real, interactive UI element and advances
 * only when the user performs the real action; there is deliberately no "Next" button. Only the SMS
 * steps are skippable (SMS is an optional feature); every step can dismiss the whole onboarding.
 */
enum class InitialOnboardingStep(
    val target: OnboardingTargetId,
    val canSkipStep: Boolean,
) {
  SMS_DISCOVERY(OnboardingTargetId.SMS_BANNER, canSkipStep = true),
  SMS_GUIDE_TO_INBOX(OnboardingTargetId.UNDECIDED_BANNER, canSkipStep = true),
  SMS_REVIEW(OnboardingTargetId.CANDIDATE_OPEN, canSkipStep = true),
  MANUAL_ADD(OnboardingTargetId.ADD_EXPENSE_FAB, canSkipStep = false),
  ENTER_AMOUNT(OnboardingTargetId.AMOUNT_FIELD, canSkipStep = false),
  CATEGORIZE(OnboardingTargetId.CATEGORY_CARD, canSkipStep = false),
  SAVE(OnboardingTargetId.SAVE_BUTTON, canSkipStep = false),
  VALUE(OnboardingTargetId.MONTHLY_SUMMARY, canSkipStep = false),
}

/** Independent contextual tutorials for secondary features, each with its own persisted state. */
enum class SecondaryTutorial(
    val target: OnboardingTargetId,
) {
  POCKETS(OnboardingTargetId.ADD_POCKET_BUTTON),
  ANALYTICS(OnboardingTargetId.ANALYTICS_SUMMARY),
  CATEGORIES(OnboardingTargetId.CREATE_CATEGORY_BUTTON),
}

/** The single coach mark that may be visible right now; never more than one at a time. */
sealed interface CoachMark {
  data class Initial(val step: InitialOnboardingStep) : CoachMark

  data class Secondary(val tutorial: SecondaryTutorial) : CoachMark
}

/**
 * Analytics hooks for onboarding. Events never carry SMS content, amounts, or other financial data.
 * The app currently has no analytics backend, so the bound implementation is a no-op; the hooks
 * exist so a backend can be attached later without touching the flow logic.
 */
interface OnboardingAnalytics {
  fun onboardingStarted()

  fun stepShown(step: String)

  fun stepCompleted(step: String)

  fun stepSkipped(step: String)

  fun smsPermissionResult(granted: Boolean)

  fun firstExpenseRegistered()

  fun initialOnboardingCompleted()

  fun onboardingDismissed()
}

class NoOpOnboardingAnalytics : OnboardingAnalytics {
  override fun onboardingStarted() = Unit

  override fun stepShown(step: String) = Unit

  override fun stepCompleted(step: String) = Unit

  override fun stepSkipped(step: String) = Unit

  override fun smsPermissionResult(granted: Boolean) = Unit

  override fun firstExpenseRegistered() = Unit

  override fun initialOnboardingCompleted() = Unit

  override fun onboardingDismissed() = Unit
}

/** The actions a coach mark offers: skip an optional step, dismiss, or confirm a final step. */
enum class CoachMarkAction {
  SKIP,
  DISMISS,
  CONFIRM,
}

/** Everything about onboarding that survives an app restart, persisted as one snapshot. */
data class PersistedOnboardingState(
    val status: OnboardingStatus = OnboardingStatus.NOT_STARTED,
    val branch: OnboardingBranch = OnboardingBranch.NONE,
    val valuePending: Boolean = false,
    val pocketsTutorialState: TutorialState = TutorialState.NOT_SHOWN,
    val analyticsTutorialState: TutorialState = TutorialState.NOT_SHOWN,
    val categoriesTutorialState: TutorialState = TutorialState.NOT_SHOWN,
)

/**
 * Coordinates every onboarding tutorial: derives the current coach mark from persisted tutorial
 * states and live application state (permission, pending SMS candidates, expense count, current
 * surface), and applies the user's skip/dismiss/confirm actions. Rendering lives in the overlay;
 * this type contains only state and rules.
 */
interface OnboardingManager {
  val coachMark: StateFlow<CoachMark?>

  /** Live layout coordinates of every registered target; absent when not on screen. */
  val targetCoordinates: Map<OnboardingTargetId, LayoutCoordinates>

  /** Registers a target's layout coordinates while it is on screen; null when it leaves. */
  fun setTargetCoordinates(id: OnboardingTargetId, coordinates: LayoutCoordinates?)

  /** Starts state collection and evaluates eligibility. Called once by the root component. */
  fun start()

  fun onMainSurfaceChanged(surface: OnboardingSurface)

  /** A full-screen flow (inbox, add expense, category selection) opened on top of the main tabs. */
  fun pushOverlaySurface(surface: OnboardingSurface)

  /** A previously pushed overlay surface closed; the one below it becomes current again. */
  fun popOverlaySurface(surface: OnboardingSurface)

  /** The add-expense form opened with an amount prefilled from an SMS candidate. */
  fun onAddExpensePrefilled()

  fun onAmountValidityChanged(valid: Boolean)

  fun onCategorySelectorOpened()

  /** The add-expense flow closed; completed is true only when an expense was actually saved. */
  fun onAddExpenseFlowFinished(completed: Boolean)

  /** Applies a coach mark action (skip an optional step, dismiss, or confirm a final step). */
  fun onCoachMarkAction(action: CoachMarkAction)
}

private enum class AddExpenseStep {
  ENTER_AMOUNT,
  CATEGORIZE,
  SAVE,
}

private data class OnboardingInputs(
    val started: Boolean = false,
    val statusLoaded: Boolean = false,
    val expensesLoaded: Boolean = false,
    val status: OnboardingStatus = OnboardingStatus.NOT_STARTED,
    val branch: OnboardingBranch = OnboardingBranch.NONE,
    val valuePending: Boolean = false,
    val pocketsState: TutorialState = TutorialState.NOT_SHOWN,
    val analyticsState: TutorialState = TutorialState.NOT_SHOWN,
    val categoriesState: TutorialState = TutorialState.NOT_SHOWN,
    val pendingCandidates: Int = 0,
    val expenseCount: Int = 0,
    val smsPermissionGranted: Boolean = false,
    val mainSurface: OnboardingSurface = OnboardingSurface.MAIN_HOME,
    val overlaySurfaces: List<OnboardingSurface> = emptyList(),
    val addExpenseStep: AddExpenseStep = AddExpenseStep.ENTER_AMOUNT,
    val secondaryShownThisSession: Boolean = false,
    val activeSecondary: SecondaryTutorial? = null,
) {
  val surface: OnboardingSurface
    get() = overlaySurfaces.lastOrNull() ?: mainSurface
}

class DefaultOnboardingManager(
    private val userSettingsRepository: UserSettingsRepository,
    private val candidateExpenseRepository: CandidateExpenseRepository,
    private val expenseRepository: ExpenseRepository,
    private val permissionController: PermissionController,
    private val analytics: OnboardingAnalytics,
    private val scope: CoroutineScope,
) : OnboardingManager {

  private val inputs = MutableStateFlow(OnboardingInputs())

  private val _coachMark = MutableStateFlow<CoachMark?>(null)
  override val coachMark: StateFlow<CoachMark?> = _coachMark.asStateFlow()

  override val targetCoordinates: MutableMap<OnboardingTargetId, LayoutCoordinates> =
      mutableStateMapOf()

  private var eligibilityHandled = false

  private val persistMutex = Mutex()

  override fun setTargetCoordinates(id: OnboardingTargetId, coordinates: LayoutCoordinates?) {
    if (coordinates == null) {
      targetCoordinates.remove(id)
    } else {
      targetCoordinates[id] = coordinates
    }
  }

  override fun start() {
    if (inputs.value.started) {
      return
    }
    inputs.update { it.copy(started = true) }
    scope.launch {
      userSettingsRepository.onboardingState.collect { state ->
        update {
          copy(
              status = state.status,
              branch = state.branch,
              valuePending = state.valuePending,
              pocketsState = state.pocketsTutorialState,
              analyticsState = state.analyticsTutorialState,
              categoriesState = state.categoriesTutorialState,
              statusLoaded = true,
          )
        }
      }
    }
    scope.launch {
      candidateExpenseRepository.observePendingCandidates().collect { candidates ->
        update { copy(pendingCandidates = candidates.size) }
      }
    }
    scope.launch {
      expenseRepository.observeExpenses().collect { expenses ->
        update { copy(expenseCount = expenses.size, expensesLoaded = true) }
      }
    }
    scope.launch {
      permissionController.isSmsPermissionGranted.collect { granted ->
        update { copy(smsPermissionGranted = granted) }
      }
    }
    scope.launch { inputs.collect { current -> onInputsChanged(current) } }
  }

  /** Writes the persisted snapshot with one field changed, serialized against other writes. */
  private fun persist(transform: (PersistedOnboardingState) -> PersistedOnboardingState) {
    scope.launch {
      persistMutex.withLock {
        userSettingsRepository.setOnboardingState(transform(inputs.value.toPersistedState()))
      }
    }
  }

  private fun OnboardingInputs.toPersistedState(): PersistedOnboardingState =
      PersistedOnboardingState(
          status = status,
          branch = branch,
          valuePending = valuePending,
          pocketsTutorialState = pocketsState,
          analyticsTutorialState = analyticsState,
          categoriesTutorialState = categoriesState,
      )

  private fun update(transform: OnboardingInputs.() -> OnboardingInputs) {
    inputs.update(transform)
  }

  private fun onInputsChanged(current: OnboardingInputs) {
    handleEligibility(current)
    val next = deriveCoachMark(current)
    if (next != _coachMark.value) {
      _coachMark.value = next
      onCoachMarkChanged(next)
    }
  }

  /**
   * A brand-new user (no expenses) starts the initial onboarding; someone who already has expenses
   * is an existing user and is never forced through it.
   */
  private fun handleEligibility(current: OnboardingInputs) {
    if (eligibilityHandled || !current.statusLoaded || !current.expensesLoaded) {
      return
    }
    if (current.status != OnboardingStatus.NOT_STARTED) {
      return
    }
    eligibilityHandled = true
    if (current.expenseCount > 0) {
      persist { it.copy(status = OnboardingStatus.COMPLETED) }
    } else {
      persist { it.copy(status = OnboardingStatus.IN_PROGRESS) }
      analytics.onboardingStarted()
    }
  }

  private fun onCoachMarkChanged(next: CoachMark?) {
    when (next) {
      is CoachMark.Initial -> analytics.stepShown(next.step.name)
      is CoachMark.Secondary -> {
        analytics.stepShown(next.tutorial.name)
        if (inputs.value.activeSecondary != next.tutorial) {
          update { copy(activeSecondary = next.tutorial, secondaryShownThisSession = true) }
        }
      }
      null -> Unit
    }
  }

  private fun deriveCoachMark(current: OnboardingInputs): CoachMark? {
    val initial = deriveInitialStep(current)
    return when {
      initial != null -> CoachMark.Initial(initial)
      else -> deriveSecondaryTutorial(current)?.let { CoachMark.Secondary(it) }
    }
  }

  private fun deriveInitialStep(current: OnboardingInputs): InitialOnboardingStep? =
      when {
        current.status != OnboardingStatus.IN_PROGRESS -> null
        current.valuePending ->
            if (current.surface == OnboardingSurface.MAIN_HOME) {
              InitialOnboardingStep.VALUE
            } else {
              null
            }
        else -> deriveStepForSurface(current)
      }

  private fun deriveStepForSurface(current: OnboardingInputs): InitialOnboardingStep? =
      when (current.surface) {
        OnboardingSurface.ADD_EXPENSE ->
            when (current.addExpenseStep) {
              AddExpenseStep.ENTER_AMOUNT -> InitialOnboardingStep.ENTER_AMOUNT
              AddExpenseStep.CATEGORIZE -> InitialOnboardingStep.CATEGORIZE
              AddExpenseStep.SAVE -> InitialOnboardingStep.SAVE
            }
        OnboardingSurface.INBOX ->
            if (current.branch == OnboardingBranch.MANUAL) {
              null
            } else {
              InitialOnboardingStep.SMS_REVIEW
            }
        OnboardingSurface.MAIN_HOME -> deriveHomeStep(current)
        else -> null
      }

  private fun deriveHomeStep(current: OnboardingInputs): InitialOnboardingStep =
      when {
        current.branch == OnboardingBranch.MANUAL -> InitialOnboardingStep.MANUAL_ADD
        !current.smsPermissionGranted -> InitialOnboardingStep.SMS_DISCOVERY
        current.pendingCandidates > 0 -> InitialOnboardingStep.SMS_GUIDE_TO_INBOX
        else -> InitialOnboardingStep.MANUAL_ADD
      }

  private fun deriveSecondaryTutorial(current: OnboardingInputs): SecondaryTutorial? {
    val candidate =
        when {
          current.status == OnboardingStatus.IN_PROGRESS -> null
          current.surface == OnboardingSurface.MAIN_POCKETS &&
              current.pocketsState == TutorialState.NOT_SHOWN -> SecondaryTutorial.POCKETS
          current.surface == OnboardingSurface.MAIN_ANALYTICS &&
              current.analyticsState == TutorialState.NOT_SHOWN &&
              current.expenseCount >= ANALYTICS_MIN_EXPENSES -> SecondaryTutorial.ANALYTICS
          current.surface == OnboardingSurface.CATEGORY_SELECTION &&
              current.categoriesState == TutorialState.NOT_SHOWN -> SecondaryTutorial.CATEGORIES
          else -> null
        }
    return if (candidate == null || current.activeSecondary == candidate) {
      candidate
    } else if (current.secondaryShownThisSession) {
      null
    } else {
      candidate
    }
  }

  override fun onMainSurfaceChanged(surface: OnboardingSurface) {
    update { copy(mainSurface = surface) }
  }

  override fun pushOverlaySurface(surface: OnboardingSurface) {
    update { copy(overlaySurfaces = overlaySurfaces + surface) }
  }

  override fun popOverlaySurface(surface: OnboardingSurface) {
    update { copy(overlaySurfaces = overlaySurfaces.dropLastWhile { it != surface }.dropLast(1)) }
  }

  override fun onAddExpensePrefilled() {
    update { copy(addExpenseStep = AddExpenseStep.CATEGORIZE) }
  }

  override fun onAmountValidityChanged(valid: Boolean) {
    if (valid && inputs.value.addExpenseStep == AddExpenseStep.ENTER_AMOUNT) {
      update { copy(addExpenseStep = AddExpenseStep.CATEGORIZE) }
      analytics.stepCompleted(InitialOnboardingStep.ENTER_AMOUNT.name)
    }
  }

  override fun onCategorySelectorOpened() {
    if (inputs.value.addExpenseStep == AddExpenseStep.CATEGORIZE) {
      update { copy(addExpenseStep = AddExpenseStep.SAVE) }
      analytics.stepCompleted(InitialOnboardingStep.CATEGORIZE.name)
    }
  }

  override fun onAddExpenseFlowFinished(completed: Boolean) {
    update { copy(addExpenseStep = AddExpenseStep.ENTER_AMOUNT) }
    if (completed && inputs.value.status == OnboardingStatus.IN_PROGRESS) {
      analytics.firstExpenseRegistered()
      persist { it.copy(valuePending = true) }
    }
  }

  override fun onCoachMarkAction(action: CoachMarkAction) {
    when (action) {
      CoachMarkAction.SKIP -> skipCurrentStep()
      CoachMarkAction.DISMISS -> dismissCurrent()
      CoachMarkAction.CONFIRM -> confirmCurrent()
    }
  }

  private fun skipCurrentStep() {
    when (val current = _coachMark.value) {
      is CoachMark.Initial -> {
        if (current.step.canSkipStep) {
          analytics.stepSkipped(current.step.name)
          persist { it.copy(branch = OnboardingBranch.MANUAL) }
        }
      }
      is CoachMark.Secondary -> dismissCurrent()
      null -> Unit
    }
  }

  private fun dismissCurrent() {
    when (val current = _coachMark.value) {
      is CoachMark.Initial -> {
        analytics.onboardingDismissed()
        persist { it.copy(status = OnboardingStatus.DISMISSED) }
      }
      is CoachMark.Secondary -> {
        analytics.stepSkipped(current.tutorial.name)
        persistTutorialState(current.tutorial, TutorialState.DISMISSED)
      }
      null -> Unit
    }
  }

  private fun confirmCurrent() {
    when (val current = _coachMark.value) {
      is CoachMark.Initial -> {
        if (current.step == InitialOnboardingStep.VALUE) {
          analytics.stepCompleted(current.step.name)
          analytics.initialOnboardingCompleted()
          persist { it.copy(valuePending = false, status = OnboardingStatus.COMPLETED) }
        }
      }
      is CoachMark.Secondary -> {
        analytics.stepCompleted(current.tutorial.name)
        persistTutorialState(current.tutorial, TutorialState.COMPLETED)
      }
      null -> Unit
    }
  }

  private fun persistTutorialState(tutorial: SecondaryTutorial, state: TutorialState) {
    update { copy(activeSecondary = null) }
    persist { persisted ->
      when (tutorial) {
        SecondaryTutorial.POCKETS -> persisted.copy(pocketsTutorialState = state)
        SecondaryTutorial.ANALYTICS -> persisted.copy(analyticsTutorialState = state)
        SecondaryTutorial.CATEGORIES -> persisted.copy(categoriesTutorialState = state)
      }
    }
  }

  private companion object {
    /** Analytics guidance appears only once there is meaningful data to analyze. */
    const val ANALYTICS_MIN_EXPENSES = 3
  }
}

@Fake
class FakeOnboardingManager(
    coachMark: CoachMark? = null,
) : OnboardingManager {
  override val coachMark: StateFlow<CoachMark?> = MutableStateFlow(coachMark).asStateFlow()

  override val targetCoordinates: Map<OnboardingTargetId, LayoutCoordinates> = emptyMap()

  override fun setTargetCoordinates(id: OnboardingTargetId, coordinates: LayoutCoordinates?) = Unit

  override fun start() = Unit

  override fun onMainSurfaceChanged(surface: OnboardingSurface) = Unit

  override fun pushOverlaySurface(surface: OnboardingSurface) = Unit

  override fun popOverlaySurface(surface: OnboardingSurface) = Unit

  override fun onAddExpensePrefilled() = Unit

  override fun onAmountValidityChanged(valid: Boolean) = Unit

  override fun onCategorySelectorOpened() = Unit

  override fun onAddExpenseFlowFinished(completed: Boolean) = Unit

  override fun onCoachMarkAction(action: CoachMarkAction) = Unit
}
