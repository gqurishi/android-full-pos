package net.orderweb.lite.feature.sale

import com.github.takahirom.roborazzi.captureRoboImage
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.SampleMenu
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class SaleScreenshotTest {
    private val categories = SampleMenu.categories.mapIndexed { i, (c, items) -> c.copy(id = i + 1L, itemCount = items.size, position = i) }
    private var nextId = 1L
    private val items: List<MenuItem> = SampleMenu.categories.flatMapIndexed { ci, (_, items) ->
        items.mapIndexed { ii, it ->
            it.copy(
                id = ci * 100L + ii + 1, categoryId = ci + 1L, position = ii,
                optionGroups = it.optionGroups.map { g -> g.copy(id = nextId++, options = g.options.map { o -> o.copy(id = nextId++) }) },
            )
        }
    }
    private fun item(name: String) = items.first { it.name == name }
    private fun opt(item: MenuItem, vararg names: String) = item.optionGroups.flatMap { it.options }.filter { it.name in names }

    private val cart = run {
        val cap = item("Cappuccino")
        Cart(OrderType.EatIn)
            .add(cap, opt(cap, "Large", "Oat", "Extra shot"))
            .add(items.first { it.categoryId == 5L })
            .add(items.first { it.categoryId == 3L })
            .let { c -> c.changeQuantity(c.lines[2].id, 1) }
    }
    private val base = SaleState(orderNumber = 1068, categories = categories, items = items, cart = cart)

    private fun shot(name: String, state: SaleState) = captureRoboImage("build/outputs/roborazzi/$name.png") {
        OrderWebTheme {
            SignedInApp(
                Staff(2, "Tom Hughes", StaffRole.Basic), Destination.Order(state.cart.type), BusinessInfo.Sample, LocalDateTime.of(2026, 12, 18, 16, 16),
                FeatureScreens({}, {}, {}, sale = { _, frame ->
                    frame(state, Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SaleActions::class.java)) { _, _, _ -> null } as SaleActions)
                }),
                {}, {}, {},
            )
        }
    }

    @Test fun order() = shot("sale_1_order", base)

    @Test fun empty() = shot("sale_2_empty_list_view", base.copy(cart = Cart(OrderType.Takeaway), grid = false, categoryId = 1))

    @Test fun options() {
        val latte = item("Latte")
        shot("sale_3_options", base.copy(picker = OptionPicker.start(latte).let { p -> p.copy(chosen = p.chosen + (latte.optionGroups[1].id to setOf(opt(latte, "Oat").first().id))) }))
    }

    @Test fun discount() = shot("sale_4_discount", base.copy(cart = cart.copy(discount = Discount.Percent(10)), dialog = SaleDialog.Discount(true, "10")))

    @Test fun cash() = shot("sale_5_cash", base.copy(dialog = SaleDialog.Payment(PaymentMethod.Cash, "20")))

    @Test fun card() = shot("sale_6_card_ticket_printed", base.copy(dialog = SaleDialog.Payment(PaymentMethod.Card, ticket = TicketStatus.Printed)))

    @Test fun done() {
        val order = Order(
            number = 1068, type = OrderType.EatIn, createdAtMillis = 0, staffName = "Tom Hughes", payment = PaymentMethod.Cash,
            lines = cart.lines.map { it.toOrderLine() }, tenderedPence = 2000,
        )
        shot("sale_7_paid_ask_receipt", base.copy(cart = Cart(OrderType.EatIn), dialog = SaleDialog.Done(order, net.orderweb.lite.data.printer.SalePrintMode.AskAfterPayment)))
        shot("sale_8_paid_printed_before", base.copy(cart = Cart(OrderType.EatIn), dialog = SaleDialog.Done(order, net.orderweb.lite.data.printer.SalePrintMode.BeforePayment)))
    }
}
