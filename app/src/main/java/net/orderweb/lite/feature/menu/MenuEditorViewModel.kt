package net.orderweb.lite.feature.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.MenuRepository

data class MenuEditorState(
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Long? = null,
    /** Items in the selected category, or matching items in every category while searching. */
    val items: List<MenuItem> = emptyList(),
    val query: String = "",
    val categoryEditor: CategoryDraft? = null,
    val itemEditor: ItemDraft? = null,
    val loading: Boolean = true,
) {
    val selectedCategory get() = categories.firstOrNull { it.id == selectedCategoryId }
    val searching get() = query.isNotBlank()
}

/** Everything the menu editor screen can ask for. */
interface MenuEditorActions {
    fun selectCategory(id: Long)
    fun search(query: String)
    fun addCategory()
    fun editCategory(category: Category)
    fun updateCategoryDraft(draft: CategoryDraft)
    fun saveCategory()
    fun moveCategory(direction: Int)
    fun deleteCategory()
    fun closeCategoryEditor()
    fun addItem()
    fun editItem(item: MenuItem)
    fun updateItemDraft(draft: ItemDraft)
    fun saveItem()
    fun deleteItem()
    fun closeItemEditor()
    fun setAvailable(item: MenuItem, available: Boolean)
}

class MenuEditorViewModel(private val menu: MenuRepository) : ViewModel(), MenuEditorActions {
    private val ui = MutableStateFlow(MenuEditorState())

    val state: StateFlow<MenuEditorState> = combine(ui, menu.categories, menu.items) { ui, categories, items ->
        val selected = ui.selectedCategoryId?.takeIf { id -> categories.any { it.id == id } } ?: categories.firstOrNull()?.id
        val shown = if (ui.query.isNotBlank()) {
            items.filter { it.name.contains(ui.query.trim(), ignoreCase = true) }
        } else {
            items.filter { it.categoryId == selected }
        }
        ui.copy(categories = categories, selectedCategoryId = selected, items = shown, loading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MenuEditorState())

    override fun selectCategory(id: Long) = ui.update { it.copy(selectedCategoryId = id, query = "") }
    override fun search(query: String) = ui.update { it.copy(query = query) }

    override fun addCategory() = ui.update { it.copy(categoryEditor = CategoryDraft()) }
    override fun editCategory(category: Category) = ui.update { it.copy(categoryEditor = CategoryDraft.from(category)) }
    override fun updateCategoryDraft(draft: CategoryDraft) = ui.update { it.copy(categoryEditor = draft) }
    override fun closeCategoryEditor() = ui.update { it.copy(categoryEditor = null) }

    override fun saveCategory() {
        val draft = ui.value.categoryEditor?.validate() ?: return
        if (draft.nameError != null) return ui.update { it.copy(categoryEditor = draft) }
        viewModelScope.launch {
            val id = menu.saveCategory(draft.toCategory())
            ui.update { it.copy(categoryEditor = null, selectedCategoryId = id, query = "") }
        }
    }

    override fun moveCategory(direction: Int) {
        val id = ui.value.categoryEditor?.id?.takeIf { it != 0L } ?: return
        viewModelScope.launch { menu.moveCategory(id, direction) }
    }

    override fun deleteCategory() {
        val draft = ui.value.categoryEditor ?: return
        if (!draft.confirmDelete) return ui.update { it.copy(categoryEditor = draft.copy(confirmDelete = true)) }
        viewModelScope.launch {
            menu.deleteCategory(draft.id)
            ui.update { it.copy(categoryEditor = null, selectedCategoryId = null) }
        }
    }

    override fun addItem() {
        val categoryId = state.value.selectedCategoryId ?: return
        ui.update { it.copy(itemEditor = ItemDraft(categoryId = categoryId)) }
    }

    override fun editItem(item: MenuItem) = ui.update { it.copy(itemEditor = ItemDraft.from(item)) }
    override fun updateItemDraft(draft: ItemDraft) = ui.update { it.copy(itemEditor = draft) }
    override fun closeItemEditor() = ui.update { it.copy(itemEditor = null) }

    override fun saveItem() {
        val draft = ui.value.itemEditor?.validate() ?: return
        if (draft.hasErrors) return ui.update { it.copy(itemEditor = draft) }
        viewModelScope.launch {
            menu.saveItem(draft.toItem())
            ui.update { it.copy(itemEditor = null) }
        }
    }

    override fun deleteItem() {
        val draft = ui.value.itemEditor ?: return
        if (!draft.confirmDelete) return ui.update { it.copy(itemEditor = draft.copy(confirmDelete = true)) }
        viewModelScope.launch {
            menu.deleteItem(draft.id)
            ui.update { it.copy(itemEditor = null) }
        }
    }

    override fun setAvailable(item: MenuItem, available: Boolean) {
        viewModelScope.launch { menu.setAvailable(item.id, available) }
    }

    class Factory(private val menu: MenuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MenuEditorViewModel(menu) as T
    }
}
