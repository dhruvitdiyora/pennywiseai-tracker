package com.pennywiseai.tracker.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.core.ApplicationScope
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.repository.CategoryDeletionImpact
import com.pennywiseai.tracker.data.repository.CategoryDeletionResult
import com.pennywiseai.tracker.data.database.entity.builtinKey
import com.pennywiseai.tracker.data.repository.CategoryRepository
import com.pennywiseai.tracker.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
    // The hide/unhide write outlives this screen on purpose — see
    // [toggleCategoryHidden].
    @ApplicationScope private val applicationScope: CoroutineScope
) : ViewModel() {

    // UI State
    private val _uiState = MutableStateFlow(CategoriesUiState())
    val uiState: StateFlow<CategoriesUiState> = _uiState.asStateFlow()

    // Categories list
    val categories: StateFlow<List<CategoryEntity>> = categoryRepository.getAllCategories()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredCategories: StateFlow<List<CategoryEntity>> = combine(
        categories,
        searchQuery
    ) { allCategories, query ->
        filterCategoriesForQuery(allCategories, query)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
    
    // Dialog states
    private val _showAddEditDialog = MutableStateFlow(false)
    val showAddEditDialog: StateFlow<Boolean> = _showAddEditDialog.asStateFlow()

    private val _editingCategory = MutableStateFlow<CategoryEntity?>(null)
    val editingCategory: StateFlow<CategoryEntity?> = _editingCategory.asStateFlow()

    // Snackbar message
    private val _snackbarMessage = MutableStateFlow<UiText?>(null)
    val snackbarMessage: StateFlow<UiText?> = _snackbarMessage.asStateFlow()

    // Why the editor's last save was refused, shown under its name field rather than in a
    // snackbar the open editor would cover (upstream #1592).
    private val _saveError = MutableStateFlow<UiText?>(null)
    val saveError: StateFlow<UiText?> = _saveError.asStateFlow()

    private val _categoryDeletion = MutableStateFlow(CategoryDeletionUiState())
    val categoryDeletion: StateFlow<CategoryDeletionUiState> = _categoryDeletion.asStateFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearchQuery() {
        _searchQuery.value = ""
    }

    fun showAddDialog() {
        _saveError.value = null
        _editingCategory.value = null
        _showAddEditDialog.value = true
    }

    fun showEditDialog(category: CategoryEntity) {
        // Built-ins can be renamed and restyled too (#823); the dialog locks their
        // type and parent, and they still can't be deleted.
        _saveError.value = null
        _editingCategory.value = category
        _showAddEditDialog.value = true
    }

    fun hideDialog() {
        _saveError.value = null
        _showAddEditDialog.value = false
        _editingCategory.value = null
    }

    fun saveCategory(
        name: String,
        color: String,
        isIncome: Boolean,
        icon: String? = null,
        parentId: Long? = null
    ) {
        viewModelScope.launch {
            _saveError.value = null
            try {
                val editingCat = _editingCategory.value

                if (editingCat != null) {
                    // Renaming onto another category's name would merge two
                    // categories' transactions silently; refuse it.
                    val clash = categoryRepository.getCategoryByName(name)
                    if (clash != null && clash.id != editingCat.id) {
                        _saveError.value = UiText.Res(R.string.categories_msg_already_exists, listOf(name))
                        return@launch
                    }
                    categoryRepository.updateCategory(
                        editingCat.copy(
                            name = name,
                            color = color,
                            isIncome = if (editingCat.isSystem) editingCat.isIncome else isIncome,
                            // Pin the built-in's identity before its name changes (#823).
                            systemName = editingCat.builtinKey,
                            icon = icon,
                            parentId = if (editingCat.isSystem) editingCat.parentId else parentId
                        ),
                        previousName = editingCat.name
                    )
                    _snackbarMessage.value = UiText.Res(R.string.categories_msg_updated)
                } else {
                    // Check if category already exists
                    if (categoryRepository.categoryExists(name)) {
                        _saveError.value = UiText.Res(R.string.categories_msg_already_exists, listOf(name))
                        return@launch
                    }

                    // Create new category
                    categoryRepository.createCategory(
                        name = name,
                        color = color,
                        isIncome = isIncome,
                        icon = icon,
                        parentId = parentId
                    )
                    _snackbarMessage.value = UiText.Res(R.string.categories_msg_created)
                }

                hideDialog()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _saveError.value = UiText.Res(R.string.categories_msg_save_error, listOf("${e.message}"))
            }
        }
    }
    
    fun requestCategoryDeletion(category: CategoryEntity) {
        if (category.isSystem) {
            _snackbarMessage.value = UiText.Res(R.string.categories_msg_system_not_deletable)
            return
        }

        _categoryDeletion.value = CategoryDeletionUiState(
            category = category,
            isLoading = true,
        )
        viewModelScope.launch {
            try {
                val impact = categoryRepository.getCategoryDeletionImpact(category.id)
                if (impact == null) {
                    _categoryDeletion.value = CategoryDeletionUiState()
                    _snackbarMessage.value = UiText.Res(R.string.categories_msg_not_found)
                } else {
                    _categoryDeletion.value = CategoryDeletionUiState(
                        category = category,
                        impact = impact,
                    )
                }
            } catch (e: Exception) {
                _categoryDeletion.value = CategoryDeletionUiState()
                _snackbarMessage.value = UiText.Res(R.string.categories_msg_check_usage_error, listOf("${e.message}"))
            }
        }
    }

    fun dismissCategoryDeletion() {
        if (!_categoryDeletion.value.isApplying) {
            _categoryDeletion.value = CategoryDeletionUiState()
        }
    }

    fun showReplacementPicker() {
        val state = _categoryDeletion.value
        if (state.category != null && state.impact?.hasReferences == true && !state.isApplying) {
            _categoryDeletion.value = state.copy(showReplacementPicker = true)
        }
    }

    fun hideReplacementPicker() {
        _categoryDeletion.value = _categoryDeletion.value.copy(showReplacementPicker = false)
    }

    fun confirmCategoryDeletion(targetCategory: CategoryEntity? = null) {
        val state = _categoryDeletion.value
        val category = state.category ?: return
        if (state.isLoading || state.isApplying) return

        _categoryDeletion.value = state.copy(
            isApplying = true,
            showReplacementPicker = false,
        )
        viewModelScope.launch {
            try {
                when (val result = categoryRepository.deleteOrReassignCategory(category.id, targetCategory?.id)) {
                    is CategoryDeletionResult.Deleted -> {
                        _categoryDeletion.value = CategoryDeletionUiState()
                        _snackbarMessage.value = if (result.impact.hasReferences) {
                            UiText.Res(R.string.categories_msg_reassigned_deleted)
                        } else {
                            UiText.Res(R.string.categories_msg_deleted)
                        }
                    }

                    is CategoryDeletionResult.TargetRequired -> {
                        _categoryDeletion.value = state.copy(
                            impact = result.impact,
                            showReplacementPicker = true,
                        )
                    }

                    is CategoryDeletionResult.TargetBudgetConflict -> {
                        val budgets = result.conflictingBudgetNames.joinToString()
                        _categoryDeletion.value = state.copy(impact = result.impact)
                        _snackbarMessage.value = if (budgets.isBlank()) {
                            UiText.Res(R.string.categories_msg_budget_conflict_generic)
                        } else {
                            UiText.Res(R.string.categories_msg_budget_conflict, listOf(budgets))
                        }
                    }

                    is CategoryDeletionResult.Rejected -> {
                        _categoryDeletion.value = state.copy(
                            impact = result.impact ?: state.impact,
                        )
                        _snackbarMessage.value = UiText.Res(result.reason.messageRes())
                    }
                }
            } catch (e: Exception) {
                _categoryDeletion.value = state
                _snackbarMessage.value = UiText.Res(R.string.categories_msg_delete_error, listOf("${e.message}"))
            }
        }
    }

    // One lock per category, so taps on the same row are applied one after
    // another instead of overlapping. Dropping a tap instead would lose it: two
    // quick taps have to land as two flips, or the row ends up in the opposite
    // state from what the user last asked for. Touched only from the main thread.
    private val toggleLocks = mutableMapOf<Long, Mutex>()

    /**
     * Hide or unhide a category (#736). Unlike delete, this is allowed for system
     * (default) categories — hiding is the safe way to tuck away an unused default:
     * the row stays in the DB so existing transactions keep their category, it's just
     * removed from the pickers.
     *
     * Takes only the id: the new value is worked out by the database, not by the
     * caller. The screen can only hold a snapshot of the row, and between a write
     * landing and the Room Flow reaching Compose that snapshot is stale — a
     * second tap in that window would ask for the same value again, so a quick
     * hide-then-show left the category hidden.
     *
     * Every tap flips the row exactly once. Taps on the same category queue
     * behind each other rather than being discarded, so two quick taps land as
     * two flips and the row ends up where the user's last tap asked for.
     *
     * Runs on the application scope, not [viewModelScope]: tapping twice and
     * immediately leaving the screen would otherwise clear the ViewModel and
     * cancel the queued second flip, persisting the opposite of what the user
     * last asked for.
     */
    fun toggleCategoryHidden(categoryId: Long) {
        val lock = toggleLocks.getOrPut(categoryId) { Mutex() }
        applicationScope.launch {
            lock.withLock {
                try {
                    val updated = categoryRepository.toggleCategoryHidden(categoryId)
                    if (updated != null) {
                        _snackbarMessage.value =
                            UiText.Res(
                                if (updated.isHidden) R.string.categories_msg_hidden else R.string.categories_msg_shown,
                                listOf(updated.name)
                            )
                    }
                } catch (e: Exception) {
                    _snackbarMessage.value = UiText.Res(R.string.categories_msg_update_error, listOf("${e.message}"))
                }
            }
        }
    }

    fun clearSnackbarMessage() {
        _snackbarMessage.value = null
    }
}

data class CategoriesUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class CategoryDeletionUiState(
    val category: CategoryEntity? = null,
    val impact: CategoryDeletionImpact? = null,
    val isLoading: Boolean = false,
    val isApplying: Boolean = false,
    val showReplacementPicker: Boolean = false,
)

internal fun filterCategoriesForQuery(
    categories: List<CategoryEntity>,
    query: String
): List<CategoryEntity> {
    val normalizedQuery = query.trim()
    return if (normalizedQuery.isEmpty()) {
        categories
    } else {
        categories.filter { category ->
            category.name.contains(normalizedQuery, ignoreCase = true)
        }
    }
}

private fun CategoryDeletionResult.RejectionReason.messageRes(): Int = when (this) {
    CategoryDeletionResult.RejectionReason.NOT_FOUND -> R.string.categories_msg_not_found
    CategoryDeletionResult.RejectionReason.SYSTEM_CATEGORY -> R.string.categories_msg_system_not_deletable
    CategoryDeletionResult.RejectionReason.SAME_TARGET -> R.string.categories_msg_same_target
    CategoryDeletionResult.RejectionReason.UNREADABLE_RULES -> R.string.categories_msg_unreadable_rules
    CategoryDeletionResult.RejectionReason.TARGET_NOT_FOUND -> R.string.categories_msg_target_not_found
    CategoryDeletionResult.RejectionReason.TYPE_MISMATCH -> R.string.categories_msg_type_mismatch
    CategoryDeletionResult.RejectionReason.CHANGED_CONCURRENTLY -> R.string.categories_msg_changed_concurrently
}
