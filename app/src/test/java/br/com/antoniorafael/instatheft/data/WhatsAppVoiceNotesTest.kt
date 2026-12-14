package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppVoiceNotesTest {

    @Test fun `reconhece a pasta de audios de cada app`() {
        val whats = "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes"
        val business = "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Voice Notes"
        assertTrue(WhatsAppVoiceNotes.isVoiceFolder(whats, WhatsAppApp.WHATSAPP))
        assertTrue(WhatsAppVoiceNotes.isVoiceFolder("primary:WhatsApp/Media/WhatsApp Voice Notes/", WhatsAppApp.WHATSAPP))
        assertTrue(WhatsAppVoiceNotes.isVoiceFolder(business, WhatsAppApp.BUSINESS))
        assertFalse(WhatsAppVoiceNotes.isVoiceFolder(whats, WhatsAppApp.BUSINESS))
        assertFalse(WhatsAppVoiceNotes.isVoiceFolder("$whats/202650", WhatsAppApp.WHATSAPP))
        assertFalse(WhatsAppVoiceNotes.isVoiceFolder("primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses", WhatsAppApp.WHATSAPP))
    }

    @Test fun `so le as subpastas semanais`() {
        assertTrue(WhatsAppVoiceNotes.isWeekFolder("202650"))
        assertFalse(WhatsAppVoiceNotes.isWeekFolder("Private"))
        assertFalse(WhatsAppVoiceNotes.isWeekFolder("20265"))
    }

    @Test fun `filtra os arquivos de audio`() {
        assertTrue(WhatsAppVoiceNotes.isVoiceNote("PTT-20261214-WA0001.opus", null))
        assertTrue(WhatsAppVoiceNotes.isVoiceNote("PTT-20261214-WA0002.M4A", "audio/mp4"))
        assertFalse(WhatsAppVoiceNotes.isVoiceNote(".nomedia", null))
        assertFalse(WhatsAppVoiceNotes.isVoiceNote("foto.jpg", "image/jpeg"))
    }
}
