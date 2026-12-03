package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test fun parse() {
        assertEquals(SemVer(1, 2, 3), SemVer.parse("v1.2.3"))
        assertEquals(SemVer(1, 0, 0), SemVer.parse("1.0.0-debug"))
        assertEquals(SemVer(2, 1, 0), SemVer.parse("2.1"))
        assertNull(SemVer.parse("latest"))
        assertNull(SemVer.parse(null))
    }

    @Test fun ordem() {
        assertTrue(SemVer.parse("1.10.0")!! > SemVer.parse("1.9.9")!!)
        assertTrue(SemVer.parse("v2.0.0")!! > SemVer.parse("1.99.99")!!)
    }

    @Test fun `nome de arquivo do download`() {
        val post = InstagramPost("ABC", "na.sa", items = listOf(
            MediaItem(MediaType.IMAGE, "https://x/a.webp?x=1", ""),
            MediaItem(MediaType.VIDEO, "https://x/b.mp4", ""),
        ))
        assertEquals("na.sa_ABC_1.webp", MediaDownloader.fileName(post, post.items[0], 0))
        assertEquals("na.sa_ABC_2.mp4", MediaDownloader.fileName(post, post.items[1], 1))
    }
}
