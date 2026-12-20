package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** One time the cash drawer was opened (or tried to be). */
@Entity(tableName = "drawer_event", indices = [Index("at")])
data class DrawerEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    @ColumnInfo(name = "staff_name") val staffName: String,
    /** See [net.orderweb.lite.data.drawer.DrawerReason]. */
    val reason: String,
    val note: String = "",
    @ColumnInfo(name = "order_number") val orderNumber: Int? = null,
    /** Null when the drawer opened; otherwise what went wrong. */
    val error: String? = null,
)

@Dao
interface DrawerDao {
    @Insert suspend fun insert(event: DrawerEventEntity): Long

    @Query("SELECT * FROM drawer_event WHERE at >= :from AND at < :to ORDER BY at DESC, id DESC")
    fun observeBetween(from: Long, to: Long): Flow<List<DrawerEventEntity>>
}
