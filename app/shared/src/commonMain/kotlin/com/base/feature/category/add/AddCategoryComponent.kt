package com.base.feature.category.add

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.base.Fake
import com.base.component.CContext
import com.base.component.componentScope
import com.base.db.CategoryEntity
import com.base.db.CategoryRepository
import com.base.usermessage.UiString
import kotlin.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pockety.app.shared.generated.resources.Res
import pockety.app.shared.generated.resources.error_empty_category_name

data class AddCategoryState(
    val nameText: String = "",
    val nameError: UiString? = null,
    val selectedColor: Long = 0xFFE57373,
    val selectedIcon: String = "restaurant",
    val isSaving: Boolean = false,
    val isEditing: Boolean = false,
)

interface AddCategoryComponent {
  val state: Value<AddCategoryState>

  fun onNameChanged(name: String)

  fun onColorSelected(color: Long)

  fun onIconSelected(icon: String)

  fun onSaveClicked(): Job

  fun onBackClicked()
}

interface AddCategoryComponentFactory {
  fun create(
      cContext: CContext,
      onCompleted: (CategoryEntity) -> Unit = {},
      onCancelled: () -> Unit,
  ): AddCategoryComponent

  /** Creates the component in edit mode for the category with [categoryId]. */
  fun create(
      cContext: CContext,
      categoryId: Long,
      onCompleted: (CategoryEntity) -> Unit = {},
      onCancelled: () -> Unit,
  ): AddCategoryComponent
}

class DefaultAddCategoryComponent(
    cContext: CContext,
    private val categoryRepository: CategoryRepository,
    private val onCompleted: (CategoryEntity) -> Unit,
    private val onCancelled: () -> Unit,
    private val editingCategoryId: Long? = null,
) : AddCategoryComponent, CContext by cContext {
  private val scope = componentScope()
  private val _state = MutableValue(AddCategoryState())
  override val state: Value<AddCategoryState> = _state

  init {
    if (editingCategoryId != null) {
      scope.launch {
        val category =
            categoryRepository.observeCategories().first().firstOrNull {
              it.id == editingCategoryId
            }
        if (category == null) {
          onCancelled()
        } else {
          _state.update {
            it.copy(
                nameText = category.name,
                selectedColor = category.color,
                selectedIcon = category.icon,
                isEditing = true,
            )
          }
        }
      }
    }
  }

  override fun onNameChanged(name: String) {
    _state.update {
      it.copy(
          nameText = name,
          nameError = null,
      )
    }
  }

  override fun onColorSelected(color: Long) {
    _state.update { it.copy(selectedColor = color) }
  }

  override fun onIconSelected(icon: String) {
    _state.update { it.copy(selectedIcon = icon) }
  }

  override fun onSaveClicked(): Job = scope.launch {
    val currentState = _state.value
    val trimmedName = currentState.nameText.trim()
    if (trimmedName.isEmpty()) {
      _state.update { it.copy(nameError = UiString(Res.string.error_empty_category_name)) }
      return@launch
    }

    _state.update { it.copy(isSaving = true) }
    try {
      if (editingCategoryId != null) {
        categoryRepository.updateCategory(
            id = editingCategoryId,
            name = trimmedName,
            icon = currentState.selectedIcon,
            color = currentState.selectedColor,
        )
        val updatedCategory =
            categoryRepository.observeCategories().first().firstOrNull {
              it.id == editingCategoryId
            }
        if (updatedCategory != null) onCompleted(updatedCategory)
      } else {
        val newId =
            categoryRepository.addCategory(
                name = trimmedName,
                icon = currentState.selectedIcon,
                color = currentState.selectedColor,
            )
        val createdCategory =
            categoryRepository.observeCategories().first().firstOrNull { it.id == newId }
                ?: CategoryEntity(
                    id = newId,
                    name = trimmedName,
                    icon = currentState.selectedIcon,
                    color = currentState.selectedColor,
                    createdAt = Clock.System.now(),
                    sortOrder = 0,
                )
        onCompleted(createdCategory)
      }
    } finally {
      _state.update { it.copy(isSaving = false) }
    }
  }

  override fun onBackClicked() {
    onCancelled()
  }
}

class DefaultAddCategoryComponentFactory(
    private val categoryRepository: CategoryRepository,
) : AddCategoryComponentFactory {
  override fun create(
      cContext: CContext,
      onCompleted: (CategoryEntity) -> Unit,
      onCancelled: () -> Unit,
  ): AddCategoryComponent =
      DefaultAddCategoryComponent(
          cContext = cContext,
          categoryRepository = categoryRepository,
          onCompleted = onCompleted,
          onCancelled = onCancelled,
      )

  override fun create(
      cContext: CContext,
      categoryId: Long,
      onCompleted: (CategoryEntity) -> Unit,
      onCancelled: () -> Unit,
  ): AddCategoryComponent =
      DefaultAddCategoryComponent(
          cContext = cContext,
          categoryRepository = categoryRepository,
          onCompleted = onCompleted,
          onCancelled = onCancelled,
          editingCategoryId = categoryId,
      )
}

@Fake
class FakeAddCategoryComponent(
    initialState: AddCategoryState = AddCategoryState(),
) : AddCategoryComponent {
  private val _state = MutableValue(initialState)
  override val state: Value<AddCategoryState> = _state

  override fun onNameChanged(name: String) {
    _state.update { it.copy(nameText = name) }
  }

  override fun onColorSelected(color: Long) {
    _state.update { it.copy(selectedColor = color) }
  }

  override fun onIconSelected(icon: String) {
    _state.update { it.copy(selectedIcon = icon) }
  }

  override fun onSaveClicked(): Job = Job().apply { complete() }

  override fun onBackClicked() {}
}

@Fake
class FakeAddCategoryComponentFactory : AddCategoryComponentFactory {
  override fun create(
      cContext: CContext,
      onCompleted: (CategoryEntity) -> Unit,
      onCancelled: () -> Unit,
  ): AddCategoryComponent = FakeAddCategoryComponent()

  override fun create(
      cContext: CContext,
      categoryId: Long,
      onCompleted: (CategoryEntity) -> Unit,
      onCancelled: () -> Unit,
  ): AddCategoryComponent = FakeAddCategoryComponent(AddCategoryState(isEditing = true))
}
