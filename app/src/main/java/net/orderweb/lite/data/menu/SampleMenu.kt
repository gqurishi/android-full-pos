package net.orderweb.lite.data.menu

/** Starter café menu added on first launch. Admins can edit or delete all of it. */
internal object SampleMenu {
    private val milk = OptionGroup(
        name = "Milk", required = true,
        options = listOf(MenuOption(name = "Whole"), MenuOption(name = "Semi-skimmed"), MenuOption(name = "Oat", priceDeltaPence = 30), MenuOption(name = "Soya", priceDeltaPence = 30)),
    )
    private val size = OptionGroup(
        name = "Size", required = true,
        options = listOf(MenuOption(name = "Regular"), MenuOption(name = "Large", priceDeltaPence = 50)),
    )
    private val extras = OptionGroup(
        name = "Extras", multiSelect = true,
        options = listOf(MenuOption(name = "Extra shot", priceDeltaPence = 50), MenuOption(name = "Vanilla syrup", priceDeltaPence = 40), MenuOption(name = "Caramel syrup", priceDeltaPence = 40)),
    )
    private val coffeeOptions = listOf(size, milk, extras)
    private val m = setOf(Allergen.Milk)

    private fun item(name: String, pence: Long, description: String = "", allergens: Set<Allergen> = emptySet(), options: List<OptionGroup> = emptyList(), vat: VatRate = VatRate.Standard) =
        MenuItem(categoryId = 0, name = name, description = description, pricePence = pence, allergens = allergens, optionGroups = options, vat = vat)

    val categories: List<Pair<Category, List<MenuItem>>> = listOf(
        Category(name = "Coffee", colour = CategoryColour.Brown) to listOf(
            item("Espresso", 220, "Single shot", options = listOf(extras)),
            item("Americano", 280, "Espresso with hot water", options = listOf(size, extras)),
            item("Latte", 340, "Espresso with steamed milk", m, coffeeOptions),
            item("Cappuccino", 330, "Espresso, steamed milk and foam", m, coffeeOptions),
            item("Flat white", 330, "Double shot with velvety milk", m, listOf(milk, extras)),
            item("Mocha", 360, "Espresso, chocolate and steamed milk", m, coffeeOptions),
            item("Iced latte", 360, "Served over ice", m, listOf(milk, extras)),
            item("Cold brew", 350, "Steeped for 18 hours, served over ice", options = listOf(extras)),
        ),
        Category(name = "Tea", colour = CategoryColour.Green) to listOf(
            item("English breakfast", 240),
            item("Earl grey", 240),
            item("Green tea", 250),
            item("Peppermint tea", 250),
            item("Chai latte", 340, "Spiced tea with steamed milk", m, listOf(size, milk)),
        ),
        Category(name = "Cold drinks", colour = CategoryColour.Blue) to listOf(
            item("Fresh orange juice", 320),
            item("Sparkling water", 180),
            item("Cola", 200),
            item("Strawberry smoothie", 420, "Strawberry, banana and yoghurt", m),
        ),
        Category(name = "Cakes & bakes", colour = CategoryColour.Pink) to listOf(
            item("Croissant", 260, "Butter croissant", setOf(Allergen.Gluten, Allergen.Milk, Allergen.Eggs)),
            item("Pain au chocolat", 290, allergens = setOf(Allergen.Gluten, Allergen.Milk, Allergen.Eggs, Allergen.Soya)),
            item("Blueberry muffin", 300, allergens = setOf(Allergen.Gluten, Allergen.Milk, Allergen.Eggs)),
            item("Carrot cake", 380, "With cream cheese frosting", setOf(Allergen.Gluten, Allergen.Milk, Allergen.Eggs, Allergen.Nuts)),
            item("Chocolate brownie", 320, allergens = setOf(Allergen.Milk, Allergen.Eggs, Allergen.Soya)),
        ),
        Category(name = "Sandwiches", colour = CategoryColour.Amber) to listOf(
            item("Ham & cheese toastie", 550, allergens = setOf(Allergen.Gluten, Allergen.Milk)),
            item("Tuna melt", 600, allergens = setOf(Allergen.Gluten, Allergen.Milk, Allergen.Fish)),
            item("Avocado on sourdough", 650, "With chilli flakes and lime", setOf(Allergen.Gluten)),
            item("BLT", 580, "Bacon, lettuce and tomato", setOf(Allergen.Gluten, Allergen.Eggs, Allergen.Mustard)),
        ),
    )
}
