package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
    fun `rejects unsupported payload versions extra fields and path content`() {
        val items = """{"type":"image","url":"$photo"}"""
        assertNotNull(InstagramBrowserImport.parse(payload(items)))
        assertNull(InstagramBrowserImport.parse(payload("")))
        assertNull(InstagramBrowserImport.parse(payload(items).replace("ExampleCode", "../direct")))
        assertNull(InstagramBrowserImport.parse(payload(items).replace("\"version\":1", "\"version\":2")))
        assertNull(InstagramBrowserImport.parse(payload(items).replace("\"version\":1", "\"version\":1,\"cookie\":\"unexpected\"")))
    }

    @Test
    fun `generated bookmark fits the Android Chrome editor`() {
        val script = File("src/main/assets/instagram-browser.js").readText()
        val bookmark = InstagramBrowserImport.bookmarklet(script, "br.com.antoniorafael.instatheft.debug")
        assertTrue(bookmark.startsWith("javascript:"))
        assertTrue("Bookmark length: ${bookmark.length}", bookmark.length <= 5_000)
    }

    private fun payload(items: String) = """{"version":1,"kind":"reel","code":"ExampleCode","items":[$items]}"""
}
