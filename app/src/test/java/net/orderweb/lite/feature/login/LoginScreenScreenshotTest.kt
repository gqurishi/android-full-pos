package net.orderweb.lite.feature.login

import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import net.orderweb.lite.ui.theme.OrderWebTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Screenshots of the login screen. Record with `./gradlew recordRoborazziDebug`;
 * images land in app/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land-xhdpi")
class LoginScreenScreenshotTest {
    private val now = LocalDateTime.of(2026, 12, 18, 11, 6)

    private fun shot(name: String, state: LoginUiState) = captureRoboImage("build/outputs/roborazzi/$name.png") {
        Screen(state)
    }

    @Composable
    private fun Screen(state: LoginUiState) = OrderWebTheme {
        LoginScreen(state, "Urban Bistro", {}, {}, {}, {}, now = now)
    }

    @Test fun empty() = shot("login_1_empty", LoginUiState())

    @Test fun typing() = shot("login_2_typing", LoginUiState(pin = "12"))

    @Test fun wrongPin() = shot("login_3_wrong_pin", LoginUiState(error = "Incorrect PIN, try again"))

    @Test fun clockMode() = shot("login_4_clock_mode", LoginUiState(mode = PinMode.ClockInOut, pin = "1"))

    @Test @Config(qualifiers = "w1024dp-h600dp-land-mdpi")
    fun smallTablet() = shot("login_5_small_tablet", LoginUiState())

    @Test @Config(qualifiers = "w411dp-h891dp-port-xhdpi")
    fun phone() = shot("login_6_phone", LoginUiState(pin = "123"))
}
