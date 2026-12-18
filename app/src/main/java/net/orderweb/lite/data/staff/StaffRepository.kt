package net.orderweb.lite.data.staff

/** Looks up staff by PIN. Real storage (Room + cloud sync) comes in a later stage. */
interface StaffRepository {
    fun findByPin(pin: String): Staff?
}

/** Placeholder staff for the UI stage. */
class InMemoryStaffRepository(
    private val staff: List<Staff> = SampleStaff,
) : StaffRepository {
    override fun findByPin(pin: String): Staff? = staff.firstOrNull { it.pin == pin }

    companion object {
        val SampleStaff = listOf(
            Staff(id = "1", name = "Sarah", role = StaffRole.Manager, pin = "1234"),
            Staff(id = "2", name = "Tom", role = StaffRole.Staff, pin = "1111"),
            Staff(id = "3", name = "Aisha", role = StaffRole.Staff, pin = "2580"),
        )
    }
}
