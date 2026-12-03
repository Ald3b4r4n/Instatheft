package br.com.antoniorafael.instatheft.ui.screens

import br.com.antoniorafael.instatheft.data.InstagramSession
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginNavigationTest {

    @Test fun `permite paginas do instagram e facebook`() {
        assertEquals(LoginNavigation.Allow, LoginNavigation.resolve("https://www.instagram.com/accounts/login/?next=%2F"))
        assertEquals(LoginNavigation.Allow, LoginNavigation.resolve("https://instagram.com/challenge/"))
        assertEquals(LoginNavigation.Allow, LoginNavigation.resolve("https://m.facebook.com/login.php?x={a|b}"))
    }

    @Test fun `bloqueia outros sites e imitacoes de dominio`() {
        assertEquals(LoginNavigation.Block, LoginNavigation.resolve("https://example.com/"))
        assertEquals(LoginNavigation.Block, LoginNavigation.resolve("https://evilinstagram.com/login"))
        assertEquals(LoginNavigation.Block, LoginNavigation.resolve("https://instagram.com.evil.net/"))
    }

    @Test fun `intent com reserva do instagram vira navegacao web`() {
        val url = "intent://applink.instagram.com/?ig_mid=03708CF1&utm_source=instagramweb" +
            "#Intent;scheme=https;package=com.instagram.android;" +
            "S.browser_fallback_url=https%3A%2F%2Fwww.instagram.com%2Faccounts%2Flogin%2F%3Fsource%3Dapplink;end"
        assertEquals(
            LoginNavigation.Redirect("https://www.instagram.com/accounts/login/?source=applink"),
            LoginNavigation.resolve(url),
        )
    }

    @Test fun `intent com reserva para a loja volta ao formulario`() {
        val url = "intent://applink.instagram.com/?ig_mid=1#Intent;scheme=https;" +
            "S.browser_fallback_url=https%3A%2F%2Fplay.google.com%2Fstore%2Fapps%2Fdetails%3Fid%3Dcom.instagram.android;end"
        assertEquals(LoginNavigation.Redirect(InstagramSession.LOGIN_URL), LoginNavigation.resolve(url))
    }

    @Test fun `esquemas de app voltam ao formulario`() {
        assertEquals(LoginNavigation.Redirect(InstagramSession.LOGIN_URL), LoginNavigation.resolve("instagram://user?username=x"))
        assertEquals(LoginNavigation.Redirect(InstagramSession.LOGIN_URL), LoginNavigation.resolve("intent://applink.instagram.com/?a=1"))
    }

    @Test fun `diagnostico mostra host e caminho sem query`() {
        assertEquals("www.instagram.com/accounts/onetap/", LoginNavigation.describe("https://www.instagram.com/accounts/onetap/?next=%2F&token=abc#x"))
        assertEquals("www.instagram.com/", LoginNavigation.describe("https://www.instagram.com"))
        assertEquals("www.instagram.com/a", LoginNavigation.describe("https://www.instagram.com:443/a"))
        assertEquals("about:", LoginNavigation.describe("about:blank"))
    }
}
