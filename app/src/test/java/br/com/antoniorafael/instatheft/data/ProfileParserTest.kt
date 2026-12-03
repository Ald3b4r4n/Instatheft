package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trechos sintéticos no formato das respostas do Instagram (URLs fictícias). */
class ProfileParserTest {

    private val pic150 = "https://scontent.cdninstagram.com/v/t51/abc_n.jpg?stp=dst-jpg_s150x150_tt6&_nc_ht=x&oh=00_A&oe=1"

    @Test fun `pagina do perfil com json embutido`() {
        val html = """<html><script>{"xig_user_by_username":{"pk":"25025320","username":"instagram",""" +
            """"profile_pic_url":"${pic150.replace("/", "\\/")}","is_private":false,"full_name":"Insta é gram"}}</script>"""
        val info = ProfileParser.parsePage(html, "instagram")!!
        assertEquals("25025320", info.id)
        assertEquals(pic150, info.picUrl)
        assertEquals(150, info.picSize)
        assertEquals("Insta é gram", info.fullName)
        assertFalse(info.isPrivate)
    }

    @Test fun `pagina sem json usa og image`() {
        val html = """<meta property="og:image" content="https://x.cdninstagram.com/a.jpg?stp=dst-jpg_s150x150&amp;oh=1" />"""
        val info = ProfileParser.parsePage(html, "nasa")!!
        assertEquals("https://x.cdninstagram.com/a.jpg?stp=dst-jpg_s150x150&oh=1", info.picUrl)
        assertNull(info.id)
    }

    @Test fun `web profile info traz a foto hd`() {
        val body = """{"data":{"user":{"id":"528817151","username":"nasa","full_name":"NASA","is_private":true,""" +
            """"profile_pic_url":"https://x/a_s150x150.jpg","profile_pic_url_hd":"https://x/a_s320x320.jpg"}},"status":"ok"}"""
        val info = ProfileParser.parseWebProfileInfo(body, "nasa")!!
        assertEquals("528817151", info.id)
        assertEquals("https://x/a_s320x320.jpg", info.picUrl)
        assertEquals(320, info.picSize)
        assertTrue(info.isPrivate)
    }

    @Test fun `user info escolhe a maior versao`() {
        val body = """{"user":{"hd_profile_pic_url_info":{"url":"https://x/hd.jpg","width":1080,"height":1080},""" +
            """"hd_profile_pic_versions":[{"width":320,"height":320,"url":"https://x/320.jpg"},""" +
            """{"width":640,"height":640,"url":"https://x/640.jpg"}]},"status":"ok"}"""
        assertEquals("https://x/hd.jpg" to 1080, ProfileParser.parseHdPic(body))
    }

    @Test fun `respostas sem perfil`() {
        assertNull(ProfileParser.parsePage("<html></html>", "x"))
        assertNull(ProfileParser.parseWebProfileInfo("""{"data":{"user":null}}""", "x"))
        assertNull(ProfileParser.parseHdPic("não é json"))
    }
}
