package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstagramLoginDiagnosticsTest {
    @Test
    fun `summarizes login routes and strips both path details and queries`() {
        assertEquals("Instagram sign-in", instagramLoginRoute("https://www.instagram.com/accounts/login/?next=private"))
        assertEquals("Instagram verification", instagramLoginRoute("https://www.instagram.com/accounts/login/two_step_verification/?code=1234"))
        assertEquals("Instagram post", instagramLoginRoute("https://www.instagram.com/p/PrivateCode/"))
        assertEquals("Instagram account settings", instagramLoginRoute("https://www.instagram.com/accounts/edit/"))
        assertEquals("external destination", instagramLoginRoute("https://instagram.com.example.test/private"))
        assertEquals("open native app", instagramLoginRoute("intent://login#Intent;token=private;end"))
    }

    @Test
    fun `records only fixed HTTP labels with an actual status code`() {
        assertEquals("POST sign-in HTTP 200", instagramAuthHttpEvent("sign-in", "POST", 200, false))
        assertEquals("GET verification HTTP 302 redirect", instagramAuthHttpEvent("verification", "GET", 302, true))
        assertNull(instagramAuthHttpEvent("username", "POST", 200, false))
        assertNull(instagramAuthHttpEvent("sign-in", "untrusted", 200, false))
        assertNull(instagramAuthHttpEvent("sign-in", "POST", 999, false))
    }

    @Test
    fun `keeps only plain import trace entries`() {
        assertEquals("import: api status 200", instagramImportTrace("api status 200"))
        assertEquals("import: api media type 2 videos 3 images 8 dash", instagramImportTrace("api media type 2 videos 3 images 8 dash"))
        assertEquals("import: video rejected extension", instagramImportTrace("video rejected extension"))
        assertNull(instagramImportTrace("video https://scontent.cdninstagram.com/x.mp4"))
        assertNull(instagramImportTrace("api id 4044804149916001780 status 200"))
        assertNull(instagramImportTrace("cookie sessionid"))
        assertNull(instagramImportTrace(null))
    }
}
