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
}
