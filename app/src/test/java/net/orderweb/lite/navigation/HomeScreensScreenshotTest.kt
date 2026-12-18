package net.orderweb.lite.navigation

import com.github.takahirom.roborazzi.captureRoboImage
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.ui.theme.OrderWebTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/** Screenshots of the signed-in screens. Record with `./gradlew recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class HomeScreensScreenshotTest {
    private val now = LocalDateTime.of(2026, 12, 18, 16, 16)
    private val admin = Staff(1, "Sarah Mitchell", StaffRole.Admin)
    private val basic = Staff(2, "Tom Hughes", StaffRole.Basic)

    private fun shot(name: String, admin: Boolean, destination: Destination) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            OrderWebTheme {
                SignedInApp(
                    staff = if (admin) this.admin else basic,
                    destination = destination,
                    business = BusinessInfo.Sample,
                    now = now,
                    screens = FeatureScreens({}, {}, {}),
                    onOpen = {}, onBack = {}, onLock = {},
                    onlineOrders = 3,
                )
            }
        }

    @Test fun basicHome() = shot("home_1_basic", admin = false, Destination.Home)

    @Test fun adminHome() = shot("home_2_admin", admin = true, Destination.Home)

    @Test fun adminNewSale() = shot("home_3_admin_new_sale", admin = true, Destination.NewSale)

    @Test fun placeholder() = shot("home_4_placeholder", admin = true, Destination.Placeholder(Feature.MenuEditor))
}
