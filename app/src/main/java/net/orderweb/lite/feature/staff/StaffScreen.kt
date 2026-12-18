package net.orderweb.lite.feature.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.staff.PIN_DIGITS
import net.orderweb.lite.data.staff.StaffMember
import net.orderweb.lite.data.staff.StaffRole
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.DialogButtons
import net.orderweb.lite.ui.components.FieldLabel
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Scrim
import net.orderweb.lite.ui.components.SwitchRow
import net.orderweb.lite.ui.components.Tag
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.SuccessGreen
import net.orderweb.lite.ui.theme.Surface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Admin list of staff: add people, set their role and PIN, see who is clocked in. */
@Composable
fun StaffContent(state: StaffUiState, actions: StaffActions, modifier: Modifier = Modifier, zone: ZoneId = ZoneId.systemDefault()) {
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val inNow = state.members.count { it.clockedIn }
                    Text("${state.members.size} staff", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("$inNow clocked in now · staff use their PIN to log in and to clock in or out", color = InkMuted, fontSize = 14.sp)
                }
                Button(
                    onClick = actions::add, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
                ) {
                    Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp))
                    Text("Add staff", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Panel(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Header("Name", Modifier.weight(1f)); Header("Role", Modifier.width(160.dp))
                    Header("Clock", Modifier.width(260.dp)); Spacer(Modifier.width(24.dp))
                }
                HorizontalDivider(color = CardBorder)
                LazyColumn {
                    items(state.members, key = { it.staff.id }) { m ->
                        StaffRow(m, zone) { actions.edit(m) }
                        HorizontalDivider(color = CardBorder, modifier = Modifier.padding(horizontal = 24.dp))
                    }
                }
            }
        }
        state.editor?.let { StaffEditor(it, actions) }
    }
}

@Composable
private fun Header(text: String, modifier: Modifier) =
    Text(text.uppercase(), color = InkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, modifier = modifier)

@Composable
private fun StaffRow(m: StaffMember, zone: ZoneId, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                Text(initials(m.staff.name), color = Accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(m.staff.name, color = if (m.active) Ink else InkMuted, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (!m.active) Text("Cannot log in", color = ErrorRed, fontSize = 13.sp)
            }
        }
        Box(Modifier.width(160.dp)) {
            if (m.staff.role == StaffRole.Admin) Tag("Admin", AccentSoft, Accent) else Tag("Basic", CardBorder, Ink)
        }
        Row(Modifier.width(260.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (m.clockedIn) SuccessGreen else CardBorder))
            Spacer(Modifier.width(8.dp))
            Text(clockText(m, zone), color = if (m.clockedIn) Ink else InkMuted, fontSize = 15.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted)
    }
}

private val Time = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private val DayTime = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.UK)

private fun clockText(m: StaffMember, zone: ZoneId): String {
    val at = m.lastClockAtMillis?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: return "Not clocked in yet"
    val time = if (at.toLocalDate() == LocalDate.now(zone)) at.format(Time) else at.format(DayTime)
    return if (m.clockedIn) "Clocked in at $time" else "Clocked out at $time"
}

private fun initials(name: String) = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

@Composable
private fun StaffEditor(draft: StaffDraft, actions: StaffActions) {
    Scrim(onDismiss = actions::close, alignment = Alignment.Center) {
        Card(
            Modifier.widthIn(max = 580.dp).fillMaxWidth().padding(24.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Surface),
        ) {
            Column(Modifier.padding(28.dp)) {
                Text(if (draft.isNew) "Add staff" else "Edit ${draft.name.ifBlank { "staff" }}", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { actions.update(draft.copy(name = it, nameError = null)) },
                    label = { Text("Full name") },
                    isError = draft.nameError != null,
                    supportingText = draft.nameError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                FieldLabel("Role")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StaffRole.entries.forEach { r -> Chip(r.label, draft.role == r) { actions.update(draft.copy(role = r, error = null)) } }
                }
                Text(draft.role.description, color = InkMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = draft.pin,
                    onValueChange = { v -> if (v.length <= PIN_DIGITS && v.all { it.isDigit() }) actions.update(draft.copy(pin = v, pinError = null)) },
                    label = { Text(if (draft.isNew) "$PIN_DIGITS-digit PIN" else "New PIN (leave blank to keep current)") },
                    isError = draft.pinError != null,
                    supportingText = { Text(draft.pinError ?: "Each person needs their own PIN.") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.width(320.dp),
                )
                Spacer(Modifier.height(8.dp))
                SwitchRow("Can log in", "Turn off for someone who has left, to keep their history.", draft.active) {
                    actions.update(draft.copy(active = it, error = null))
                }
                draft.error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = ErrorRed, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!draft.isNew) {
                        TextButton(onClick = actions::delete) {
                            Text(if (draft.confirmDelete) "Tap again to delete" else "Delete", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    DialogButtons(onCancel = actions::close, onSave = actions::save)
                }
            }
        }
    }
}
