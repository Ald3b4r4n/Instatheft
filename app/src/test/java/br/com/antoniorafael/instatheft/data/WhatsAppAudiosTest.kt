package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64

class WhatsAppAudiosTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
    private fun encode(data: ByteArray) = Base64.getEncoder().encodeToString(data)

    @Test
    fun `detects the audio format from the content`() {
        assertEquals(AudioFormat.OGG, AudioFormat.detect("OggS12345678".toByteArray()))
        assertEquals(AudioFormat.MP3, AudioFormat.detect("ID3".toByteArray()))
        assertEquals(AudioFormat.MP3, AudioFormat.detect(bytes(0xFF, 0xFB, 0x90)))
        assertEquals(AudioFormat.AAC, AudioFormat.detect(bytes(0xFF, 0xF1, 0x50)))
        assertEquals(AudioFormat.M4A, AudioFormat.detect("0000ftypM4A ".toByteArray()))
        assertEquals(AudioFormat.WAV, AudioFormat.detect("RIFF0000WAVE".toByteArray()))
        assertEquals(AudioFormat.AMR, AudioFormat.detect("#!AMR\n".toByteArray()))
        assertNull(AudioFormat.detect("<html></html>".toByteArray()))
        assertNull(AudioFormat.detect(bytes(0xFF, 0xD8, 0xFF))) // JPEG
        assertNull(AudioFormat.detect(ByteArray(0)))
    }

    @Test
    fun `names keep the original title and get the real extension`() {
        assertEquals("PTT-20261214-WA0001.ogg", whatsAppAudioName("PTT-20261214-WA0001.opus", AudioFormat.OGG))
        assertEquals(
            "WhatsApp Ptt 2026-12-14 at 10.00.00.ogg",
            whatsAppAudioName("WhatsApp Ptt 2026-12-14 at 10.00.00.ogg", AudioFormat.OGG),
        )
        assertEquals("etc_passwd.mp3", whatsAppAudioName("../../etc/passwd".removePrefix("../../"), AudioFormat.MP3))
        assertTrue('/' !in whatsAppAudioName("../../etc/passwd", AudioFormat.MP3))
        assertEquals("whatsapp_audio_7.ogg", whatsAppAudioName(null, AudioFormat.OGG, now = 7))
    }

    @Test
    fun `assembles the chunks in order`() {
        val receiver = WhatsAppAudioReceiver(folder.root)
        val data = ByteArray(1000) { it.toByte() }
        assertEquals(WhatsAppAudioReceiver.Event.Started, receiver.accept("start|a1|1000|nota|de voz.ogg"))
        assertNull(receiver.accept("chunk|a1|${encode(data.copyOfRange(0, 600))}"))
        assertNull(receiver.accept("chunk|a1|${encode(data.copyOfRange(600, 1000))}"))
        val done = receiver.accept("end|a1") as WhatsAppAudioReceiver.Event.Finished
        assertEquals("nota|de voz.ogg", done.name)
        assertArrayEquals(data, done.file.readBytes())
    }

    @Test
    fun `rejects wrong sizes, bad data and unknown transfers`() {
        val receiver = WhatsAppAudioReceiver(folder.root, maxBytes = 10)
        val failed = WhatsAppAudioReceiver.Event.Failed
        assertEquals(failed, receiver.accept("start|a|11|grande.ogg"))
        assertNull(receiver.accept("chunk|zz|AAAA"))
        receiver.accept("start|b|4|curto.ogg")
        assertEquals(failed, receiver.accept("end|b"))
        receiver.accept("start|c|2|longo.ogg")
        assertEquals(failed, receiver.accept("chunk|c|${encode(ByteArray(3))}"))
        receiver.accept("start|d|3|ruim.ogg")
        assertEquals(failed, receiver.accept("chunk|d|***"))
        assertNull(receiver.accept("start|../x|3|id.ogg"))
        assertTrue(folder.root.listFiles().orEmpty().isEmpty())
    }
}
