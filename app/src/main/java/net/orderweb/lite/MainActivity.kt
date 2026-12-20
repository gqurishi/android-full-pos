package net.orderweb.lite

import android.Manifest
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import net.orderweb.lite.cloud.CloudSyncService
import net.orderweb.lite.cloud.Connection
import net.orderweb.lite.cloud.PrintState
import net.orderweb.lite.feature.cloud.CloudSyncContent
import net.orderweb.lite.feature.cloud.CloudSyncViewModel
import net.orderweb.lite.feature.online.NewOrderAlert
import net.orderweb.lite.feature.online.OnlineOrdersContent
import net.orderweb.lite.feature.online.OnlineOrdersViewModel
import net.orderweb.lite.navigation.Destination
import kotlinx.coroutines.flow.first
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.feature.sale.SaleDevices
import net.orderweb.lite.feature.sale.SaleViewModel
import net.orderweb.lite.print.ReceiptFormatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.feature.login.LoginScreen
import net.orderweb.lite.feature.login.LoginViewModel
import net.orderweb.lite.feature.menu.MenuEditorContent
import net.orderweb.lite.feature.orders.OrderHistoryContent
import net.orderweb.lite.feature.orders.OrderHistoryViewModel
import net.orderweb.lite.print.SystemReceiptPrinter
import net.orderweb.lite.print.ThermalReceiptPrinter
import net.orderweb.lite.feature.printers.PrintersContent
import net.orderweb.lite.feature.printers.PrintersViewModel
import net.orderweb.lite.feature.menu.MenuEditorViewModel
import net.orderweb.lite.feature.settings.BusinessProfileContent
import net.orderweb.lite.feature.settings.BusinessProfileViewModel
import net.orderweb.lite.feature.staff.StaffContent
import net.orderweb.lite.feature.staff.StaffViewModel
import net.orderweb.lite.navigation.AppNavigator
import net.orderweb.lite.navigation.FeatureScreens
import net.orderweb.lite.navigation.SignedInApp
import net.orderweb.lite.ui.components.rememberNow
import net.orderweb.lite.ui.theme.OrderWebTheme
import net.orderweb.lite.ui.theme.Surface

