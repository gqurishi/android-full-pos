package net.orderweb.lite.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Small outlined icons drawn in code, so the app needs no icon library. */
object PosIcons {

    val Lock: ImageVector by lazy {
        ImageVector.Builder("Lock", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                // shackle
                moveTo(8f, 10.5f); verticalLineTo(7.5f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7.5f); verticalLineTo(10.5f)
                // body
                moveTo(7f, 10.5f); horizontalLineTo(17f)
                arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 12f); verticalLineTo(19.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 17f, 21f); horizontalLineTo(7f)
                arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 19.5f); verticalLineTo(12f)
                arcTo(1.5f, 1.5f, 0f, false, true, 7f, 10.5f); close()
                // keyhole
                moveTo(12f, 14.6f); verticalLineTo(16.6f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 13.2f)
                arcTo(1.1f, 1.1f, 0f, true, true, 12f, 15.4f)
                arcTo(1.1f, 1.1f, 0f, true, true, 12f, 13.2f); close()
            }
        }.build()
    }

    val Backspace: ImageVector by lazy {
        ImageVector.Builder("Backspace", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.5f, 5f); horizontalLineTo(19.5f)
                arcTo(2f, 2f, 0f, false, true, 21.5f, 7f); verticalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 19.5f, 19f); horizontalLineTo(8.5f)
                lineTo(2.5f, 12f); close()
                moveTo(11.5f, 9f); lineTo(17.5f, 15f)
                moveTo(17.5f, 9f); lineTo(11.5f, 15f)
            }
        }.build()
    }
}
