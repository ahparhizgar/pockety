package com.base.feature.category.add

import com.base.component.TestCContext
import com.base.db.CategoryEntity
import com.base.db.CategoryRepository
import com.base.testValue
import com.base.util.FakeCallback
import com.base.util.FakeCallback1
import com.base.util.MainDispatcherExtension
import com.base.util.integrationKoin
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first

class AddCategoryTest : BehaviorSpec() {
  init {
    extensions(MainDispatcherExtension())

    Given("AddCategoryComponent") {
      val koin by integrationKoin()
      val completedCallback by testValue { FakeCallback1<CategoryEntity>() }
      val cancelledCallback by testValue { FakeCallback<Unit>() }
      val categoryRepository by testValue { koin.get<CategoryRepository>() }

      val component: AddCategoryComponent by testValue {
        koin
            .get<AddCategoryComponentFactory>()
            .create(
                cContext = TestCContext(),
                onCompleted = completedCallback,
                onCancelled = cancelledCallback,
            )
      }

      When("submitting with an empty category name") {
        beforeEach {
          component.onNameChanged("")
          component.onSaveClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("validation error is shown and category is not saved") {
          val state = component.state.value
          state.nameError.shouldNotBeNull()
          completedCallback.shouldNotBeCalled()

          val categories = categoryRepository.observeCategories().first()
          categories shouldHaveSize 0
        }
      }

      When("submitting with a valid category name, color, and icon") {
        beforeEach {
          component.onNameChanged("Coffee")
          component.onColorSelected(0xFF6F4E37)
          component.onIconSelected("coffee")
          component.onSaveClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("category is saved to repository and onCompleted callback is called") {
          completedCallback.shouldBeCalled()

          val categories = categoryRepository.observeCategories().first()
          categories shouldHaveSize 1
          categories[0].name shouldBe "Coffee"
          categories[0].color shouldBe 0xFF6F4E37
          categories[0].icon shouldBe "coffee"
        }
      }
    }

    Given("AddCategoryComponent in edit mode for an existing category") {
      val koin by integrationKoin()
      val completedCallback by testValue { FakeCallback1<CategoryEntity>() }
      val cancelledCallback by testValue { FakeCallback<Unit>() }
      val categoryRepository by testValue { koin.get<CategoryRepository>() }

      var categoryId: Long by testValue { -1L }

      val component: AddCategoryComponent by testValue {
        koin
            .get<AddCategoryComponentFactory>()
            .create(
                cContext = TestCContext(),
                categoryId = categoryId,
                onCompleted = completedCallback,
                onCancelled = cancelledCallback,
            )
      }

      beforeEach {
        categoryId =
            categoryRepository.addCategory(
                name = "Dining",
                icon = "restaurant",
                color = 0xFFE57373,
            )
        // Accessing the component creates it, which loads the edited category.
        component.state.value
        testCoroutineScheduler.advanceUntilIdle()
      }

      Then("the form is prefilled with the category and marked as editing") {
        val state = component.state.value
        state.isEditing shouldBe true
        state.nameText shouldBe "Dining"
        state.selectedIcon shouldBe "restaurant"
        state.selectedColor shouldBe 0xFFE57373
      }

      When("submitting with a new name") {
        beforeEach {
          component.onNameChanged("Dining Out")
          component.onSaveClicked()
          testCoroutineScheduler.advanceUntilIdle()
        }

        Then("the existing category is updated and onCompleted is called") {
          completedCallback.shouldBeCalled()
          completedCallback.lastValue?.name shouldBe "Dining Out"

          val categories = categoryRepository.observeCategories().first()
          val updated = categories.first { it.id == categoryId }
          updated.name shouldBe "Dining Out"
          updated.icon shouldBe "restaurant"
        }
      }
    }
  }
}