class MainActivity : ComponentActivity() {
    private val app get() = application as OrderWebLiteApp
    private val login: LoginViewModel by viewModels { LoginViewModel.Factory(app.staffRepository) }
    private val navigator: AppNavigator by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OrderWebTheme {
                val business by app.businessRepository.info.collectAsStateWithLifecycle(BusinessInfo("", "Till 1"))
                val now = rememberNow()
                val state by login.state.collectAsStateWithLifecycle()
                val staff by login.session.collectAsStateWithLifecycle()
                val stack by navigator.stack.collectAsStateWithLifecycle()
                val screens = remember { featureScreens() }
                val sync by app.cloudSync.status.collectAsStateWithLifecycle()
                val onlineOrders by remember {
                    app.database.cloudDao().observeOrders().map { list ->
                        val open = list.filter { !it.cancelled && !it.completed && it.printState != PrintState.Skipped.name }
                        open.size to list.count { !it.seen && !it.cancelled }
                    }
                }.collectAsStateWithLifecycle(0 to 0)
                val (openOnline, unseen) = onlineOrders
                val syncOn = sync.connection != Connection.Off && sync.connection != Connection.NotSetUp

                // Ring until someone looks at new online orders.
                LaunchedEffect(unseen > 0) {
                    if (unseen > 0) {
                        val tone = runCatching { RingtoneManager.getRingtone(this@MainActivity, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) }.getOrNull()
                        while (true) { runCatching { tone?.play() }; delay(4_000) }
                    }
                }

                // Every sign-in starts on that person's home screen.
                LaunchedEffect(staff) { navigator.reset() }

                Box(Modifier.fillMaxSize().background(Surface).safeDrawingPadding()) {
                    val current = staff
                    if (current == null) {
                        LoginScreen(
                            state = state,
                            businessName = business.name,
                            logoPath = business.logoPath,
                            onDigit = login::onDigit,
                            onBackspace = login::onBackspace,
                            onClear = login::onClear,
                            onClockInOut = login::onClockInOut,
                            now = now,
                        )
                    } else {
                        BackHandler(enabled = stack.size > 1) { navigator.back() }
                        SignedInApp(
                            staff = current,
                            destination = stack.last(),
                            business = business,
                            now = now,
                            screens = screens,
                            onOpen = navigator::open,
                            onBack = { navigator.back() },
                            onLock = login::lock,
                            onlineOrders = openOnline,
                            isOnline = !syncOn || sync.connection == Connection.Online,
                            onHome = navigator::reset,
                        )
                    }
                    if (unseen > 0) {
                        val viewing = current != null && stack.last() == Destination.OnlineOrders
                        if (!viewing) {
                            NewOrderAlert(
                                count = unseen,
                                onView = if (current != null) ({ navigator.open(Destination.OnlineOrders) }) else null,
                                onDismiss = { app.appScope.launch { app.cloudSync.processor.markAllSeen() } },
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 16.dp, end = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun saleDevices() = object : SaleDevices {
        override suspend fun openDrawer(order: Order): String? = app.cashDrawer.openForCashSale(order.staffName, order.number)

        override suspend fun printReceipt(order: Order): String? {
            val profile = app.businessRepository.profile.first()
            return ThermalReceiptPrinter(app.printService, SystemReceiptPrinter(this@MainActivity))
                .print("Receipt ${order.number}") { width -> ReceiptFormatter.format(order, profile, reprint = false, width = width) }
        }

        override suspend fun printTicket(order: Order): String? {
            val profile = app.businessRepository.profile.first()
            return ThermalReceiptPrinter(app.printService, SystemReceiptPrinter(this@MainActivity))
                .print("Order ${order.number}") { width -> ReceiptFormatter.format(order, profile, reprint = false, width = width, unpaid = true) }
        }
    }

    private fun featureScreens() = FeatureScreens(
        menuEditor = {
            val vm: MenuEditorViewModel = viewModel(factory = MenuEditorViewModel.Factory(app.menuRepository))
            val s by vm.state.collectAsStateWithLifecycle()
            BackHandler(enabled = s.itemEditor != null || s.categoryEditor != null) {
                if (s.itemEditor != null) vm.closeItemEditor() else vm.closeCategoryEditor()
            }
            MenuEditorContent(s, vm)
        },
        staff = {
            val vm: StaffViewModel = viewModel(factory = StaffViewModel.Factory(app.staffRepository))
            val s by vm.state.collectAsStateWithLifecycle()
            BackHandler(enabled = s.editor != null) { vm.close() }
            StaffContent(s, vm)
        },
        businessProfile = {
            val vm: BusinessProfileViewModel = viewModel(factory = BusinessProfileViewModel.Factory(app.businessRepository))
            val s by vm.state.collectAsStateWithLifecycle()
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.pickedLogo(it) }
            BusinessProfileContent(
                state = s,
                onEdit = vm::edit,
                onPickLogo = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemoveLogo = vm::removeLogo,
                onSave = vm::save,
            )
        },
        orderHistory = {
            val who = login.session.collectAsStateWithLifecycle().value
            val vm: OrderHistoryViewModel = viewModel(
                key = "history-${who?.id}",
                factory = OrderHistoryViewModel.Factory(
                    app.orderRepository, app.businessRepository, app.database.cloudDao().observeOrders(),
                    staffName = who?.name ?: "", canRefund = who?.role == net.orderweb.lite.data.staff.StaffRole.Admin,
                    hooks = object : net.orderweb.lite.feature.orders.RefundHooks {
                        override suspend fun isDayClosed(millis: Long): Boolean {
                            val day = net.orderweb.lite.data.report.BusinessDay(app.reportSettings.dayEndHour.value).dateOf(millis, java.time.ZoneId.systemDefault())
                            return app.reportRepository.zFor(day) != null
                        }
                        override suspend fun cashRefund(order: Order) { app.cashDrawer.openForRefund(who?.name ?: "", order.number) }
                    },
                ),
            )
            val s by vm.state.collectAsStateWithLifecycle()
            val actions = remember(vm) { vm.actions(ThermalReceiptPrinter(app.printService, SystemReceiptPrinter(this@MainActivity))) }
            OrderHistoryContent(s, actions)
        },
        onlineOrders = {
            val vm: OnlineOrdersViewModel = viewModel(factory = OnlineOrdersViewModel.Factory(app.database.cloudDao(), app.cloudSync))
            val s by vm.state.collectAsStateWithLifecycle()
            BackHandler(enabled = s.completing != null) { vm.cancelComplete() }
            OnlineOrdersContent(s, vm)
        },
        cloudSync = {
            val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            val vm: CloudSyncViewModel = viewModel(
                factory = CloudSyncViewModel.Factory(app.cloudSettings, app.cloudSync, app.orderWebApi, app.database.cloudDao()) { enabled ->
                    if (enabled) {
                        if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        CloudSyncService.start(this@MainActivity)
                    } else {
                        CloudSyncService.stop(this@MainActivity)
                    }
                },
            )
            val s by vm.state.collectAsStateWithLifecycle()
            CloudSyncContent(s, vm)
        },
        sale = { type, frame ->
            val who = login.session.collectAsStateWithLifecycle().value
            val vm: SaleViewModel = viewModel(
                key = "sale-${type.name}-${who?.id}",
                factory = SaleViewModel.Factory(type, who?.name ?: "", app.menuRepository, app.orderRepository, app.heldOrders, saleDevices()) { app.salePrintSettings.mode.value },
            )
            val s by vm.state.collectAsStateWithLifecycle()
            BackHandler(enabled = s.picker != null || s.dialog != null) { if (s.picker != null) vm.closePicker() else vm.closeDialog() }
            frame(s, vm)
        },
        cashDrawer = {
            val who = login.session.collectAsStateWithLifecycle().value
            val vm: net.orderweb.lite.feature.drawer.CashDrawerViewModel = viewModel(
                key = "drawer-${who?.id}",
                factory = net.orderweb.lite.feature.drawer.CashDrawerViewModel.Factory(app.cashDrawer, app.orderRepository, who?.name ?: ""),
            )
            val s by vm.state.collectAsStateWithLifecycle()
            net.orderweb.lite.feature.drawer.CashDrawerContent(s, vm)
        },
        reports = {
            val who = login.session.collectAsStateWithLifecycle().value
            val vm: net.orderweb.lite.feature.reports.ReportsViewModel = viewModel(
                key = "reports-${who?.id}",
                factory = net.orderweb.lite.feature.reports.ReportsViewModel.Factory(
                    app.orderRepository, app.reportRepository, app.reportSettings, app.cashDrawer,
                    app.database.cloudDao().observeOrders().map { list ->
                        list.mapNotNull { e ->
                            runCatching { net.orderweb.lite.data.report.OnlineSale.of(net.orderweb.lite.data.cloud.OnlineOrder.parse(org.json.JSONObject(e.json)), e.createdAt, e.cancelled) }.getOrNull()
                        }
                    },
                    { app.businessRepository.profile.first() },
                    ThermalReceiptPrinter(app.printService, SystemReceiptPrinter(this@MainActivity)),
                    who?.name ?: "",
                ),
            )
            val s by vm.state.collectAsStateWithLifecycle()
            net.orderweb.lite.feature.reports.ReportsContent(s, vm)
        },
        printers = {
            val vm: PrintersViewModel = viewModel(
                factory = PrintersViewModel.Factory(app.printerRepository, app.printService, app.usbPrinters, app.networkScanner, app.businessRepository, app.salePrintSettings),
            )
            val s by vm.state.collectAsStateWithLifecycle()
            BackHandler(enabled = s.editor != null) { vm.close() }
            PrintersContent(s, vm)
        },
    )
}
