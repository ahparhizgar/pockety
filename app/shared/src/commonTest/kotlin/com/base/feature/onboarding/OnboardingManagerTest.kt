package com.base.feature.onboarding

import com.base.db.FakeCandidateExpenseEntityFactory
import com.base.db.FakeCandidateExpenseRepository
import com.base.db.FakeExpenseFactory
import com.base.db.FakeExpenseRepository
import com.base.feature.settings.FakeUserSettingsRepository
import com.base.onboarding.CoachMark
import com.base.onboarding.CoachMarkAction
import com.base.onboarding.DefaultOnboardingManager
import com.base.onboarding.InitialOnboardingStep
import com.base.onboarding.NoOpOnboardingAnalytics
import com.base.onboarding.OnboardingBranch
import com.base.onboarding.OnboardingStatus
import com.base.onboarding.OnboardingSurface
import com.base.onboarding.PersistedOnboardingState
import com.base.onboarding.SecondaryTutorial
import com.base.onboarding.TutorialState
import com.base.permission.FakePermissionController
import com.base.testValue
import com.base.util.MainDispatcherExtension
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher

class OnboardingManagerTest : BehaviorSpec() {
  init {
    extensions(MainDispatcherExtension())

    Given("a brand-new user without SMS permission or expenses") {
      val settings by testValue { FakeUserSettingsRepository() }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository = FakeCandidateExpenseRepository(),
                expenseRepository = FakeExpenseRepository(),
                permissionController = FakePermissionController(),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the manager starts") {
        beforeEach { testCoroutineScheduler.advanceUntilIdle() }

        Then("the initial onboarding starts at SMS discovery") {
          settings.onboardingState.first().status shouldBe OnboardingStatus.IN_PROGRESS
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.SMS_DISCOVERY)
        }
      }

