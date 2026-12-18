package net.orderweb.lite.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.navigation.Feature
import net.orderweb.lite.ui.components.PosTopBar
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.Surface
import java.time.LocalDateTime

private sealed interface AdminAction {
    data object NewSale : AdminAction
    data object Lock : AdminAction
    data class Open(val feature: Feature) : AdminAction
}

private data class AdminTile(val label: String, val icon: ImageVector, val action: AdminAction, val badge: Int? = null)

/** Home for admin users: 12 tiles, in the order the person asked for. */
@Composable
fun AdminHomeScreen(
    business: BusinessInfo,
    staff: Staff,
    now: LocalDateTime,
    onlineOrderCount: Int,
    onNewSale: () -> Unit,
    onOpen: (Feature) -> Unit,
    onLock: () -> Unit,
) {
    val tiles = listOf(
        AdminTile("New sale", Icons.Outlined.ShoppingCart, AdminAction.NewSale),
        AdminTile("Online orders", Icons.Outlined.ShoppingBag, AdminAction.Open(Feature.OnlineOrders), onlineOrderCount.takeIf { it > 0 }),
        AdminTile("Order history", Icons.Outlined.ReceiptLong, AdminAction.Open(Feature.OrderHistory)),
        AdminTile("Menu editor", Icons.Outlined.Restaurant, AdminAction.Open(Feature.MenuEditor)),
        AdminTile("Staff", Icons.Outlined.Group, AdminAction.Open(Feature.Staff)),
        AdminTile("Reports", Icons.Outlined.ShowChart, AdminAction.Open(Feature.Reports)),
        AdminTile("Printers", Icons.Outlined.Print, AdminAction.Open(Feature.Printers)),
        AdminTile("Payments", Icons.Outlined.CreditCard, AdminAction.Open(Feature.Payments)),
        AdminTile("Settings", Icons.Outlined.Settings, AdminAction.Open(Feature.Settings)),
        AdminTile("Cloud sync", Icons.Outlined.Cloud, AdminAction.Open(Feature.CloudSync)),
        AdminTile("Cash drawer", Icons.Outlined.AccountBalanceWallet, AdminAction.Open(Feature.CashDrawer)),
        AdminTile("Lock POS", Icons.Outlined.Lock, AdminAction.Lock),
    )
    val onTile: (AdminAction) -> Unit = {
        when (it) {
            AdminAction.NewSale -> onNewSale()
            AdminAction.Lock -> onLock()
            is AdminAction.Open -> onOpen(it.feature)
        }
    }

    Column(Modifier.fillMaxSize().background(PageBackground)) {
        PosTopBar(business, staff, now, onLock)
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp, vertical = 28.dp)) {
            Text("Hello, ${staff.name.substringBefore(' ')}", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            Text("What would you like to do?", color = InkMuted, fontSize = 17.sp)
            Spacer(Modifier.height(22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                tiles.chunked(4).forEach { row ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        row.forEach { tile ->
                            TileCard(tile, primary = tile.action == AdminAction.NewSale, Modifier.weight(1f).fillMaxHeight()) { onTile(tile.action) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileCard(tile: AdminTile, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val container = if (primary) OrderWebBlue else Surface
    val content = if (primary) Surface else Ink
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        border = if (primary) null else BorderStroke(1.dp, CardBorder),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape)
                        .background(if (primary) Color.White.copy(alpha = 0.18f) else AccentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(tile.icon, contentDescription = null, tint = if (primary) Surface else Accent, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(tile.label, color = content, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
            tile.badge?.let {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(14.dp).size(28.dp).clip(CircleShape).background(OrderWebBlue),
                    contentAlignment = Alignment.Center,
                ) { Text("$it", color = Surface, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
