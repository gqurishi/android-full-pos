package net.orderweb.lite.data.staff

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.ClockEventEntity
import net.orderweb.lite.data.db.StaffEntity
import java.security.MessageDigest

/** Staff and their PINs, stored on the device. */
interface StaffRepository {
    val staff: Flow<List<StaffMember>>

    suspend fun findByPin(pin: String): Staff?

    /** Records a clock in or out and returns true if the person is now clocked in. */
    suspend fun toggleClock(staffId: Long, atMillis: Long = System.currentTimeMillis()): Boolean

    suspend fun save(edit: StaffEdit): SaveStaffResult
    suspend fun delete(id: Long): SaveStaffResult
}

/** A staff member as the Staff screen shows them. */
data class StaffMember(
    val staff: Staff,
    val active: Boolean,
    val clockedIn: Boolean,
    val lastClockAtMillis: Long?,
)

/** What the admin typed. A blank [pin] on an existing person keeps their current PIN. */
data class StaffEdit(
    val id: Long = 0,
    val name: String,
    val role: StaffRole,
    val pin: String,
    val active: Boolean = true,
)

sealed interface SaveStaffResult {
    data object Saved : SaveStaffResult
    data class Invalid(val nameError: String? = null, val pinError: String? = null, val general: String? = null) : SaveStaffResult
}

fun isValidPin(pin: String) = pin.length == PIN_DIGITS && pin.all { it.isDigit() }

const val PIN_DIGITS = 4

class RoomStaffRepository(private val db: AppDatabase) : StaffRepository {
    private val dao = db.staffDao()

    override val staff: Flow<List<StaffMember>> = dao.observeStaff().map { rows ->
        rows.map { StaffMember(it.staff.toModel(), it.staff.active, it.lastClockedIn == true, it.lastClockAt) }
    }

    override suspend fun findByPin(pin: String): Staff? =
        dao.findByPinHash(hashPin(pin))?.takeIf { it.active }?.toModel()

    override suspend fun toggleClock(staffId: Long, atMillis: Long): Boolean = db.withTransaction {
        val nowIn = dao.lastClockedIn(staffId) != true
        dao.insertClockEvent(ClockEventEntity(staffId = staffId, clockedIn = nowIn, atMillis = atMillis))
        nowIn
    }

    override suspend fun save(edit: StaffEdit): SaveStaffResult = db.withTransaction {
        val name = edit.name.trim()
        val existing = if (edit.id != 0L) dao.get(edit.id) else null
        val changingPin = edit.id == 0L || edit.pin.isNotEmpty()

        val nameError = if (name.isEmpty()) "Enter a name" else null
        var pinError = when {
            changingPin && !isValidPin(edit.pin) -> "PIN must be $PIN_DIGITS digits"
            else -> null
        }
        val hash = if (changingPin) hashPin(edit.pin) else existing?.pinHash.orEmpty()
        if (pinError == null && changingPin) {
            val owner = dao.findByPinHash(hash)
            if (owner != null && owner.id != edit.id) pinError = "Someone else already uses this PIN"
        }
        if (nameError != null || pinError != null) return@withTransaction SaveStaffResult.Invalid(nameError, pinError)

        val losesAdmin = existing?.role == StaffRole.Admin.name && existing.active &&
            (edit.role != StaffRole.Admin || !edit.active)
        if (losesAdmin && dao.activeAdminsExcluding(edit.id) == 0) {
            return@withTransaction SaveStaffResult.Invalid(general = "Keep at least one active admin, or nobody can manage the till.")
        }

        val entity = StaffEntity(id = edit.id, name = name, role = edit.role.name, pinHash = hash, active = edit.active)
        if (edit.id == 0L) dao.insert(entity) else dao.update(entity)
        SaveStaffResult.Saved
    }

    override suspend fun delete(id: Long): SaveStaffResult = db.withTransaction {
        val existing = dao.get(id) ?: return@withTransaction SaveStaffResult.Saved
        if (existing.role == StaffRole.Admin.name && existing.active && dao.activeAdminsExcluding(id) == 0) {
            return@withTransaction SaveStaffResult.Invalid(general = "This is the only admin. Make someone else an admin first.")
        }
        dao.delete(id)
        SaveStaffResult.Saved
    }

    /** Adds starter staff on first launch so the till can be opened. */
    suspend fun seedIfEmpty() {
        if (dao.count() > 0) return
        SampleStaff.forEach { (staff, pin) ->
            dao.insert(StaffEntity(name = staff.name, role = staff.role.name, pinHash = hashPin(pin), active = true))
        }
    }

    companion object {
        /** Starter staff. The admin should change these PINs. */
        val SampleStaff = listOf(
            Staff(0, "Sarah Mitchell", StaffRole.Admin) to "1234",
            Staff(0, "Tom Hughes", StaffRole.Basic) to "1111",
            Staff(0, "Aisha Khan", StaffRole.Basic) to "2580",
        )

        fun hashPin(pin: String): String =
            MessageDigest.getInstance("SHA-256").digest("orderweb-lite:$pin".toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}

private fun StaffEntity.toModel() = Staff(
    id = id, name = name,
    role = runCatching { StaffRole.valueOf(role) }.getOrDefault(StaffRole.Basic),
)
