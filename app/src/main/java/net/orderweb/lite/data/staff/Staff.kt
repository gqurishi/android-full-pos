package net.orderweb.lite.data.staff

data class Staff(
    val id: String,
    val name: String,
    val role: StaffRole,
    val pin: String,
)

enum class StaffRole { Manager, Staff }
