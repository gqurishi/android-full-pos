package net.orderweb.lite.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A closed business day. [json] is the report as it was at closing, so later refunds never change it. */
@Entity(tableName = "z_report", indices = [Index(value = ["number"], unique = true), Index(value = ["business_date"], unique = true)])
data class ZReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: Int,
    /** yyyy-MM-dd of the business day. */
    @ColumnInfo(name = "business_date") val businessDate: String,
    @ColumnInfo(name = "closed_at") val closedAt: Long,
    @ColumnInfo(name = "closed_by") val closedBy: String,
    val json: String,
    /** See [net.orderweb.lite.data.report.CloudState]. */
    @ColumnInfo(name = "cloud_state") val cloudState: String,
    @ColumnInfo(name = "cloud_error") val cloudError: String? = null,
)

@Dao
interface ReportDao {
    @Insert suspend fun insert(report: ZReportEntity): Long

    @Query("SELECT * FROM z_report ORDER BY number DESC")
    fun observeAll(): Flow<List<ZReportEntity>>

    @Query("SELECT * FROM z_report WHERE business_date = :date")
    suspend fun byDate(date: String): ZReportEntity?

    @Query("SELECT * FROM z_report WHERE number = :number")
    suspend fun byNumber(number: Int): ZReportEntity?

    @Query("SELECT COALESCE(MAX(number), 0) FROM z_report")
    suspend fun maxNumber(): Int

    @Query("UPDATE z_report SET cloud_state = :state, cloud_error = :error WHERE number = :number")
    suspend fun setCloud(number: Int, state: String, error: String?)
}
