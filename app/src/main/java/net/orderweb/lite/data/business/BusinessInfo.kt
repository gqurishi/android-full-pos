package net.orderweb.lite.data.business

/** What the till shows about the business: name, logo and which till this is. */
data class BusinessInfo(val name: String, val tillName: String, val logoPath: String? = null) {
    val initials: String
        get() = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

    companion object {
        val Sample = BusinessInfo(name = "Urban Bistro", tillName = "Till 1")
    }
}

/** The business's own details, edited in Settings > Business profile. */
data class BusinessProfile(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val website: String = "",
    val addressLine1: String = "",
    val addressLine2: String = "",
    val city: String = "",
    val postcode: String = "",
    val vatNumber: String = "",
    val logoPath: String? = null,
)
