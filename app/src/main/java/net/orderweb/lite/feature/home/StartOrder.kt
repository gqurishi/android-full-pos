package net.orderweb.lite.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.navigation.OrderType
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.Surface

/**
 * "Start a new order" with Eat-in and Takeaway. The basic home shows it
 * directly; the admin reaches it through New sale, so there is one sales flow.
 */
@Composable
fun StartOrder(onStart: (OrderType) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = 1100.dp).padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Start a new order", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            OrderTypeCard(
                Icons.Outlined.TableRestaurant, "Eat-in", "Customer stays in the shop",
                Modifier.weight(1f),
            ) { onStart(OrderType.EatIn) }
            OrderTypeCard(
                Icons.Outlined.ShoppingBag, "Takeaway", "Order to go",
                Modifier.weight(1f),
            ) { onStart(OrderType.Takeaway) }
        }
    }
}

@Composable
private fun OrderTypeCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 340.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        border = BorderStroke(1.dp, CardBorder),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(140.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(64.dp))
            }
            Spacer(Modifier.height(30.dp))
            Text(title, color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(subtitle, color = InkMuted, fontSize = 18.sp)
        }
    }
}
