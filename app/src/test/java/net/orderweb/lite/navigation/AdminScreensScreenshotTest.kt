package net.orderweb.lite.navigation

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.SampleMenu
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffMember
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.feature.menu.CategoryDraft
import net.orderweb.lite.feature.menu.ItemDraft
import net.orderweb.lite.feature.menu.MenuEditorActions
import net.orderweb.lite.feature.menu.MenuEditorContent
import net.orderweb.lite.feature.menu.MenuEditorState
import net.orderweb.lite.feature.settings.BusinessProfileContent
import net.orderweb.lite.feature.settings.BusinessProfileUiState
import net.orderweb.lite.feature.staff.StaffActions
import net.orderweb.lite.feature.staff.StaffContent
import net.orderweb.lite.feature.staff.StaffDraft
import net.orderweb.lite.feature.staff.StaffUiState
import net.orderweb.lite.ui.theme.OrderWebTheme
import net.orderweb.lite.feature.orders.range
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.reflect.Proxy
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Screenshots of the admin screens with sample data. Record with `./gradlew recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class AdminScreensScreenshotTest {
    private val now = LocalDateTime.of(2026, 12, 18, 16, 16)
    private val admin = Staff(1, "Sarah Mitchell", StaffRole.Admin)

    private val categories = SampleMenu.categories.mapIndexed { i, (c, items) -> c.copy(id = i + 1L, itemCount = items.size, position = i) }
    private val items: List<MenuItem> = SampleMenu.categories.flatMapIndexed { ci, (_, items) ->
        items.mapIndexed { ii, it -> it.copy(id = ci * 100L + ii + 1, categoryId = ci + 1L) }
    }.map { if (it.name == "Mocha") it.copy(available = false) else it }
    private val coffee = MenuEditorState(categories, 1, items.filter { it.categoryId == 1L }, loading = false)

    private inline fun <reified T> noOp(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> null } as T

    private fun shot(name: String, destination: Destination, screens: FeatureScreens = FeatureScreens({}, {}, {})) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            OrderWebTheme {
                SignedInApp(admin, destination, BusinessInfo.Sample, now, screens, {}, {}, {})
            }
        }

    private fun menu(state: MenuEditorState) = FeatureScreens({ MenuEditorContent(state, noOp<MenuEditorActions>()) }, {}, {})

    @Test fun menuEditor() = shot("admin_1_menu_editor", Destination.MenuEditor, menu(coffee))

    @Test fun menuItemEditor() {
        val latte = items.first { it.name == "Latte" }
        shot("admin_2_menu_item_editor", Destination.MenuEditor, menu(coffee.copy(itemEditor = ItemDraft.from(latte))))
    }

    @Test fun menuCategoryEditor() =
        shot("admin_3_menu_category_editor", Destination.MenuEditor, menu(coffee.copy(categoryEditor = CategoryDraft.from(categories[0]))))

    @Test fun menuSearch() {
        val q = "latte"
        shot("admin_4_menu_search", Destination.MenuEditor, menu(coffee.copy(query = q, items = items.filter { it.name.contains(q, true) })))
    }

    private val zone = ZoneId.of("Europe/London")
    private fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 18, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val members = listOf(
        StaffMember(admin, true, true, at(8, 2)),
        StaffMember(Staff(2, "Aisha Khan", StaffRole.Basic), true, true, at(9, 14)),
        StaffMember(Staff(3, "James O'Neill", StaffRole.Basic), true, false, at(15, 30)),
        StaffMember(Staff(4, "Tom Hughes", StaffRole.Basic), true, false, null),
        StaffMember(Staff(5, "Priya Shah", StaffRole.Basic), false, false, null),
    )

    @Composable private fun StaffScreen(state: StaffUiState) = StaffContent(state, noOp<StaffActions>(), zone = zone)

    @Test fun staff() = shot("admin_5_staff", Destination.Staff, FeatureScreens({}, { StaffScreen(StaffUiState(members)) }, {}))

    @Test fun staffEditor() = shot(
        "admin_6_staff_editor", Destination.Staff,
        FeatureScreens({}, { StaffScreen(StaffUiState(members, StaffDraft(name = "Ben Carter", pin = "48"))) }, {}),
    )

    @Test fun settings() = shot("admin_7_settings", Destination.Settings)

    @Test fun businessProfile() = shot(
        "admin_8_business_profile", Destination.BusinessProfile,
        FeatureScreens({}, {}, {
            BusinessProfileContent(
                BusinessProfileUiState(
                    BusinessProfile(
                        name = "Urban Bistro", phone = "020 7946 0123", email = "hello@urbanbistro.co.uk",
                        addressLine1 = "12 High Street", city = "London", postcode = "N1 7GU",
                    ),
                    loaded = true,
                ),
                {}, {}, {}, {},
            )
        }),
    )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class OrderHistoryScreenshotTest {
    private val zone = ZoneId.of("Europe/London")
    private val today = java.time.LocalDate.now(zone)
    private val orders = net.orderweb.lite.data.order.SampleOrders.generate(today, zone)
        .mapIndexed { i, o -> o.copy(id = i + 1L, number = 1001 + i) }
        .reversed()
    private val todays = net.orderweb.lite.feature.orders.Period.Today.range(today, zone)
        .let { (from, to) -> orders.filter { it.createdAtMillis in from until to } }

    private fun shot(name: String, state: net.orderweb.lite.feature.orders.OrderHistoryState, staff: Staff = Staff(2, "Tom Hughes", StaffRole.Basic)) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            OrderWebTheme {
                SignedInApp(
                    staff, Destination.OrderHistory, BusinessInfo.Sample, LocalDateTime.now(zone),
                    FeatureScreens({}, {}, {}, {
                        net.orderweb.lite.feature.orders.OrderHistoryContent(
                            state,
                            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(net.orderweb.lite.feature.orders.OrderHistoryActions::class.java)) { _, _, _ -> null }
                                as net.orderweb.lite.feature.orders.OrderHistoryActions,
                            zone = zone,
                        )
                    }),
                    {}, {}, {},
                )
            }
        }

    @Test fun today() = shot("orders_1_today", net.orderweb.lite.feature.orders.OrderHistoryState(orders = todays, selectedId = todays[2].id))

    @Test fun search() {
        val hit = orders.filter { it.number == todays[5].number }
        shot("orders_2_search", net.orderweb.lite.feature.orders.OrderHistoryState(period = net.orderweb.lite.feature.orders.Period.All, query = "${hit[0].number}", orders = hit, selectedId = hit[0].id,
            message = "Reprint of order #${hit[0].number} sent"))
    }

    @Test fun withOnline() {
        fun online(id: String, number: String, name: String, h: Int, m: Int, paid: Boolean) = net.orderweb.lite.feature.orders.HistoryItem.Online(
            net.orderweb.lite.feature.online.OnlineOrderRow(
                net.orderweb.lite.data.cloud.OnlineOrder.parse(net.orderweb.lite.cloud.sampleOrder(id, number, if (paid) "paid" else "pending").put("customer_name", name)),
                net.orderweb.lite.cloud.PrintState.Printed, null, false, false, if (paid) "paid" else "pending", null,
            ),
            today.atTime(h, m).atZone(zone).toInstant().toEpochMilli(),
        )
        val web = listOf(online("w1", "W-2207", "Priya Patel", 12, 41, true), online("w2", "W-2206", "John Smith", 10, 5, false))
        shot("orders_3_with_online", net.orderweb.lite.feature.orders.OrderHistoryState(orders = todays, online = web, selectedOnlineId = "w1"), Staff(1, "Admin", StaffRole.Admin))
    }

    @Test fun refund() {
        val o = todays.first { it.status == net.orderweb.lite.data.order.OrderStatus.Completed }.copy(payment = net.orderweb.lite.data.order.PaymentMethod.Cash)
        shot(
            "orders_5_refund",
            net.orderweb.lite.feature.orders.OrderHistoryState(
                orders = todays.map { if (it.id == o.id) o else it }, selectedId = o.id, canRefund = true,
                statusChange = net.orderweb.lite.feature.orders.StatusChange(o, net.orderweb.lite.data.order.OrderStatus.Refunded, "Cold coffee"),
            ),
            Staff(1, "Admin", StaffRole.Admin),
        )
    }

    @Test fun refundButtons() = shot(
        "orders_6_refund_buttons",
        net.orderweb.lite.feature.orders.OrderHistoryState(orders = todays, selectedId = todays.first { it.status == net.orderweb.lite.data.order.OrderStatus.Completed }.id, canRefund = true),
        Staff(1, "Admin", StaffRole.Admin),
    )

    @Test fun pickedDay() = shot(
        "orders_4_picked_day",
        net.orderweb.lite.feature.orders.OrderHistoryState(day = today.minusDays(1), orders = orders.filter { java.time.Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).toLocalDate() == today.minusDays(1) }.also { }, selectedId = null),
        Staff(1, "Admin", StaffRole.Admin),
    )
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class PrintersScreenshotTest {
    private val counter = net.orderweb.lite.data.printer.PrinterConfig(1, "Front counter", net.orderweb.lite.data.printer.PrinterConnection.Network("192.168.1.87"), isDefault = true)
    private val kitchen = net.orderweb.lite.data.printer.PrinterConfig(2, "Back office", net.orderweb.lite.data.printer.PrinterConnection.Usb(0x0483, 0x5743, "Xprinter XP-Q801 (0483:5743)"), net.orderweb.lite.data.printer.PaperWidth.Mm58)
    private val list = net.orderweb.lite.feature.printers.PrintersState(
        printers = listOf(counter, kitchen),
        status = mapOf(
            1L to net.orderweb.lite.feature.printers.PrinterStatus(true, "Test page sent"),
            2L to net.orderweb.lite.feature.printers.PrinterStatus(false, "USB printer not found. Check the cable and that the printer is switched on."),
        ),
    )

    private fun shot(name: String, state: net.orderweb.lite.feature.printers.PrintersState) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            OrderWebTheme {
                SignedInApp(
                    Staff(1, "Sarah Mitchell", StaffRole.Admin), Destination.Printers, BusinessInfo.Sample, LocalDateTime.of(2026, 12, 18, 21, 30),
                    FeatureScreens({}, {}, {}, {}, {
                        net.orderweb.lite.feature.printers.PrintersContent(
                            state,
                            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(net.orderweb.lite.feature.printers.PrintersActions::class.java)) { _, _, _ -> null }
                                as net.orderweb.lite.feature.printers.PrintersActions,
                        )
                    }),
                    {}, {}, {},
                )
            }
        }

    @Test fun list() = shot("printers_1_list", list)

    @Test fun empty() = shot("printers_2_empty", net.orderweb.lite.feature.printers.PrintersState())

    @Test fun addNetwork() = shot(
        "printers_3_add_network",
        list.copy(
            editor = net.orderweb.lite.feature.printers.PrinterDraft(name = "Front counter", host = "192.168.1.87"),
            found = listOf("192.168.1.87", "192.168.1.120"), tabletIp = "192.168.1.20",
            editorStatus = net.orderweb.lite.feature.printers.PrinterStatus(true, "Test page sent"),
        ),
    )

    @Test fun addUsb() = shot(
        "printers_4_add_usb",
        list.copy(
            editor = net.orderweb.lite.feature.printers.PrinterDraft(
                name = "Back office", kind = net.orderweb.lite.feature.printers.ConnectionKind.Usb,
                usb = net.orderweb.lite.feature.printers.UsbChoice(0x0483, 0x5743, "Xprinter XP-Q801 (0483:5743)"),
            ),
            usbDevices = listOf(net.orderweb.lite.feature.printers.UsbChoice(0x0483, 0x5743, "Xprinter XP-Q801 (0483:5743)")),
        ),
    )
}
