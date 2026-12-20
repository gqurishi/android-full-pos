package net.orderweb.lite.feature.drawer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.drawer.CashDrawer
import net.orderweb.lite.data.drawer.DrawerEvent
import net.orderweb.lite.data.drawer.DrawerHardware
import net.orderweb.lite.data.drawer.DrawerReason
import net.orderweb.lite.data.printer.PrinterConfig
import net.orderweb.lite.data.printer.PrinterConnection
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.navigation.Destination
import net.orderweb.lite.navigation.FeatureScreens
import net.orderweb.lite.navigation.SignedInApp
import net.orderweb.lite.ui.theme.OrderWebTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private class FakeHardware(var printer: PrinterConfig?, var error: String? = null) : DrawerHardware {
    var kicks = 0
    override suspend fun drawerPrinter() = printer
    override suspend fun kick(printer: PrinterConfig): String? { kicks++; return error }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class CashDrawerTest {
    private val printer = PrinterConfig(1, "Front counter", PrinterConnection.Network("192.168.1.50"), isDefault = true)
    private fun db() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()

    @Test fun `opening by hand kicks the drawer and logs who and why`() = runTest {
        val hw = FakeHardware(printer)
        val drawer = CashDrawer(db(), hw) { 5_000 }
        assertNull(drawer.open("Admin", DrawerReason.Change, "  £20 into coins "))
        assertEquals(1, hw.kicks)
        val e = drawer.eventsBetween(0, 10_000).first().single()
        assertEquals("Admin", e.staffName); assertEquals(DrawerReason.Change, e.reason); assertEquals("£20 into coins", e.note); assertTrue(e.ok)
    }

    @Test fun `no printer gives a message and logs the failed try`() = runTest {
        val drawer = CashDrawer(db(), FakeHardware(null)) { 5_000 }
        assertNotNull(drawer.open("Admin", DrawerReason.NoSale))
        assertTrue(!drawer.eventsBetween(0, 10_000).first().single().ok)
    }

    @Test fun `cash sale opens only when the printer is set to`() = runTest {
        val hw = FakeHardware(printer.copy(openDrawerOnCash = false))
        val drawer = CashDrawer(db(), hw) { 5_000 }
        assertNull(drawer.openForCashSale("Tom", 1004))
        assertEquals(0, hw.kicks)
        assertTrue(drawer.eventsBetween(0, 10_000).first().isEmpty())

        hw.printer = printer
        drawer.openForCashSale("Tom", 1005)
        assertEquals(1, hw.kicks)
        val e = drawer.eventsBetween(0, 10_000).first().single()
        assertEquals(DrawerReason.CashSale, e.reason); assertEquals(1005, e.orderNumber); assertEquals("Tom", e.staffName)
    }

    @Test fun screen() {
        val zone = ZoneId.systemDefault()
        fun at(h: Int, m: Int) = LocalDate.of(2026, 12, 18).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        val state = CashDrawerState(
            printer = printer, printerChecked = true, cashSalesPence = 18_450, cashSalesCount = 14,
            reason = DrawerReason.Change, note = "Swap £20 note",
            result = DrawerResult(true, "Drawer opened"),
            events = listOf(
                DrawerEvent(5, at(16, 10), "Admin", DrawerReason.Change, "Swap £20 note", null, null),
                DrawerEvent(4, at(15, 42), "Tom Hughes", DrawerReason.CashSale, "", 1014, null),
                DrawerEvent(3, at(13, 5), "Sara Khan", DrawerReason.PayOut, "Milk from shop", null, null),
                DrawerEvent(2, at(11, 20), "Tom Hughes", DrawerReason.CashSale, "", 1006, "Printer offline"),
                DrawerEvent(1, at(8, 2), "Admin", DrawerReason.Float, "£100 float", null, null),
            ),
        )
        val actions = object : CashDrawerActions {
            override fun selectReason(reason: DrawerReason) {}
            override fun editNote(note: String) {}
            override fun open() {}
        }
        captureRoboImage("build/outputs/roborazzi/drawer_1_screen.png") {
            OrderWebTheme {
                SignedInApp(
                    Staff(1, "Admin", StaffRole.Admin), Destination.CashDrawer, BusinessInfo.Sample, LocalDateTime.of(2026, 12, 18, 16, 16),
                    FeatureScreens({}, {}, {}, cashDrawer = { CashDrawerContent(state, actions, zone) }),
                    {}, {}, {},
                )
            }
        }
    }
}
