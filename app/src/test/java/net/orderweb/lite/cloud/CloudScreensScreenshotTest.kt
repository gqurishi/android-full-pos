package net.orderweb.lite.cloud

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.cloud.CloudSettings
import net.orderweb.lite.data.cloud.OnlineOrder
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.feature.cloud.CloudForm
import net.orderweb.lite.feature.cloud.CloudSyncActions
import net.orderweb.lite.feature.cloud.CloudSyncContent
import net.orderweb.lite.feature.cloud.CloudSyncState
import net.orderweb.lite.feature.cloud.TestResult
import net.orderweb.lite.feature.online.NewOrderAlert
import net.orderweb.lite.feature.online.OnlineOrderRow
import net.orderweb.lite.feature.online.OnlineOrdersActions
import net.orderweb.lite.feature.online.OnlineOrdersContent
import net.orderweb.lite.feature.online.OnlineOrdersState
import net.orderweb.lite.feature.online.OnlineTab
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
class CloudScreensScreenshotTest {
    private val now = LocalDateTime.of(2026, 12, 18, 18, 34)
    private val nowMillis = 1_766_082_840_000L // 18:34 UK
    private val admin = Staff(1, "Sarah Mitchell", StaffRole.Admin)
    private val basic = Staff(2, "Tom Hughes", StaffRole.Basic)

    private inline fun <reified T> noOp(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> null } as T

    private fun shot(name: String, staff: Staff, destination: Destination, screens: FeatureScreens, alert: Int = 0) =
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            OrderWebTheme {
                Box(Modifier.fillMaxSize()) {
                    SignedInApp(staff, destination, BusinessInfo.Sample, now, screens, {}, {}, {}, onlineOrders = 4)
                    if (alert > 0) NewOrderAlert(alert, {}, {}, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                }
            }
        }

    private val saved = CloudSettings(slug = "urban-bistro", deviceId = "android-till-1", hasApiKey = true, enabled = true, lastSync = "2026-12-18T18:33:10.000Z")

    private fun cloud(state: CloudSyncState) = FeatureScreens({}, {}, {}, cloudSync = { CloudSyncContent(state, noOp<CloudSyncActions>()) })

    @Test fun connected() = shot(
        "cloud_1_connected", admin, Destination.CloudSync,
        cloud(
            CloudSyncState(
                form = CloudForm(saved.baseUrl, saved.slug, saved.deviceId, "", true, true), saved = saved,
                status = SyncStatus(Connection.Online, tenantName = "Urban Bistro", lastContactAt = nowMillis - 4_000),
                test = TestResult(true, "Connected to Urban Bistro. The key works."),
            ),
        ),
    )

    @Test fun firstSetUp() = shot(
        "cloud_2_setup_errors", admin, Destination.CloudSync,
        cloud(
            CloudSyncState(
                form = CloudForm(slug = "Urban Bistro", deviceId = "android-4f2a9c1e", newKey = "pos_123", enabled = true),
                saved = CloudSettings(deviceId = "android-4f2a9c1e"),
                status = SyncStatus(Connection.NotSetUp),
                errors = mapOf("slug" to "Lower-case letters, numbers and dashes, such as urban-bistro", "newKey" to "The key starts with pos_ followed by 64 letters and numbers"),
            ),
        ),
    )

    @Test fun keyInvalid() = shot(
        "cloud_3_key_invalid", admin, Destination.CloudSync,
        cloud(
            CloudSyncState(
                form = CloudForm(saved.baseUrl, saved.slug, saved.deviceId, "", true, true), saved = saved, pendingAcks = 2,
                status = SyncStatus(Connection.KeyInvalid, lastError = "OrderWeb rejected the key or device ID. Enter a valid key."),
            ),
        ),
    )

    private fun row(id: String, number: String, state: PrintState, payment: String = "pending", advanceAt: String? = null, printAt: Long? = null, name: String = "John Smith", type: String = "delivery") =
        OnlineOrderRow(
            OnlineOrder.parse(sampleOrder(id, number, payment, advanceAt).put("customer_name", name).put("order_type", type).put("payment_method", if (payment == "paid") "card" else "cash")),
            state, printAt, cancelled = false, completed = false, paymentStatus = payment, lastError = if (state == PrintState.Failed) "Printer out of paper" else null,
        )

    private val orders = listOf(
        row("a", "1046", PrintState.Queued, name = "Priya Patel", type = "collection"),
        row("b", "1045", PrintState.Printed, payment = "paid"),
        row("c", "1044", PrintState.Failed, name = "Liam O'Brien", type = "collection"),
        row("d", "1043", PrintState.Printed, payment = "paid", name = "Emma Clarke"),
        row("e", "1040", PrintState.Queued, advanceAt = "2026-12-19T19:00:00+00:00", printAt = 1_766_163_600_000L, name = "Noah Evans"),
        row("f", "1031", PrintState.Review, name = "Grace Hall", type = "collection"),
    )

    private fun online(state: OnlineOrdersState) = FeatureScreens({}, {}, {}, onlineOrders = { OnlineOrdersContent(state, noOp<OnlineOrdersActions>()) })

    @Test fun onlineActive() = shot("online_1_active", basic, Destination.OnlineOrders, online(OnlineOrdersState(orders, selectedId = "b", connection = Connection.Online, now = nowMillis)))

    @Test fun onlineReview() = shot("online_2_review_offline", basic, Destination.OnlineOrders, online(OnlineOrdersState(orders, OnlineTab.Review, connection = Connection.Offline, now = nowMillis)))

    @Test fun onlineComplete() = shot("online_3_take_payment", admin, Destination.OnlineOrders, online(OnlineOrdersState(orders, selectedId = "d", connection = Connection.Online, completing = "a", now = nowMillis)))

    @Test fun newOrderAlert() = shot("online_4_new_order_alert", basic, Destination.Home, FeatureScreens({}, {}, {}), alert = 1)
}
