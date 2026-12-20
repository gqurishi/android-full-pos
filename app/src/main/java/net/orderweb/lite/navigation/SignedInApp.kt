package net.orderweb.lite.navigation

import androidx.compose.runtime.Composable
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.feature.home.AdminHomeScreen
import net.orderweb.lite.feature.home.BasicHomeScreen
import net.orderweb.lite.feature.home.StartOrder
import net.orderweb.lite.feature.placeholder.ComingSoon
import net.orderweb.lite.feature.placeholder.SubPage
import net.orderweb.lite.feature.settings.SettingsHubContent
import java.time.LocalDateTime
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.feature.sale.SaleActions
import net.orderweb.lite.feature.sale.SaleScreen
import net.orderweb.lite.feature.sale.SaleState

/** Screens that need their own ViewModel, supplied by the activity (or by tests). */
class FeatureScreens(
    val menuEditor: @Composable () -> Unit,
    val staff: @Composable () -> Unit,
    val businessProfile: @Composable () -> Unit,
    val orderHistory: @Composable () -> Unit = {},
    val printers: @Composable () -> Unit = {},
    val onlineOrders: @Composable () -> Unit = {},
    val cloudSync: @Composable () -> Unit = {},
    val cashDrawer: @Composable () -> Unit = {},
    val reports: @Composable () -> Unit = {},
    /** The till for one order type. Calls [frame] with the screen's state and actions. */
    val sale: @Composable (type: OrderType, frame: @Composable (SaleState, SaleActions) -> Unit) -> Unit = { _, _ -> },
)

/** Shows the screen on top of the back stack. The staff member's role picks the home screen. */
@Composable
fun SignedInApp(
    staff: Staff,
    destination: Destination,
    business: BusinessInfo,
    now: LocalDateTime,
    screens: FeatureScreens,
    onOpen: (Destination) -> Unit,
    onBack: () -> Unit,
    onLock: () -> Unit,
    onlineOrders: Int = 0,
    isOnline: Boolean = true,
    onHome: () -> Unit = onBack,
) {
    val page = @Composable { title: String, content: @Composable () -> Unit ->
        SubPage(title, business, staff, now, onBack, onLock, content)
    }
    val isAdmin = staff.role == StaffRole.Admin

    when (destination) {
        Destination.Home -> when (staff.role) {
            StaffRole.Basic -> BasicHomeScreen(
                business, staff, now,
                onlineOrderCount = onlineOrders,
                isOnline = isOnline,
                onStartOrder = { onOpen(Destination.Order(it)) },
                onOpen = { onOpen(Destination.of(it)) },
                onLock = onLock,
            )
            StaffRole.Admin -> AdminHomeScreen(
                business, staff, now,
                onlineOrderCount = onlineOrders,
                onNewSale = { onOpen(Destination.NewSale) },
                onOpen = { onOpen(Destination.of(it)) },
                onLock = onLock,
            )
        }
        Destination.NewSale -> page("New sale") { StartOrder(onStart = { onOpen(Destination.Order(it)) }) }
        is Destination.Order -> screens.sale(destination.type) { state, actions ->
            SaleScreen(state, actions, business, staff, now, isOnline, onBack, onLock, onHome)
        }
        // Basic and admin users can both look up and reprint orders.
        Destination.OrderHistory -> page("Order history") { screens.orderHistory() }
        Destination.OnlineOrders -> page("Online orders") { screens.onlineOrders() }
        // Admin-only screens. Basic users have no way to reach them, and this guards it anyway.
        Destination.MenuEditor -> page("Menu editor") { if (isAdmin) screens.menuEditor() else AdminOnly() }
        Destination.Staff -> page("Staff") { if (isAdmin) screens.staff() else AdminOnly() }
        Destination.Settings -> page("Settings") {
            if (isAdmin) SettingsHubContent(onOpenBusinessProfile = { onOpen(Destination.BusinessProfile) }) else AdminOnly()
        }
        Destination.Printers -> page("Printers") { if (isAdmin) screens.printers() else AdminOnly() }
        Destination.CashDrawer -> page("Cash drawer") { if (isAdmin) screens.cashDrawer() else AdminOnly() }
        Destination.Reports -> page("Reports") { if (isAdmin) screens.reports() else AdminOnly() }
        Destination.CloudSync -> page("Cloud sync") { if (isAdmin) screens.cloudSync() else AdminOnly() }
        Destination.BusinessProfile -> page("Business profile") { if (isAdmin) screens.businessProfile() else AdminOnly() }
        is Destination.Placeholder -> page(destination.feature.title) {
            ComingSoon(destination.feature.title, destination.feature.summary)
        }
    }
}

@Composable
private fun AdminOnly() = ComingSoon("Admins only", "Ask an admin to open this.")
