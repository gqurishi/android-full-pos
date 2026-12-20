package net.orderweb.lite.feature.reports

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.report.CloudState
import net.orderweb.lite.data.report.CountRow
import net.orderweb.lite.data.report.HourRow
import net.orderweb.lite.data.report.SalesReport
import net.orderweb.lite.data.report.ZReport
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.ModalButtons
import net.orderweb.lite.ui.components.ModalCard
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.SuccessGreen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Short = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
private val Time = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)

/** Reports: sales, cash and card, VAT, hours, items and staff for a period, plus X and Z reports. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ReportsContent(state: ReportsState, actions: ReportsActions, modifier: Modifier = Modifier, zone: ZoneId = ZoneId.systemDefault()) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp)) {
            FilterBar(state, actions) { picking = true }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Headline(state, zone)
                    Kpis(state.report)
                    PaymentsCard(state.report)
                    HourCard(state.report, state.selectedHour, actions)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ListCard("By type", state.report.types, Modifier.weight(1f), unit = "order")
                        ListCard("By staff", state.report.staff, Modifier.weight(1f), unit = "order", empty = "No sales yet")
                    }
                }
                Column(Modifier.width(420.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    EndOfDayCard(state, actions, zone)
                    VatCard(state.report)
                    ListCard("Best sellers", state.report.items, Modifier.fillMaxWidth(), unit = "sold", empty = "No items sold yet")
                    OnlineCard(state.report)
                }
            }
        }
        if (state.confirmClose) CloseDialog(state, actions)
        if (picking) RangePicker(state, zone, onPick = { a, b -> actions.setDates(a, b); picking = false }, onDismiss = { picking = false })
    }
}

@Composable
private fun FilterBar(state: ReportsState, actions: ReportsActions, onPickDates: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ReportPeriod.entries.filter { it != ReportPeriod.Custom }.forEach { p -> Chip(p.label, state.period == p) { actions.setPeriod(p) } }
            Chip(if (state.period == ReportPeriod.Custom) state.title else "Pick dates", state.period == ReportPeriod.Custom) { onPickDates() }
        }
        Menu(state.staff ?: "All staff", listOf<Pair<String, () -> Unit>>("All staff" to { actions.setStaff(null) }) + state.staffNames.map { n -> n to { actions.setStaff(n) } })
        Spacer(Modifier.width(8.dp))
        Menu("Day ends %02d:00".format(state.dayEndHour), net.orderweb.lite.data.report.ReportSettings.CHOICES.map { h -> "%02d:00".format(h) to { actions.setDayEnd(h) } })
    }
}

@Composable
private fun Menu(label: String, options: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(44.dp)) {
            Text(label, color = Ink, fontSize = 15.sp); Spacer(Modifier.width(4.dp)); Icon(Icons.Outlined.ExpandMore, null, tint = InkMuted, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (text, go) -> DropdownMenuItem(text = { Text(text) }, onClick = { go(); open = false }) }
        }
    }
}

@Composable
private fun Headline(state: ReportsState, zone: ZoneId) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(state.title + (state.staff?.let { " · $it" } ?: ""), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        val z = state.z
        if (state.locked && z != null) {
            Row(Modifier.background(AccentSoft, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, null, tint = Accent, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text("Closed · Z#${z.number} at ${Instant.ofEpochMilli(z.closedAtMillis).atZone(zone).format(Time)}", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Card(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Panel(modifier) {
        Column(Modifier.padding(20.dp)) {
            title?.let { Text(it, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(12.dp)) }
            content()
        }
    }
}

@Composable
private fun Kpis(r: SalesReport) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Kpi("Net sales", formatPence(r.netPence), if (r.discountPence > 0) "after ${formatPence(r.discountPence)} discounts" else "after refunds", Modifier.weight(1.3f), big = true)
        Kpi("Orders", r.orderCount.toString(), if (r.voidCount > 0) "${r.voidCount} voided" else "till sales", Modifier.weight(1f))
        Kpi("Average order", formatPence(r.averagePence), "per sale", Modifier.weight(1f))
        Kpi("Refunds", formatPence(r.refundPence), "${r.refundCount} refund${if (r.refundCount == 1) "" else "s"}", Modifier.weight(1f))
    }
}

@Composable
private fun Kpi(label: String, value: String, sub: String, modifier: Modifier, big: Boolean = false) {
    Panel(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = InkMuted, fontSize = 14.sp)
            Text(value, color = Ink, fontSize = if (big) 30.sp else 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = InkMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PaymentsCard(r: SalesReport) {
    Card("Cash and card") {
        Row {
            PayTotal("Cash", r.cashPence, r.cashCount, Accent, Modifier.weight(1f))
            PayTotal("Card", r.cardPence, r.cardCount, OrderWebBlue, Modifier.weight(1f))
            Column(Modifier.weight(1f)) {
                Text("Drawer opened, no sale", color = InkMuted, fontSize = 14.sp)
                Text(r.drawerOpensNoSale.toString(), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        val total = (r.cashPence.coerceAtLeast(0) + r.cardPence.coerceAtLeast(0)).toFloat()
        if (total > 0) {
            Spacer(Modifier.height(14.dp))
            val cash = r.cashPence.coerceAtLeast(0) / total
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val gap = 2.dp.toPx()
                val cw = size.width * cash
                if (cw > 0) drawRoundRect(Accent, size = Size((cw - gap / 2).coerceAtLeast(0f), size.height), cornerRadius = CornerRadius(5.dp.toPx()))
                if (cw < size.width) drawRoundRect(OrderWebBlue, topLeft = Offset(cw + gap / 2, 0f), size = Size(size.width - cw - gap / 2, size.height), cornerRadius = CornerRadius(5.dp.toPx()))
            }
            Spacer(Modifier.height(6.dp))
            Row {
                Text("Cash ${Math.round(cash * 100)}%", color = InkMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("Card ${100 - Math.round(cash * 100)}%", color = InkMuted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun PayTotal(label: String, pence: Long, count: Int, colour: Color, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(colour, RoundedCornerShape(3.dp))); Spacer(Modifier.width(6.dp))
            Text(label, color = InkMuted, fontSize = 14.sp)
        }
        Text(formatPence(pence), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("$count sale${if (count == 1) "" else "s"}", color = InkMuted, fontSize = 13.sp)
    }
}

@Composable
private fun HourCard(r: SalesReport, selected: Int?, actions: ReportsActions) {
    Card(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sales by hour", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val pick = r.hours.firstOrNull { it.hour == selected }
            val busiest = r.busiestHour
            when {
                pick != null -> Text("%02d:00–%02d:00 · %s · %d order%s".format(pick.hour, (pick.hour + 1) % 24, formatPence(pick.salesPence), pick.orders, if (pick.orders == 1) "" else "s"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                busiest != null -> Text("Busiest %02d:00 · tap a bar for details".format(busiest.hour), color = InkMuted, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        val shown = shownHours(r.hours)
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { Text("No sales in this period", color = InkMuted, fontSize = 15.sp) }
        } else {
            HourChart(shown, r.busiestHour?.hour, selected, actions::selectHour)
        }
    }
}

/** The hours worth drawing: from an hour before the first sale to an hour after the last, at least 8. */
internal fun shownHours(hours: List<HourRow>): List<HourRow> {
    val first = hours.indexOfFirst { it.orders > 0 }
    if (first < 0) return emptyList()
    val last = hours.indexOfLast { it.orders > 0 }
    var a = (first - 1).coerceAtLeast(0); var b = (last + 1).coerceAtMost(hours.lastIndex)
    while (b - a + 1 < 8) { if (a > 0) a-- else if (b < hours.lastIndex) b++ else break; if (b - a + 1 < 8 && b < hours.lastIndex) b++ }
    return hours.subList(a, b + 1)
}

