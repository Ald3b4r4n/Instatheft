package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XParserTest {

    private val video = """{"__typename":"Tweet","created_at":"2022-10-26T18:45:58.000Z","id_str":"1585341984679469056",
        "text":"oi &amp; tchau https://t.co/D68z4K2wq7",
        "user":{"screen_name":"elonmusk","profile_image_url_https":"https://pbs.twimg.com/profile_images/1/a_normal.jpg"},
        "mediaDetails":[{"type":"video","media_url_https":"https://pbs.twimg.com/ext_tw_video_thumb/1/pu/img/D.jpg",
        "original_info":{"height":1080,"width":1920},
        "video_info":{"variants":[
          {"content_type":"application/x-mpegURL","url":"https://video.twimg.com/pl/T.m3u8"},
          {"bitrate":256000,"content_type":"video/mp4","url":"https://video.twimg.com/vid/480x270/a.mp4?tag=14"},
          {"bitrate":10368000,"content_type":"video/mp4","url":"https://video.twimg.com/vid/1920x1080/b.mp4?tag=14"},
          {"bitrate":832000,"content_type":"video/mp4","url":"https://video.twimg.com/vid/640x360/c.mp4?tag=14"}]}}]}"""

    @Test fun `le video na maior qualidade, autor e texto`() {
        val post = (XParser.parse(video) as XParser.Result.Found).post
        assertEquals("x:1585341984679469056", post.shortcode)
        assertEquals(Platform.X, post.platform)
        assertEquals("elonmusk", post.ownerUsername)
        assertEquals("https://pbs.twimg.com/profile_images/1/a_200x200.jpg", post.ownerAvatarUrl)
        assertEquals("oi & tchau", post.caption)
        assertEquals(1666809958L, post.takenAt)
        assertEquals("https://x.com/elonmusk/status/1585341984679469056", post.permalink)
        val item = post.items.single()
        assertEquals(MediaType.VIDEO, item.type)
        assertEquals("https://video.twimg.com/vid/1920x1080/b.mp4?tag=14", item.url)
        assertEquals("https://pbs.twimg.com/ext_tw_video_thumb/1/pu/img/D.jpg?name=medium", item.thumbnailUrl)
        assertEquals("elonmusk_x_1585341984679469056.mp4", MediaDownloader.fileName(post, item, 0))
    }

    @Test fun `le fotos e gif e nomeia os arquivos`() {
        val body = """{"id_str":"99","user":{"screen_name":"u"},"text":"https://t.co/a https://t.co/b",
            "mediaDetails":[
              {"type":"photo","media_url_https":"https://pbs.twimg.com/media/A.jpg","original_info":{"width":4096,"height":2048}},
              {"type":"animated_gif","media_url_https":"https://pbs.twimg.com/tweet_video_thumb/G.jpg",
               "video_info":{"variants":[{"bitrate":0,"content_type":"video/mp4","url":"https://video.twimg.com/tweet_video/G.mp4"}]}}]}"""
        val post = (XParser.parse(body) as XParser.Result.Found).post
        assertEquals(null, post.caption)
        assertEquals(listOf(MediaType.IMAGE, MediaType.VIDEO), post.items.map { it.type })
        assertEquals("https://pbs.twimg.com/media/A.jpg?name=orig", post.items[0].url)
        assertEquals("https://video.twimg.com/tweet_video/G.mp4", post.items[1].url)
        assertEquals(
            listOf("u_x_99_1.jpg", "u_x_99_2.mp4"),
            post.items.mapIndexed { i, item -> MediaDownloader.fileName(post, item, i) },
        )
    }

    @Test fun `usa a midia do post citado quando o post nao tem midia`() {
        val body = """{"id_str":"1","user":{"screen_name":"quem_citou"},"text":"olha",
            "quoted_tweet":${video.replace("\n", "")}}"""
        val post = (XParser.parse(body) as XParser.Result.Found).post
        assertEquals("elonmusk", post.ownerUsername)
        assertEquals("x:1585341984679469056", post.shortcode)
    }

    @Test fun `post indisponivel, sem midia ou invalido`() {
        assertEquals(XParser.Result.Unavailable, XParser.parse("""{"__typename":"TweetTombstone","tombstone":{"text":{"text":"x"}}}"""))
        assertEquals(XParser.Result.Unavailable, XParser.parse("{}"))
        assertEquals(XParser.Result.NoMedia, XParser.parse("""{"id_str":"5","text":"só texto","user":{"screen_name":"a"}}"""))
        assertEquals(XParser.Result.Unknown, XParser.parse("<!DOCTYPE html>"))
    }

    @Test fun `tamanho da imagem e token`() {
        assertEquals("https://pbs.twimg.com/media/A?format=png&name=orig", XParser.imageSize("https://pbs.twimg.com/media/A?format=png&name=small", "orig"))
        val token = XParser.token("1585341984679469056")
        assertTrue(token.isNotEmpty() && token.none { it == '.' || it == '0' })
    }
}
