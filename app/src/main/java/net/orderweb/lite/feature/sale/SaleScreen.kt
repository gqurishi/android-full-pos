package net.orderweb.lite.feature.sale

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BreakfastDining
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EmojiFoodBeverage
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LunchDining
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import net.orderweb.lite.data.printer.SalePrintMode
import androidx.compose.material.icons.outlined.Print
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.business.BusinessInfo
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.formatDelta
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.data.menu.parsePence
import net.orderweb.lite.data.order.OrderType
import net.orderweb.lite.data.order.PaymentMethod
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.ui.components.LogoImage
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Scrim
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.SuccessGreen
import net.orderweb.lite.ui.theme.Surface
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CashGreen = Color(0xFF16A34A)

/** The till: menu on the left, the order and payment on the right. */
@Composable
fun SaleScreen(
    state: SaleState,
    actions: SaleActions,
    business: BusinessInfo,
    staff: Staff,
    now: LocalDateTime,
    isOnline: Boolean?,
    onBack: () -> Unit,
    onLock: () -> Unit,
    /** Back to the dashboard once a sale is finished. */
    onHome: () -> Unit = onBack,
) {
    LaunchedEffect(state.finished) {
        if (state.finished) { actions.consumeFinished(); onHome() }
    }
    Box(Modifier.fillMaxSize().background(PageBackground)) {
        Column(Modifier.fillMaxSize()) {
            SaleTopBar(business, staff, now, isOnline, onBack, onLock)
            Row(Modifier.fillMaxSize()) {
                MenuSide(state, actions, Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, top = 16.dp, end = 14.dp))
                OrderSide(state, actions, Modifier.width(430.dp).fillMaxHeight().background(Surface).padding(16.dp))
            }
        }
        state.picker?.let { OptionPickerDialog(it, actions) }
        when (val d = state.dialog) {
            is SaleDialog.Discount -> DiscountDialog(d, state.cart, actions)
            is SaleDialog.Note -> NoteDialog(d, state.cart.type, actions)
            SaleDialog.Held -> HeldDialog(state, actions)
            SaleDialog.ClearConfirm -> ConfirmDialog("Clear this order?", "All ${state.cart.itemCount} items will be removed.", "Clear order", actions::clear, actions::closeDialog)
            is SaleDialog.Payment -> PaymentDialog(d, state.cart, actions)
            is SaleDialog.Done -> DoneDialog(d, actions)
            null -> Unit
        }
    }
}

@Composable
private fun SaleTopBar(business: BusinessInfo, staff: Staff, now: LocalDateTime, isOnline: Boolean?, onBack: () -> Unit, onLock: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(76.dp).background(Surface).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SquareButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(AccentSoft), contentAlignment = Alignment.Center) {
            LogoImage(business.logoPath, Modifier.size(44.dp).background(Surface), ContentScale.Crop) {
                Text(business.initials, color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(business.name, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("${staff.name} · ${business.tillName}", color = InkMuted, fontSize = 14.sp, maxLines = 1)
        }
        if (isOnline != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (isOnline) SuccessGreen else ErrorRed))
                Spacer(Modifier.width(8.dp))
                Text(if (isOnline) "Online" else "Offline", color = if (isOnline) SuccessGreen else ErrorRed, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
                Icon(if (isOnline) Icons.Outlined.Wifi else Icons.Outlined.WifiOff, null, tint = if (isOnline) SuccessGreen else ErrorRed)
            }
            Spacer(Modifier.width(18.dp))
            Box(Modifier.width(1.dp).height(36.dp).background(CardBorder))
            Spacer(Modifier.width(18.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.UK)), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(now.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)), color = InkMuted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(16.dp))
        SquareButton(Icons.Outlined.Lock, "Lock", onLock, tint = Accent)
    }
    HorizontalDivider(color = CardBorder)
}

@Composable
private fun SquareButton(icon: ImageVector, description: String, onClick: () -> Unit, tint: Color = Ink) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, CardBorder, RoundedCornerShape(12.dp)).background(Surface).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint) }
}

