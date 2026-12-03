package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppStatusesTest {

    @Test fun `reconhece a pasta de status de cada app`() {
        assertTrue(WhatsAppStatuses.isStatusFolder("primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses", WhatsAppApp.WHATSAPP))
        assertTrue(WhatsAppStatuses.isStatusFolder("primary:WhatsApp/Media/.Statuses/", WhatsAppApp.WHATSAPP))
        assertTrue(
            WhatsAppStatuses.isStatusFolder(
                "1A2B-3C4D:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses",
                WhatsAppApp.BUSINESS,
            ),
        )
        assertFalse(WhatsAppStatuses.isStatusFolder("primary:Android/media/com.whatsapp/WhatsApp/Media", WhatsAppApp.WHATSAPP))
        assertFalse(WhatsAppStatuses.isStatusFolder("primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses", WhatsAppApp.BUSINESS))
    }

    @Test fun `filtra fotos e videos`() {
        assertEquals(MediaType.IMAGE, WhatsAppStatuses.mediaKind("a1b2.jpg", null))
        assertEquals(MediaType.VIDEO, WhatsAppStatuses.mediaKind("a1b2.mp4", "video/mp4"))
        assertEquals(MediaType.IMAGE, WhatsAppStatuses.mediaKind("sem_extensao", "image/webp"))
        assertNull(WhatsAppStatuses.mediaKind(".nomedia", null))
        assertNull(WhatsAppStatuses.mediaKind("nota.txt", "text/plain"))
    }

    @Test fun `tipo do arquivo salvo`() {
        assertEquals("video/mp4", WhatsAppStatuses.mimeFor("a.mp4", true))
        assertEquals("image/jpeg", WhatsAppStatuses.mimeFor("a.jpg", false))
        assertEquals("image/webp", WhatsAppStatuses.mimeFor("a.webp", false))
    }
}
