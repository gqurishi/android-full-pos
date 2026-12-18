package net.orderweb.lite.feature.login

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import net.orderweb.lite.ui.components.BusinessLogo
import net.orderweb.lite.ui.components.PosIcons
import net.orderweb.lite.ui.components.PoweredByOrderWeb
import net.orderweb.lite.ui.theme.DotEmpty
import net.orderweb.lite.ui.theme.ErrorRed
import net.orderweb.lite.ui.theme.Ink
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.InkSubtle
import net.orderweb.lite.ui.theme.KeyBorder
import net.orderweb.lite.ui.theme.KeyFill
import net.orderweb.lite.ui.theme.KeyFillPressed
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.PanelBottom
import net.orderweb.lite.ui.theme.PanelTop
import net.orderweb.lite.ui.theme.SuccessGreen
import net.orderweb.lite.ui.theme.Surface
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Staff PIN login. Stateless: all state comes from [state], all input goes out
 * through the callbacks. Typing the fourth digit submits automatically.
 */
@Composable
fun LoginScreen(
    state: LoginUiState,
    businessName: String,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onClockInOut: () -> Unit,
    modifier: Modifier = Modifier,
    now: LocalDateTime = rememberNow(),
) {
    BoxWithConstraints(modifier.fillMaxSize().background(Surface)) {
        val wide = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                BrandPanel(businessName, Modifier.fillMaxHeight().weight(0.455f))
            }
            PinPanel(
                state = state,
                businessName = businessName.takeUnless { wide },
                now = now,
                onDigit = onDigit,
                onBackspace = onBackspace,
                onClear = onClear,
                onClockInOut = onClockInOut,
                modifier = Modifier.fillMaxHeight().weight(0.545f),
            )
        }
    }
}

@Composable
private fun BrandPanel(businessName: String, modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.verticalGradient(listOf(PanelTop, PanelBottom)))) {
        Column(
            Modifier.align(Alignment.Center).offset(y = (-24).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BusinessLogo(businessName, size = 165.dp)
            Spacer(Modifier.height(36.dp))
            Text("Welcome back!", color = Ink, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Text(businessName, color = InkMuted, fontSize = 27.sp, fontWeight = FontWeight.Medium)
        }
        PoweredByOrderWeb(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp))
    }
}

@Composable
private fun PinPanel(
    state: LoginUiState,
    businessName: String?,
    now: LocalDateTime,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onClockInOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.background(Surface)) {
        // Keys shrink on shorter screens; 89dp tall on a 720dp tablet.
        val keyHeight = ((maxHeight - 360.dp) / 4).coerceIn(56.dp, 89.dp)
        val keyWidth = min(keyHeight * 1.39f, (maxWidth - 64.dp) / 3)
        val gap = keyHeight * 0.17f
        val buttonWidth = min(keyWidth * 3 + gap * 2 + 136.dp, maxWidth - 32.dp)

        // Clock sits in the corner when there is room, otherwise above the title.
        val clockInCorner = maxWidth >= 640.dp
        if (clockInCorner) {
            ClockReadout(now, Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 22.dp))
        }

        Column(
            Modifier.fillMaxSize().padding(top = if (clockInCorner) 44.dp else 16.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!clockInCorner) {
                ClockReadout(now, centered = true)
                Spacer(Modifier.height(12.dp))
            }
            if (businessName != null) {
                Text(businessName, color = InkMuted, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(PosIcons.Lock, contentDescription = null, tint = InkSubtle, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (state.mode == PinMode.ClockInOut) "Clock in / out" else "Staff login",
                    color = if (state.mode == PinMode.ClockInOut) OrderWebBlue else InkSubtle,
                    fontSize = 19.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("Enter your PIN", color = Ink, fontSize = 31.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(20.dp))
            PinDots(filled = state.pin.length, errorCount = state.errorCount)
            StatusLine(state)
            Spacer(Modifier.weight(0.2f))
            Keypad(keyWidth, keyHeight, gap, onDigit, onBackspace, onClear)
            Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
            ClockInOutButton(
                active = state.mode == PinMode.ClockInOut,
                onClick = onClockInOut,
                modifier = Modifier.width(buttonWidth).height(68.dp),
            )
        }
    }
}

@Composable
private fun ClockReadout(now: LocalDateTime, modifier: Modifier = Modifier, centered: Boolean = false) {
    val time = remember(now.hour, now.minute) { now.format(TimeFormat).uppercase() }
    val date = remember(now.toLocalDate()) { now.format(DateFormat) }
    Column(modifier, horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.End) {
        Text(time, color = OrderWebBlue, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(date, color = InkSubtle, fontSize = 15.sp)
    }
}

@Composable
private fun PinDots(filled: Int, errorCount: Int) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(errorCount) {
        if (errorCount == 0) return@LaunchedEffect
        for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) {
            shake.animateTo(x, spring(stiffness = Spring.StiffnessHigh))
        }
    }
    Row(
        Modifier
            .offset { IntOffset(shake.value.dp.roundToPx(), 0) }
            .semantics { contentDescription = "$filled of $PIN_LENGTH digits entered" },
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        repeat(PIN_LENGTH) { i ->
            val color by animateColorAsState(if (i < filled) OrderWebBlue else DotEmpty, label = "dot")
            Box(Modifier.size(19.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun StatusLine(state: LoginUiState) {
    val (text, color) = when {
        state.error != null -> state.error to ErrorRed
        state.notice != null -> state.notice to SuccessGreen
        state.mode == PinMode.ClockInOut -> "Enter your PIN to clock in or out" to InkMuted
        else -> "" to InkMuted
    }
    Text(
        text,
        color = color,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 10.dp).height(20.dp),
    )
}

@Composable
private fun Keypad(
    keyWidth: Dp,
    keyHeight: Dp,
    gap: Dp,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
) {
    val rows = listOf("123", "456", "789")
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { d -> DigitKey(d, keyWidth, keyHeight) { onDigit(d) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            PadKey(keyWidth, keyHeight, "Clear", onClear) {
                Text("Clear", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            }
            DigitKey('0', keyWidth, keyHeight) { onDigit('0') }
            PadKey(keyWidth, keyHeight, "Delete last digit", onBackspace) {
                Icon(PosIcons.Backspace, contentDescription = null, tint = Ink, modifier = Modifier.size(36.dp))
            }
        }
    }
}

@Composable
private fun DigitKey(d: Char, w: Dp, h: Dp, onClick: () -> Unit) =
    PadKey(w, h, d.toString(), onClick) {
        Text(d.toString(), color = Ink, fontSize = 38.sp, fontWeight = FontWeight.SemiBold)
    }

@Composable
private fun PadKey(
    w: Dp,
    h: Dp,
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .size(w, h)
            .clip(shape)
            .background(if (pressed) KeyFillPressed else KeyFill)
            .border(BorderStroke(1.dp, KeyBorder), shape)
            .clickable(interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ClockInOutButton(active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = OrderWebBlue),
        border = if (active) BorderStroke(3.dp, Ink.copy(alpha = 0.25f)) else null,
    ) {
        Text(
            if (active) "Cancel clock in / out" else "Clock In / Out",
            fontSize = 27.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private val TimeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.UK)
private val DateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.UK)

/** Current time, refreshed every few seconds so the clock stays on the minute. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            now = LocalDateTime.now()
        }
    }
    return now
}
