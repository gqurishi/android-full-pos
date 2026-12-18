package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "printer")
data class PrinterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** "network" or "usb". */
    val kind: String,
    val host: String?,
    val port: Int?,
    @ColumnInfo(name = "usb_vendor_id") val usbVendorId: Int?,
    @ColumnInfo(name = "usb_product_id") val usbProductId: Int?,
    @ColumnInfo(name = "usb_label") val usbLabel: String?,
    val paper: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "open_drawer_on_cash") val openDrawerOnCash: Boolean,
)

@Dao
interface PrinterDao {
    @Query("SELECT * FROM printer ORDER BY is_default DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<PrinterEntity>>

    @Query("SELECT * FROM printer WHERE is_default = 1 LIMIT 1")
    suspend fun getDefault(): PrinterEntity?

    @Query("SELECT COUNT(*) FROM printer")
    suspend fun count(): Int

    @Query("UPDATE printer SET is_default = 0")
    suspend fun clearDefault()

    @Query("UPDATE printer SET is_default = 1 WHERE id = :id")
    suspend fun markDefault(id: Long)

    @Query("UPDATE printer SET is_default = 1 WHERE id = (SELECT id FROM printer ORDER BY id LIMIT 1) AND NOT EXISTS (SELECT 1 FROM printer WHERE is_default = 1)")
    suspend fun ensureDefault()

    @Insert suspend fun insert(printer: PrinterEntity): Long
    @Update suspend fun update(printer: PrinterEntity)

    @Query("DELETE FROM printer WHERE id = :id")
    suspend fun delete(id: Long)
}
