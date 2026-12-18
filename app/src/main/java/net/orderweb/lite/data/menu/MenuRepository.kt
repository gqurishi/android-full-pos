package net.orderweb.lite.data.menu

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.CategoryEntity
import net.orderweb.lite.data.db.MenuItemEntity
import net.orderweb.lite.data.db.MenuItemWithOptions
import net.orderweb.lite.data.db.MenuOptionEntity
import net.orderweb.lite.data.db.OptionGroupEntity

/** The menu, stored on the device. Admins edit it; the order screen reads it. */
class MenuRepository(private val db: AppDatabase) {
    private val dao = db.menuDao()

    val categories: Flow<List<Category>> = dao.observeCategories().map { rows ->
        rows.map { it.category.toModel(it.itemCount) }
    }

    val items: Flow<List<MenuItem>> = dao.observeItems().map { rows -> rows.map { it.toModel() } }

    suspend fun saveCategory(category: Category): Long =
        if (category.id == 0L) {
            dao.insertCategory(category.toEntity().copy(position = dao.maxCategoryPosition() + 1))
        } else {
            dao.updateCategory(category.toEntity())
            category.id
        }

    /** Deletes the category and every item in it. */
    suspend fun deleteCategory(id: Long) = dao.deleteCategory(id)

    /** Moves a category one place up (-1) or down (+1). */
    suspend fun moveCategory(id: Long, direction: Int) = db.withTransaction {
        val list = dao.categories().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + direction
        if (from < 0 || to !in list.indices) return@withTransaction
        list.add(to, list.removeAt(from))
        dao.updateCategories(list.mapIndexed { i, c -> c.copy(position = i) })
    }

    /** Saves an item with its option groups, replacing any groups it had before. */
    suspend fun saveItem(item: MenuItem): Long = db.withTransaction {
        val id = if (item.id == 0L) {
            dao.insertItem(item.toEntity().copy(position = dao.maxItemPosition(item.categoryId) + 1))
        } else {
            dao.updateItem(item.toEntity())
            dao.deleteGroupsForItem(item.id)
            item.id
        }
        item.optionGroups.forEachIndexed { gi, group ->
            val groupId = dao.insertGroup(
                OptionGroupEntity(itemId = id, name = group.name, required = group.required, multiSelect = group.multiSelect, position = gi),
            )
            dao.insertOptions(group.options.mapIndexed { oi, o ->
                MenuOptionEntity(groupId = groupId, name = o.name, priceDeltaPence = o.priceDeltaPence, position = oi)
            })
        }
        id
    }

    suspend fun setAvailable(id: Long, available: Boolean) = dao.setAvailable(id, available)

    suspend fun deleteItem(id: Long) = dao.deleteItem(id)

    /** Fills an empty menu with a sample café menu, so a new till has something to start from. */
    suspend fun seedIfEmpty() {
        if (dao.categoryCount() > 0) return
        db.withTransaction {
            SampleMenu.categories.forEach { (category, items) ->
                val id = saveCategory(category)
                items.forEach { saveItem(it.copy(categoryId = id)) }
            }
        }
    }
}

private fun CategoryEntity.toModel(itemCount: Int) = Category(
    id = id, name = name,
    colour = runCatching { CategoryColour.valueOf(colour) }.getOrDefault(CategoryColour.Purple),
    visible = visible, position = position, itemCount = itemCount,
)

private fun Category.toEntity() = CategoryEntity(id = id, name = name.trim(), colour = colour.name, visible = visible, position = position)

private fun MenuItemWithOptions.toModel() = MenuItem(
    id = item.id,
    categoryId = item.categoryId,
    name = item.name,
    description = item.description,
    pricePence = item.pricePence,
    vat = runCatching { VatRate.valueOf(item.vat) }.getOrDefault(VatRate.Standard),
    available = item.available,
    allergens = item.allergens.split(",").filter { it.isNotBlank() }
        .mapNotNull { runCatching { Allergen.valueOf(it) }.getOrNull() }.toSet(),
    optionGroups = groups.sortedBy { it.group.position }.map { g ->
        OptionGroup(
            id = g.group.id, name = g.group.name, required = g.group.required, multiSelect = g.group.multiSelect,
            options = g.options.sortedBy { it.position }.map { MenuOption(it.id, it.name, it.priceDeltaPence) },
        )
    },
    position = item.position,
)

private fun MenuItem.toEntity() = MenuItemEntity(
    id = id, categoryId = categoryId, name = name.trim(), description = description.trim(),
    pricePence = pricePence, vat = vat.name, available = available,
    allergens = allergens.sortedBy { it.ordinal }.joinToString(",") { it.name },
    position = position,
)
