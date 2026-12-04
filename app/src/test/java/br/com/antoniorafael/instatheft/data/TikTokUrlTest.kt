package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TikTokUrlTest {

    @Test fun `reconhece link completo de video e de fotos`() {
        assertEquals(
            TikTokUrl.Parsed.Post("6718335390845095173", "scout2015", "video"),
            TikTokUrl.parse("https://www.tiktok.com/@scout2015/video/6718335390845095173?is_from_webapp=1&sender_device=pc"),
        )
        assertEquals(
            TikTokUrl.Parsed.Post("7300000000000000001", "user.name_1", "photo"),
            TikTokUrl.parse("olha isso tiktok.com/@user.name_1/photo/7300000000000000001 kkk"),
        )
        assertEquals(TikTokUrl.Parsed.Post("6718335390845095173", null, "video"), TikTokUrl.parse("https://www.tiktok.com/embed/v2/6718335390845095173"))
    }

    @Test fun `reconhece links curtos`() {
        assertEquals(TikTokUrl.Parsed.Short("https://vm.tiktok.com/ZMabc123/"), TikTokUrl.parse("https://vm.tiktok.com/ZMabc123/"))
        assertEquals(TikTokUrl.Parsed.Short("https://vt.tiktok.com/ZSxyz9"), TikTokUrl.parse("Veja: vt.tiktok.com/ZSxyz9"))
        assertEquals(TikTokUrl.Parsed.Short("https://www.tiktok.com/t/ZTabcd12/"), TikTokUrl.parse("https://www.tiktok.com/t/ZTabcd12/"))
    }

    @Test fun `ignora links que nao sao de post`() {
        assertEquals(TikTokUrl.Parsed.Invalid, TikTokUrl.parse("https://www.tiktok.com/@scout2015"))
        assertEquals(TikTokUrl.Parsed.Invalid, TikTokUrl.parse("https://www.instagram.com/p/ABC123/"))
        assertNull(TikTokUrl.extractLink("nada aqui"))
        assertEquals("https://vm.tiktok.com/ZMabc123/", TikTokUrl.extractLink("Confira vm.tiktok.com/ZMabc123/ no TikTok"))
    }

    @Test fun `monta o endereco da pagina`() {
        assertEquals("https://www.tiktok.com/@a/video/1", TikTokUrl.postUrl("1", "a"))
        assertEquals("https://www.tiktok.com/@/photo/2", TikTokUrl.postUrl("2", null, "photo"))
    }
}