@Composable
private fun HourChart(hours: List<HourRow>, busiest: Int?, selected: Int?, onSelect: (Int?) -> Unit) {
    val measurer = rememberTextMeasurer()
    val axis = TextStyle(color = InkMuted, fontSize = 12.sp)
    val label = TextStyle(color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val max = hours.maxOf { it.salesPence }.coerceAtLeast(1)
    val step = niceStep(max)
    val top = ((max + step - 1) / step) * step
    Canvas(
        Modifier.fillMaxWidth().height(200.dp).pointerInput(hours) {
            detectTapGestures { p ->
                val left = 52.dp.toPx()
                val slot = (size.width - left) / hours.size
                val i = ((p.x - left) / slot).toInt()
                onSelect(hours.getOrNull(i)?.hour)
            }
        },
    ) {
        val left = 52.dp.toPx(); val bottom = size.height - 22.dp.toPx(); val topY = 18.dp.toPx()
        val h = bottom - topY
        // Recessive grid with three £ labels.
        for (k in 0..2) {
            val v = top * k / 2
            val y = bottom - h * v / top
            drawLine(CardBorder, Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            val t = measurer.measure(shortPounds(v), axis)
            drawText(t, topLeft = Offset(left - t.size.width - 8.dp.toPx(), y - t.size.height / 2))
        }
        val slot = (size.width - left) / hours.size
        val barW = (slot * 0.62f).coerceAtMost(36.dp.toPx())
        hours.forEachIndexed { i, row ->
            val x = left + slot * i + (slot - barW) / 2
            if (row.salesPence > 0) {
                val bh = (h * row.salesPence / top).coerceAtLeast(2.dp.toPx())
                val faded = selected != null && selected != row.hour
                roundedTopBar(x, bottom - bh, barW, bh, 4.dp.toPx(), if (faded) Accent.copy(alpha = 0.35f) else Accent)
                if (row.hour == busiest || row.hour == selected) {
                    val t = measurer.measure(shortPounds(row.salesPence), label)
                    drawText(t, topLeft = Offset(x + barW / 2 - t.size.width / 2, bottom - bh - t.size.height - 2.dp.toPx()))
                }
            }
            if (i % 2 == 0 || hours.size <= 12) {
                val t = measurer.measure("%02d".format(row.hour), axis)
                drawText(t, topLeft = Offset(x + barW / 2 - t.size.width / 2, bottom + 4.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.roundedTopBar(x: Float, y: Float, w: Float, h: Float, r: Float, colour: Color) {
    val rr = r.coerceAtMost(h).coerceAtMost(w / 2)
    val path = Path().apply {
        moveTo(x, y + h); lineTo(x, y + rr); quadraticTo(x, y, x + rr, y); lineTo(x + w - rr, y); quadraticTo(x + w, y, x + w, y + rr); lineTo(x + w, y + h); close()
    }
    drawPath(path, colour)
}

private fun niceStep(maxPence: Long): Long {
    val half = maxPence / 2.0
    val mag = Math.pow(10.0, Math.floor(Math.log10(half.coerceAtLeast(1.0))))
    val n = listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * mag >= half } * mag
    return n.toLong().coerceAtLeast(100)
}

private fun shortPounds(p: Long): String = if (p >= 100_000) "£%.1fk".format(Locale.UK, p / 100_000.0) else "£${p / 100}"

@Composable
private fun ListCard(title: String, rows: List<CountRow>, modifier: Modifier, unit: String, empty: String = "Nothing yet") {
    Card(title, modifier) {
        val shown = rows.filter { it.count > 0 || it.pence != 0L }
        if (shown.isEmpty()) Text(empty, color = InkMuted, fontSize = 15.sp)
        val max = shown.maxOfOrNull { it.pence }?.coerceAtLeast(1) ?: 1
        shown.forEach { r ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${r.count} $unit${if (r.count == 1 || unit == "sold") "" else "s"}", color = InkMuted, fontSize = 13.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(formatPence(r.pence), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).background(PageBackground, RoundedCornerShape(2.dp))) {
                    Box(Modifier.fillMaxWidth((r.pence.toFloat() / max).coerceIn(0f, 1f)).height(4.dp).background(Accent.copy(alpha = 0.7f), RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}

@Composable
private fun VatCard(r: SalesReport) {
    Card("VAT") {
        Row {
            Text("Rate", color = InkMuted, fontSize = 13.sp, modifier = Modifier.weight(0.7f))
            listOf("Net", "VAT", "Gross").forEach { Text(it, color = InkMuted, fontSize = 13.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End) }
        }
        HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 6.dp))
        if (r.vat.isEmpty()) Text("No sales yet", color = InkMuted, fontSize = 15.sp)
        r.vat.forEach { v ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${v.rate}%", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.7f))
                listOf(v.netPence, v.vatPence, v.grossPence).forEach { Text(formatPence(it), color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End) }
            }
        }
        HorizontalDivider(color = CardBorder, modifier = Modifier.padding(vertical = 6.dp))
        Row {
            Text("Total VAT", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(formatPence(r.vatPence), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OnlineCard(r: SalesReport) {
    Card("Online orders") {
        val o = r.online
        if (o.count == 0 && o.cancelled == 0) { Text("No online orders in this period", color = InkMuted, fontSize = 15.sp); return@Card }
        Line("${o.count} order${if (o.count == 1) "" else "s"}", formatPence(o.totalPence), bold = true)
        Line("Paid online", formatPence(o.paidOnlinePence))
        Line("Pay at the shop", formatPence(o.payAtShopPence))
        if (o.cancelled > 0) Line("Cancelled", o.cancelled.toString())
        Spacer(Modifier.height(6.dp))
        Text("Kept apart from the till's cash and card.", color = InkMuted, fontSize = 13.sp)
    }
}

@Composable
private fun Line(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, color = if (bold) Ink else InkMuted, fontSize = 15.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(value, color = Ink, fontSize = 15.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun EndOfDayCard(state: ReportsState, actions: ReportsActions, zone: ZoneId) {
    Card("End of day") {
        state.message?.let {
            Row(Modifier.fillMaxWidth().background(PageBackground, RoundedCornerShape(10.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = actions::dismissMessage) { Icon(Icons.Outlined.Close, "Dismiss", modifier = Modifier.size(18.dp)) }
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = actions::printX, enabled = !state.busy, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(54.dp)) {
                Icon(Icons.Outlined.Print, null, tint = Ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                Text("X report", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = actions::askClose, enabled = state.canClose && !state.busy, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1.3f).height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
            ) { Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Close the day", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
        Text(
            when {
                state.locked -> "This day is closed. Its figures are locked."
                !state.singleDay -> "Pick a single day to close it."
                state.staff != null -> "Show all staff to close the day."
                state.fromDate.isAfter(state.today) -> "This day hasn't started."
                else -> "X shows the figures so far. Close the day prints the Z report and locks it."
            },
            color = InkMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
        )
        if (state.zReports.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = CardBorder)
            state.zReports.take(5).forEach { z -> ZRow(z, actions, zone); HorizontalDivider(color = CardBorder) }
        }
    }
}

@Composable
private fun ZRow(z: ZReport, actions: ReportsActions, zone: ZoneId) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Z#${z.number} · ${z.date.format(Short)}", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            val (icon, colour) = when (z.cloud) {
                CloudState.Sent -> Icons.Outlined.CloudDone to SuccessGreen
                CloudState.Waiting -> Icons.Outlined.CloudUpload to InkMuted
                CloudState.Failed -> Icons.Outlined.ErrorOutline to ErrorRed
                CloudState.NotSent -> Icons.Outlined.CloudOff to InkMuted
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = colour, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(4.dp))
                Text("${formatPence(z.report.netPence)} · ${z.cloud.label}", color = colour.takeIf { it != InkMuted } ?: InkMuted, fontSize = 13.sp)
            }
            z.cloudError?.let { Text(it, color = ErrorRed, fontSize = 12.sp, maxLines = 2) }
        }
        if (z.cloud == CloudState.NotSent || z.cloud == CloudState.Failed) {
            TextButton(onClick = { actions.sendZ(z.number) }) { Text(if (z.cloud == CloudState.Failed) "Retry" else "Send", color = Accent) }
        }
        IconButton(onClick = { actions.reprintZ(z.number) }) { Icon(Icons.Outlined.Print, "Reprint Z#${z.number}", tint = Ink) }
    }
}

@Composable
private fun CloseDialog(state: ReportsState, actions: ReportsActions) {
    ModalCard(onDismiss = actions::cancelClose) {
        Text("Close ${state.fromDate.format(Short)}?", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text("This prints the Z report and locks the day's figures. It can't be undone.", color = InkMuted, fontSize = 15.sp)
        Spacer(Modifier.height(14.dp))
        val r = state.report
        Line("Net sales", formatPence(r.netPence), bold = true)
        Line("Cash", formatPence(r.cashPence))
        Line("Card", formatPence(r.cardPence))
        Line("VAT", formatPence(r.vatPence))
        Line("Orders", r.orderCount.toString())
        ModalButtons("Close the day", onCancel = actions::cancelClose, onConfirm = actions::confirmClose)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun RangePicker(state: ReportsState, zone: ZoneId, onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    fun utc(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val last = utc(state.today)
    val picker = androidx.compose.material3.rememberDateRangePickerState(
        initialSelectedStartDateMillis = utc(state.fromDate), initialSelectedEndDateMillis = utc(state.toDate),
        selectableDates = object : androidx.compose.material3.SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= last },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val a = picker.selectedStartDateMillis
                if (a != null) {
                    val day = { m: Long -> Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate() }
                    onPick(day(a), day(picker.selectedEndDateMillis ?: a))
                } else onDismiss()
            }) { Text("Show report", color = Accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink) } },
    ) { androidx.compose.material3.DateRangePicker(picker, modifier = Modifier.height(520.dp)) }
}
