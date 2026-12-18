package net.orderweb.lite.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.data.staff.Staff
import net.orderweb.lite.ui.theme.InkMuted

/** Temporary landing screen after login, until the POS screen is built. */
@Composable
fun SignedInPlaceholder(staff: Staff, onSignOut: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Hi ${staff.name}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text("Signed in as ${staff.role}", fontSize = 18.sp, color = InkMuted)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onSignOut) { Text("Sign out") }
    }
}
