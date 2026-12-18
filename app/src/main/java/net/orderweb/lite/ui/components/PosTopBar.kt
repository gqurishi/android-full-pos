package net.orderweb.lite.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.Surface
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Top bar shared by every signed-in screen: who and where, the time, and Lock. */
@Composable
fun PosTopBar(
    business: BusinessInfo,
    staff: Staff,
    now: LocalDateTime,
    onLock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(Surface)) {
        Box(Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 28.dp)) {
            // Left: business and staff member
            Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(AccentSoft)
                        .border(1.dp, Accent.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(business.initials, color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(business.name, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${staff.name} · ${business.tillName}",
                            color = InkMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (staff.role == StaffRole.Admin) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Admin",
                                color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(CircleShape).background(AccentSoft)
                                    .padding(horizontal = 8.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }

            // Centre: product mark
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                OrderWebLiteBadge()
                Spacer(Modifier.width(10.dp))
                Text("OrderWeb", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(" Lite", color = OrderWebBlue, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }

            // Right: time and Lock
            Row(
                Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                val time = remember(now.hour, now.minute) { now.format(TopTime) }
                val date = remember(now.toLocalDate()) { now.format(TopDate) }
                Column(horizontalAlignment = Alignment.End) {
                    Text(time, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(date, color = InkMuted, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onLock,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.height(54.dp),
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Lock", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        HorizontalDivider(color = CardBorder)
    }
}

/** Small blue tile with a white ring, the OrderWeb Lite app mark. */
@Composable
fun OrderWebLiteBadge(size: androidx.compose.ui.unit.Dp = 30.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.25f)).background(OrderWebBlue),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 0.5f).border(size * 0.1f, Surface, CircleShape))
    }
}

private val TopTime = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private val TopDate = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)
