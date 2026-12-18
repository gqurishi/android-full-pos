package net.orderweb.lite.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.business.BusinessRepository

data class BusinessProfileUiState(
    val profile: BusinessProfile = BusinessProfile(),
    val loaded: Boolean = false,
    val nameError: String? = null,
    val emailError: String? = null,
    val phoneError: String? = null,
    val saved: Boolean = false,
    val dirty: Boolean = false,
)

/** Checks the form; returns the state with error messages set. */
fun BusinessProfileUiState.validated(): BusinessProfileUiState {
    val p = profile
    return copy(
        nameError = if (p.name.isBlank()) "Enter your business name" else null,
        emailError = if (p.email.isNotBlank() && !Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""").matches(p.email.trim())) "Check the email address" else null,
        phoneError = if (p.phone.isNotBlank() && p.phone.count { it.isDigit() } !in 7..15) "Check the phone number" else null,
    )
}

val BusinessProfileUiState.hasErrors get() = nameError != null || emailError != null || phoneError != null

class BusinessProfileViewModel(private val repo: BusinessRepository) : ViewModel() {
    private val _state = MutableStateFlow(BusinessProfileUiState())
    val state: StateFlow<BusinessProfileUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.update { it.copy(profile = repo.profile.first(), loaded = true) } }
    }

    fun edit(change: (BusinessProfile) -> BusinessProfile) =
        _state.update { it.copy(profile = change(it.profile), saved = false, dirty = true, nameError = null, emailError = null, phoneError = null) }

    fun pickedLogo(uri: Uri?) {
        uri ?: return
        viewModelScope.launch {
            val path = repo.importLogo(uri) ?: return@launch
            edit { it.copy(logoPath = path) }
        }
    }

    fun removeLogo() = edit { it.copy(logoPath = null) }

    fun save() {
        val checked = _state.value.validated()
        if (checked.hasErrors) return _state.update { checked }
        viewModelScope.launch {
            repo.save(checked.profile)
            _state.update { checked.copy(saved = true, dirty = false) }
        }
    }

    class Factory(private val repo: BusinessRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = BusinessProfileViewModel(repo) as T
    }
}
