package net.orderweb.lite.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CategoryEntity::class, MenuItemEntity::class, OptionGroupEntity::class, MenuOptionEntity::class,
        StaffEntity::class, ClockEventEntity::class, BusinessProfileEntity::class,
        OrderEntity::class, OrderLineEntity::class, PrinterEntity::class,
        OnlineOrderEntity::class, PrintJobEntity::class, OutboxEntity::class,
        DrawerEventEntity::class, ZReportEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun menuDao(): MenuDao
    abstract fun staffDao(): StaffDao
    abstract fun businessDao(): BusinessDao
    abstract fun orderDao(): OrderDao
    abstract fun printerDao(): PrinterDao
    abstract fun cloudDao(): CloudDao
    abstract fun drawerDao(): DrawerDao
    abstract fun reportDao(): ReportDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "orderweb-lite.db").build()
    }
}
