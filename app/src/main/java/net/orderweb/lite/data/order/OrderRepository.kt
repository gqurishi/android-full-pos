package net.orderweb.lite.data.order

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.OrderEntity
import net.orderweb.lite.data.db.OrderLineEntity
import net.orderweb.lite.data.db.OrderWithLines
import net.orderweb.lite.data.order.OrderType

/** Saved orders. The order screen will call [save]; Order history reads them back. */
class OrderRepository(private val db: AppDatabase) {
    private val dao = db.orderDao()

    fun ordersBetween(fromMillis: Long, toMillis: Long): Flow<List<Order>> =
        dao.observeBetween(fromMillis, toMillis).map { rows -> rows.map { it.toModel() } }

    /** Saves a new order with the next order number, and returns that number. */
    suspend fun save(order: Order): Int = db.withTransaction {
        val number = dao.maxNumber() + 1
        val id = dao.insert(order.copy(number = number).toEntity())
        dao.insertLines(order.lines.mapIndexed { i, l ->
            OrderLineEntity(orderId = id, position = i, name = l.name, quantity = l.quantity, unitPricePence = l.unitPricePence, options = l.options, vatPercent = l.vatPercent)
        })
        number
    }

    /** Sold, refunded or voided in the range: what a report needs. */
    fun activityBetween(fromMillis: Long, toMillis: Long): Flow<List<Order>> =
        dao.observeActivityBetween(fromMillis, toMillis).map { rows -> rows.map { it.toModel() } }

    /** Refunds or voids a completed order. Returns false if it was already refunded or voided. */
    suspend fun setStatus(orderId: Long, status: OrderStatus, by: String, reason: String, atMillis: Long = System.currentTimeMillis()): Boolean {
        require(status != OrderStatus.Completed)
        return dao.updateStatus(orderId, status.name, atMillis, by, reason.trim()) > 0
    }

    suspend fun markPrinted(orderId: Long) = dao.incrementPrintCount(orderId)

    suspend fun isEmpty() = dao.count() == 0

    /** The number the next saved order will get. */
    suspend fun nextNumber() = dao.maxNumber() + 1
}

private fun OrderWithLines.toModel() = Order(
    id = order.id,
    number = order.number,
    type = runCatching { OrderType.valueOf(order.type) }.getOrDefault(OrderType.Takeaway),
    status = runCatching { OrderStatus.valueOf(order.status) }.getOrDefault(OrderStatus.Completed),
    createdAtMillis = order.createdAt,
    staffName = order.staffName,
    reference = order.reference,
    payment = runCatching { PaymentMethod.valueOf(order.payment) }.getOrDefault(PaymentMethod.Card),
    lines = lines.sortedBy { it.position }.map { OrderLine(it.name, it.quantity, it.unitPricePence, it.options, it.vatPercent) },
    printCount = order.printCount,
    discountPence = order.discountPence,
    note = order.note,
    tenderedPence = order.tenderedPence,
    statusAtMillis = order.statusAt,
    statusBy = order.statusBy,
    statusReason = order.statusReason,
)

private fun Order.toEntity() = OrderEntity(
    id = id, number = number, type = type.name, status = status.name, createdAt = createdAtMillis,
    staffName = staffName, reference = reference.trim(), payment = payment.name, totalPence = totalPence, printCount = printCount,
    discountPence = discountPence, note = note.trim(), tenderedPence = tenderedPence,
    statusAt = statusAtMillis, statusBy = statusBy, statusReason = statusReason,
)
