package net.orderweb.lite.feature.login

import net.orderweb.lite.data.staff.InMemoryStaffRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinPadLogicTest {
    private val logic = PinPadLogic(InMemoryStaffRepository())

    private fun type(pin: String, start: LoginUiState = LoginUiState()): Pair<LoginUiState, LoginResult?> {
        var state = start
        var result: LoginResult? = null
        pin.forEach { val (s, r) = logic.digit(state, it); state = s; result = r }
        return state to result
    }

    @Test fun `fourth digit signs in`() {
        val (state, result) = type("1234")
        assertTrue(result is LoginResult.SignedIn)
        assertEquals(net.orderweb.lite.data.staff.StaffRole.Admin, (result as LoginResult.SignedIn).staff.role)
        assertEquals("", state.pin)
    }

    @Test fun `three digits do nothing yet`() {
        val (state, result) = type("123")
        assertNull(result)
        assertEquals("123", state.pin)
    }

    @Test fun `wrong pin clears and shows error`() {
        val (state, result) = type("9999")
        assertEquals(LoginResult.WrongPin, result)
        assertEquals("", state.pin)
        assertEquals(1, state.errorCount)
        assertTrue(state.error != null)
    }

    @Test fun `backspace and clear`() {
        val (state, _) = type("12")
        assertEquals("1", logic.backspace(state).pin)
        assertEquals("", logic.clear(state).pin)
    }

    @Test fun `clock mode toggles in then out`() {
        val clockMode = logic.toggleClockMode(LoginUiState())
        val (afterIn, first) = type("1111", clockMode)
        assertEquals(LoginResult.Clocked(InMemoryStaffRepository.SampleStaff[1], true), first)
        assertEquals("Tom clocked in", afterIn.notice)
        val (_, second) = type("1111", logic.toggleClockMode(LoginUiState()))
        assertEquals(false, (second as LoginResult.Clocked).clockedIn)
    }
}
