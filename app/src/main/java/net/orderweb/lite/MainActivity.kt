package net.orderweb.lite

import android.os.Bundle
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
                        )
                    }
                }
            }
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
            val vm: OrderHistoryViewModel = viewModel(factory = OrderHistoryViewModel.Factory(app.orderRepository, app.businessRepository))
            val s by vm.state.collectAsStateWithLifecycle()
            val actions = remember(vm) { vm.actions(ThermalReceiptPrinter(app.printService, SystemReceiptPrinter(this@MainActivity))) }
            OrderHistoryContent(s, actions)
        },
        printers = {
            val vm: PrintersViewModel = viewModel(
                factory = PrintersViewModel.Factory(app.printerRepository, app.printService, app.usbPrinters, app.networkScanner, app.businessRepository),
            )
            val s by vm.state.collectAsStateWithLifecycle()
            BackHandler(enabled = s.editor != null) { vm.close() }
            PrintersContent(s, vm)
        },
    )
}
