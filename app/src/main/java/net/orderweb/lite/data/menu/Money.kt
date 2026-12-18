package net.orderweb.lite.data.menu

/** Formats pence as pounds, e.g. 280 -> "£2.80". */
fun formatPence(pence: Long): String {
    val sign = if (pence < 0) "-" else ""
    val abs = kotlin.math.abs(pence)
    return "$sign£${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/** Formats a price change on an option, e.g. 30 -> "+£0.30"; 0 -> "". */
fun formatDelta(pence: Long): String = when {
    pence > 0 -> "+" + formatPence(pence)
    pence < 0 -> formatPence(pence)
    else -> ""
}

/** Pence as an editable string, e.g. 280 -> "2.80", 0 -> "". */
fun penceToInput(pence: Long): String = if (pence == 0L) "" else formatPence(pence).removePrefix("£")

/**
 * Reads a typed price such as "2.8", "2.80", "£3" or ".5" into pence.
 * Returns null when it is not a valid amount.
 */
fun parsePence(input: String): Long? {
    val text = input.trim().removePrefix("£").trim()
    if (text.isEmpty()) return null
    val match = Regex("""^(\d{0,5})(?:\.(\d{0,2}))?$""").matchEntire(text) ?: return null
    val (pounds, pennies) = match.destructured
    if (pounds.isEmpty() && pennies.isEmpty()) return null
    return (pounds.ifEmpty { "0" }.toLong() * 100) + pennies.padEnd(2, '0').ifEmpty { "00" }.toLong()
}
