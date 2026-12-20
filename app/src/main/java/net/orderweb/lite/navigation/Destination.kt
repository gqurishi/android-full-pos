package net.orderweb.lite.navigation

import net.orderweb.lite.data.order.OrderType

/** Screens reachable once a staff member has signed in. */
sealed interface Destination {
    /** Basic users get the cashier home, admins the admin home. */
    data object Home : Destination

    /** Eat-in / Takeaway chooser, opened from the admin's New sale tile. */
    data object NewSale : Destination

    data class Order(val type: OrderType) : Destination

    data object MenuEditor : Destination
    data object OrderHistory : Destination
    data object Printers : Destination
    data object Staff : Destination
    data object Settings : Destination
    data object BusinessProfile : Destination
    data object OnlineOrders : Destination
    data object CloudSync : Destination
    data object CashDrawer : Destination
    data object Reports : Destination

    /** Stand-in for a feature that is not built yet. */
    data class Placeholder(val feature: Feature) : Destination

    companion object {
        /** Where a home-screen button goes: the built screen, or a placeholder. */
        fun of(feature: Feature): Destination = when (feature) {
            Feature.MenuEditor -> MenuEditor
            Feature.Staff -> Staff
            Feature.Settings -> Settings
            Feature.OrderHistory -> OrderHistory
            Feature.Printers -> Printers
            Feature.OnlineOrders -> OnlineOrders
            Feature.CloudSync -> CloudSync
            Feature.CashDrawer -> CashDrawer
            Feature.Reports -> Reports
            else -> Placeholder(feature)
        }
    }
}

enum class Feature(val title: String, val summary: String) {
    OnlineOrders("Online orders", "Orders placed on your OrderWeb website, ready to accept and print."),
    OrderHistory("Order history", "Today's and past orders, with reprint and refund."),
    MenuEditor("Menu editor", "Categories, items, prices, options and allergens."),
    Staff("Staff", "Add staff, set PINs and choose who is an admin."),
    Reports("Reports", "Sales by day, item, payment type and staff member."),
    Printers("Printers", "Receipt and kitchen printers."),
    Payments("Payments", "Card reader, cash and other payment types."),
    Settings("Settings", "Business details, tax, receipts and tills."),
    CloudSync("Cloud sync", "Connection to OrderWeb cloud and last sync time."),
    CashDrawer("Cash drawer", "Open the drawer, float, pay-ins and pay-outs, end of day count."),
}
