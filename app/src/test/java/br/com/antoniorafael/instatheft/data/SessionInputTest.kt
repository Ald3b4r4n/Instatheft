package br.com.antoniorafael.instatheft.data

import br.com.antoniorafael.instatheft.data.InstagramSession.Companion.ParsedSession
import br.com.antoniorafael.instatheft.data.InstagramSession.Companion.parseSessionInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Valores sintéticos: nenhum é uma sessão real. */
class SessionInputTest {

    private val value = "1234567890%3AAbCdEfGhIjKlMn%3A12%3AAYfakefakefake"

    @Test fun `valor puro codificado`() {
        assertEquals(ParsedSession(value, "1234567890"), parseSessionInput(value))
    }

    @Test fun `valor decodificado com dois pontos`() {
        assertEquals(ParsedSession(value, "1234567890"), parseSessionInput("1234567890:AbCdEfGhIjKlMn:12:AYfakefakefake"))
    }

    @Test fun `linha de cookies e aspas`() {
        assertEquals(ParsedSession(value, "1234567890"), parseSessionInput("csrftoken=x; sessionid=$value; ds_user_id=1234567890"))
        assertEquals(ParsedSession(value, "1234567890"), parseSessionInput("  \"$value\"  "))
    }

    @Test fun `rejeita entradas invalidas`() {
        assertNull(parseSessionInput(""))
        assertNull(parseSessionInput("minha senha"))
        assertNull(parseSessionInput("abc%3Adef%3Aghijklmnopqrstuv"))
        assertNull(parseSessionInput("123%3Acurto"))
        assertNull(parseSessionInput("csrftoken=x; ds_user_id=1"))
    }

    @Test fun `le cookies`() {
        assertEquals(mapOf("a" to "1", "b" to "x=y"), InstagramSession.parseCookies("a=1; b=x=y; lixo"))
    }
}
