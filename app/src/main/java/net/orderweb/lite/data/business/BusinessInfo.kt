package net.orderweb.lite.data.business

/** Placeholder until business details come from OrderWeb cloud. */
data class BusinessInfo(val name: String, val tillName: String) {
    val initials: String
        get() = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

    companion object {
        val Sample = BusinessInfo(name = "Urban Bistro", tillName = "Till 1")
    }
}
