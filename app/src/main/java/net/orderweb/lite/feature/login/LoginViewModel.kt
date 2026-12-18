package net.orderweb.lite.feature.login

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.orderweb.lite.data.staff.InMemoryStaffRepository
import net.orderweb.lite.data.staff.Staff

class LoginViewModel : ViewModel() {
    private val logic = PinPadLogic(InMemoryStaffRepository())

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    private val _session = MutableStateFlow<Staff?>(null)
    /** The signed-in staff member, or null while the PIN screen shows. */
    val session: StateFlow<Staff?> = _session.asStateFlow()

    fun onDigit(d: Char) {
        val (next, result) = logic.digit(_state.value, d)
        _state.value = next
        if (result is LoginResult.SignedIn) _session.value = result.staff
    }

    fun onBackspace() { _state.value = logic.backspace(_state.value) }
    fun onClear() { _state.value = logic.clear(_state.value) }
    fun onClockInOut() { _state.value = logic.toggleClockMode(_state.value) }
    fun lock() { _session.value = null }
}
