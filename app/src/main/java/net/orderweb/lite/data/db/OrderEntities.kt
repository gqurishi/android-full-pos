package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "orders", indices = [Index(value = ["number"], unique = true), Index("created_at")])
data class OrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: Int,
    val type: String,
    val status: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "staff_name") val staffName: String,
    val reference: String,
    val payment: String,
    @ColumnInfo(name = "total_pence") val totalPence: Long,
    @ColumnInfo(name = "print_count") val printCount: Int,
    @ColumnInfo(name = "discount_pence", defaultValue = "0") val discountPence: Long = 0,
    @ColumnInfo(defaultValue = "") val note: String = "",
    @ColumnInfo(name = "tendered_pence") val tenderedPence: Long? = null,
    /** When it was refunded or voided. */
    @ColumnInfo(name = "status_at") val statusAt: Long? = null,
    @ColumnInfo(name = "status_by", defaultValue = "") val statusBy: String = "",
    @ColumnInfo(name = "status_reason", defaultValue = "") val statusReason: String = "",
)

@Entity(
    tableName = "order_line",
    foreignKeys = [ForeignKey(OrderEntity::class, ["id"], ["order_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("order_id")],
)
data class OrderLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "order_id") val orderId: Long,
    val position: Int,
    val name: String,
    val quantity: Int,
    @ColumnInfo(name = "unit_price_pence") val unitPricePence: Long,
    val options: String,
    @ColumnInfo(name = "vat_percent") val vatPercent: Int,
)

data class OrderWithLines(
    @Embedded val order: OrderEntity,
    @Relation(parentColumn = "id", entityColumn = "order_id") val lines: List<OrderLineEntity>,
)

@Dao
interface OrderDao {
    /** Orders created in [fromMillis, toMillis), newest first. */
    @Transaction
    @Query("SELECT * FROM orders WHERE created_at >= :fromMillis AND created_at < :toMillis ORDER BY created_at DESC, id DESC")
    fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<OrderWithLines>>

    /** Orders sold, refunded or voided in [fromMillis, toMillis), for reports. */
    @Transaction
    @Query("SELECT * FROM orders WHERE (created_at >= :fromMillis AND created_at < :toMillis) OR (status_at >= :fromMillis AND status_at < :toMillis) ORDER BY created_at")
    fun observeActivityBetween(fromMillis: Long, toMillis: Long): Flow<List<OrderWithLines>>

    @Query("UPDATE orders SET status = :status, status_at = :at, status_by = :by, status_reason = :reason WHERE id = :id AND status = 'Completed'")
    suspend fun updateStatus(id: Long, status: String, at: Long, by: String, reason: String): Int

    @Query("SELECT COALESCE(MAX(number), 1000) FROM orders")
    suspend fun maxNumber(): Int

    @Query("SELECT COUNT(*) FROM orders")
    suspend fun count(): Int

    @Insert suspend fun insert(order: OrderEntity): Long
    @Insert suspend fun insertLines(lines: List<OrderLineEntity>)

    @Query("UPDATE orders SET print_count = print_count + 1 WHERE id = :id")
    suspend fun incrementPrintCount(id: Long)
}
