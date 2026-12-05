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
        val expected = requireNotNull(InstagramBrowserImport.postAt("https://www.instagram.com/someone/reel/ExampleCode/?x=1"))
        val post = requireNotNull(InstagramBrowserImport.parse(payload("""{"type":"image","url":"$photo"}""")))
        assertTrue(InstagramBrowserImport.matchesPost(post, expected))
        assertNull(InstagramBrowserImport.postAt("https://www.instagram.com.evil.test/reel/ExampleCode/"))
        assertNull(InstagramBrowserImport.postAt("https://www.instagram.com:8443/reel/ExampleCode/"))
        assertNull(InstagramBrowserImport.postAt("https://www.instagram.com/accounts/login/?next=/reel/ExampleCode/"))
        assertNull(InstagramBrowserImport.postAt("http://www.instagram.com/reel/ExampleCode/"))
        assertTrue(!InstagramBrowserImport.matchesPost(post, expected.copy(shortcode = "OtherCode")))
    }

    private fun payload(items: String) = """{"version":1,"kind":"reel","code":"ExampleCode","items":[$items]}"""
}
