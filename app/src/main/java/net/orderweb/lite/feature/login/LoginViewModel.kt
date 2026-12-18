package net.orderweb.lite.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRepository

class LoginViewModel(staff: StaffRepository) : ViewModel() {
    private val logic = PinPadLogic(staff)

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    private val _session = MutableStateFlow<Staff?>(null)

    /** The signed-in staff member, or null while the PIN screen shows. */
    val session: StateFlow<Staff?> = _session.asStateFlow()

    private var checking = false

    fun onDigit(d: Char) {
        if (checking) return
        val current = _state.value
        if (current.pin.length + 1 < PIN_LENGTH) {
            _state.value = logic.typed(current, d)
            return
        }
        checking = true
        _state.value = logic.typed(current, d) // show the 4th dot while checking
        viewModelScope.launch {
            val (next, result) = logic.digit(current, d)
            _state.value = next
            if (result is LoginResult.SignedIn) _session.value = result.staff
            checking = false
        }
    }

    fun onBackspace() { _state.value = logic.backspace(_state.value) }
    fun onClear() { _state.value = logic.clear(_state.value) }
    fun onClockInOut() { _state.value = logic.toggleClockMode(_state.value) }

    /** Logs out completely: the next person must enter a PIN. */
    fun lock() {
        _session.value = null
        _state.value = LoginUiState()
    }

    class Factory(private val staff: StaffRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LoginViewModel(staff) as T
    }
}
