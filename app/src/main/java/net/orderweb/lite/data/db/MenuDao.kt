package net.orderweb.lite.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MenuDao {
    @Query(
        """SELECT category.*, (SELECT COUNT(*) FROM menu_item WHERE category_id = category.id) AS item_count
           FROM category ORDER BY position, id"""
    )
    fun observeCategories(): Flow<List<CategoryWithCount>>

    @Transaction
    @Query("SELECT * FROM menu_item ORDER BY position, id")
    fun observeItems(): Flow<List<MenuItemWithOptions>>

    @Query("SELECT COUNT(*) FROM category")
    suspend fun categoryCount(): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM category")
    suspend fun maxCategoryPosition(): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM menu_item WHERE category_id = :categoryId")
    suspend fun maxItemPosition(categoryId: Long): Int

    @Query("SELECT * FROM category ORDER BY position, id")
    suspend fun categories(): List<CategoryEntity>

    @Insert suspend fun insertCategory(category: CategoryEntity): Long
    @Update suspend fun updateCategory(category: CategoryEntity)
    @Update suspend fun updateCategories(categories: List<CategoryEntity>)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Insert suspend fun insertItem(item: MenuItemEntity): Long
    @Update suspend fun updateItem(item: MenuItemEntity)

    @Query("UPDATE menu_item SET available = :available WHERE id = :id")
    suspend fun setAvailable(id: Long, available: Boolean)

    @Query("DELETE FROM menu_item WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("DELETE FROM option_group WHERE item_id = :itemId")
    suspend fun deleteGroupsForItem(itemId: Long)

    @Insert suspend fun insertGroup(group: OptionGroupEntity): Long
    @Insert suspend fun insertOptions(options: List<MenuOptionEntity>)
}
