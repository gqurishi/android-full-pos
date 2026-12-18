package net.orderweb.lite.feature.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.orderweb.lite.data.staff.SaveStaffResult
import net.orderweb.lite.data.staff.StaffEdit
import net.orderweb.lite.data.staff.StaffMember
import net.orderweb.lite.data.staff.StaffRepository
import net.orderweb.lite.data.staff.StaffRole

/** Staff member being added or edited, as typed. */
data class StaffDraft(
    val id: Long = 0,
    val name: String = "",
    val role: StaffRole = StaffRole.Basic,
    val pin: String = "",
    val active: Boolean = true,
    val nameError: String? = null,
    val pinError: String? = null,
    val error: String? = null,
    val confirmDelete: Boolean = false,
) {
    val isNew get() = id == 0L

    fun toEdit() = StaffEdit(id, name, role, pin, active)

    companion object {
        fun from(m: StaffMember) = StaffDraft(id = m.staff.id, name = m.staff.name, role = m.staff.role, active = m.active)
    }
}

data class StaffUiState(
    val members: List<StaffMember> = emptyList(),
    val editor: StaffDraft? = null,
)

interface StaffActions {
    fun add()
    fun edit(member: StaffMember)
    fun update(draft: StaffDraft)
    fun save()
    fun delete()
    fun close()
}

class StaffViewModel(private val repo: StaffRepository) : ViewModel(), StaffActions {
    private val editor = MutableStateFlow<StaffDraft?>(null)

    val state: StateFlow<StaffUiState> = combine(repo.staff, editor) { members, draft -> StaffUiState(members, draft) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StaffUiState())

    override fun add() { editor.value = StaffDraft() }
    override fun edit(member: StaffMember) { editor.value = StaffDraft.from(member) }
    override fun update(draft: StaffDraft) { editor.value = draft }
    override fun close() { editor.value = null }

    override fun save() {
        val draft = editor.value ?: return
        viewModelScope.launch {
            when (val r = repo.save(draft.toEdit())) {
                SaveStaffResult.Saved -> editor.value = null
                is SaveStaffResult.Invalid -> editor.update { it?.copy(nameError = r.nameError, pinError = r.pinError, error = r.general) }
            }
        }
    }

    override fun delete() {
        val draft = editor.value ?: return
        if (!draft.confirmDelete) return editor.update { it?.copy(confirmDelete = true) }
        viewModelScope.launch {
            when (val r = repo.delete(draft.id)) {
                SaveStaffResult.Saved -> editor.value = null
                is SaveStaffResult.Invalid -> editor.update { it?.copy(error = r.general, confirmDelete = false) }
            }
        }
    }

    class Factory(private val repo: StaffRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = StaffViewModel(repo) as T
    }
}