/** An icon for a menu section, guessed from its name. */
fun categoryIcon(name: String?): ImageVector {
    val n = name?.lowercase() ?: return Icons.Outlined.Widgets
    return when {
        "coffee" in n -> Icons.Outlined.Coffee
        "tea" in n -> Icons.Outlined.EmojiFoodBeverage
        "drink" in n || "juice" in n -> Icons.Outlined.LocalDrink
        "cake" in n || "bake" in n || "dessert" in n -> Icons.Outlined.Cake
        "sandwich" in n || "burger" in n || "lunch" in n -> Icons.Outlined.LunchDining
        "breakfast" in n -> Icons.Outlined.BreakfastDining
        "snack" in n -> Icons.Outlined.Fastfood
        else -> Icons.Outlined.Restaurant
    }
}

@Composable
private fun MenuSide(state: SaleState, actions: SaleActions, modifier: Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryTab("All", Icons.Outlined.Widgets, state.categoryId == null) { actions.selectCategory(null) }
            state.categories.forEach { c -> CategoryTab(c.name, categoryIcon(c.name), state.categoryId == c.id) { actions.selectCategory(c.id) } }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.query, onValueChange = actions::search, singleLine = true,
                placeholder = { Text("Search products…", color = InkMuted) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = InkMuted) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Surface, focusedContainerColor = Surface, unfocusedBorderColor = CardBorder),
                modifier = Modifier.weight(1f).height(56.dp),
            )
            Spacer(Modifier.width(10.dp))
            ViewToggle(Icons.Outlined.GridView, state.grid) { actions.setGrid(true) }
            Spacer(Modifier.width(8.dp))
            ViewToggle(Icons.AutoMirrored.Outlined.List, !state.grid) { actions.setGrid(false) }
        }
        Spacer(Modifier.height(14.dp))
        val items = state.visibleItems
        val categories = state.categories.associateBy { it.id }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (state.query.isBlank()) "No items here yet. Add them in Menu editor." else "Nothing matches \"${state.query}\"", color = InkMuted, fontSize = 16.sp)
            }
        } else if (state.grid) {
            LazyVerticalGrid(GridCells.Adaptive(150.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { ItemTile(it, categories[it.categoryId]) { actions.tapItem(it) } }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { ItemRow(it, categories[it.categoryId]) { actions.tapItem(it) } }
            }
        }
    }
}

@Composable
private fun CategoryTab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.widthIn(min = 104.dp).height(76.dp).clip(RoundedCornerShape(14.dp))
            .background(if (selected) Accent else Surface)
            .border(1.dp, if (selected) Accent else CardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (selected) Color.White else Accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = if (selected) Color.White else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ViewToggle(icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(if (selected) Accent else Surface)
            .border(1.dp, if (selected) Accent else CardBorder, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (selected) Color.White else Ink) }
}

