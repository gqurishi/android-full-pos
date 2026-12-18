package net.orderweb.lite.feature.menu

import net.orderweb.lite.data.menu.Allergen
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.CategoryColour
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.MenuOption
import net.orderweb.lite.data.menu.OptionGroup
import net.orderweb.lite.data.menu.VatRate
import net.orderweb.lite.data.menu.parsePence
import net.orderweb.lite.data.menu.penceToInput

/** Category being added or edited, as typed. */
data class CategoryDraft(
    val id: Long = 0,
    val name: String = "",
    val colour: CategoryColour = CategoryColour.Purple,
    val visible: Boolean = true,
    val position: Int = 0,
    val itemCount: Int = 0,
    val nameError: String? = null,
    val confirmDelete: Boolean = false,
) {
    val isNew get() = id == 0L

    fun validate(): CategoryDraft = copy(nameError = if (name.isBlank()) "Enter a name" else null)

    fun toCategory() = Category(id = id, name = name.trim(), colour = colour, visible = visible, position = position)

    companion object {
        fun from(c: Category) = CategoryDraft(c.id, c.name, c.colour, c.visible, c.position, c.itemCount)
    }
}

/** Item being added or edited, as typed. Prices stay as text until saved. */
data class ItemDraft(
    val id: Long = 0,
    val categoryId: Long,
    val name: String = "",
    val price: String = "",
    val description: String = "",
    val vat: VatRate = VatRate.Standard,
    val available: Boolean = true,
    val allergens: Set<Allergen> = emptySet(),
    val groups: List<GroupDraft> = emptyList(),
    val position: Int = 0,
    val nameError: String? = null,
    val priceError: String? = null,
    val confirmDelete: Boolean = false,
) {
    val isNew get() = id == 0L
    val hasErrors get() = nameError != null || priceError != null || groups.any { it.hasErrors }

    /** Returns the draft with error messages filled in. */
    fun validate(): ItemDraft = copy(
        nameError = if (name.isBlank()) "Enter a name" else null,
        priceError = if (parsePence(price) == null) "Enter a price, e.g. 2.80" else null,
        groups = groups.map { it.validate() },
    )

    fun toItem() = MenuItem(
        id = id, categoryId = categoryId, name = name.trim(), description = description.trim(),
        pricePence = parsePence(price) ?: 0, vat = vat, available = available, allergens = allergens,
        optionGroups = groups.map { it.toGroup() }, position = position,
    )

    companion object {
        fun from(item: MenuItem) = ItemDraft(
            id = item.id, categoryId = item.categoryId, name = item.name,
            price = penceToInput(item.pricePence), description = item.description, vat = item.vat,
            available = item.available, allergens = item.allergens,
            groups = item.optionGroups.map { GroupDraft.from(it) }, position = item.position,
        )
    }
}

data class GroupDraft(
    val key: Long = nextKey(),
    val name: String = "",
    val required: Boolean = false,
    val multiSelect: Boolean = false,
    val options: List<OptionDraft> = listOf(OptionDraft(), OptionDraft()),
    val nameError: String? = null,
    val optionsError: String? = null,
) {
    val hasErrors get() = nameError != null || optionsError != null || options.any { it.hasErrors }

    fun validate(): GroupDraft {
        val checked = options.filterNot { it.name.isBlank() && it.price.isBlank() }.map { it.validate() }
        return copy(
            nameError = if (name.isBlank()) "Name this group, e.g. Milk" else null,
            options = checked.ifEmpty { options },
            optionsError = if (checked.isEmpty()) "Add at least one choice" else null,
        )
    }

    fun toGroup() = OptionGroup(
        name = name.trim(), required = required, multiSelect = multiSelect,
        options = options.filterNot { it.name.isBlank() }.map { MenuOption(name = it.name.trim(), priceDeltaPence = parsePence(it.price) ?: 0) },
    )

    companion object {
        fun from(g: OptionGroup) = GroupDraft(
            name = g.name, required = g.required, multiSelect = g.multiSelect,
            options = g.options.map { OptionDraft(name = it.name, price = penceToInput(it.priceDeltaPence)) },
        )
    }
}

data class OptionDraft(
    val key: Long = nextKey(),
    val name: String = "",
    /** Extra cost; blank means no extra charge. */
    val price: String = "",
    val nameError: String? = null,
    val priceError: String? = null,
) {
    val hasErrors get() = nameError != null || priceError != null

    fun validate() = copy(
        nameError = if (name.isBlank()) "Enter a name" else null,
        priceError = if (price.isNotBlank() && parsePence(price) == null) "Invalid price" else null,
    )
}

private var keySeed = 0L
private fun nextKey() = ++keySeed
