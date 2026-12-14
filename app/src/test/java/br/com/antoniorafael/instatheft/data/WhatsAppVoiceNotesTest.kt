package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppVoiceNotesTest {

    @Test fun `reconhece a pasta de audios de cada app`() {
        val whats = "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes"
        val business = "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Voice Notes"
        assertTrue(WhatsAppVoiceNotes.isAudioFolder(whats, WhatsAppApp.WHATSAPP, AudioFolder.VOICE))
        assertTrue(WhatsAppVoiceNotes.isAudioFolder("primary:WhatsApp/Media/WhatsApp Voice Notes/", WhatsAppApp.WHATSAPP, AudioFolder.VOICE))
        assertTrue(WhatsAppVoiceNotes.isAudioFolder(business, WhatsAppApp.BUSINESS, AudioFolder.VOICE))
        assertFalse(WhatsAppVoiceNotes.isAudioFolder(whats, WhatsAppApp.BUSINESS, AudioFolder.VOICE))
        assertFalse(WhatsAppVoiceNotes.isAudioFolder("$whats/202650", WhatsAppApp.WHATSAPP, AudioFolder.VOICE))
        assertFalse(WhatsAppVoiceNotes.isAudioFolder("primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses", WhatsAppApp.WHATSAPP, AudioFolder.VOICE))
    }

    @Test fun `separa a pasta de encaminhados da de mensagens de voz`() {
        val files = "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio"
        val business = "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Audio"
        assertTrue(WhatsAppVoiceNotes.isAudioFolder(files, WhatsAppApp.WHATSAPP, AudioFolder.FILES))
        assertTrue(WhatsAppVoiceNotes.isAudioFolder(business, WhatsAppApp.BUSINESS, AudioFolder.FILES))
        assertFalse(WhatsAppVoiceNotes.isAudioFolder(files, WhatsAppApp.WHATSAPP, AudioFolder.VOICE))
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
