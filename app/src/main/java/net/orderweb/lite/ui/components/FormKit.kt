package net.orderweb.lite.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.menu.Allergen
import net.orderweb.lite.data.menu.Category
import net.orderweb.lite.data.menu.CategoryColour
import net.orderweb.lite.data.menu.MenuItem
import net.orderweb.lite.data.menu.VatRate
import net.orderweb.lite.data.menu.formatPence
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.Surface

// Shared building blocks for admin forms and lists.

@Composable
fun Panel(modifier: Modifier, content: @Composable () -> Unit) {
    Card(
        modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        border = BorderStroke(1.dp, CardBorder),
    ) { content() }
}

@Composable
fun Scrim(onDismiss: () -> Unit, alignment: Alignment, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x66111827))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = alignment,
    ) {
        // Swallow taps on the panel itself so they do not close it.
        Box(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) { content() }
    }
}

@Composable
fun Section(title: String, hint: String? = null) {
    Spacer(Modifier.height(18.dp))
    Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    hint?.let { Text(it, color = InkMuted, fontSize = 14.sp) }
    Spacer(Modifier.height(8.dp))
}

@Composable
fun FieldLabel(text: String) {
    Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: (Boolean) -> Unit) {
    FilterChip(
        selected = selected,
        onClick = { onClick(!selected) },
        label = { Text(label, fontSize = 15.sp) },
        leadingIcon = if (selected) { { Icon(Icons.Outlined.Check, null, modifier = Modifier.size(18.dp)) } } else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AccentSoft, selectedLabelColor = Accent, selectedLeadingIconColor = Accent,
        ),
    )
}

@Composable
fun Tag(text: String, background: Color, colour: Color) {
    Text(
        text, color = colour, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(CircleShape).background(background).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = InkMuted, fontSize = 14.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Accent))
    }
}

@Composable
fun DialogButtons(onCancel: () -> Unit, onSave: () -> Unit) {
    OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp)) {
        Text("Cancel", color = Ink, fontSize = 16.sp)
    }
    Spacer(Modifier.width(12.dp))
    Button(
        onClick = onSave, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
    ) { Text("Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}


/** A centred card over a dimmed screen, for confirmations. */
@Composable
fun ModalCard(width: Int = 520, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Scrim(onDismiss = onDismiss, alignment = Alignment.Center) {
        Panel(Modifier.widthIn(max = width.dp).fillMaxWidth()) { androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) { content() } }
    }
}

/** Cancel and confirm buttons for a [ModalCard]. */
@Composable
fun ModalButtons(confirm: String, enabled: Boolean = true, colour: Color = OrderWebBlue, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(56.dp)) { Text("Cancel", color = Ink, fontSize = 17.sp) }
        Button(
            onClick = onConfirm, enabled = enabled, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colour),
        ) { Text(confirm, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
    }
}
