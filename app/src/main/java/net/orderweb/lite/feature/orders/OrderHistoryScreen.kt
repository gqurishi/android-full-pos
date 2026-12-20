package net.orderweb.lite.feature.orders

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.order.Order
import net.orderweb.lite.data.order.OrderStatus
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.ModalButtons
import net.orderweb.lite.ui.components.ModalCard
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Tag
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import java.time.Instant
import java.time.LocalDate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import net.orderweb.lite.feature.online.OnlineOrderRow
import net.orderweb.lite.print.OnlineTicketFormatter
import net.orderweb.lite.ui.theme.SuccessGreen
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Order history: find an order by number, see what was in it, reprint the receipt. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun OrderHistoryContent(state: OrderHistoryState, actions: OrderHistoryActions, modifier: Modifier = Modifier, zone: ZoneId = ZoneId.systemDefault()) {
    var picking by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (picking) {
        val today = LocalDate.now(zone)
        val picker = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = (state.day ?: today).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            },
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    picker.selectedDateMillis?.let { actions.setDay(Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("Show orders", color = Accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { picking = false }) { Text("Cancel", color = Ink) } },
        ) { androidx.compose.material3.DatePicker(picker) }
    }
    Box(modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Period.entries.forEach { p -> Chip(p.label, state.day == null && state.period == p) { actions.setPeriod(p) } }
                    Chip(state.day?.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)) ?: "Pick date", state.day != null) { picking = true }
                }
                OutlinedTextField(
                    value = state.query,
                    onValueChange = actions::search,
                    placeholder = { Text("Number or name") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = if (state.query.isNotEmpty()) {
                        { IconButton(onClick = { actions.search("") }) { Icon(Icons.Outlined.Close, "Clear search") } }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(240.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                HistoryFilter.entries.forEach { f -> Chip(f.label, state.filter == f) { actions.setFilter(f) } }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${state.items.size} order${if (state.items.size == 1) "" else "s"} · ${formatPence(state.totalPence)}" +
                    if (state.online.isNotEmpty() && state.filter == HistoryFilter.All) " · ${state.online.size} online" else "",
                color = InkMuted, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(10.dp))
            Panel(Modifier.fillMaxSize()) {
                if (state.items.isEmpty()) {
                    EmptyState(
                        if (state.query.isNotBlank()) "No order matches \"${state.query.trim()}\""
                        else if (state.day != null) "No orders on ${state.periodLabel}" else "No orders ${state.period.label.lowercase()}",
                    )
                } else {
                    LazyColumn {
                        items(state.items, key = { it.key }) { item ->
                            when (item) {
                                is HistoryItem.Till -> OrderRow(item.order, state.selectedOnlineId == null && item.order.id == state.selectedId, zone) { actions.select(item.order) }
                                is HistoryItem.Online -> OnlineRow(item, item.row.id == state.selectedOnlineId, zone) { actions.selectOnline(item.row.id) }
                            }
                            HorizontalDivider(color = CardBorder)
                        }
                    }
                }
            }
        }
        Panel(Modifier.width(440.dp).fillMaxHeight()) {
            val order = state.selected
            val online = state.selectedOnline
            when {
                online != null -> OnlineDetail(online, state, actions, zone)
                order != null -> OrderDetail(order, state, actions, zone)
                else -> EmptyState("Choose an order to see it here")
            }
        }
    }
    state.statusChange?.let { StatusDialog(it, actions) }
    }
}

@Composable
private fun StatusDialog(c: StatusChange, actions: OrderHistoryActions) {
    val refund = c.status == OrderStatus.Refunded
    ModalCard(onDismiss = actions::cancelStatus) {
        Text(if (refund) "Refund order #${c.order.number}?" else "Void order #${c.order.number}?", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (refund) "Give back ${formatPence(c.order.totalPence)} by ${c.order.payment.label.lowercase()}. It comes off today's sales in Reports." +
                (if (c.order.payment == net.orderweb.lite.data.order.PaymentMethod.Cash) " The cash drawer opens." else " Refund it on the card terminal too.")
            else "Use this for a sale rung up by mistake, before the day is closed. It is left out of Reports.",
            color = InkMuted, fontSize = 15.sp,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = c.reason, onValueChange = actions::editStatusReason, label = { Text("Reason") }, singleLine = true,
            isError = c.error != null, supportingText = c.error?.let { { Text(it) } },
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
        )
        ModalButtons(if (c.busy) "Saving…" else if (refund) "Refund" else "Void", enabled = !c.busy, colour = ErrorRed, onCancel = actions::cancelStatus, onConfirm = actions::confirmStatus)
    }
}

