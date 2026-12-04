package br.com.antoniorafael.instatheft.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstagramEmailLinkTest {
    @Test
    fun `accepts instagram links even inside text`() {
        assertEquals(
            "https://www.instagram.com/_n/emaillogin?uid=abc&token=xyz",
            InstagramEmailLink.parse("Log in as you: https://www.instagram.com/_n/emaillogin?uid=abc&token=xyz."),
        )
        assertEquals("https://instagram.com/accounts/", InstagramEmailLink.parse("  https://instagram.com/accounts/  "))
    }

    @Test
    fun `unwraps gmail redirect`() {
        assertEquals(
            "https://www.instagram.com/_n/emaillogin?uid=abc",
            InstagramEmailLink.parse("https://www.google.com/url?q=https://www.instagram.com/_n/emaillogin?uid%3Dabc&sa=D"),
        )
    }

    @Test
    fun `rejects other sites and insecure links`() {
        assertNull(InstagramEmailLink.parse("https://instagram.com.example.test/login"))
        assertNull(InstagramEmailLink.parse("http://www.instagram.com/_n/emaillogin"))
        assertNull(InstagramEmailLink.parse("https://user:pass@www.instagram.com/"))
        assertNull(InstagramEmailLink.parse("https://www.google.com/url?q=https://evil.test/"))
        assertNull(InstagramEmailLink.parse(""))
        assertNull(InstagramEmailLink.parse(null))
    }
}
