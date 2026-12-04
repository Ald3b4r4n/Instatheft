package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XUrlTest {

    @Test fun `reconhece links do x e do twitter`() {
        assertEquals(XUrl.Post("1585341984679469056", "elonmusk"), XUrl.parse("https://x.com/elonmusk/status/1585341984679469056?s=46&t=abc"))
        assertEquals(XUrl.Post("12345", "jack"), XUrl.parse("twitter.com/jack/status/12345"))
        assertEquals(XUrl.Post("123456", null), XUrl.parse("https://mobile.twitter.com/i/web/status/123456"))
        assertEquals(XUrl.Post("123456", null), XUrl.parse("https://x.com/i/status/123456"))
        assertEquals(XUrl.Post("123456", "user_1"), XUrl.parse("olha isso https://fxtwitter.com/user_1/status/123456/video/1 kkk"))
        assertEquals(XUrl.Post("123456", "itau"), XUrl.parse("https://x.com/itau/statuses/123456"))
    }

    @Test fun `ignora links que nao sao posts`() {
        assertNull(XUrl.parse("https://x.com/elonmusk"))
        assertNull(XUrl.parse("https://netflix.com/user/status/123456"))
        assertNull(XUrl.parse("https://www.instagram.com/p/ABC/"))
        assertNull(XUrl.parse(null))
    }

    @Test fun `monta o link canonico`() {
        assertEquals("https://x.com/jack/status/20", XUrl.postUrl("20", "jack"))
        assertEquals("https://x.com/i/status/20", XUrl.postUrl("20", null))
        assertEquals("https://x.com/i/status/123456", XUrl.extractLink("https://twitter.com/i/web/status/123456"))
    }
}
