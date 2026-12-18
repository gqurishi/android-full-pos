package net.orderweb.lite.navigation

import net.orderweb.lite.data.order.OrderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigatorTest {
    @Test fun `open, back and reset`() {
        val nav = AppNavigator()
        assertFalse(nav.back())
        nav.open(Destination.NewSale)
        nav.open(Destination.Order(OrderType.EatIn))
        assertEquals(Destination.Order(OrderType.EatIn), nav.stack.value.last())
        assertTrue(nav.back())
        assertEquals(Destination.NewSale, nav.stack.value.last())
        nav.reset()
        assertEquals(listOf(Destination.Home), nav.stack.value)
    }
}
