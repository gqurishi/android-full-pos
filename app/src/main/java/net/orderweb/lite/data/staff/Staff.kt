package net.orderweb.lite.data.staff

data class Staff(
    val id: Long,
    val name: String,
    val role: StaffRole,
) {
    val firstName: String get() = name.trim().substringBefore(' ')
}

/** Basic users take orders. Admins also manage menu, staff, reports and settings. */
enum class StaffRole(val label: String, val description: String) {
    Basic("Basic", "Takes orders, clocks in and out"),
    Admin("Admin", "Full access: menu, staff, reports and settings"),
}
