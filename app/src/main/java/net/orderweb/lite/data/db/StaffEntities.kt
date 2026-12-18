package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "staff", indices = [Index(value = ["pin_hash"], unique = true)])
data class StaffEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    /** SHA-256 of the PIN; the PIN itself is never stored. */
    @ColumnInfo(name = "pin_hash") val pinHash: String,
    val active: Boolean,
)

@Entity(
    tableName = "clock_event",
    foreignKeys = [ForeignKey(StaffEntity::class, ["id"], ["staff_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("staff_id")],
)
data class ClockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "staff_id") val staffId: Long,
    @ColumnInfo(name = "clocked_in") val clockedIn: Boolean,
    @ColumnInfo(name = "at_millis") val atMillis: Long,
)

/** One row (id 1) holding the business's own details. */
@Entity(tableName = "business_profile")
data class BusinessProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val phone: String,
    val email: String,
    val website: String,
    @ColumnInfo(name = "address_line1") val addressLine1: String,
    @ColumnInfo(name = "address_line2") val addressLine2: String,
    val city: String,
    val postcode: String,
    @ColumnInfo(name = "vat_number") val vatNumber: String,
    @ColumnInfo(name = "logo_path") val logoPath: String?,
)

data class StaffWithLastClock(
    @androidx.room.Embedded val staff: StaffEntity,
    @ColumnInfo(name = "last_clocked_in") val lastClockedIn: Boolean?,
    @ColumnInfo(name = "last_clock_at") val lastClockAt: Long?,
)

@Dao
interface StaffDao {
    @Query(
        """SELECT staff.*,
             (SELECT clocked_in FROM clock_event WHERE staff_id = staff.id ORDER BY at_millis DESC, id DESC LIMIT 1) AS last_clocked_in,
             (SELECT at_millis FROM clock_event WHERE staff_id = staff.id ORDER BY at_millis DESC, id DESC LIMIT 1) AS last_clock_at
           FROM staff ORDER BY role = 'Admin' DESC, name COLLATE NOCASE"""
    )
    fun observeStaff(): Flow<List<StaffWithLastClock>>

    @Query("SELECT * FROM staff WHERE pin_hash = :pinHash LIMIT 1")
    suspend fun findByPinHash(pinHash: String): StaffEntity?

    @Query("SELECT COUNT(*) FROM staff")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM staff WHERE role = 'Admin' AND active = 1 AND id != :excludingId")
    suspend fun activeAdminsExcluding(excludingId: Long): Int

    @Query("SELECT * FROM staff WHERE id = :id")
    suspend fun get(id: Long): StaffEntity?

    @Insert suspend fun insert(staff: StaffEntity): Long
    @Update suspend fun update(staff: StaffEntity)

    @Query("DELETE FROM staff WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT clocked_in FROM clock_event WHERE staff_id = :staffId ORDER BY at_millis DESC, id DESC LIMIT 1")
    suspend fun lastClockedIn(staffId: Long): Boolean?

    @Insert suspend fun insertClockEvent(event: ClockEventEntity): Long

    @Query("SELECT * FROM clock_event WHERE staff_id = :staffId ORDER BY at_millis DESC, id DESC LIMIT :limit")
    suspend fun recentClockEvents(staffId: Long, limit: Int): List<ClockEventEntity>
}

@Dao
interface BusinessDao {
    @Query("SELECT * FROM business_profile WHERE id = 1")
    fun observe(): Flow<BusinessProfileEntity?>

    @Query("SELECT * FROM business_profile WHERE id = 1")
    suspend fun get(): BusinessProfileEntity?

    @Upsert suspend fun upsert(profile: BusinessProfileEntity)
}
