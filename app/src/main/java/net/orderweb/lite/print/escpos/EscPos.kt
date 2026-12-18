package net.orderweb.lite.print.escpos

import net.orderweb.lite.print.Align
import net.orderweb.lite.print.Receipt
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * ESC/POS commands for 80mm and 58mm thermal printers such as Xprinter.
 * Text is sent in Windows-1252, so £ and € print correctly.
 */
object EscPos {
    private const val ESC: Byte = 0x1B
    private const val GS: Byte = 0x1D
    private const val FS: Byte = 0x1C
    private val Cp1252: Charset = Charset.forName("windows-1252")

    /** Reset, leave Chinese mode (Xprinter's default on some firmware) and pick code page WPC1252. */
    val INIT = byteArrayOf(ESC, 0x40, FS, 0x2E, ESC, 0x74, 16)

    /** Feed paper and do a partial cut. */
    val CUT = byteArrayOf(GS, 0x56, 66, 3)

    /** Pulse drawer pin 2 (the usual RJ11 cash drawer port): 50ms on, 500ms off. */
    val OPEN_DRAWER = byteArrayOf(ESC, 0x70, 0x00, 0x19, 0xFA.toByte())

    fun align(a: Align) = byteArrayOf(ESC, 0x61, when (a) { Align.Left -> 0; Align.Center -> 1; Align.Right -> 2 })
    fun bold(on: Boolean) = byteArrayOf(ESC, 0x45, if (on) 1 else 0)
    fun size(big: Boolean) = byteArrayOf(GS, 0x21, if (big) 0x11 else 0x00)
    fun feed(lines: Int) = byteArrayOf(ESC, 0x64, lines.coerceIn(0, 255).toByte())

    fun text(s: String): ByteArray = s.toByteArray(Cp1252)

    /** The full byte stream for a receipt: init, every line, then feed and cut. */
    fun encode(receipt: Receipt, cut: Boolean = true, openDrawer: Boolean = false): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(INIT)
        receipt.rows.forEach { row ->
            out.write(align(row.align))
            out.write(bold(row.bold))
            out.write(size(row.big))
            out.write(text(row.text))
            out.write('\n'.code)
        }
        out.write(bold(false)); out.write(size(false)); out.write(align(Align.Left))
        out.write(feed(3))
        if (cut) out.write(CUT)
        if (openDrawer) out.write(OPEN_DRAWER)
        return out.toByteArray()
    }
}
