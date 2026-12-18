package net.orderweb.lite.feature.login

import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRepository

const val PIN_LENGTH = 4

enum class PinMode { SignIn, ClockInOut }

data class LoginUiState(
    val pin: String = "",
    val mode: PinMode = PinMode.SignIn,
    /** Shown under the dots after a wrong PIN. */
    val error: String? = null,
    /** Shown under the dots after a clock in / out. */
    val notice: String? = null,
    /** Bumped on every wrong PIN so the dots shake again. */
    val errorCount: Int = 0,
)

sealed interface LoginResult {
    data class SignedIn(val staff: Staff) : LoginResult
    data class Clocked(val staff: Staff, val clockedIn: Boolean) : LoginResult
    data object WrongPin : LoginResult
}

/**
 * Plain Kotlin state holder for the PIN pad, so it can be unit tested and
 * reused on iPad later. The Android ViewModel wraps it.
 */
class PinPadLogic(private val staff: StaffRepository) {
    private val clockedIn = mutableSetOf<String>()

    fun digit(state: LoginUiState, d: Char): Pair<LoginUiState, LoginResult?> {
        if (state.pin.length >= PIN_LENGTH) return state to null
        val pin = state.pin + d
        val typing = state.copy(pin = pin, error = null, notice = null)
        if (pin.length < PIN_LENGTH) return typing to null

        val match = staff.findByPin(pin)
            ?: return typing.copy(
                pin = "",
                error = "Incorrect PIN, try again",
                errorCount = state.errorCount + 1,
            ) to LoginResult.WrongPin

        return when (state.mode) {
            PinMode.SignIn -> LoginUiState() to LoginResult.SignedIn(match)
            PinMode.ClockInOut -> {
                val nowIn = clockedIn.add(match.id) || run { clockedIn.remove(match.id); false }
                val verb = if (nowIn) "clocked in" else "clocked out"
                LoginUiState(notice = "${match.name.substringBefore(' ')} $verb") to LoginResult.Clocked(match, nowIn)
            }
        }
    }

    fun backspace(state: LoginUiState) =
        state.copy(pin = state.pin.dropLast(1), error = null, notice = null)

    fun clear(state: LoginUiState) = state.copy(pin = "", error = null, notice = null)

    fun toggleClockMode(state: LoginUiState) = LoginUiState(
        mode = if (state.mode == PinMode.ClockInOut) PinMode.SignIn else PinMode.ClockInOut,
        errorCount = state.errorCount,
    )
}
