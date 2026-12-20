package net.orderweb.lite.feature.reports

import com.github.takahirom.roborazzi.captureRoboImage
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderLine
import net.orderweb.lite.data.order.OrderStatus
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.report.BusinessDay
import net.orderweb.lite.data.report.CloudState
import net.orderweb.lite.data.report.OnlineSale
import net.orderweb.lite.data.report.SalesReport
import net.orderweb.lite.data.report.ZReport
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.navigation.Destination
import net.orderweb.lite.navigation.FeatureScreens
import net.orderweb.lite.navigation.SignedInApp
import net.orderweb.lite.ui.theme.OrderWebTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy
import java.time.LocalDateTime
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class ReportsScreenshotTest {
    private val menu = listOf(
        OrderLine("Latte", 1, 340), OrderLine("Cappuccino", 1, 330), OrderLine("Flat white", 1, 330), OrderLine("Americano", 1, 280),
        OrderLine("Croissant", 1, 260, vatPercent = 0), OrderLine("Blueberry muffin", 1, 300, vatPercent = 0),
        OrderLine("Ham & cheese toastie", 1, 550), OrderLine("Avocado on sourdough", 1, 650), OrderLine("Orange juice", 1, 250, vatPercent = 5),
    )
    private val staff = listOf("Tom Hughes", "Aisha Khan", "Sarah Mitchell")
    // Busy breakfast and lunch, quiet afternoon.
    private val perHour = mapOf(7 to 4, 8 to 9, 9 to 7, 10 to 5, 11 to 6, 12 to 10, 13 to 8, 14 to 4, 15 to 3, 16 to 2)

    private val orders: List<Order> = Random(3).let { r ->
        var n = 2001
        perHour.flatMap { (h, count) ->
            (0 until count).map {
                val lines = (1..r.nextInt(1, 4)).map { menu.random(r) }.groupBy { it.name }.map { (_, l) -> l.first().copy(quantity = l.size) }
                val t = at(Day, h, r.nextInt(0, 60))
                Order(
                    number = n++, type = if (r.nextInt(3) == 0) OrderType.EatIn else OrderType.Takeaway, createdAtMillis = t, staffName = staff.random(r),
                    payment = if (r.nextInt(10) < 3) PaymentMethod.Cash else PaymentMethod.Card, lines = lines,
                    status = when (n) { 2010 -> OrderStatus.Void; 2030 -> OrderStatus.Refunded; else -> OrderStatus.Completed },
                    statusAtMillis = if (n == 2030) t + 600_000 else null,
                    discountPence = if (n % 17 == 0) 100 else 0,
                )
            }
        }
    }
    private val online = listOf(
        OnlineSale(at(Day, 12, 15), 2670, true, false), OnlineSale(at(Day, 12, 40), 1850, true, false),
        OnlineSale(at(Day, 13, 5), 2290, false, false), OnlineSale(at(Day, 17, 30), 3120, true, false), OnlineSale(at(Day, 18, 0), 1500, true, true),
    )
    private val range = BusinessDay(4).range(Day, Day, London)
    private val report = SalesReport.build(range.first, range.second, orders, online, zone = London, dayStartHour = 4)
    private val earlier = listOf(
        ZReport(12, Day.minusDays(1), at(Day.minusDays(1), 22, 4), "Admin", report.copy(grossPence = 61_240, refundPence = 0, refundCount = 0), CloudState.Sent, null),
        ZReport(11, Day.minusDays(2), at(Day.minusDays(2), 21, 50), "Admin", report.copy(grossPence = 54_810), CloudState.Failed, "OrderWeb refused the key. Reports need the restaurant key."),
        ZReport(10, Day.minusDays(3), at(Day.minusDays(3), 22, 12), "Admin", report.copy(grossPence = 58_300), CloudState.NotSent, null),
    )
    private val base = ReportsState(
        fromDate = Day, toDate = Day, today = Day, report = report, zReports = earlier, loaded = true,
        staffNames = staff.sorted(), selectedHour = null,
    )

    private fun shot(name: String, state: ReportsState) = captureRoboImage("build/outputs/roborazzi/$name.png") {
        OrderWebTheme {
            SignedInApp(
                Staff(1, "Admin", StaffRole.Admin), Destination.Reports, BusinessInfo.Sample, LocalDateTime.of(2026, 12, 18, 17, 45),
                FeatureScreens({}, {}, {}, reports = {
                    ReportsContent(state, Proxy.newProxyInstance(javaClass.classLoader, arrayOf(ReportsActions::class.java)) { _, _, _ -> null } as ReportsActions, zone = London)
                }),
                {}, {}, {},
            )
        }
    }

    @Test fun today() = shot("reports_1_today", base)

    @Test fun hourPicked() = shot("reports_2_hour_picked", base.copy(selectedHour = 12, staff = null))

    @Test fun closeConfirm() = shot("reports_3_close_confirm", base.copy(confirmClose = true))

    @Test fun closed() {
        val z = ZReport(13, Day, at(Day, 22, 6), "Admin", report, CloudState.Sent, null)
        shot("reports_4_closed", base.copy(z = z, zReports = listOf(z) + earlier, message = "Day closed with Z report #13"))
    }

    @Config(qualifiers = "w1280dp-h1500dp-land-xhdpi")
    @Test fun fullPage() = shot("reports_5_full_page", base)
}
