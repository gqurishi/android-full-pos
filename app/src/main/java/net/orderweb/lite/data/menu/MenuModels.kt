package net.orderweb.lite.data.menu

/** A menu section, such as Coffee or Cakes. */
data class Category(
    val id: Long = 0,
    val name: String,
    val colour: CategoryColour = CategoryColour.Purple,
    val visible: Boolean = true,
    val position: Int = 0,
    val itemCount: Int = 0,
)

data class MenuItem(
    val id: Long = 0,
    val categoryId: Long,
    val name: String,
    val description: String = "",
    val pricePence: Long,
    val vat: VatRate = VatRate.Standard,
    val available: Boolean = true,
    val allergens: Set<Allergen> = emptySet(),
    val optionGroups: List<OptionGroup> = emptyList(),
    val position: Int = 0,
)

/** Choices on an item, such as Milk (Whole, Oat +30p) or Size (Regular, Large +50p). */
data class OptionGroup(
    val id: Long = 0,
    val name: String,
    val required: Boolean = false,
    val multiSelect: Boolean = false,
    val options: List<MenuOption> = emptyList(),
)

data class MenuOption(
    val id: Long = 0,
    val name: String,
    val priceDeltaPence: Long = 0,
)

/** UK VAT rates. Café food and drink is usually standard rate; some cold takeaway food is zero rated. */
enum class VatRate(val percent: Int, val label: String) {
    Standard(20, "20%"),
    Reduced(5, "5%"),
    Zero(0, "0%"),
}

/** The 14 allergens UK food businesses must declare. */
enum class Allergen(val label: String) {
    Celery("Celery"),
    Gluten("Gluten"),
    Crustaceans("Crustaceans"),
    Eggs("Eggs"),
    Fish("Fish"),
    Lupin("Lupin"),
    Milk("Milk"),
    Molluscs("Molluscs"),
    Mustard("Mustard"),
    Nuts("Tree nuts"),
    Peanuts("Peanuts"),
    Sesame("Sesame"),
    Soya("Soya"),
    Sulphites("Sulphites"),
}

/** Tile colours for categories, so staff can find a section at a glance. */
enum class CategoryColour(val argb: Long) {
    Purple(0xFF7C3AED),
    Blue(0xFF2563EB),
    Teal(0xFF0D9488),
    Green(0xFF16A34A),
    Amber(0xFFD97706),
    Orange(0xFFEA580C),
    Red(0xFFDC2626),
    Pink(0xFFDB2777),
    Brown(0xFF92400E),
    Slate(0xFF475569),
}
