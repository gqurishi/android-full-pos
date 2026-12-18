package net.orderweb.lite.feature.printers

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.printer.PaperWidth
import net.orderweb.lite.data.printer.PrinterConfig
import net.orderweb.lite.data.printer.PrinterConnection
import net.orderweb.lite.data.printer.summary
import net.orderweb.lite.ui.components.Chip
import net.orderweb.lite.ui.components.DialogButtons
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Scrim
import net.orderweb.lite.ui.components.Section
import net.orderweb.lite.ui.components.SwitchRow
import net.orderweb.lite.ui.components.Tag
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

/** Admin printers page: set up Xprinter (or other ESC/POS) thermal printers over Ethernet or USB. */
@Composable
fun PrintersContent(state: PrintersState, actions: PrintersActions, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${state.printers.size} printer${if (state.printers.size == 1) "" else "s"}", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text("Receipts and reprints go to the default printer.", color = InkMuted, fontSize = 14.sp)
                    }
                    Button(
                        onClick = actions::add, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
                    ) {
                        Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp))
                        Text("Add printer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                PrintModeCard(state.printMode, actions)
                Spacer(Modifier.height(14.dp))
                if (state.printers.isEmpty()) {
                    Panel(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().padding(40.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(84.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Print, null, tint = Accent, modifier = Modifier.size(40.dp))
                            }
                            Spacer(Modifier.height(16.dp))
                            Text("No printer set up yet", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            Text("Until you add one, reprints use Android's print screen.", color = InkMuted, fontSize = 15.sp)
                        }
                    }
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        state.printers.forEach { PrinterCard(it, state.status[it.id], state.busy, actions) }
                    }
                }
            }
            HelpPanel(Modifier.width(380.dp).fillMaxHeight())
        }
        state.editor?.let { PrinterEditor(it, state, actions) }
    }
}

