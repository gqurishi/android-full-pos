package net.orderweb.lite.feature.online

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.cloud.Connection
import net.orderweb.lite.cloud.PrintState
import net.orderweb.lite.print.OnlineTicketFormatter
import net.orderweb.lite.print.OnlineTicketFormatter.money
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Scrim
import net.orderweb.lite.ui.components.Tag
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.SuccessGreen
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Amber = Color(0xFFD97706)
private val Time = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private val DayTime = DateTimeFormatter.ofPattern("EEE dd MMM HH:mm", Locale.UK)

/** Banner shown when online orders can't arrive. Null when connected. */
@Composable
fun OfflineBanner(connection: Connection, modifier: Modifier = Modifier) {
    val text = when (connection) {
        Connection.Online -> return
        Connection.Connecting -> "Connecting to OrderWeb…"
        Connection.Offline -> "Offline: new online orders can't arrive. Retrying…"
        Connection.KeyInvalid -> "POS key not valid. An admin needs to enter a new key in Cloud sync."
        Connection.Off, Connection.NotSetUp -> "Online orders are off on this till. An admin can connect in Cloud sync."
    }
    val colour = if (connection == Connection.Connecting || connection == Connection.Off || connection == Connection.NotSetUp) Amber else ErrorRed
    Row(
        modifier.fillMaxWidth().background(colour.copy(alpha = 0.1f), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = colour, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun OnlineOrdersContent(state: OnlineOrdersState, actions: OnlineOrdersActions, zone: ZoneId = OnlineTicketFormatter.London, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp)) {
            if (state.connection != Connection.Online) { OfflineBanner(state.connection); Spacer(Modifier.height(12.dp)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OnlineTab.entries.forEach { t ->
                    val n = state.inTab(t).size
                    Chip(if (t == OnlineTab.Done) t.label else "${t.label} ($n)", state.tab == t) { actions.selectTab(t) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Panel(Modifier.weight(0.45f).fillMaxHeight()) {
                    if (state.visible.isEmpty()) {
                        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.ShoppingBag, null, tint = Accent, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(emptyText(state.tab), color = InkMuted, fontSize = 16.sp)
                        }
                    } else {
                        LazyColumn {
                            items(state.visible, key = { it.id }) { row ->
                                OrderRow(row, row.id == state.selected?.id, state.now, zone) { actions.select(row.id) }
                                HorizontalDivider(color = CardBorder)
                            }
                        }
                    }
                }
                Panel(Modifier.weight(0.55f).fillMaxHeight()) {
                    val sel = state.selected?.takeIf { it.tab(state.now) == state.tab || it.id == state.selectedId }
                    if (sel == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Pick an order", color = InkMuted, fontSize = 16.sp) }
                    else OrderDetail(sel, state.now, zone, actions)
                }
            }
        }
        state.completing?.let { id -> state.orders.firstOrNull { it.id == id }?.let { CompleteDialog(it, actions) } }
    }
}

private fun emptyText(tab: OnlineTab) = when (tab) {
    OnlineTab.Active -> "No online orders right now"
    OnlineTab.Advance -> "No advance orders"
    OnlineTab.Review -> "Nothing to review"
    OnlineTab.Done -> "No finished orders yet"
}

@Composable
private fun StateTag(row: OnlineOrderRow, now: Long, zone: ZoneId) {
    when {
        row.cancelled -> Tag("Cancelled", ErrorRed.copy(alpha = 0.1f), ErrorRed)
        row.completed -> Tag("Completed", SuccessGreen.copy(alpha = 0.1f), SuccessGreen)
        else -> when (row.state) {
            PrintState.Queued -> if ((row.printAt ?: 0) > now) Tag("Prints ${Instant.ofEpochMilli(row.printAt!!).atZone(zone).format(Time)}", AccentSoft, Accent)
            else Tag("Printing", AccentSoft, Accent)
            PrintState.Printed -> Tag("Printed", SuccessGreen.copy(alpha = 0.1f), SuccessGreen)
            PrintState.Failed -> Tag("Print failed", ErrorRed.copy(alpha = 0.1f), ErrorRed)
            PrintState.Review -> Tag("Check first", Amber.copy(alpha = 0.12f), Amber)
            PrintState.Skipped -> Tag("Not printed", CardBorder, InkMuted)
            PrintState.DisplayOnly -> Tag("Other till prints", CardBorder, InkMuted)
            PrintState.PrintedElsewhere -> Tag("Printed on other till", SuccessGreen.copy(alpha = 0.1f), SuccessGreen)
        }
    }
}

@Composable
private fun OrderRow(row: OnlineOrderRow, selected: Boolean, now: Long, zone: ZoneId, onClick: () -> Unit) {
    val o = row.order
    Row(
        Modifier.fillMaxWidth().background(if (selected) AccentSoft else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#${o.orderNumber}", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(o.orderType.label, color = InkMuted, fontSize = 15.sp)
            }
            Text(
                listOfNotNull(o.customerName.ifBlank { null }, placed(o.createdAt, zone)).joinToString(" · "),
                color = InkMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            StateTag(row, now, zone)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(money(o.total), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (row.needsPayment && !row.cancelled) Text("NOT PAID", color = ErrorRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            else if (row.paymentStatus == "paid") Text("Paid", color = SuccessGreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun placed(createdAt: String, zone: ZoneId) = runCatching { Instant.parse(createdAt).atZone(zone).format(Time) }.getOrNull()

@Composable
private fun OrderDetail(row: OnlineOrderRow, now: Long, zone: ZoneId, actions: OnlineOrdersActions) {
    val o = row.order
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("#${o.orderNumber} · ${o.orderType.label}", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    placed(o.createdAt, zone)?.let { Text("Placed at $it", color = InkMuted, fontSize = 14.sp) }
                }
                StateTag(row, now, zone)
            }
            if (o.isAdvance && o.scheduledFor != null) {
                val at = runCatching { OffsetDateTime.parse(o.scheduledFor).atZoneSameInstant(zone).format(DayTime) }.getOrDefault(o.scheduledFor)
                Text("Advance order for $at", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            }
            if (row.state == PrintState.Review) {
                Text(
                    "Missed while this till was offline or before it was set up. Another till may have printed it already: check before printing.",
                    color = Ink, fontSize = 14.sp,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().background(Amber.copy(alpha = 0.1f), RoundedCornerShape(10.dp)).padding(12.dp),
                )
            }
            row.lastError?.takeIf { row.state == PrintState.Failed }?.let {
                Text("Printer: $it. Retrying automatically.", color = ErrorRed, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(14.dp))
            if (o.customerName.isNotBlank()) Text(o.customerName, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            o.customerPhone?.let { Text(it, color = InkMuted, fontSize = 15.sp) }
            o.address?.let { Text(it, color = InkMuted, fontSize = 15.sp) }
            Spacer(Modifier.height(12.dp)); HorizontalDivider(color = CardBorder); Spacer(Modifier.height(8.dp))
            o.items.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${item.quantity} × ${item.name}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(money(item.lineTotal), color = Ink, fontSize = 16.sp)
                }
                item.addons.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(start = 18.dp)) {
                        Text("+ ${a.name}", color = InkMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (a.price.signum() != 0) Text(money(a.price), color = InkMuted, fontSize = 14.sp)
                    }
                }
                item.instructions?.let { Text("“$it”", color = Accent, fontSize = 14.sp, modifier = Modifier.padding(start = 18.dp)) }
            }
            Spacer(Modifier.height(8.dp)); HorizontalDivider(color = CardBorder); Spacer(Modifier.height(8.dp))
            Total("Subtotal", money(o.subtotal))
            if (o.discount.signum() != 0) Total("Discount", money(o.discount.negate()))
            if (o.deliveryFee.signum() != 0) Total("Delivery fee", money(o.deliveryFee))
            if (o.serviceCharge.signum() != 0) Total("Service charge", money(o.serviceCharge))
            if (o.cardTips.signum() != 0) Total("Tip", money(o.cardTips))
            Total("Total", money(o.total), big = true)
            Text(
                when {
                    row.needsPayment -> "NOT PAID: collect ${money(o.total)}"
                    row.paymentStatus == "paid" -> "Paid" + methodLabel(o.paymentMethod).let { if (it.isBlank()) "" else " by $it" }
                    else -> row.paymentStatus.replaceFirstChar { it.uppercase() }
                },
                color = if (row.needsPayment) ErrorRed else SuccessGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp),
            )
            o.specialInstructions?.let {
                Text("Notes: $it", color = Ink, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp).fillMaxWidth().background(AccentSoft, RoundedCornerShape(10.dp)).padding(12.dp))
            }
        }
        if (!row.cancelled) {
            HorizontalDivider(color = CardBorder)
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (row.state) {
                    PrintState.Review -> {
                        OutlinedButton(onClick = { actions.skip(row.id) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp)) {
                            Text("Don't print", color = Ink, fontSize = 16.sp)
                        }
                        PrimaryButton("Print now", Modifier.weight(1f)) { actions.print(row.id) }
                    }
                    else -> {
                        OutlinedButton(onClick = { actions.print(row.id) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp)) {
                            Icon(Icons.Outlined.Print, null, tint = Ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                            Text(if (row.state == PrintState.Printed || row.state == PrintState.PrintedElsewhere) "Reprint" else "Print now", color = Ink, fontSize = 16.sp)
                        }
                        if (!row.completed && row.state != PrintState.Queued && row.state != PrintState.Failed) PrimaryButton(if (row.needsPayment) "Take payment & complete" else "Complete", Modifier.weight(1f)) { actions.startComplete(row.id) }
                    }
                }
            }
        }
    }
}

private fun methodLabel(m: String) = when (m) { "cash" -> "cash"; "card" -> "card"; "gift_card" -> "gift card"; else -> m }

@Composable
private fun PrimaryButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, shape = RoundedCornerShape(12.dp), modifier = modifier.height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue)) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Total(label: String, value: String, big: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = if (big) Ink else InkMuted, fontSize = if (big) 19.sp else 15.sp, fontWeight = if (big) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(value, color = Ink, fontSize = if (big) 19.sp else 15.sp, fontWeight = if (big) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Marks an order finished. For unpaid orders staff pick how the customer paid; paid ones keep their online method. */
@Composable
private fun CompleteDialog(row: OnlineOrderRow, actions: OnlineOrdersActions) {
    Scrim(onDismiss = actions::cancelComplete, alignment = Alignment.Center) {
        Panel(Modifier.widthIn(max = 460.dp)) {
            Column(Modifier.padding(24.dp)) {
                Text("Complete order #${row.order.orderNumber}", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (row.needsPayment) {
                    Text("Collect ${money(row.order.total)}. How did the customer pay?", color = InkMuted, fontSize = 15.sp)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("cash" to "Cash", "card" to "Card", "gift_card" to "Gift card").forEach { (m, label) ->
                            Box(
                                Modifier.weight(1f).height(64.dp).border(1.dp, CardBorder, RoundedCornerShape(12.dp)).clickable { actions.complete(row.id, m) },
                                contentAlignment = Alignment.Center,
                            ) { Text(label, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                } else {
                    Text("Already paid online. This tells OrderWeb the order is finished.", color = InkMuted, fontSize = 15.sp)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Complete", Modifier.fillMaxWidth()) { actions.complete(row.id, row.order.paymentMethod.ifBlank { "card" }) }
                }
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(onClick = actions::cancelComplete, modifier = Modifier.align(Alignment.End)) { Text("Cancel", color = Ink) }
            }
        }
    }
}

/** Shown over every screen while new online orders haven't been looked at. */
@Composable
fun NewOrderAlert(count: Int, onView: (() -> Unit)?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.widthIn(max = 640.dp).fillMaxWidth().background(OrderWebBlue, RoundedCornerShape(16.dp)).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ShoppingBag, null, tint = Color.White, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (count == 1) "New online order" else "$count new online orders", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(if (onView != null) "Tap View to see it." else "Sign in to see it.", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        }
        androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Mute", color = Color.White, fontSize = 16.sp) }
        if (onView != null) {
            Button(onClick = onView, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White)) {
                Text("View", color = OrderWebBlue, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
