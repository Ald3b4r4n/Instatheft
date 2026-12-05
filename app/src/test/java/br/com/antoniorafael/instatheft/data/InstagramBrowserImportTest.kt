package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramBrowserImportTest {
    private val photo = "https://scontent.cdninstagram.com/v/t51/photo.jpg?id=one&sig=two%2Fthree"
    private val video = "https://video.fbcdn.net/v/t50/clip.mp4?sig=two"

    @Test
    fun `imports photos and videos in order with signed URLs and canonical post link`() {
        val post = requireNotNull(InstagramBrowserImport.parse(payload(
            """{"type":"image","url":"$photo"},{"type":"video","url":"$video","thumbnail":"$photo"}""",
        )))

        assertEquals("https://www.instagram.com/reel/ExampleCode/", post.permalink)
        assertEquals(listOf(MediaType.IMAGE, MediaType.VIDEO), post.items.map { it.type })
        assertEquals(listOf(photo, video), post.items.map { it.url })
        assertEquals(photo, post.items[1].thumbnailUrl)
    }

    @Test
    fun `rejects URLs outside expected HTTPS media CDN and incomplete streams`() {
        val urls = listOf(
            "http://scontent.cdninstagram.com/photo.jpg",
            "https://scontent.cdninstagram.com.evil.test/photo.jpg",
            "https://scontent.cdninstagram.com@evil.test/photo.jpg",
            "https://user@scontent.cdninstagram.com/photo.jpg",
            "https://scontent.cdninstagram.com:8443/photo.jpg",
            "https://scontent.cdninstagram.com/photo.jpg#fragment",
            "blob:https://www.instagram.com/video",
        )
        for (url in urls) assertNull(url, InstagramBrowserImport.parse(payload("""{"type":"image","url":"$url"}""")))
        assertNull(InstagramBrowserImport.parse(payload("""{"type":"video","url":"$video&bytestart=0&byteend=999"}""")))
        assertNull(InstagramBrowserImport.parse(payload("""{"type":"video","url":"$video","thumbnail":"https://evil.test/photo.jpg"}""")))
    }

    @Test
    fun `accepts signed videos without extension but not stream segments`() {
        val signed = "https://scontent.cdninstagram.com/o1/v/t2/f2/m86/AQOabc?efg=x&oh=y"
        assertEquals(signed, InstagramBrowserImport.parse(payload("""{"type":"video","url":"$signed"}"""))?.items?.single()?.url)
        assertNull(InstagramBrowserImport.parse(payload("""{"type":"video","url":"https://video.fbcdn.net/v/t50/seg.m4s"}""")))
        assertNull(InstagramBrowserImport.parse(payload("""{"type":"video","url":"https://video.fbcdn.net/v/t50/manifest.mpd"}""")))
        assertNull(InstagramBrowserImport.parse(payload("""{"type":"image","url":"https://scontent.cdninstagram.com/o1/v/noext"}""")))
    }

    @Test
    fun `rejects unsupported payload versions extra fields and path content`() {
        val items = """{"type":"image","url":"$photo"}"""
        assertNotNull(InstagramBrowserImport.parse(payload(items)))
        assertNull(InstagramBrowserImport.parse(payload("")))
        assertNull(InstagramBrowserImport.parse(payload(items).replace("ExampleCode", "../direct")))
        assertNull(InstagramBrowserImport.parse(payload(items).replace("\"version\":1", "\"version\":2")))
        assertNull(InstagramBrowserImport.parse(payload(items).replace("\"version\":1", "\"version\":1,\"cookie\":\"unexpected\"")))
    }

    @Test
    fun `only imports the post currently open on an Instagram HTTPS origin`() {
        val expected = requireNotNull(InstagramBrowserImport.targetAt("https://www.instagram.com/someone/reel/ExampleCode/?x=1"))
        val post = requireNotNull(InstagramBrowserImport.parse(payload("""{"type":"image","url":"$photo"}""")))
        assertTrue(InstagramBrowserImport.matches(post, expected))
        assertNull(InstagramBrowserImport.targetAt("https://www.instagram.com.evil.test/reel/ExampleCode/"))
        assertNull(InstagramBrowserImport.targetAt("https://www.instagram.com:8443/reel/ExampleCode/"))
        assertNull(InstagramBrowserImport.targetAt("https://www.instagram.com/accounts/login/?next=/reel/ExampleCode/"))
        assertNull(InstagramBrowserImport.targetAt("http://www.instagram.com/reel/ExampleCode/"))
        assertTrue(!InstagramBrowserImport.matches(post, expected.copy(code = "OtherCode")))
    }

    @Test
    fun `imports stories highlights and profile pictures of the page that is open`() {
        val item = """{"type":"image","url":"$photo"},{"type":"video","url":"$video"}"""
        val story = requireNotNull(InstagramBrowserImport.parse(payload(item, "story", "someone.here"), now = 1700000000))
        assertEquals("story_1700000000", story.shortcode)
        assertEquals("someone.here", story.ownerUsername)
        assertEquals(2, story.items.size)
        assertTrue(InstagramBrowserImport.matches(story, requireNotNull(InstagramBrowserImport.targetAt("https://www.instagram.com/stories/someone.here/3456789012345678901/"))))

        val highlight = requireNotNull(InstagramBrowserImport.parse(payload(item, "highlight", "17912345678901234")))
        assertEquals("destaque_17912345678901234", highlight.shortcode)
        assertEquals(InstagramBrowserImport.Target("highlight", "17912345678901234"), InstagramBrowserImport.targetAt(highlight.sourceUrl))

        val profile = requireNotNull(InstagramBrowserImport.parse(payload(item, "profile", "someone")))
        assertTrue(profile.isProfile)
        assertEquals("profile:someone", profile.shortcode)
        assertEquals(1, profile.items.size)

        assertNull(InstagramBrowserImport.parse(payload(item, "story", "../direct")))
        assertNull(InstagramBrowserImport.parse(payload(item, "highlight", "abc")))
        assertNull(InstagramBrowserImport.parse(payload(item, "profile", "explore")))
        assertNull(InstagramBrowserImport.parse(payload(item, "direct", "someone")))
    }

    @Test
    fun `recognizes the page open in the browser`() {
        assertEquals(InstagramBrowserImport.Target("story", "someone"), InstagramBrowserImport.targetAt("https://www.instagram.com/stories/Someone/"))
        assertEquals(InstagramBrowserImport.Target("profile", "someone"), InstagramBrowserImport.targetAt("https://www.instagram.com/someone/?hl=pt"))
        assertNull(InstagramBrowserImport.targetAt("https://www.instagram.com/explore/"))
        assertNull(InstagramBrowserImport.targetAt("https://www.instagram.com/direct/inbox/"))
        assertNull(InstagramBrowserImport.targetAt("https://www.instagram.com/"))
        assertEquals(
            InstagramBrowserImport.Target("highlight", "1791"),
            InstagramBrowserImport.targetFor(InstagramUrl.parse("https://www.instagram.com/stories/highlights/1791/")),
        )
        assertEquals(
            InstagramBrowserImport.Target("story", "nasa"),
            InstagramBrowserImport.targetFor(InstagramUrl.parse("https://www.instagram.com/stories/nasa/123/")),
        )
        assertNull(InstagramBrowserImport.targetFor(InstagramUrl.Parsed.Story()))
    }

    private fun payload(items: String, kind: String, code: String) =
        """{"version":1,"kind":"$kind","code":"$code","items":[$items]}"""

    private fun payload(items: String) = """{"version":1,"kind":"reel","code":"ExampleCode","items":[$items]}"""
}
