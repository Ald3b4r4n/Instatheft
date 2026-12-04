package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokParserTest {

    private fun page(json: String, id: String = "api-data") =
        """<html><head><script id="$id" type="application/json">$json</script></head></html>"""

    @Test fun `le video, capa, autor e audio da pagina de celular`() {
        val html = page(
            """{"videoDetail":{"statusCode":0,"itemInfo":{"itemStruct":{"id":"6718335390845095173","desc":"oi","createTime":"1564","author":{"uniqueId":"scout2015","avatarMedium":"https://p16/a.jpeg"},"video":{"width":576,"height":1024,"cover":"https://p19/c.image","playAddr":"https://v16-webapp-prime.tiktok.com/video/x/","downloadAddr":""},"music":{"playUrl":"https://v77.tiktokcdn.com/m","coverLarge":"https://p16/m.jpeg"}}}}}""",
        )
        val post = (TikTokParser.parsePage(html, null) as TikTokParser.Result.Found).post
        assertEquals("tiktok:6718335390845095173", post.shortcode)
        assertEquals(Platform.TIKTOK, post.platform)
        assertEquals("scout2015", post.ownerUsername)
        assertEquals("https://www.tiktok.com/@scout2015/video/6718335390845095173", post.permalink)
        assertEquals(listOf(MediaType.VIDEO, MediaType.AUDIO), post.items.map { it.type })
        assertEquals("https://v16-webapp-prime.tiktok.com/video/x/", post.items[0].url)
        assertEquals("https://p19/c.image", post.items[0].thumbnailUrl)
        assertEquals(1564L, post.takenAt)
    }

    @Test fun `le postagem de fotos da pagina de computador`() {
        val html = page(
            """{"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{"id":"7300","author":{"uniqueId":"u"},"imagePost":{"images":[{"imageURL":{"urlList":["https://p/1.jpeg"]},"imageWidth":1080,"imageHeight":1440},{"imageURL":{"urlList":["https://p/2.jpeg"]}}]},"video":{"cover":"https://p/c"},"music":{"playUrl":"https://m/a.mp3"}}}}}}""",
            id = "__UNIVERSAL_DATA_FOR_REHYDRATION__",
        )
        val post = (TikTokParser.parsePage(html, null) as TikTokParser.Result.Found).post
        assertEquals(listOf(MediaType.IMAGE, MediaType.IMAGE, MediaType.AUDIO), post.items.map { it.type })
        assertEquals("https://www.tiktok.com/@u/photo/7300", post.permalink)
        assertEquals(
            listOf("u_tiktok_7300_1.jpeg", "u_tiktok_7300_2.jpeg", "u_tiktok_7300_audio.mp3").map { it.replace(".jpeg", ".jpg") },
            post.items.mapIndexed { i, item -> MediaDownloader.fileName(post, item, i) },
        )
    }

    @Test fun `status de erro e verificacao anti-robo`() {
        assertEquals(TikTokParser.Result.Status(10204), TikTokParser.parsePage(page("""{"videoDetail":{"statusCode":10204}}"""), "1"))
        assertEquals(
            TikTokParser.Result.Status(TikTokParser.STATUS_PRIVATE),
            TikTokParser.parsePage(page("""{"videoDetail":{"statusCode":10222}}"""), "1"),
        )
        assertEquals(TikTokParser.Result.Blocked, TikTokParser.parsePage("""<script id="slardar-config">{"slardarClient": "SlardarWAF"}</script>""", "1"))
        assertTrue(TikTokParser.parsePage("<html></html>", "1") is TikTokParser.Result.Unknown)
    }
}
