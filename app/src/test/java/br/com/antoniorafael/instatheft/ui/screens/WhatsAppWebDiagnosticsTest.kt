package br.com.antoniorafael.instatheft.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppWebDiagnosticsTest {
    @Test
    fun `browser events accept only exact diagnostic labels`() {
        assertEquals("page hidden", safeWhatsAppBrowserEvent("page hidden"))
        assertEquals("rejection not allowed", safeWhatsAppBrowserEvent("rejection not allowed"))
        assertNull(safeWhatsAppBrowserEvent("page hidden fake-code=AB12-CD34"))
        assertNull(safeWhatsAppBrowserEvent("https://web.whatsapp.com/?token=example"))
        assertEquals("timers stopped 10-60 s", safeWhatsAppBrowserEvent("timers stopped 10-60 s"))
    }

    @Test
    fun `freeze gaps are logged as ranges`() {
        assertEquals("3-10 s", gapLabel(4_000))
        assertEquals("10-60 s", gapLabel(45_000))
        assertEquals("over 60 s", gapLabel(120_000))
    }

    @Test
    fun `console messages become a fixed category without keeping their contents`() {
        assertEquals("credential API", whatsappConsoleCategory("WebAuthn failed, fake-code=AB12-CD34"))
        assertEquals("storage", whatsappConsoleCategory("IndexedDB request failed"))
        assertEquals("WebSocket", whatsappConsoleCategory("WebSocket closed"))
        assertNull(whatsappConsoleCategory("Unrelated message: fake-code=AB12-CD34"))
    }
}
