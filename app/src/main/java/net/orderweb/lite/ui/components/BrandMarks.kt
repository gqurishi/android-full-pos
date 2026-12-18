package net.orderweb.lite.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.orderweb.lite.ui.theme.InkMuted
import net.orderweb.lite.ui.theme.OrderWebBlue
import net.orderweb.lite.ui.theme.OrderWebNavy

private val LogoGreen = Color(0xFF4A5A1C)

/**
 * Stand-in for the business's own logo until logos come from OrderWeb cloud.
 * Draws a ringed wordmark: first word large, the rest spaced out underneath.
 */
@Composable
fun BusinessLogo(businessName: String, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val words = businessName.trim().split(" ").filter { it.isNotBlank() }
    val main = words.firstOrNull()?.uppercase() ?: ""
    val sub = words.drop(1).joinToString(" ").uppercase()

    Box(modifier.size(width = size * 1.4f, height = size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            // Ring broken on both sides, where the wordmark sits.
            drawArc(LogoGreen, 218f, 104f, false, style = stroke)
            drawArc(LogoGreen, 32f, 116f, false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                main,
                color = LogoGreen,
                fontSize = (size.value * 0.30f).sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (sub.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(size * 0.22f).height(2.dp).background(LogoGreen))
                    Text(
                        sub,
                        color = LogoGreen,
                        fontSize = (size.value * 0.085f).sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (size.value * 0.04f).sp,
                        modifier = Modifier.padding(horizontal = 10.dp),
                        maxLines = 1,
                    )
                    Box(Modifier.width(size * 0.22f).height(2.dp).background(LogoGreen))
                }
            }
        }
    }
}

/** OrderWeb mark: a cloud outline over a "w". */
@Composable
fun OrderWebMark(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val brush = Brush.linearGradient(listOf(OrderWebBlue, OrderWebNavy), Offset(0f, 0f), Offset(w, h))
        val s = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // "o"
        drawCircle(brush, radius = w * 0.24f, center = Offset(w * 0.3f, h * 0.6f), style = s)
        // cloud top
        drawArc(brush, 200f, 160f, false, Offset(w * 0.36f, h * 0.14f), Size(w * 0.5f, h * 0.5f), style = s)
        // "w"
        val p = Path().apply {
            moveTo(w * 0.5f, h * 0.5f)
            lineTo(w * 0.62f, h * 0.82f)
            lineTo(w * 0.74f, h * 0.55f)
            lineTo(w * 0.86f, h * 0.82f)
            lineTo(w * 0.96f, h * 0.5f)
        }
        drawPath(p, brush, style = s)
    }
}

@Composable
fun PoweredByOrderWeb(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        OrderWebMark(size = 46.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Powered by", color = InkMuted, fontSize = 15.sp)
            Text("OrderWeb", color = OrderWebNavy, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
