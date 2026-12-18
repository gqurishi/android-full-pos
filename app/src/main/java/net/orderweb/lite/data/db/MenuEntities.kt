package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colour: String,
    val visible: Boolean,
    val position: Int,
)

@Entity(
    tableName = "menu_item",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["category_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("category_id")],
)
data class MenuItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val name: String,
    val description: String,
    @ColumnInfo(name = "price_pence") val pricePence: Long,
    val vat: String,
    val available: Boolean,
    /** Comma-separated Allergen names. */
    val allergens: String,
    val position: Int,
)

@Entity(
    tableName = "option_group",
    foreignKeys = [ForeignKey(MenuItemEntity::class, ["id"], ["item_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("item_id")],
)
data class OptionGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "item_id") val itemId: Long,
    val name: String,
    val required: Boolean,
    @ColumnInfo(name = "multi_select") val multiSelect: Boolean,
    val position: Int,
)

@Entity(
    tableName = "menu_option",
    foreignKeys = [ForeignKey(OptionGroupEntity::class, ["id"], ["group_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("group_id")],
)
data class MenuOptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "group_id") val groupId: Long,
    val name: String,
    @ColumnInfo(name = "price_delta_pence") val priceDeltaPence: Long,
    val position: Int,
)

data class CategoryWithCount(
    @Embedded val category: CategoryEntity,
    @ColumnInfo(name = "item_count") val itemCount: Int,
)

data class OptionGroupWithOptions(
    @Embedded val group: OptionGroupEntity,
    @Relation(parentColumn = "id", entityColumn = "group_id")
    val options: List<MenuOptionEntity>,
)

data class MenuItemWithOptions(
    @Embedded val item: MenuItemEntity,
    @Relation(entity = OptionGroupEntity::class, parentColumn = "id", entityColumn = "item_id")
    val groups: List<OptionGroupWithOptions>,
)
