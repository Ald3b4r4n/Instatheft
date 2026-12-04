package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures sintéticas com o mesmo formato das respostas públicas do Instagram. */
class MediaParserTest {

    private val graphSidecar = """
        {"data":{"xdt_shortcode_media":{
          "__typename":"XDTGraphSidecar","shortcode":"ABC123def","display_url":"https://cdn.example/cover.jpg",
          "owner":{"username":"nasa","profile_pic_url":"https://cdn.example/avatar.jpg"},
          "taken_at_timestamp":1700000000,
          "edge_media_to_caption":{"edges":[{"node":{"text":"Hello space"}}]},
          "edge_sidecar_to_children":{"edges":[
            {"node":{"__typename":"XDTGraphImage","is_video":false,"display_url":"https://cdn.example/1.jpg",
              "dimensions":{"width":1080,"height":1350},
              "display_resources":[{"src":"https://cdn.example/1_640.jpg","config_width":640,"config_height":800},
                                   {"src":"https://cdn.example/1_1080.jpg","config_width":1080,"config_height":1350}]}},
            {"node":{"__typename":"XDTGraphVideo","is_video":true,"display_url":"https://cdn.example/2.jpg",
              "video_url":"https://cdn.example/2.mp4","dimensions":{"width":1080,"height":1920}}}
          ]}
        }},"status":"ok"}
    """.trimIndent()

    @Test fun `graphql carrossel com foto e video`() {
        val post = MediaParser.parseJson(graphSidecar, "fallback")!!
        assertEquals("ABC123def", post.shortcode)
        assertEquals("nasa", post.ownerUsername)
        assertEquals("Hello space", post.caption)
        assertEquals(1700000000L, post.takenAt)
        assertEquals(2, post.items.size)
        assertEquals(MediaType.IMAGE, post.items[0].type)
        assertEquals("https://cdn.example/1_1080.jpg", post.items[0].url) // maior resolução
        assertEquals(MediaType.VIDEO, post.items[1].type)
        assertEquals("https://cdn.example/2.mp4", post.items[1].url)
        assertEquals("https://cdn.example/2.jpg", post.items[1].thumbnailUrl)
        assertTrue(post.isComplete)
    }

    @Test fun `api v1 com carousel_media`() {
        val body = """
            {"items":[{"code":"XYZ987","pk":"1","media_type":8,"taken_at":1710000000,
              "user":{"username":"natgeo"},"caption":{"text":"Wild"},
              "carousel_media":[
                {"pk":"2","media_type":1,"image_versions2":{"candidates":[
                    {"url":"https://cdn.example/a_small.jpg","width":320,"height":400},
                    {"url":"https://cdn.example/a_big.jpg","width":1080,"height":1350}]}},
                {"pk":"3","media_type":2,"original_width":720,"original_height":1280,
                  "image_versions2":{"candidates":[{"url":"https://cdn.example/b.jpg","width":720,"height":1280}]},
                  "video_versions":[{"type":101,"url":"https://cdn.example/b_low.mp4","width":480,"height":854},
                                    {"type":102,"url":"https://cdn.example/b_hd.mp4","width":720,"height":1280}]}
              ]}]}
        """.trimIndent()
        val post = MediaParser.parseJson(body, "fallback")!!
        assertEquals("XYZ987", post.shortcode)
        assertEquals("natgeo", post.ownerUsername)
        assertEquals("Wild", post.caption)
        assertEquals(listOf(MediaType.IMAGE, MediaType.VIDEO), post.items.map { it.type })
        assertEquals("https://cdn.example/a_big.jpg", post.items[0].url)
        assertEquals("https://cdn.example/b_hd.mp4", post.items[1].url)
        assertEquals("https://cdn.example/b.jpg", post.items[1].thumbnailUrl)
    }