@Composable
private fun PrinterCard(printer: PrinterConfig, status: PrinterStatus?, busy: Boolean, actions: PrintersActions) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                    Icon(if (printer.connection is PrinterConnection.Usb) Icons.Outlined.Usb else Icons.Outlined.Lan, null, tint = Accent, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(printer.name, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        if (printer.isDefault) { Spacer(Modifier.width(10.dp)); Tag("Default", AccentSoft, Accent) }
                    }
                    Text("${printer.connection.summary} · ${printer.paper.label} paper", color = InkMuted, fontSize = 15.sp)
                }
                TextButton(onClick = { actions.edit(printer) }) { Text("Edit", color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
            }
            status?.let { StatusLine(it, Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { actions.testPrint(printer) }, enabled = !busy, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Outlined.Print, null, tint = Ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                    Text("Test print", color = Ink, fontSize = 15.sp)
                }
                OutlinedButton(onClick = { actions.openDrawer(printer) }, enabled = !busy, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) {
                    Text("Open cash drawer", color = Ink, fontSize = 15.sp)
                }
                if (!printer.isDefault) {
                    OutlinedButton(onClick = { actions.setDefault(printer) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(48.dp)) {
                        Text("Make default", color = Ink, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

/** Admin choice of when sales print: before payment, or ask after payment. */
@Composable
private fun PrintModeCard(mode: net.orderweb.lite.data.printer.SalePrintMode, actions: PrintersActions) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text("When to print a sale", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                net.orderweb.lite.data.printer.SalePrintMode.entries.forEach { m ->
                    val on = m == mode
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) AccentSoft else Surface)
                            .border(if (on) 2.dp else 1.dp, if (on) Accent else CardBorder, RoundedCornerShape(12.dp))
                            .clickable { actions.setPrintMode(m) }.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        RadioButton(selected = on, onClick = { actions.setPrintMode(m) }, colors = RadioButtonDefaults.colors(selectedColor = Accent))
                        Column(Modifier.padding(top = 10.dp)) {
                            Text(m.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(m.summary, color = InkMuted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(status: PrinterStatus, modifier: Modifier = Modifier) {
    val colour = if (status.ok) SuccessGreen else ErrorRed
    Row(
        modifier.fillMaxWidth().background(colour.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(if (status.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = colour, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(status.text, color = if (status.ok) colour else Ink, fontSize = 14.sp)
    }
}

@Composable
private fun HelpPanel(modifier: Modifier) {
    Panel(modifier) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp)) {
            Text("Connecting an Xprinter", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            HelpStep(Icons.Outlined.Lan, "Ethernet", listOf(
                "Plug the printer into the same router as this tablet.",
                "Find its IP address: switch the printer off, hold FEED, switch on, then let go. It prints a self-test page showing the IP.",
                "Tap Add printer, choose Network, and enter that IP, or tap Search network.",
                "Port is 9100 unless you changed it.",
            ))
            Spacer(Modifier.height(18.dp))
            HelpStep(Icons.Outlined.Usb, "USB", listOf(
                "Connect the printer to the tablet's USB port (use a USB-C OTG adapter if needed).",
                "Tap Add printer, choose USB and pick the printer.",
                "When Android asks, tap Allow, and tick \"always\" so it doesn't ask again.",
            ))
            Spacer(Modifier.height(18.dp))
            Text("Cash drawer", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("Plug the drawer's cable into the printer's DK (RJ11) port. The till opens it through the printer.", color = InkMuted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun HelpStep(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, steps: List<String>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp))
        Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
    steps.forEachIndexed { i, s ->
        Row(Modifier.padding(top = 6.dp)) {
            Text("${i + 1}.", color = InkMuted, fontSize = 14.sp, modifier = Modifier.width(22.dp))
            Text(s, color = InkMuted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun PrinterEditor(draft: PrinterDraft, state: PrintersState, actions: PrintersActions) {
    val update = actions::update
    Scrim(onDismiss = actions::close, alignment = Alignment.CenterEnd) {
        Column(
            Modifier.fillMaxHeight().widthIn(max = 620.dp).fillMaxWidth()
                .background(Surface, RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (draft.isNew) "Add printer" else "Edit printer", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = actions::close) { Icon(Icons.Outlined.Close, "Close") }
            }
            HorizontalDivider(color = CardBorder)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 20.dp)) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { update(draft.copy(name = it, nameError = null)) },
                    label = { Text("Name, e.g. Front counter") },
                    isError = draft.nameError != null,
                    supportingText = draft.nameError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Section("Connection")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConnectionKind.entries.forEach { k -> Chip(k.label, draft.kind == k) { update(draft.copy(kind = k, hostError = null, usbError = null)) } }
                }
                Spacer(Modifier.height(12.dp))
                when (draft.kind) {
                    ConnectionKind.Network -> NetworkFields(draft, state, actions)
                    ConnectionKind.Usb -> UsbFields(draft, state, actions)
                }
                Section("Paper width")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperWidth.entries.forEach { p -> Chip(p.label, draft.paper == p) { update(draft.copy(paper = p)) } }
                }
                Spacer(Modifier.height(16.dp))
                SwitchRow("Default printer", "Receipts and reprints print here.", draft.isDefault) { update(draft.copy(isDefault = it)) }
                Spacer(Modifier.height(10.dp))
                SwitchRow("Open cash drawer on cash sales", "For a drawer plugged into this printer.", draft.openDrawerOnCash) { update(draft.copy(openDrawerOnCash = it)) }
                state.editorStatus?.let { StatusLine(it, Modifier.padding(top = 16.dp)) }
            }
            HorizontalDivider(color = CardBorder)
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!draft.isNew) {
                    TextButton(onClick = actions::delete) {
                        Text(if (draft.confirmDelete) "Tap again to delete" else "Delete", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = actions::testDraft, enabled = !state.busy, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp)) {
                    Icon(Icons.Outlined.Print, null, tint = Ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (state.busy) "Printing…" else "Test print", color = Ink, fontSize = 16.sp)
                }
                Spacer(Modifier.width(12.dp))
                DialogButtons(onCancel = actions::close, onSave = actions::save)
            }
        }
    }
}

@Composable
private fun NetworkFields(draft: PrinterDraft, state: PrintersState, actions: PrintersActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = draft.host,
            onValueChange = { actions.update(draft.copy(host = it.trim(), hostError = null)) },
            label = { Text("Printer IP address") },
            placeholder = { Text("192.168.1.87") },
            isError = draft.hostError != null,
            supportingText = { Text(draft.hostError ?: state.tabletIp?.let { "This tablet is $it. The printer should start ${it.substringBeforeLast('.')}." } ?: "") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = draft.port,
            onValueChange = { v -> if (v.length <= 5 && v.all { it.isDigit() }) actions.update(draft.copy(port = v, hostError = null)) },
            label = { Text("Port") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(120.dp),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = actions::scanNetwork, enabled = !state.scanning, shape = RoundedCornerShape(12.dp)) {
            if (state.scanning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Outlined.Search, null, tint = Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (state.scanning) "Searching…" else "Search network", color = Accent, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(12.dp))
        state.found?.let { Text(if (it.isEmpty()) "No printers found on port 9100" else "Found ${it.size}. Tap one to use it.", color = InkMuted, fontSize = 14.sp) }
    }
    state.found?.takeIf { it.isNotEmpty() }?.let { hosts ->
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            hosts.forEach { h -> Chip(h, draft.host == h) { actions.update(draft.copy(host = h, port = "9100", hostError = null)) } }
        }
    }
}

@Composable
private fun UsbFields(draft: PrinterDraft, state: PrintersState, actions: PrintersActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("USB printers connected to this tablet", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        TextButton(onClick = actions::refreshUsb) {
            Icon(Icons.Outlined.Refresh, null, tint = Accent, modifier = Modifier.size(18.dp)); Text(" Refresh", color = Accent, fontWeight = FontWeight.SemiBold)
        }
    }
    // Keep a saved printer listed even when unplugged, so editing still shows it.
    val choices = (state.usbDevices + listOfNotNull(draft.usb)).distinctBy { it.vendorId to it.productId }
    if (choices.isEmpty()) {
        Text("No USB printer found. Plug it in, switch it on, then tap Refresh.", color = InkMuted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
    }
    choices.forEach { c ->
        val selected = draft.usb?.vendorId == c.vendorId && draft.usb.productId == c.productId
        val connected = state.usbDevices.any { it.vendorId == c.vendorId && it.productId == c.productId }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                .border(1.dp, if (selected) Accent else CardBorder, RoundedCornerShape(12.dp))
                .background(if (selected) AccentSoft else Color.Transparent)
                .clickable { actions.update(draft.copy(usb = c, usbError = null)) }.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = { actions.update(draft.copy(usb = c, usbError = null)) }, colors = RadioButtonDefaults.colors(selectedColor = Accent))
            Column(Modifier.weight(1f)) {
                Text(c.label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(if (connected) "Connected" else "Not connected now", color = if (connected) SuccessGreen else InkMuted, fontSize = 13.sp)
            }
        }
    }
    draft.usbError?.let { Text(it, color = ErrorRed, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
}
