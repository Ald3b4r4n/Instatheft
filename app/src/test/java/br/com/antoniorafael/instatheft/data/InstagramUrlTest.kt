package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Test

class InstagramUrlTest {

    @Test fun `reconhece post comum`() {
        assertEquals(InstagramUrl.Parsed.Post("CxYz123_-ab", "p"), InstagramUrl.parse("https://www.instagram.com/p/CxYz123_-ab/"))
    }

    @Test fun `reconhece reel com query e sem https`() {
        assertEquals(
            InstagramUrl.Parsed.Post("DAbCdEfGhIj", "reel"),
            InstagramUrl.parse("instagram.com/reel/DAbCdEfGhIj/?igsh=MTd4ZXN0"),
        )
    }

    @Test fun `reconhece link com nome de usuario e reels`() {
        assertEquals(
            InstagramUrl.Parsed.Post("C9qWeRtYuI0", "reels"),
            InstagramUrl.parse("https://www.instagram.com/nasa/reels/C9qWeRtYuI0"),
        )
        assertEquals(
            InstagramUrl.Parsed.Post("B1tvCode99", "tv"),
            InstagramUrl.parse("https://m.instagram.com/tv/B1tvCode99/"),
        )
    }

    @Test fun `detecta stories`() {
        assertEquals(InstagramUrl.Parsed.Story(username = "nasa"), InstagramUrl.parse("https://www.instagram.com/stories/nasa/3456789012345678901/"))
        assertEquals(InstagramUrl.Parsed.Story(username = "nasa"), InstagramUrl.parse("veja https://instagram.com/stories/NASA?igsh=x"))
        assertEquals(
            InstagramUrl.Parsed.Story(highlightId = "17912345678901234"),
            InstagramUrl.parse("https://www.instagram.com/stories/highlights/17912345678901234/"),
        )
        val short = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("highlight:17912345678901234".toByteArray())
        assertEquals(InstagramUrl.Parsed.Story(highlightId = "17912345678901234"), InstagramUrl.parse("https://www.instagram.com/s/$short?story_media_id=1"))
        assertEquals(InstagramUrl.Parsed.Story(), InstagramUrl.parse("https://www.instagram.com/s/aGVsbG8gd29ybGQ"))
    }

    @Test fun `rejeita links invalidos`() {
        assertEquals(InstagramUrl.Parsed.Invalid, InstagramUrl.parse("https://example.com/p/abc"))
        assertEquals(InstagramUrl.Parsed.Invalid, InstagramUrl.parse(""))
    }

    @Test fun `converte shortcode em id de midia`() {
        assertEquals("0", InstagramUrl.shortcodeToMediaId("A"))
        assertEquals("64", InstagramUrl.shortcodeToMediaId("BA"))
        assertEquals("63", InstagramUrl.shortcodeToMediaId("_"))
        // 11 caracteres "_" = 64^11 - 1
        assertEquals(java.math.BigInteger.valueOf(64).pow(11).subtract(java.math.BigInteger.ONE).toString(),
            InstagramUrl.shortcodeToMediaId("___________"))
        // posts privados: o sufixo extra é ignorado
        assertEquals(InstagramUrl.shortcodeToMediaId("DgdwOY9BcZZ"),
            InstagramUrl.shortcodeToMediaId("DgdwOY9BcZZ" + "x".repeat(28)))
        assertEquals(null, InstagramUrl.shortcodeToMediaId("ab.c"))
    }

    @Test fun `aceita shortcode longo de post privado`() {
        val code = "DgdwOY9BcZZ" + "AbCdEfGhIjKlMnOpQrStUvWxYz12"
        assertEquals(InstagramUrl.Parsed.Post(code, "p"), InstagramUrl.parse("https://www.instagram.com/p/$code/"))
    }

    @Test fun `extrai link de texto compartilhado`() {
        val shared = "Olha esse post do @nasa https://www.instagram.com/p/CxYz123_-ab/?igsh=abc incrível!"
        assertEquals("https://www.instagram.com/p/CxYz123_-ab", InstagramUrl.extractLink(shared))
    }

    @Test fun `reconhece perfis por link e por arroba`() {
        val nasa = InstagramUrl.Parsed.Profile("nasa")
        assertEquals(nasa, InstagramUrl.parse("https://www.instagram.com/nasa/"))
        assertEquals(nasa, InstagramUrl.parse("https://instagram.com/NASA?igsh=abc123"))
        assertEquals(nasa, InstagramUrl.parse("Olha esse perfil https://www.instagram.com/nasa veja"))
        assertEquals(nasa, InstagramUrl.parse("@nasa"))
        assertEquals(InstagramUrl.Parsed.Profile("joao.silva_1"), InstagramUrl.parse(" joao.silva_1 "))
    }

    @Test fun `caminhos do site e textos soltos nao sao perfis`() {
        assertEquals(InstagramUrl.Parsed.Invalid, InstagramUrl.parse("https://www.instagram.com/explore/"))
        assertEquals(InstagramUrl.Parsed.Invalid, InstagramUrl.parse("https://www.instagram.com/accounts/login/"))
        assertEquals(InstagramUrl.Parsed.Invalid, InstagramUrl.parse("isso nao e um link"))
        assertEquals(InstagramUrl.Parsed.Invalid, InstagramUrl.parse("@.nasa"))
    }
}
