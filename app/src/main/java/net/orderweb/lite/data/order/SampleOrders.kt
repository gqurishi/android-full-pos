package net.orderweb.lite.data.order

import net.orderweb.lite.data.order.OrderType
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Made-up orders so Order history can be tried before the order screen exists.
 * Only added in test (debug) builds.
 */
object SampleOrders {
    private val menu = listOf(
        OrderLine("Latte", 1, 340, "Regular, Whole"),
        OrderLine("Latte", 1, 420, "Large, Oat"),
        OrderLine("Cappuccino", 1, 330, "Regular, Semi-skimmed"),
        OrderLine("Flat white", 1, 330, "Whole"),
        OrderLine("Americano", 1, 280, "Regular"),
        OrderLine("Espresso", 1, 220),
        OrderLine("English breakfast", 1, 240),
        OrderLine("Chai latte", 1, 340, "Regular, Oat"),
        OrderLine("Croissant", 1, 260),
        OrderLine("Blueberry muffin", 1, 300),
        OrderLine("Carrot cake", 1, 380),
        OrderLine("Ham & cheese toastie", 1, 550),
        OrderLine("Avocado on sourdough", 1, 650),
        OrderLine("Sparkling water", 1, 180, vatPercent = 20),
    )
    private val staff = listOf("Tom Hughes", "Aisha Khan", "Sarah Mitchell")

    fun generate(today: LocalDate, zone: ZoneId, seed: Int = 7): List<Order> {
        val random = Random(seed)
        return (2 downTo 0).flatMap { daysAgo ->
            val day = today.minusDays(daysAgo.toLong())
            val count = if (daysAgo == 0) 14 else 18
            (0 until count).map { i ->
                val minutes = 7 * 60 + 30 + i * (9 * 60 / count) + random.nextInt(0, 15)
                val at = day.atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
                val lines = (1..random.nextInt(1, 5)).map { menu.random(random).copy(quantity = if (random.nextInt(6) == 0) 2 else 1) }
                    .groupBy { it.name to it.options }.map { (_, same) -> same.first().copy(quantity = same.sumOf { it.quantity }) }
                val type = if (random.nextBoolean()) OrderType.EatIn else OrderType.Takeaway
                val refunded = random.nextInt(25) == 0
                Order(
                    number = 0,
                    type = type,
                    status = if (refunded) OrderStatus.Refunded else OrderStatus.Completed,
                    statusAtMillis = if (refunded) at + 20 * 60_000 else null,
                    statusReason = if (refunded) "Wrong order" else "",
                    createdAtMillis = at,
                    staffName = staff.random(random),
                    reference = if (type == OrderType.EatIn) "Table ${random.nextInt(1, 13)}" else listOf("", "", "Jess", "Mo", "Daniel").random(random),
                    payment = if (random.nextInt(4) == 0) PaymentMethod.Cash else PaymentMethod.Card,
                    lines = lines,
                )
            }
        }
    }
}
