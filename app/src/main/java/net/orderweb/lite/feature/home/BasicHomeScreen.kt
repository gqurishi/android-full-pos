package net.orderweb.lite.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.navigation.Feature
import net.orderweb.lite.navigation.OrderType
import net.orderweb.lite.ui.components.PosTopBar
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.SuccessGreen
import net.orderweb.lite.ui.theme.Surface
import java.time.LocalDateTime

/** Home for basic users (cashiers): start an order, see online orders and history. */
@Composable
fun BasicHomeScreen(
    business: BusinessInfo,
    staff: Staff,
    now: LocalDateTime,
    onlineOrderCount: Int,
    isOnline: Boolean,
    onStartOrder: (OrderType) -> Unit,
    onOpen: (Feature) -> Unit,
    onLock: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(PageBackground)) {
        PosTopBar(business, staff, now, onLock)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            StartOrder(onStartOrder)
        }
        HorizontalDivider(color = CardBorder)
        Row(Modifier.fillMaxWidth().height(78.dp).background(Surface)) {
            BottomCell(Icons.Outlined.Language, "Online Orders", Modifier.weight(1f), { onOpen(Feature.OnlineOrders) }) {
                if (onlineOrderCount > 0) CountBadge(onlineOrderCount)
            }
            VerticalDivider(color = CardBorder)
            BottomCell(Icons.Outlined.History, "Order History", Modifier.weight(1f), { onOpen(Feature.OrderHistory) })
            VerticalDivider(color = CardBorder)
            BottomCell(Icons.Outlined.Wifi, if (isOnline) "Online" else "Offline", Modifier.weight(1f), { onOpen(Feature.CloudSync) }) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (isOnline) SuccessGreen else Ink.copy(alpha = 0.3f)))
            }
        }
    }
}

@Composable
private fun BottomCell(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxHeight().clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}

@Composable
private fun CountBadge(count: Int) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(OrderWebBlue),
        contentAlignment = Alignment.Center,
    ) {
        Text("$count", color = Surface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
