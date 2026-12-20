package net.orderweb.lite.feature.cloud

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.cloud.Connection
import net.orderweb.lite.print.OnlineTicketFormatter
import net.orderweb.lite.ui.components.FieldLabel
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Section
import net.orderweb.lite.ui.components.SwitchRow
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.SuccessGreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Amber = Color(0xFFD97706)

fun Connection.colour(): Color = when (this) {
    Connection.Online -> SuccessGreen
    Connection.Connecting -> Amber
    Connection.Offline, Connection.KeyInvalid -> ErrorRed
    Connection.Off, Connection.NotSetUp -> InkMuted
}

/** Admin page: connect this till to the restaurant's OrderWeb account. */
@Composable
fun CloudSyncContent(state: CloudSyncState, actions: CloudSyncActions, zone: ZoneId = OnlineTicketFormatter.London, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Panel(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text("OrderWeb connection", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Online orders from your website arrive here, print on the receipt printer and are confirmed back to OrderWeb.", color = InkMuted, fontSize = 15.sp)
                val f = state.form
                Spacer(Modifier.height(18.dp))
                Field("Website address", f.baseUrl, state.errors["baseUrl"], KeyboardType.Uri) { v -> actions.edit { it.copy(baseUrl = v) } }
                Field("Restaurant code", f.slug, state.errors["slug"] ?: "The tenant slug OrderWeb gave you, such as urban-bistro", KeyboardType.Ascii, isError = "slug" in state.errors) { v ->
                    actions.edit { it.copy(slug = v.lowercase()) }
                }
                FieldLabel("POS key")
                if (state.saved.hasApiKey && f.newKey.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().background(AccentSoft, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Key, null, tint = Accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                        Text("Key saved and encrypted on this tablet", color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = actions::removeKey) { Text("Remove", color = ErrorRed, fontWeight = FontWeight.SemiBold) }
                    }
                    Text("To replace it, type the new key below.", color = InkMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = f.newKey, onValueChange = { v -> actions.edit { it.copy(newKey = v.trim()) } },
                    placeholder = { Text("pos_…") }, singleLine = true, isError = "newKey" in state.errors,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                state.errors["newKey"]?.let { Text(it, color = ErrorRed, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
                Spacer(Modifier.height(14.dp))
                Field("Device ID", f.deviceId, state.errors["deviceId"] ?: "With a device key, this must match the ID registered with the key.", KeyboardType.Ascii, isError = "deviceId" in state.errors) { v ->
                    actions.edit { it.copy(deviceId = v) }
                }
                Section("On this till")
                Spacer(Modifier.height(8.dp))
                SwitchRow("Receive online orders", "Keep a live connection to OrderWeb, even with the screen off.", f.enabled) { v -> actions.edit { it.copy(enabled = v) } }
                Spacer(Modifier.height(12.dp))
                SwitchRow("Printing till", "Print online orders here and confirm them to OrderWeb. Choose one till per restaurant.", f.printingTill) { v ->
                    actions.edit { it.copy(printingTill = v) }
                }
                Spacer(Modifier.height(12.dp))
                SwitchRow("Send end-of-day reports", "Send each Z report to OrderWeb when the day is closed. Needs the restaurant key, not a device key.", f.sendReports) { v ->
                    actions.edit { it.copy(sendReports = v) }
                }
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = actions::testConnection, enabled = !state.testing, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp)) {
                        if (state.testing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Test connection", color = Ink, fontSize = 16.sp)
                    }
                    Button(
                        onClick = actions::save, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
                    ) { Text("Save", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                }
                state.test?.let { Notice(it.ok, it.text, Modifier.padding(top = 14.dp)) }
                state.message?.let { Text(it, color = InkMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp)) }
            }
        }
        StatusPanel(state, actions, zone, Modifier.width(400.dp).fillMaxHeight())
    }
}

@Composable
private fun Field(label: String, value: String, hint: String?, type: KeyboardType, isError: Boolean = false, onChange: (String) -> Unit) {
    FieldLabel(label)
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    hint?.let { Text(it, color = if (isError) ErrorRed else InkMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun Notice(ok: Boolean, text: String, modifier: Modifier = Modifier) {
    val colour = if (ok) SuccessGreen else ErrorRed
    Row(modifier.fillMaxWidth().background(colour.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(12.dp)) {
        Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = colour, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = 14.sp)
    }
}

@Composable
private fun StatusPanel(state: CloudSyncState, actions: CloudSyncActions, zone: ZoneId, modifier: Modifier) {
    val c = state.status.connection
    val time = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss", Locale.UK)
    Panel(modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(c.colour().copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(if (c == Connection.Online || c == Connection.Connecting) Icons.Outlined.Cloud else Icons.Outlined.CloudOff, null, tint = c.colour(), modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(c.label, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(state.status.tenantName ?: state.saved.slug.ifBlank { "No restaurant yet" }, color = InkMuted, fontSize = 15.sp)
                }
            }
            state.status.lastError?.takeIf { c != Connection.Online }?.let { Notice(false, it, Modifier.padding(top = 14.dp)) }
            Spacer(Modifier.height(16.dp)); HorizontalDivider(); Spacer(Modifier.height(10.dp))
            InfoRow("Last sync", state.saved.lastSync?.let { runCatching { Instant.parse(it).atZone(zone).format(time) }.getOrNull() } ?: "Never")
            InfoRow("Last message", state.status.lastContactAt?.let { Instant.ofEpochMilli(it).atZone(zone).format(time) } ?: "None yet")
            InfoRow("Confirmations waiting to send", state.pendingAcks.toString())
            InfoRow("Printing till", if (state.saved.printingTill) "Yes" else "No, shows orders only")
            InfoRow("Device ID", state.saved.deviceId)
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = actions::syncNow, enabled = c == Connection.Online || c == Connection.Offline,
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.Outlined.Sync, null, tint = Ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                Text("Sync now", color = Ink, fontSize = 16.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text("Good to know", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            listOf(
                "Your website stops taking orders if no till is connected for 20 minutes, so keep this tablet on and connected.",
                "In Android settings, set this app's battery use to Unrestricted so it stays connected with the screen off.",
                "Missed orders found after time offline go to Online orders > Needs review, so staff can check before printing.",
                "Use a test restaurant while trying things out: confirmations change real orders.",
            ).forEach { Text("• $it", color = InkMuted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp)) }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = InkMuted, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