      When("the user skips the SMS step") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onCoachMarkAction(CoachMarkAction.SKIP)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the branch becomes manual and the add-expense step shows") {
          settings.onboardingState.first().branch shouldBe OnboardingBranch.MANUAL
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.MANUAL_ADD)
        }
      }

      When("the user dismisses the onboarding") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onCoachMarkAction(CoachMarkAction.DISMISS)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the onboarding is dismissed and no coach mark shows") {
          settings.onboardingState.first().status shouldBe OnboardingStatus.DISMISSED
          manager.coachMark.value shouldBe null
        }
      }
    }

    Given("an existing user who already has expenses") {
      val settings by testValue { FakeUserSettingsRepository() }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository = FakeCandidateExpenseRepository(),
                expenseRepository =
                    FakeExpenseRepository(
                        initialExpenses = FakeExpenseFactory.createList(2),
                    ),
                permissionController = FakePermissionController(),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the manager starts") {
        beforeEach { testCoroutineScheduler.advanceUntilIdle() }

        Then("the initial onboarding is silently completed and never shows") {
          settings.onboardingState.first().status shouldBe OnboardingStatus.COMPLETED
          manager.coachMark.value shouldBe null
        }
      }
    }

    Given("a new user with SMS permission and a pending detected expense") {
      val settings by testValue { FakeUserSettingsRepository() }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository =
                    FakeCandidateExpenseRepository(
                        initialCandidates = FakeCandidateExpenseEntityFactory.createList(1),
                    ),
                expenseRepository = FakeExpenseRepository(),
                permissionController = FakePermissionController(initialSmsPermissionGranted = true),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the user is on the home screen") {
        beforeEach { testCoroutineScheduler.advanceUntilIdle() }

        Then("the guide points at the undecided expenses banner") {
          manager.coachMark.value shouldBe
              CoachMark.Initial(InitialOnboardingStep.SMS_GUIDE_TO_INBOX)
        }
      }

      When("the user opens the inbox") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.INBOX)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the review step points at the candidate register button") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.SMS_REVIEW)
        }
      }

      When("the SMS expense form opens prefilled") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.onAddExpensePrefilled()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the amount step is skipped and categorization shows") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.CATEGORIZE)
        }
      }
    }

    Given("a user registering an expense manually") {
      val settings by testValue {
        FakeUserSettingsRepository(
            initialOnboardingState =
                PersistedOnboardingState(
                    status = OnboardingStatus.IN_PROGRESS,
                    branch = OnboardingBranch.MANUAL,
                ),
        )
      }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository = FakeCandidateExpenseRepository(),
                expenseRepository = FakeExpenseRepository(),
                permissionController = FakePermissionController(),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the add expense form opens") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the amount step shows") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.ENTER_AMOUNT)
        }
      }

      When("a valid amount is entered") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.onAmountValidityChanged(true)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the categorization step shows") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.CATEGORIZE)
        }
      }

      When("the category selector is opened") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.onAmountValidityChanged(true)
          manager.onCategorySelectorOpened()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the save step shows") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.SAVE)
        }
      }

      When("the flow is cancelled") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.popOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.onAddExpenseFlowFinished(completed = false)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the onboarding stays in progress at the manual add step") {
          settings.onboardingState.first().status shouldBe OnboardingStatus.IN_PROGRESS
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.MANUAL_ADD)
        }
      }

      When("the expense is saved and the flow completes") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.onAmountValidityChanged(true)
          manager.popOverlaySurface(OnboardingSurface.ADD_EXPENSE)
          manager.onAddExpenseFlowFinished(completed = true)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the value step shows on the home screen") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.VALUE)
        }
      }

      When("the value step is confirmed") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onAddExpenseFlowFinished(completed = true)
          testCoroutineScheduler.advanceUntilIdle()
          manager.onCoachMarkAction(CoachMarkAction.CONFIRM)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the initial onboarding is completed and nothing shows") {
          settings.onboardingState.first().status shouldBe OnboardingStatus.COMPLETED
          settings.onboardingState.first().valuePending shouldBe false
          manager.coachMark.value shouldBe null
        }
      }
    }

    Given("a user whose initial onboarding is finished") {
      val settings by testValue {
        FakeUserSettingsRepository(
            initialOnboardingState =
                PersistedOnboardingState(status = OnboardingStatus.COMPLETED),
        )
      }
      val expenseRepository by testValue {
        FakeExpenseRepository(initialExpenses = FakeExpenseFactory.createList(3))
      }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository = FakeCandidateExpenseRepository(),
                expenseRepository = expenseRepository,
                permissionController = FakePermissionController(),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the user visits the pockets tab") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onMainSurfaceChanged(OnboardingSurface.MAIN_POCKETS)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the pockets tutorial shows") {
          manager.coachMark.value shouldBe CoachMark.Secondary(SecondaryTutorial.POCKETS)
        }
      }

      When("the pockets tutorial is confirmed") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onMainSurfaceChanged(OnboardingSurface.MAIN_POCKETS)
          testCoroutineScheduler.advanceUntilIdle()
          manager.onCoachMarkAction(CoachMarkAction.CONFIRM)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("it is persisted as completed and never shows again") {
          settings.onboardingState.first().pocketsTutorialState shouldBe TutorialState.COMPLETED
          manager.coachMark.value shouldBe null
        }
      }

      When("the user visits analytics in the same session after pockets was shown") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onMainSurfaceChanged(OnboardingSurface.MAIN_POCKETS)
          testCoroutineScheduler.advanceUntilIdle()
          manager.onCoachMarkAction(CoachMarkAction.CONFIRM)
          manager.onMainSurfaceChanged(OnboardingSurface.MAIN_ANALYTICS)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("no second tutorial is pushed in the same session") {
          manager.coachMark.value shouldBe null
        }
      }
    }

    Given("a user with enough expenses in a fresh session") {
      val settings by testValue {
        FakeUserSettingsRepository(
            initialOnboardingState =
                PersistedOnboardingState(status = OnboardingStatus.COMPLETED),
        )
      }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository = FakeCandidateExpenseRepository(),
                expenseRepository =
                    FakeExpenseRepository(
                        initialExpenses = FakeExpenseFactory.createList(3),
                    ),
                permissionController = FakePermissionController(),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the user visits analytics") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.onMainSurfaceChanged(OnboardingSurface.MAIN_ANALYTICS)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the analytics tutorial shows") {
          manager.coachMark.value shouldBe CoachMark.Secondary(SecondaryTutorial.ANALYTICS)
        }
      }

      When("the user opens the category selection") {
        beforeEach {
          testCoroutineScheduler.advanceUntilIdle()
          manager.pushOverlaySurface(OnboardingSurface.CATEGORY_SELECTION)
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the categories tutorial shows") {
          manager.coachMark.value shouldBe CoachMark.Secondary(SecondaryTutorial.CATEGORIES)
        }
      }
    }

    Given("an interrupted onboarding resumed after a restart") {
      val settings by testValue {
        FakeUserSettingsRepository(
            initialOnboardingState =
                PersistedOnboardingState(
                    status = OnboardingStatus.IN_PROGRESS,
                    branch = OnboardingBranch.MANUAL,
                ),
        )
      }
      val manager by testValue {
        DefaultOnboardingManager(
                userSettingsRepository = settings,
                candidateExpenseRepository = FakeCandidateExpenseRepository(),
                expenseRepository = FakeExpenseRepository(),
                permissionController = FakePermissionController(),
                analytics = NoOpOnboardingAnalytics(),
                scope = CoroutineScope(StandardTestDispatcher(testCoroutineScheduler)),
            )
            .also { it.start() }
      }

      When("the manager starts") {
        beforeEach { testCoroutineScheduler.advanceUntilIdle() }

        Then("the step is re-derived from the persisted branch") {
          manager.coachMark.value shouldBe CoachMark.Initial(InitialOnboardingStep.MANUAL_ADD)
        }
      }
    }
  }
}