    @Test fun `embed com contextJSON escapado`() {
        val inner = """{"context":{},"gql_data":{"shortcode_media":{"__typename":"GraphImage","shortcode":"EMB1","is_video":false,"display_url":"https://cdn.example/e.jpg?x=1&y=2","owner":{"username":"someone"}}}}"""
        val escaped = inner.replace("\\", "\\\\").replace("\"", "\\\"")
        val html = """<html><script>window.foo = {"contextJSON":"$escaped","other":1};</script></html>"""
        val post = MediaParser.parseEmbedHtml(html, "EMB1")!!
        assertEquals("someone", post.ownerUsername)
        assertEquals("https://cdn.example/e.jpg?x=1&y=2", post.items.single().url)
    }

    @Test fun `embed de video sem url fica incompleto`() {
        val inner = """{"gql_data":{"shortcode_media":{"__typename":"GraphVideo","shortcode":"VID1","is_video":true,"display_url":"https://cdn.example/v.jpg"}}}"""
        val escaped = inner.replace("\"", "\\\"")
        val post = MediaParser.parseEmbedHtml("""{"contextJSON":"$escaped"}""", "VID1")!!
        assertFalse(post.isComplete)
        assertTrue(post.onlyDownloadable().items.isEmpty())
    }

    @Test fun `embed so com tag de imagem`() {
        val html = """<div><span class="UsernameText">artista</span><img class="EmbeddedMediaImage" alt="x" src="https://cdn.example/i.jpg?a=1&amp;b=2"></div>"""
        val post = MediaParser.parseEmbedHtml(html, "IMG1")!!
        assertEquals("artista", post.ownerUsername)
        assertEquals("https://cdn.example/i.jpg?a=1&b=2", post.items.single().url)
    }

    @Test fun `respostas sem midia devolvem null`() {
        assertNull(MediaParser.parseJson("""{"data":{"xdt_shortcode_media":null}}""", "x"))
        assertNull(MediaParser.parseJson("not json", "x"))
        assertNull(MediaParser.parseEmbedHtml("<html></html>", "x"))
    }

    @Test fun `objeto balanceado respeita chaves dentro de strings`() {
        val text = """xx {"a":"}{","b":{"c":1}} yy"""
        assertEquals("""{"a":"}{","b":{"c":1}}""", MediaParser.extractBalancedObject(text, text.indexOf('{')))
        assertNotNull(MediaParser.extractJsonStringValue("""k: "a\"b" """, "k:"))
    }

    @Test fun `pagina publica do post traz o video de Reel com musica protegida`() {
        // Outro post (sugestão) aparece antes; o parser precisa escolher o do link.
        val other = """{"require":[{"code":"OUTRO123456","pk":"1","video_versions":[{"type":101,"url":"https://cdn/outro.mp4"}]}]}"""
        val target = """{"require":[[{"__bbox":{"result":{"data":{"xig_polaris_media":{"if_not_gated_logged_out":{""" +
            """"code":"DgiB_GtxOX0","pk":"4044804149916001780","media_type":2,"taken_at":1796398205,""" +
            """"original_width":720,"original_height":1280,"user":{"username":"estive.ansioso","profile_pic_url":"https://cdn/a.jpg"},""" +
            """"caption":{"text":"oi"},"image_versions2":{"candidates":[{"width":640,"height":1136,"url":"https://cdn/capa.jpg"}]},""" +
            """"video_versions":[{"type":101,"url":"https://cdn/reel.mp4"}]}}}}}}]]}"""
        val html = """<html><script type="application/json" data-sjs>$other</script>""" +
            """<script type="application/json" nonce="x" data-sjs>{"sem":"midia","code":"DgiB_GtxOX0"}</script>""" +
            """<script type="application/json" data-sjs>$target</script></html>"""
        val post = MediaParser.parsePostPage(html, "DgiB_GtxOX0")!!
        assertEquals("DgiB_GtxOX0", post.shortcode)
        assertEquals("estive.ansioso", post.ownerUsername)
        assertEquals(1796398205L, post.takenAt)
        val item = post.items.single()
        assertEquals(MediaType.VIDEO, item.type)
        assertEquals("https://cdn/reel.mp4", item.url)
        assertEquals("https://cdn/capa.jpg", item.thumbnailUrl)
        assertTrue(post.isComplete)
        assertNull(MediaParser.parsePostPage(html, "NAOEXISTE00"))
    }
}
