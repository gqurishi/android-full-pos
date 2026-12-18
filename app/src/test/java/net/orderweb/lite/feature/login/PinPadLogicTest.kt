package net.orderweb.lite.feature.login

import kotlinx.coroutines.test.runTest
import net.orderweb.lite.data.staff.SaveStaffResult
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffEdit
import net.orderweb.lite.data.staff.StaffMember
import net.orderweb.lite.data.staff.StaffRepository
import net.orderweb.lite.data.staff.StaffRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeStaff : StaffRepository {
    val sarah = Staff(1, "Sarah Mitchell", StaffRole.Admin)
    val tom = Staff(2, "Tom Hughes", StaffRole.Basic)
    private val pins = mapOf("1234" to sarah, "1111" to tom)
    private val clockedIn = mutableSetOf<Long>()
    override val staff: Flow<List<StaffMember>> = flowOf(emptyList())
    override suspend fun findByPin(pin: String) = pins[pin]
    override suspend fun toggleClock(staffId: Long, atMillis: Long) =
        if (clockedIn.add(staffId)) true else { clockedIn.remove(staffId); false }
    override suspend fun save(edit: StaffEdit) = SaveStaffResult.Saved
    override suspend fun delete(id: Long) = SaveStaffResult.Saved
}

class PinPadLogicTest {
    private val repo = FakeStaff()
    private val logic = PinPadLogic(repo)

    private suspend fun type(pin: String, start: LoginUiState = LoginUiState()): Pair<LoginUiState, LoginResult?> {
        var state = start
        var result: LoginResult? = null
        pin.forEach { val (s, r) = logic.digit(state, it); state = s; result = r }
        return state to result
    }

    @Test fun `fourth digit signs in`() = runTest {
        val (state, result) = type("1234")
        assertEquals(LoginResult.SignedIn(repo.sarah), result)
        assertEquals("", state.pin)
    }

    @Test fun `three digits do nothing yet`() = runTest {
        val (state, result) = type("123")
        assertNull(result)
        assertEquals("123", state.pin)
    }

    @Test fun `wrong pin clears and shows error`() = runTest {
        val (state, result) = type("9999")
        assertEquals(LoginResult.WrongPin, result)
        assertEquals("", state.pin)
        assertEquals(1, state.errorCount)
        assertTrue(state.error != null)
    }

    @Test fun `backspace and clear`() = runTest {
        val (state, _) = type("12")
        assertEquals("1", logic.backspace(state).pin)
        assertEquals("", logic.clear(state).pin)
    }

    @Test fun `clock mode toggles in then out and returns to sign in`() = runTest {
        val (afterIn, first) = type("1111", logic.toggleClockMode(LoginUiState()))
        assertEquals(LoginResult.Clocked(repo.tom, true), first)
        assertEquals("Tom clocked in", afterIn.notice)
        assertEquals(PinMode.SignIn, afterIn.mode)
        val (afterOut, second) = type("1111", logic.toggleClockMode(LoginUiState()))
        assertEquals(LoginResult.Clocked(repo.tom, false), second)
        assertEquals("Tom clocked out", afterOut.notice)
    }
}
