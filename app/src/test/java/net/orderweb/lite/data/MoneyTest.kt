package net.orderweb.lite.data

import net.orderweb.lite.data.menu.formatDelta
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.menu.parsePence
import net.orderweb.lite.data.menu.penceToInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test fun parse() {
        assertEquals(280L, parsePence("2.80"))
        assertEquals(280L, parsePence("2.8"))
        assertEquals(300L, parsePence("£3"))
        assertEquals(50L, parsePence(".5"))
        assertEquals(1205L, parsePence(" 12.05 "))
        assertNull(parsePence(""))
        assertNull(parsePence("abc"))
        assertNull(parsePence("2.805"))
        assertNull(parsePence("."))
    }

    @Test fun format() {
        assertEquals("£2.80", formatPence(280))
        assertEquals("£0.05", formatPence(5))
        assertEquals("+£0.30", formatDelta(30))
        assertEquals("", formatDelta(0))
        assertEquals("2.80", penceToInput(280))
        assertEquals("", penceToInput(0))
    }
}
