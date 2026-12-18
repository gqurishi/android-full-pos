package net.orderweb.lite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.orderweb.lite.feature.home.SignedInPlaceholder
import net.orderweb.lite.feature.login.LoginScreen
import net.orderweb.lite.feature.login.LoginViewModel
import net.orderweb.lite.ui.theme.OrderWebTheme

class MainActivity : ComponentActivity() {
    private val login: LoginViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OrderWebTheme {
                val state by login.state.collectAsStateWithLifecycle()
                val staff by login.signedIn.collectAsStateWithLifecycle()
                val current = staff
                if (current == null) {
                    LoginScreen(
                        state = state,
                        businessName = "Urban Bistro",
                        onDigit = login::onDigit,
                        onBackspace = login::onBackspace,
                        onClear = login::onClear,
                        onClockInOut = login::onClockInOut,
                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                    )
                } else {
                    SignedInPlaceholder(current, onSignOut = login::signOut)
                }
            }
        }
    }
}
