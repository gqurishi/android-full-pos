package net.orderweb.lite.feature.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.drawer.DrawerEvent
import net.orderweb.lite.data.drawer.DrawerReason
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.printer.summary
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.SuccessGreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CashGreen = Color(0xFF16A34A)
private val Amber = Color(0xFFD97706)

/** Admin cash drawer page: open the drawer with a reason, see today's cash and every open. */
@Composable
fun CashDrawerContent(state: CashDrawerState, actions: CashDrawerActions, zone: ZoneId = ZoneId.systemDefault(), modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.AccountBalanceWallet, null, tint = Accent, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Cash drawer", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        val p = state.printer
                        Text(
                            when {
                                p != null -> "Opens through ${p.name} (${p.connection.summary})"
                                state.printerChecked -> "No receipt printer set up yet"
                                else -> "Checking printer…"
                            },
                            color = if (p == null && state.printerChecked) Amber else InkMuted, fontSize = 15.sp,
                        )
                        state.printer?.let {
                            Text(
                                if (it.openDrawerOnCash) "Opens by itself when a sale is paid in cash" else "Doesn't open for cash sales (turn it on in Printers)",
                                color = InkMuted, fontSize = 14.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("Why are you opening it?", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DrawerReason.manual.forEach { r -> Chip(r.label, state.reason == r) { actions.selectReason(r) } }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = state.note, onValueChange = actions::editNote, singleLine = true,
                    label = { Text(if (state.reason == DrawerReason.PayIn || state.reason == DrawerReason.PayOut) "Amount and what for" else "Note (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.weight(1f))
                state.result?.let { r ->
                    val c = if (r.ok) SuccessGreen else ErrorRed
                    Row(Modifier.fillMaxWidth().background(c.copy(alpha = 0.08f), RoundedCornerShape(12.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (r.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = c)
                        Spacer(Modifier.width(10.dp))
                        Text(r.text, color = Ink, fontSize = 15.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                }
                Button(
                    onClick = actions::open, enabled = !state.busy, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(80.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CashGreen),
                ) {
                    if (state.busy) CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 3.dp)
                    else {
                        Icon(Icons.Outlined.AccountBalanceWallet, null, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(12.dp))
                        Text("Open cash drawer", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Panel(Modifier.width(460.dp).fillMaxHeight()) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(22.dp)) {
                    Text("Today", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Stat("Cash sales", formatPence(state.cashSalesPence), "${state.cashSalesCount} sale${if (state.cashSalesCount == 1) "" else "s"}", Modifier.weight(1f))
                        Stat("Drawer opens", state.opensToday.toString(), "${state.manualOpensToday} without a sale", Modifier.weight(1f))
                    }
                }
                HorizontalDivider(color = CardBorder)
                if (state.events.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Not opened yet today", color = InkMuted, fontSize = 16.sp) }
                } else {
                    LazyColumn {
                        items(state.events, key = { it.id }) { e -> EventRow(e, zone); HorizontalDivider(color = CardBorder) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, sub: String, modifier: Modifier) {
    Column(modifier.background(PageBackground, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Text(label, color = InkMuted, fontSize = 14.sp)
        Text(value, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = InkMuted, fontSize = 13.sp)
    }
}

@Composable
private fun EventRow(e: DrawerEvent, zone: ZoneId) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Instant.ofEpochMilli(e.atMillis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.UK)), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(60.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (e.reason == DrawerReason.CashSale && e.orderNumber != null) "Cash sale #${e.orderNumber}" else e.reason.label,
                color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            )
            Text(listOf(e.staffName, e.note).filter { it.isNotBlank() }.joinToString(" · "), color = InkMuted, fontSize = 13.sp)
            e.error?.let { Text("Didn't open: $it", color = ErrorRed, fontSize = 13.sp) }
        }
        Icon(if (e.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = if (e.ok) SuccessGreen else ErrorRed, modifier = Modifier.size(20.dp))
    }
}
