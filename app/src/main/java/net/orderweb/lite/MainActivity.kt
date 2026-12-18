package net.orderweb.lite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.feature.login.LoginScreen
import net.orderweb.lite.feature.login.LoginViewModel
import net.orderweb.lite.navigation.AppNavigator
import net.orderweb.lite.navigation.SignedInApp
import net.orderweb.lite.ui.components.rememberNow
import net.orderweb.lite.ui.theme.OrderWebTheme
import net.orderweb.lite.ui.theme.Surface

class MainActivity : ComponentActivity() {
    private val login: LoginViewModel by viewModels()
    private val navigator: AppNavigator by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OrderWebTheme {
                val business = BusinessInfo.Sample
                val now = rememberNow()
                val state by login.state.collectAsStateWithLifecycle()
                val staff by login.session.collectAsStateWithLifecycle()
                val stack by navigator.stack.collectAsStateWithLifecycle()

                // Every sign-in starts on that person's home screen.
                LaunchedEffect(staff) { navigator.reset() }

                Box(Modifier.fillMaxSize().background(Surface).safeDrawingPadding()) {
                    val current = staff
                    if (current == null) {
                        LoginScreen(
                            state = state,
                            businessName = business.name,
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
                            onOpen = navigator::open,
                            onBack = { navigator.back() },
                            onLock = login::lock,
                        )
                    }
                }
            }
        }
    }
}
