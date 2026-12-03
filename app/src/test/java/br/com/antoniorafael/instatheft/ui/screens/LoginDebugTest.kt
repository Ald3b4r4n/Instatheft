package br.com.antoniorafael.instatheft.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LoginDebugTest {

    @Test fun `remove parametros de urls`() {
        assertEquals(
            "erro em https://www.instagram.com/api/v1/web/accounts/login/ajax/?… agora",
            sanitizeDebugText("erro em https://www.instagram.com/api/v1/web/accounts/login/ajax/?token=abc&x=1 agora"),
        )
    }

    @Test fun `esconde tokens longos e corta textos grandes`() {
        val token = "AbCdEfGhIjKlMnOpQrStUvWxYz0123456789AbCdEfGhIjKlMnOp"
        assertFalse(sanitizeDebugText("sessao $token fim").contains(token))
        assertEquals(301, sanitizeDebugText("a ".repeat(400)).length)
    }
}