@Composable
private fun ItemTile(item: MenuItem, category: Category?, onClick: () -> Unit) {
    val colour = Color(category?.colour?.argb ?: 0xFF7C3AED)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface).border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(10.dp)).background(colour.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
            Icon(categoryIcon(category?.name), null, tint = colour, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(item.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(formatPence(item.pricePence), color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ItemRow(item: MenuItem, category: Category?, onClick: () -> Unit) {
    val colour = Color(category?.colour?.argb ?: 0xFF7C3AED)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Surface).border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(colour.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
            Icon(categoryIcon(category?.name), null, tint = colour, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (item.optionGroups.isNotEmpty()) Text(item.optionGroups.joinToString(" · ") { it.name }, color = InkMuted, fontSize = 13.sp)
        }
        Text(formatPence(item.pricePence), color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OrderSide(state: SaleState, actions: SaleActions, modifier: Modifier) {
    val cart = state.cart
    Column(modifier) {
        Column(Modifier.weight(1f).fillMaxWidth().border(1.dp, CardBorder, RoundedCornerShape(16.dp))) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(AccentSoft), contentAlignment = Alignment.Center) {
                    Icon(if (cart.type == OrderType.EatIn) Icons.Outlined.TableRestaurant else Icons.Outlined.ShoppingBag, null, tint = Accent, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Order #${state.orderNumber ?: "…"}", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val ref = cart.reference.takeIf { it.isNotBlank() }?.let { if (cart.type == OrderType.EatIn) " · Table $it" else " · $it" } ?: ""
                    Text(cart.type.label + ref, color = InkMuted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (state.held.isNotEmpty()) {
                    TextButton(onClick = actions::showHeld) { Text("Held (${state.held.size})", color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
                }
            }
            HorizontalDivider(color = CardBorder)
            if (cart.isEmpty) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Tap an item to add it", color = InkMuted, fontSize = 16.sp)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(cart.lines, key = { it.id }) { line ->
                        LineRow(line, actions)
                        HorizontalDivider(color = CardBorder.copy(alpha = 0.6f))
                    }
                    if (cart.note.isNotBlank()) item {
                        Text("Note: ${cart.note}", color = Accent, fontSize = 14.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrderAction(Icons.Outlined.DeleteOutline, "Clear Order", ErrorRed, Modifier.weight(1f), !cart.isEmpty, actions::askClear)
            OrderAction(Icons.Outlined.BookmarkBorder, "Hold Order", Accent, Modifier.weight(1f), !cart.isEmpty, actions::hold)
            OrderAction(Icons.Outlined.Sell, "Discount", Accent, Modifier.weight(1f), !cart.isEmpty, actions::openDiscount)
            OrderAction(Icons.Outlined.EditNote, "Note", Accent, Modifier.weight(1f), true, actions::openNote)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, CardBorder, RoundedCornerShape(16.dp))) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                TotalRow("Subtotal", formatPence(cart.subtotalPence))
                TotalRow("Discount" + (cart.discount?.let { " (${it.label})" } ?: ""), "-" + formatPence(cart.discountPence), SuccessGreen)
                cart.vatByRate.forEach { (rate, vat) -> TotalRow("VAT ($rate%)", formatPence(vat)) }
                if (cart.vatByRate.isEmpty()) TotalRow("VAT", formatPence(0))
            }
            Row(Modifier.fillMaxWidth().background(AccentSoft).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Total", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(" (Inc. VAT)", color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(formatPence(cart.totalPence), color = Accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PayButton("Cash", Icons.Outlined.Payments, CashGreen, Modifier.weight(1f), !cart.isEmpty) { actions.pay(PaymentMethod.Cash) }
            PayButton("Card", Icons.Outlined.CreditCard, OrderWebBlue, Modifier.weight(1f), !cart.isEmpty) { actions.pay(PaymentMethod.Card) }
        }
    }
}

@Composable
private fun LineRow(line: CartLine, actions: SaleActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(enabled = line.item.optionGroups.isNotEmpty()) { actions.editLine(line.id) }) {
            Text(line.item.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.options.isNotEmpty()) Text(line.optionsText, color = InkMuted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.border(1.dp, CardBorder, RoundedCornerShape(20.dp)).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton("−") { actions.changeQuantity(line.id, -1) }
            Text(line.quantity.toString(), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
            StepButton("+") { actions.changeQuantity(line.id, 1) }
        }
        Text(formatPence(line.totalPence), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(76.dp), textAlign = TextAlign.End)
        Box(Modifier.size(40.dp).clickable { actions.removeLine(line.id) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.DeleteOutline, "Remove", tint = ErrorRed, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OrderAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Column(
        modifier.height(72.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else InkMuted.copy(alpha = 0.5f), modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = if (enabled) Ink else InkMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun TotalRow(label: String, value: String, valueColour: Color = Ink) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = InkMuted, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColour, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PayButton(label: String, icon: ImageVector, colour: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp), modifier = modifier.height(76.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colour, disabledContainerColor = colour.copy(alpha = 0.35f), disabledContentColor = Color.White),
    ) {
        Icon(icon, null, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

// ---- Dialogs ----

@Composable
private fun DialogCard(width: Int = 520, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Scrim(onDismiss = onDismiss, alignment = Alignment.Center) {
        Panel(Modifier.widthIn(max = width.dp).fillMaxWidth()) { Column(Modifier.padding(24.dp)) { content() } }
    }
}

@Composable
private fun DialogTitle(title: String, subtitle: String? = null) {
    Text(title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    subtitle?.let { Text(it, color = InkMuted, fontSize = 15.sp) }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun DialogFooter(cancel: String = "Cancel", confirm: String, enabled: Boolean = true, colour: Color = OrderWebBlue, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(56.dp)) { Text(cancel, color = Ink, fontSize = 17.sp) }
        Button(
            onClick = onConfirm, enabled = enabled, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colour),
        ) { Text(confirm, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun OptionPickerDialog(picker: OptionPicker, actions: SaleActions) {
    DialogCard(600, actions::closePicker) {
        DialogTitle(picker.item.name, formatPence(picker.item.pricePence))
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            picker.item.optionGroups.filter { it.options.isNotEmpty() }.forEach { g ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when { g.required && g.multiSelect -> "Required, choose any"; g.required -> "Required, choose one"; g.multiSelect -> "Optional, choose any"; else -> "Optional" },
                        color = if (g.required && picker.chosen[g.id].isNullOrEmpty()) ErrorRed else InkMuted, fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    g.options.forEach { o ->
                        val on = o.id in (picker.chosen[g.id] ?: emptySet())
                        Column(
                            Modifier.widthIn(min = 120.dp).clip(RoundedCornerShape(12.dp)).background(if (on) AccentSoft else Surface)
                                .border(if (on) 2.dp else 1.dp, if (on) Accent else CardBorder, RoundedCornerShape(12.dp))
                                .clickable { actions.toggleOption(g, o) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(o.name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            formatDelta(o.priceDeltaPence).takeIf { it.isNotEmpty() }?.let { Text(it, color = Accent, fontSize = 14.sp) }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        DialogFooter(
            confirm = (if (picker.lineId != null) "Update · " else "Add · ") + formatPence(picker.unitPence),
            enabled = picker.missing().isEmpty(), onCancel = actions::closePicker, onConfirm = actions::confirmPicker,
        )
    }
}

@Composable
private fun DiscountDialog(d: SaleDialog.Discount, cart: Cart, actions: SaleActions) {
    DialogCard(onDismiss = actions::closeDialog) {
        DialogTitle("Discount", "Subtotal ${formatPence(cart.subtotalPence)}")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(true to "Percent %", false to "Amount £").forEach { (pct, label) ->
                Box(
                    Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(12.dp)).background(if (d.percentMode == pct) Accent else Surface)
                        .border(1.dp, if (d.percentMode == pct) Accent else CardBorder, RoundedCornerShape(12.dp))
                        .clickable { actions.editDiscount(d.copy(percentMode = pct, input = "")) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (d.percentMode == pct) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (d.percentMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(5, 10, 15, 20, 50).forEach { p -> QuickChip("$p%", d.input == p.toString(), Modifier.weight(1f)) { actions.editDiscount(d.copy(input = p.toString())) } }
            }
            Spacer(Modifier.height(12.dp))
        }
        OutlinedTextField(
            value = d.input, onValueChange = { actions.editDiscount(d.copy(input = it)) }, singleLine = true,
            label = { Text(if (d.percentMode) "Percent off" else "Amount off (£)") },
            keyboardOptions = KeyboardOptions(keyboardType = if (d.percentMode) KeyboardType.Number else KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        val preview = if (d.percentMode) d.input.toIntOrNull()?.takeIf { it in 1..100 }?.let { Discount.Percent(it) } else parsePence(d.input)?.takeIf { it > 0 }?.let { Discount.Amount(it) }
        preview?.let { Text("Takes off ${formatPence(it.pence(cart.subtotalPence))}. New total ${formatPence(cart.subtotalPence - it.pence(cart.subtotalPence))}", color = SuccessGreen, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp)) }
        if (cart.discount != null) TextButton(onClick = actions::removeDiscount) { Text("Remove discount", color = ErrorRed) }
        DialogFooter(confirm = "Apply", enabled = preview != null, onCancel = actions::closeDialog, onConfirm = actions::applyDiscount)
    }
}

@Composable
private fun QuickChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(12.dp)).background(if (selected) AccentSoft else Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) Accent else CardBorder, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun NoteDialog(d: SaleDialog.Note, type: OrderType, actions: SaleActions) {
    DialogCard(onDismiss = actions::closeDialog) {
        DialogTitle("Order details")
        OutlinedTextField(
            value = d.reference, onValueChange = { actions.editNote(d.copy(reference = it)) }, singleLine = true,
            label = { Text(if (type == OrderType.EatIn) "Table number" else "Customer name") }, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = d.text, onValueChange = { actions.editNote(d.copy(text = it)) }, minLines = 3,
            label = { Text("Note (printed on the receipt)") }, placeholder = { Text("e.g. Nut allergy, extra hot") }, modifier = Modifier.fillMaxWidth(),
        )
        DialogFooter(confirm = "Save", onCancel = actions::closeDialog, onConfirm = actions::saveNote)
    }
}

@Composable
private fun HeldDialog(state: SaleState, actions: SaleActions) {
    DialogCard(onDismiss = actions::closeDialog) {
        DialogTitle("Held orders", if (state.cart.isEmpty) null else "The current order will be held in its place.")
        if (state.held.isEmpty()) Text("No held orders", color = InkMuted)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.held.forEach { h ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                        .clickable { actions.resume(h.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            h.cart.type.label + (h.cart.reference.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                            color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text("${h.cart.itemCount} items · ${h.staffName}", color = InkMuted, fontSize = 14.sp)
                    }
                    Text(formatPence(h.cart.totalPence), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(12.dp))
                    Text("Resume", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = actions::closeDialog, modifier = Modifier.align(Alignment.End)) { Text("Close", color = Ink, fontSize = 16.sp) }
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    DialogCard(460, onCancel) {
        DialogTitle(title, text)
        DialogFooter(confirm = confirm, colour = ErrorRed, onCancel = onCancel, onConfirm = onConfirm)
    }
}

/** Notes a customer might hand over for [total]: exact, then the next round amounts. */
fun quickCash(total: Long): List<Long> {
    val notes = listOf(500L, 1000L, 2000L, 5000L)
    val rounded = notes.map { n -> ((total + n - 1) / n) * n }
    return (listOf(total) + rounded).filter { it >= total }.distinct().sorted().take(5)
}

@Composable
private fun PaymentDialog(d: SaleDialog.Payment, cart: Cart, actions: SaleActions) {
    val total = cart.totalPence
    DialogCard(if (d.method == PaymentMethod.Cash) 640 else 520, actions::closeDialog) {
        if (d.method == PaymentMethod.Card) {
            DialogTitle("Card payment", "${cart.itemCount} items")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AccentSoft).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Take this amount on the card terminal", color = InkMuted, fontSize = 15.sp)
                Text(formatPence(total), color = Ink, fontSize = 44.sp, fontWeight = FontWeight.Bold)
            }
            Text("When the terminal says approved, tap Approved to finish the sale.", color = InkMuted, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
            TicketLine(d, actions)
            DialogFooter(confirm = if (d.busy) "Saving…" else "Approved", enabled = !d.busy, colour = OrderWebBlue, onCancel = actions::closeDialog, onConfirm = actions::confirmPayment)
        } else {
            val tendered = if (d.tendered.isBlank()) null else parsePence(d.tendered)
            DialogTitle("Cash payment", "Total ${formatPence(total)}")
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Cash given", color = InkMuted, fontSize = 15.sp)
                    Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).border(2.dp, Accent, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        Text(if (d.tendered.isBlank()) formatPence(total) else "£" + d.tendered, color = if (d.tendered.isBlank()) InkMuted else Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        quickCash(total).forEach { amount ->
                            QuickChip(if (amount == total) "Exact" else formatPence(amount), tendered == amount, Modifier.width(120.dp)) {
                                actions.setTendered(net.orderweb.lite.data.menu.penceToInput(amount))
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    val change = (tendered ?: total) - total
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (change >= 0) SuccessGreen.copy(alpha = 0.1f) else ErrorRed.copy(alpha = 0.1f)).padding(16.dp)) {
                        Text("Change", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(if (change >= 0) formatPence(change) else "Short ${formatPence(-change)}", color = if (change >= 0) SuccessGreen else ErrorRed, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                    d.error?.let { Text(it, color = ErrorRed, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                }
                CashKeypad(d.tendered) { actions.setTendered(it) }
            }
            TicketLine(d, actions)
            DialogFooter(confirm = if (d.busy) "Saving…" else "Take cash", enabled = !d.busy, colour = CashGreen, onCancel = actions::closeDialog, onConfirm = actions::confirmPayment)
        }
    }
}

/** Print-before-payment: shows whether the order ticket printed, with a retry if it didn't. */
@Composable
private fun TicketLine(d: SaleDialog.Payment, actions: SaleActions) {
    val (text, colour) = when (d.ticket) {
        TicketStatus.None -> return
        TicketStatus.Printing -> "Printing the order…" to InkMuted
        TicketStatus.Printed -> "Order printed" to SuccessGreen
        TicketStatus.Failed -> "Order didn't print: ${d.ticketError ?: "printer error"}" to ErrorRed
    }
    Row(
        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colour.copy(alpha = 0.08f)).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Print, null, tint = colour, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Text(text, color = if (d.ticket == TicketStatus.Failed) ErrorRed else Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (d.ticket == TicketStatus.Failed || d.ticket == TicketStatus.Printed) {
            TextButton(onClick = actions::reprintTicket) { Text(if (d.ticket == TicketStatus.Failed) "Try again" else "Print again", color = Accent, fontWeight = FontWeight.SemiBold) }
        } else Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun CashKeypad(value: String, onChange: (String) -> Unit) {
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", "⌫")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.size(width = 72.dp, height = 56.dp).clip(RoundedCornerShape(12.dp)).background(PageBackground).clickable {
                            val next = when (k) {
                                "⌫" -> value.dropLast(1)
                                "." -> if ('.' in value) value else (value.ifEmpty { "0" } + ".")
                                else -> if (value.substringAfter('.', "").length >= 2 && '.' in value) value else value + k
                            }
                            if (next.isEmpty() || parsePence(next) != null || next.endsWith(".")) onChange(next)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (k == "⌫") Icon(Icons.Outlined.Backspace, "Delete", tint = Ink) else Text(k, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneDialog(d: SaleDialog.Done, actions: SaleActions) {
    val o = d.order
    val ask = d.mode == SalePrintMode.AskAfterPayment
    DialogCard(520, {}) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.CheckCircle, null, tint = SuccessGreen, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(8.dp))
            Text("Paid · Order #${o.number}", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("${formatPence(o.totalPence)} by ${o.payment.label.lowercase()}", color = InkMuted, fontSize = 16.sp)
            o.changePence?.let { change ->
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SuccessGreen.copy(alpha = 0.1f)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Change due", color = Ink, fontSize = 16.sp)
                    Text(formatPence(change), color = SuccessGreen, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    Text("from ${formatPence(o.tenderedPence ?: 0)}", color = InkMuted, fontSize = 14.sp)
                }
            }
            d.message?.let { Text(it, color = ErrorRed, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)) }
            if (ask) {
                Spacer(Modifier.height(18.dp))
                Text("Print receipt?", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (ask) {
            DialogFooter(
                cancel = "No", confirm = if (d.printing) "Printing…" else if (d.message != null) "Try again" else "Yes, print",
                enabled = !d.printing, onCancel = { actions.finish(false) }, onConfirm = { actions.finish(true) },
            )
        } else {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { actions.finish(false) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
            ) { Text("Done", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}
