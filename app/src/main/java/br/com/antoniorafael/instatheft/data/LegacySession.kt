package br.com.antoniorafael.instatheft.data

import android.content.Context
import android.webkit.CookieManager

/**
 * Até a 1.6.0 havia login no Instagram (WebView ou importação do `sessionid`). O Instagram
 * bloqueia login em navegadores embutidos, então o recurso saiu. Aqui apagamos, uma vez, os
 * cookies de sessão que tenham ficado guardados da versão antiga. Só os do Instagram: o
 * WhatsApp Web usa outro perfil de WebView e não é afetado.
 */
object LegacySession {

    private const val BASE_URL = "https://www.instagram.com"

    /** Roda uma vez por instalação (a WebView é cara de iniciar). */
    fun clearOnce(context: Context) {
        val prefs = context.getSharedPreferences("legacy", Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY, false)) return
        runCatching { clear() }
        prefs.edit().putBoolean(KEY, true).apply()
    }

    private const val KEY = "instagram_session_cleared"

    private fun clear() {
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
        val raw = manager.getCookie(BASE_URL) ?: return
        val names = raw.split(';').mapNotNull { it.substringBefore('=', "").trim().takeIf(String::isNotEmpty) }
        if (names.isEmpty()) return
        for (name in names) {
            for (domain in listOf("Domain=.instagram.com; ", "")) {
                manager.setCookie(BASE_URL, "$name=; ${domain}Path=/; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT")
            }
        }
        manager.flush()
    }
}
