package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * An OrderWeb online order held on this till. [id] is OrderWeb's order id and the primary key,
 * so two copies arriving together (WebSocket and pull) can never both be saved.
 */
@Entity(tableName = "online_order")
data class OnlineOrderEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "order_number") val orderNumber: String,
    /** The order exactly as OrderWeb sent it (contract v2). */
    val json: String,
    /** See [net.orderweb.lite.cloud.PrintState]. */
    @ColumnInfo(name = "print_state") val printState: String,
    /** When the kitchen ticket is due (advance orders: 3 hours before), epoch millis. */
    @ColumnInfo(name = "print_at") val printAt: Long?,
    @ColumnInfo(name = "scheduled_for") val scheduledFor: Long?,
    val cancelled: Boolean = false,
    /** Finished and paid at the till. */
    val completed: Boolean = false,
    @ColumnInfo(name = "payment_status") val paymentStatus: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "received_at") val receivedAt: Long,
    /** False until staff have looked at it; drives the new-order alert. */
    val seen: Boolean = false,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
)

/** One thing to print for an online order. Unique per order and type, so a ticket is never queued twice. */
@Entity(tableName = "print_job", indices = [Index(value = ["order_id", "type"], unique = true)])
data class PrintJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "order_id") val orderId: String,
    /** "ticket", "changed" or "cancel". */
    val type: String,
    /** "pending", "done" or "failed". Failed jobs are retried. */
    val state: String = "pending",
    val attempts: Int = 0,
    @ColumnInfo(name = "due_at") val dueAt: Long,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
)

/**
 * A request to OrderWeb that must get through (received, printed, failed, completed acks).
 * Retried with the same idempotency key and exactly the same body until the server answers.
 */
@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val body: String,
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String?,
    @ColumnInfo(name = "order_id") val orderId: String?,
    val attempts: Int = 0,
    @ColumnInfo(name = "next_try_at") val nextTryAt: Long,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
)

@Dao
interface CloudDao {
    @Query("SELECT * FROM online_order ORDER BY created_at DESC")
    fun observeOrders(): Flow<List<OnlineOrderEntity>>

    @Query("SELECT * FROM online_order WHERE id = :id")
    suspend fun order(id: String): OnlineOrderEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrder(order: OnlineOrderEntity): Long

    @Update suspend fun updateOrder(order: OnlineOrderEntity)

    @Query("UPDATE online_order SET seen = 1 WHERE seen = 0")
    suspend fun markAllSeen()

    @Query("SELECT COUNT(*) FROM online_order")
    suspend fun orderCount(): Int

    @Query("SELECT COUNT(*) FROM online_order WHERE cancelled = 0 AND print_state IN ('Queued', 'Failed', 'Review')")
    suspend fun pendingPrintCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertJob(job: PrintJobEntity): Long

    @Query("SELECT * FROM print_job WHERE order_id = :orderId AND type = :type")
    suspend fun job(orderId: String, type: String): PrintJobEntity?

    @Update suspend fun updateJob(job: PrintJobEntity)

    @Query("SELECT * FROM print_job WHERE state != 'done' AND due_at <= :now ORDER BY due_at, id")
    suspend fun dueJobs(now: Long): List<PrintJobEntity>

    @Query("SELECT MIN(due_at) FROM print_job WHERE state != 'done'")
    suspend fun nextJobDue(): Long?

    @Query("DELETE FROM print_job WHERE order_id = :orderId AND type = :type AND state != 'done'")
    suspend fun cancelJob(orderId: String, type: String)

    @Insert suspend fun insertOutbox(item: OutboxEntity): Long

    @Query("SELECT * FROM outbox WHERE next_try_at <= :now ORDER BY id LIMIT 20")
    suspend fun dueOutbox(now: Long): List<OutboxEntity>

    @Query("SELECT MIN(next_try_at) FROM outbox")
    suspend fun nextOutboxDue(): Long?

    @Update suspend fun updateOutbox(item: OutboxEntity)

    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun deleteOutbox(id: Long)

    @Query("UPDATE outbox SET next_try_at = 0")
    suspend fun retryOutboxNow()

    @Query("SELECT COUNT(*) FROM outbox")
    fun observeOutboxCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM outbox")
    suspend fun outboxCount(): Int

    @Query("SELECT * FROM outbox ORDER BY id")
    suspend fun allOutbox(): List<OutboxEntity>
}
