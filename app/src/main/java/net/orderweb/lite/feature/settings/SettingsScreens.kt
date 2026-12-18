package net.orderweb.lite.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.ui.components.LogoImage
import net.orderweb.lite.ui.components.Panel
import net.orderweb.lite.ui.components.Tag
import net.orderweb.lite.ui.theme.Accent
import net.orderweb.lite.ui.theme.AccentSoft
import net.orderweb.lite.ui.theme.CardBorder
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PageBackground
import net.orderweb.lite.ui.theme.SuccessGreen
import net.orderweb.lite.ui.theme.Surface

private data class SettingsSection(val title: String, val summary: String, val icon: ImageVector, val ready: Boolean)

private val Sections = listOf(
    SettingsSection("Business profile", "Logo, name, contact details and address", Icons.Outlined.Storefront, true),
    SettingsSection("Receipts", "Header, footer and what prints on receipts", Icons.Outlined.ReceiptLong, false),
    SettingsSection("Tax & VAT", "VAT registration and default rates", Icons.Outlined.Percent, false),
    SettingsSection("Tills & devices", "Till names and connected devices", Icons.Outlined.PointOfSale, false),
    SettingsSection("Opening hours", "When you take online orders", Icons.Outlined.AccessTime, false),
)

/** Settings home. Only Business profile is built; the rest show what is coming. */
@Composable
fun SettingsHubContent(onOpenBusinessProfile: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal = 28.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Sections.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { s ->
                    Card(
                        onClick = onOpenBusinessProfile,
                        enabled = s.ready,
                        modifier = Modifier.weight(1f).heightIn(min = 110.dp).alpha(if (s.ready) 1f else 0.6f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Surface, disabledContainerColor = Surface),
                        border = BorderStroke(1.dp, CardBorder),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(56.dp).clip(CircleShape).background(AccentSoft), contentAlignment = Alignment.Center) {
                                Icon(s.icon, null, tint = Accent, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.width(18.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                Text(s.summary, color = InkMuted, fontSize = 15.sp)
                            }
                            if (s.ready) Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted) else Tag("Coming soon", PageBackground, InkMuted)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Business profile form. Name and logo also appear on the PIN screen and top bar. */
@Composable
fun BusinessProfileContent(
    state: BusinessProfileUiState,
    onEdit: ((BusinessProfile) -> BusinessProfile) -> Unit,
    onPickLogo: () -> Unit,
    onRemoveLogo: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = state.profile
    Row(modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        // Logo
        Panel(Modifier.width(320.dp)) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Logo", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
                Text("Shown on the PIN screen and top bar.", color = InkMuted, fontSize = 14.sp, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier.size(220.dp).clip(RoundedCornerShape(18.dp)).background(PageBackground)
                        .border(1.dp, CardBorder, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    LogoImage(p.logoPath, Modifier.size(200.dp), ContentScale.Fit) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Image, null, tint = InkMuted, modifier = Modifier.size(48.dp))
                            Text("No logo yet", color = InkMuted, fontSize = 15.sp)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onPickLogo, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentSoft, contentColor = Accent),
                ) { Text(if (p.logoPath == null) "Upload logo" else "Change logo", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
                if (p.logoPath != null) {
                    TextButton(onClick = onRemoveLogo) { Text("Remove logo", color = InkMuted) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Square or wide image, PNG or JPG.", color = InkMuted, fontSize = 13.sp)
            }
        }

        // Details
        Panel(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Business details", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (state.saved) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                        Text(" Saved", color = SuccessGreen, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(14.dp))
                    }
                    Button(
                        onClick = onSave, enabled = state.loaded, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
                    ) { Text("Save changes", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Field("Business name", p.name, state.nameError, Modifier.fillMaxWidth(), caps = KeyboardCapitalization.Words) { v -> onEdit { it.copy(name = v) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Field("Phone", p.phone, state.phoneError, Modifier.weight(1f), KeyboardType.Phone) { v -> onEdit { it.copy(phone = v) } }
                        Field("Email", p.email, state.emailError, Modifier.weight(1f), KeyboardType.Email) { v -> onEdit { it.copy(email = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Field("Website (optional)", p.website, null, Modifier.weight(1f), KeyboardType.Uri) { v -> onEdit { it.copy(website = v) } }
                        Field("VAT number (optional)", p.vatNumber, null, Modifier.weight(1f), caps = KeyboardCapitalization.Characters) { v -> onEdit { it.copy(vatNumber = v) } }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Address", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Field("Address line 1", p.addressLine1, null, Modifier.fillMaxWidth(), caps = KeyboardCapitalization.Words) { v -> onEdit { it.copy(addressLine1 = v) } }
                    Field("Address line 2 (optional)", p.addressLine2, null, Modifier.fillMaxWidth(), caps = KeyboardCapitalization.Words) { v -> onEdit { it.copy(addressLine2 = v) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Field("Town or city", p.city, null, Modifier.weight(1f), caps = KeyboardCapitalization.Words) { v -> onEdit { it.copy(city = v) } }
                        Field("Postcode", p.postcode, null, Modifier.weight(1f), caps = KeyboardCapitalization.Characters) { v -> onEdit { it.copy(postcode = v) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    error: String?,
    modifier: Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.None,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = { Text(error ?: "") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = caps),
        modifier = modifier,
    )
}
