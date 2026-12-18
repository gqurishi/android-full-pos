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
import java.time.LocalDateTime

/** Shows the screen on top of the back stack. The staff member's role picks the home screen. */
@Composable
fun SignedInApp(
    staff: Staff,
    destination: Destination,
    business: BusinessInfo,
    now: LocalDateTime,
    onOpen: (Destination) -> Unit,
    onBack: () -> Unit,
    onLock: () -> Unit,
) {
    val onlineOrders = 3 // placeholder until online orders are wired up
    fun page(title: String, content: @Composable () -> Unit) =
        @Composable { SubPage(title, business, staff, now, onBack, onLock, content) }

    when (destination) {
        Destination.Home -> when (staff.role) {
            StaffRole.Basic -> BasicHomeScreen(
                business, staff, now,
                onlineOrderCount = onlineOrders,
                isOnline = true,
                onStartOrder = { onOpen(Destination.Order(it)) },
                onOpen = { onOpen(Destination.Placeholder(it)) },
                onLock = onLock,
            )
            StaffRole.Admin -> AdminHomeScreen(
                business, staff, now,
                onlineOrderCount = onlineOrders,
                onNewSale = { onOpen(Destination.NewSale) },
                onOpen = { onOpen(Destination.Placeholder(it)) },
                onLock = onLock,
            )
        }
        Destination.NewSale -> page("New sale") {
            StartOrder(onStart = { onOpen(Destination.Order(it)) })
        }()
        is Destination.Order -> page("${destination.type.label} order") {
            ComingSoon("${destination.type.label} order", "The order screen: menu, basket and payment.")
        }()
        is Destination.Placeholder -> page(destination.feature.title) {
            ComingSoon(destination.feature.title, destination.feature.summary)
        }()
    }
}
