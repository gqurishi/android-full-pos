package net.orderweb.lite.print

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.orderweb.lite.data.business.BusinessProfile
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.printer.PaperWidth
import net.orderweb.lite.data.printer.PrinterConfig
import net.orderweb.lite.data.printer.PrinterConnection
import net.orderweb.lite.data.printer.PrinterRepository
import net.orderweb.lite.data.printer.isValidIpv4
import net.orderweb.lite.feature.printers.ConnectionKind
import net.orderweb.lite.feature.printers.PrinterDraft
import net.orderweb.lite.print.escpos.EscPos
import net.orderweb.lite.print.escpos.NetworkTransport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrintingTest {
    private val page = ReceiptFormatter.testPage("Front counter", "Network · 192.168.1.87", 48, BusinessProfile(name = "Urban Bistro"))

    @Test fun `escpos stream starts with init, ends with cut, encodes pound sign`() {
        val bytes = EscPos.encode(page)
        assertArrayEquals(EscPos.INIT, bytes.copyOfRange(0, EscPos.INIT.size))
        assertArrayEquals(EscPos.CUT, bytes.copyOfRange(bytes.size - EscPos.CUT.size, bytes.size))
        assertTrue("£ is 0xA3 in WPC1252", bytes.contains(0xA3.toByte()))
        val withDrawer = EscPos.encode(page, openDrawer = true)
        assertArrayEquals(EscPos.OPEN_DRAWER, withDrawer.copyOfRange(withDrawer.size - EscPos.OPEN_DRAWER.size, withDrawer.size))
    }

    @Test fun `lines fit the paper`() {
        assertTrue(page.rows.all { it.text.length <= if (it.big) 24 else 48 })
        val narrow = ReceiptFormatter.testPage("P", "USB", PaperWidth.Mm58.chars, BusinessProfile())
        assertTrue(narrow.rows.all { it.text.length <= if (it.big) 16 else 32 })
    }

    @Test fun `network transport sends the bytes over tcp`() = runTest {
        val server = ServerSocket(0)
        var received = ByteArray(0)
        val t = thread { server.accept().use { received = it.getInputStream().readBytes() } }
        val bytes = EscPos.encode(page)
        assertNull(NetworkTransport("127.0.0.1", server.localPort).send(bytes))
        t.join(5_000); server.close()
        assertArrayEquals(bytes, received)
    }

    @Test fun `network transport explains when the printer is unreachable`() = runTest {
        val port = ServerSocket(0).use { it.localPort } // closed now
        assertNotNull(NetworkTransport("127.0.0.1", port, timeoutMs = 1_000).send(byteArrayOf(1)))
    }

    @Test fun `ip address and draft validation`() {
        assertTrue(isValidIpv4("192.168.1.87"))
        assertFalse(isValidIpv4("192.168.1"))
        assertFalse(isValidIpv4("192.168.1.300"))
        assertTrue(PrinterDraft(host = "10.0.0").validate().hasErrors)
        assertFalse(PrinterDraft(host = "10.0.0.5").validate().hasErrors)
        assertTrue(PrinterDraft(kind = ConnectionKind.Usb).validate().hasErrors)
    }

    @Test fun `first printer becomes default and default moves`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = PrinterRepository(db)
        val a = repo.save(PrinterConfig(name = "Counter", connection = PrinterConnection.Network("192.168.1.87")))
        val b = repo.save(PrinterConfig(name = "Kitchen", connection = PrinterConnection.Usb(0x0483, 0x5743, "Xprinter")))
        assertEquals(a, repo.defaultPrinter()?.id)
        repo.setDefault(b)
        assertEquals(b, repo.defaultPrinter()?.id)
        assertEquals(1, repo.printers.first().count { it.isDefault })
        repo.delete(b)
        assertEquals(a, repo.defaultPrinter()?.id)
        assertEquals(PrinterConnection.Network("192.168.1.87", 9100), repo.defaultPrinter()?.connection)
        db.close()
    }
}
