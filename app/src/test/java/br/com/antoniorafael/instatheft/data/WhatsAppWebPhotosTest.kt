package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppWebPhotosTest {
    @Test
    fun `main frame allows only WhatsApp Web HTTPS origin`() {
        assertTrue(isWhatsAppWebPage("https://web.whatsapp.com/"))
        assertFalse(isWhatsAppWebPage("https://web.whatsapp.com.example.org/"))
        assertFalse(isWhatsAppWebPage("https://web.whatsapp.com@elsewhere.example/"))
        assertFalse(isWhatsAppWebPage("https://web.whatsapp.com:8080/"))
        assertFalse(isWhatsAppWebPage("http://web.whatsapp.com/"))
    }

    @Test
    fun `copy only accepts WebView images from the WhatsApp Web origin and HTTPS WhatsApp CDN`() {
        assertTrue(isWhatsAppBrowserPhoto("https://web.whatsapp.com/photo"))
        assertTrue(isWhatsAppBrowserPhoto("blob:https://web.whatsapp.com/1"))
        assertFalse(isWhatsAppBrowserPhoto("blob:https://other.example/1"))
        assertFalse(isWhatsAppBrowserPhoto("content://whatsapp/photos/1"))
        assertTrue(isWhatsAppCdnPhoto("https://pps.whatsapp.net/v/photo.jpg"))
        assertFalse(isWhatsAppCdnPhoto("https://fakewhatsapp.net/photo.jpg"))
        assertFalse(isWhatsAppCdnPhoto("https://pps.whatsapp.net.example.org/photo.jpg"))
        assertFalse(isWhatsAppCdnPhoto("http://pps.whatsapp.net/photo.jpg"))
    }

    @Test
    fun `desktop user agent preserves the WebView Chromium version`() {
        val mobile = "Mozilla/5.0 (Linux; Android 14; wv) Chrome/130.0.6723.86 Mobile Safari/537.36"

        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.6723.86 Safari/537.36",
            whatsAppDesktopUserAgent(mobile),
        )
    }
}
