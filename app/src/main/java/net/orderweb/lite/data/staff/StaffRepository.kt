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
            Staff(id = "1", name = "Sarah Mitchell", role = StaffRole.Admin, pin = "1234"),
            Staff(id = "2", name = "Tom Hughes", role = StaffRole.Basic, pin = "1111"),
            Staff(id = "3", name = "Aisha Khan", role = StaffRole.Basic, pin = "2580"),
        )
    }
}
