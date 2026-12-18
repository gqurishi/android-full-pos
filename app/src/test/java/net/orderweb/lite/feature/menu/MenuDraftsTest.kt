package net.orderweb.lite.feature.menu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuDraftsTest {
    @Test fun `item needs a name and valid price`() {
        val bad = ItemDraft(categoryId = 1, name = " ", price = "abc").validate()
        assertTrue(bad.hasErrors)
        val ok = ItemDraft(categoryId = 1, name = "Latte", price = "3.4").validate()
        assertFalse(ok.hasErrors)
        assertEquals(340L, ok.toItem().pricePence)
    }

    @Test fun `empty option rows are dropped and blank price is free`() {
        val draft = ItemDraft(
            categoryId = 1, name = "Latte", price = "3",
            groups = listOf(GroupDraft(name = "Milk", options = listOf(OptionDraft(name = "Whole"), OptionDraft(name = "Oat", price = "0.3"), OptionDraft()))),
        ).validate()
        assertFalse(draft.hasErrors)
        val options = draft.toItem().optionGroups.single().options
        assertEquals(listOf("Whole" to 0L, "Oat" to 30L), options.map { it.name to it.priceDeltaPence })
    }

    @Test fun `option group needs a name and a choice`() {
        val draft = ItemDraft(categoryId = 1, name = "Latte", price = "3", groups = listOf(GroupDraft())).validate()
        assertTrue(draft.hasErrors)
        assertTrue(draft.groups.single().optionsError != null)
    }
}