private val Time = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private val DayTime = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.UK)
private val Full = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.UK)

private fun whenText(millis: Long, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    return if (at.toLocalDate() == LocalDate.now(zone)) at.format(Time) else at.format(DayTime)
}

@Composable
private fun OrderRow(order: Order, selected: Boolean, zone: ZoneId, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (selected) AccentSoft else Color.Transparent).clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(110.dp)) {
            Text("#${order.number}", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(whenText(order.createdAtMillis, zone), color = InkMuted, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeTag(order.type)
                if (order.reference.isNotBlank()) Text(order.reference, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (order.status != OrderStatus.Completed) Tag(order.status.label, ErrorRed.copy(alpha = 0.1f), ErrorRed)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                order.lines.joinToString(", ") { if (it.quantity > 1) "${it.quantity}× ${it.name}" else it.name },
                color = InkMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(formatPence(order.totalPence), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("${order.payment.label} · ${order.staffName.substringBefore(' ')}", color = InkMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun TypeTag(type: OrderType) =
    if (type == OrderType.EatIn) Tag(type.label, AccentSoft, Accent) else Tag(type.label, Color(0xFFE0ECFF), OrderWebBlue)

@Composable
private fun OrderDetail(order: Order, state: OrderHistoryState, actions: OrderHistoryActions, zone: ZoneId) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Order #${order.number}", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TypeTag(order.type)
            }
            Text(Instant.ofEpochMilli(order.createdAtMillis).atZone(zone).format(Full), color = InkMuted, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            Detail("Served by", order.staffName)
            if (order.reference.isNotBlank()) Detail(if (order.type == OrderType.EatIn) "Table" else "Name", order.reference.removePrefix("Table ").trim())
            Detail("Payment", order.payment.label)
            if (order.status != OrderStatus.Completed) {
                Detail("Status", order.status.label + (order.statusAtMillis?.let { " " + whenText(it, zone) } ?: ""), ErrorRed)
                if (order.statusBy.isNotBlank()) Detail("By", order.statusBy)
                if (order.statusReason.isNotBlank()) Detail("Reason", order.statusReason)
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = CardBorder)
            order.lines.forEach { line ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text("${line.quantity}×", color = InkMuted, fontSize = 16.sp, modifier = Modifier.width(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text(line.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        if (line.options.isNotBlank()) Text(line.options, color = InkMuted, fontSize = 14.sp)
                    }
                    Text(formatPence(line.totalPence), color = Ink, fontSize = 16.sp)
                }
            }
            HorizontalDivider(color = CardBorder)
            Spacer(Modifier.height(10.dp))
            if (order.discountPence > 0) {
                Row {
                    Text("Discount", color = InkMuted, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(formatPence(-order.discountPence), color = InkMuted, fontSize = 15.sp)
                }
            }
            Row {
                Text("Total", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(formatPence(order.totalPence), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            order.changePence?.let { change ->
                Row {
                    Text("Cash ${formatPence(order.tenderedPence ?: 0)}, change", color = InkMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(formatPence(change), color = InkMuted, fontSize = 14.sp)
                }
            }
            if (order.note.isNotBlank()) Text("Note: ${order.note}", color = InkMuted, fontSize = 14.sp)
            order.vatByRate.forEach { (rate, vat) ->
                Row {
                    Text("Includes VAT at $rate%", color = InkMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(formatPence(vat), color = InkMuted, fontSize = 14.sp)
                }
            }
        }
        HorizontalDivider(color = CardBorder)
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            state.message?.let {
                Row(
                    Modifier.fillMaxWidth().background(PageBackground, RoundedCornerShape(10.dp)).padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(it, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = actions::dismissMessage) { Icon(Icons.Outlined.Close, "Dismiss", modifier = Modifier.size(18.dp)) }
                }
                Spacer(Modifier.height(12.dp))
            }
            Button(
                onClick = { actions.reprint(order) }, enabled = !state.printing,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
            ) {
                Icon(Icons.Outlined.Print, null); Spacer(Modifier.width(10.dp))
                Text(if (state.printing) "Printing…" else "Reprint receipt", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                when (order.printCount) { 0 -> "Not reprinted yet"; 1 -> "Reprinted once"; else -> "Reprinted ${order.printCount} times" },
                color = InkMuted, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            )
            if (state.canRefund && order.status == OrderStatus.Completed) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { actions.askStatus(order, OrderStatus.Refunded) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(50.dp),
                    ) { Text("Refund", color = ErrorRed, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { actions.askStatus(order, OrderStatus.Void) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(50.dp),
                    ) { Text("Void", color = ErrorRed, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun Detail(label: String, value: String, colour: Color = Ink) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, color = InkMuted, fontSize = 15.sp, modifier = Modifier.width(110.dp))
        Text(value, color = colour, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.ReceiptLong, null, tint = InkMuted, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text(text, color = InkMuted, fontSize = 17.sp)
        }
    }
}

@Composable
private fun OnlineRow(item: HistoryItem.Online, selected: Boolean, zone: ZoneId, onClick: () -> Unit) {
    val o = item.row.order
    Row(
        Modifier.fillMaxWidth().background(if (selected) AccentSoft else Color.Transparent).clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(110.dp)) {
            Text("#${o.orderNumber}", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(whenText(item.atMillis, zone), color = InkMuted, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tag("Online · ${o.orderType.label}", Color(0xFFDCFCE7), SuccessGreen)
                if (o.customerName.isNotBlank()) Text(o.customerName, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                if (item.row.cancelled) Tag("Cancelled", ErrorRed.copy(alpha = 0.1f), ErrorRed)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                o.items.joinToString(", ") { if (it.quantity > 1) "${it.quantity}× ${it.name}" else it.name },
                color = InkMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(OnlineTicketFormatter.money(o.total), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(if (item.row.paymentStatus == "paid") "Paid online" else if (item.row.needsPayment) "Not paid" else item.row.paymentStatus, color = InkMuted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun OnlineDetail(row: OnlineOrderRow, state: OrderHistoryState, actions: OrderHistoryActions, zone: ZoneId) {
    val o = row.order
    val money = OnlineTicketFormatter::money
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Order #${o.orderNumber}", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Tag("Online", Color(0xFFDCFCE7), SuccessGreen)
            }
            runCatching { Instant.parse(o.createdAt).atZone(zone).format(Full) }.getOrNull()?.let { Text(it, color = InkMuted, fontSize = 15.sp) }
            Spacer(Modifier.height(12.dp))
            Detail("Type", o.orderType.label)
            if (o.customerName.isNotBlank()) Detail("Customer", o.customerName)
            o.customerPhone?.let { Detail("Phone", it) }
            o.address?.let { Detail("Address", it) }
            Detail(
                "Payment",
                when { row.cancelled -> "Cancelled"; row.paymentStatus == "paid" -> "Paid (${o.paymentMethod.replace('_', ' ')})"; row.needsPayment -> "Not paid"; else -> row.paymentStatus },
                if (row.cancelled || row.needsPayment) ErrorRed else Ink,
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = CardBorder)
            o.items.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text("${item.quantity}×", color = InkMuted, fontSize = 16.sp, modifier = Modifier.width(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        if (item.addons.isNotEmpty()) Text(item.addons.joinToString(", ") { it.name }, color = InkMuted, fontSize = 14.sp)
                        item.instructions?.let { Text("“$it”", color = Accent, fontSize = 14.sp) }
                    }
                    Text(money(item.lineTotal), color = Ink, fontSize = 16.sp)
                }
            }
            HorizontalDivider(color = CardBorder)
            Spacer(Modifier.height(10.dp))
            if (o.discount.signum() != 0) Detail("Discount", money(o.discount.negate()))
            if (o.deliveryFee.signum() != 0) Detail("Delivery", money(o.deliveryFee))
            if (o.cardTips.signum() != 0) Detail("Tip", money(o.cardTips))
            Row {
                Text("Total", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(money(o.total), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            o.specialInstructions?.let { Text("Note: $it", color = InkMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        HorizontalDivider(color = CardBorder)
        PrintFooter(state, actions, if (row.cancelled) "Reprint cancel slip" else "Reprint ticket") { actions.reprintOnline(row) }
    }
}

@Composable
private fun PrintFooter(state: OrderHistoryState, actions: OrderHistoryActions, label: String, onPrint: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        state.message?.let {
            Row(
                Modifier.fillMaxWidth().background(PageBackground, RoundedCornerShape(10.dp)).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(it, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = actions::dismissMessage) { Icon(Icons.Outlined.Close, "Dismiss", modifier = Modifier.size(18.dp)) }
            }
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = onPrint, enabled = !state.printing,
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(60.dp),
            colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
        ) {
            Icon(Icons.Outlined.Print, null); Spacer(Modifier.width(10.dp))
            Text(if (state.printing) "Printing…" else label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
