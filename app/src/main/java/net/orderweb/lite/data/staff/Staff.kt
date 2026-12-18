package net.orderweb.lite.data.staff

data class Staff(
    val id: String,
    val name: String,
    val role: StaffRole,
    val pin: String,
) {
    val initials: String
        get() = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
}

/** Basic users take orders. Admins also manage menu, staff, reports and settings. */
enum class StaffRole { Basic, Admin }
