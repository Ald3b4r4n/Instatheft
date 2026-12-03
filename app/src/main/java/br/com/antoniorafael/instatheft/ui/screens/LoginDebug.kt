package br.com.antoniorafael.instatheft.ui.screens

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Registro de depuração da tela de login, para o usuário copiar e mandar ao desenvolvedor.
 *
 * Nunca entra: senha, valores de cookies, parâmetros de URL (podem levar tokens) nem corpo
 * das requisições. URLs viram só host + caminho; das respostas do Instagram ficam apenas
 * campos de status conhecidos (ver [DEBUG_HOOK_JS]).
 */
object LoginDebugLog {
    private const val MAX_LINES = 400
    private var start = SystemClock.elapsedRealtime()

    val lines = mutableStateListOf<String>()

    /** Captura das respostas de login (injeta [DEBUG_HOOK_JS]); desligada por padrão. */
    var captureResponses by mutableStateOf(false)

    fun add(message: String) {
        val t = (SystemClock.elapsedRealtime() - start) / 100 / 10.0
        lines.add("+${t}s ${sanitizeDebugText(message)}")
        while (lines.size > MAX_LINES) lines.removeAt(0)
    }

    fun clear() {
        lines.clear()
        start = SystemClock.elapsedRealtime()
    }

    fun text(): String = lines.joinToString("\n")

}

/** Remove parâmetros de URLs, esconde tokens longos e corta textos grandes (mensagens de console). */
internal fun sanitizeDebugText(text: String): String =
    text.replace(Regex("""(https?://[^\s?#"']+)[?#][^\s"']*"""), "$1?…")
        .replace(Regex("""[A-Za-z0-9%_\-]{48,}"""), "[…]")
        .let { if (it.length > 300) it.take(300) + "…" else it }

/**
 * Observa (sem alterar) as chamadas de login da página: para URLs de login/autenticação,
 * registra método, status HTTP e só estes campos da resposta JSON. Sai pelo console com o
 * prefixo [instatheft], lido em WebChromeClient.onConsoleMessage.
 */
internal const val DEBUG_HOOK_JS = """
(function () {
  if (window.__instatheftDebug) return;
  window.__instatheftDebug = true;
  var KEYS = ['status', 'authenticated', 'user', 'message', 'error_type', 'two_factor_required',
              'checkpoint_url', 'lock', 'spam', 'error_title', 'showAccountRecoveryModal', 'invalid_credentials'];
  function interesting(u) { return /login|auth|challenge|checkpoint|captcha|bloks|two_factor|onetap/i.test(u || ''); }
  function where(u) { try { var x = new URL(u, location.href); return x.host + x.pathname; } catch (e) { return '?'; } }
  function summary(t) {
    if (!t) return '';
    var out = [];
    KEYS.forEach(function (k) {
      var m = new RegExp('"' + k + '"\\s*:\\s*("([^"]{0,100})"|true|false|null|-?\\d+)').exec(t);
      if (m) out.push(k + '=' + (m[2] !== undefined ? m[2] : m[1]));
    });
    return out.join(' ');
  }
  function log(kind, u, status, t) {
    console.info('[instatheft] ' + kind + ' ' + status + ' ' + where(u) + ' ' + summary(t));
  }
  var of = window.fetch;
  if (of) {
    window.fetch = function (input, init) {
      var u = (typeof input === 'string') ? input : (input && input.url);
      var m = (init && init.method) || (input && input.method) || 'GET';
      var p = of.apply(this, arguments);
      if (interesting(u)) {
        p.then(function (r) {
          r.clone().text().then(function (t) { log('fetch ' + m, u, r.status, t); },
                                function () { log('fetch ' + m, u, r.status, ''); });
        }, function () { log('fetch ' + m, u, 'ERR', ''); });
      }
      return p;
    };
  }
  var oo = XMLHttpRequest.prototype.open, os = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function (m, u) { this.__it = [m, u]; return oo.apply(this, arguments); };
  XMLHttpRequest.prototype.send = function () {
    var x = this;
    if (x.__it && interesting(x.__it[1])) {
      x.addEventListener('loadend', function () {
        var t = '';
        try { if (x.responseType === '' || x.responseType === 'text') t = x.responseText; } catch (e) {}
        log('xhr ' + x.__it[0], x.__it[1], x.status, t);
      });
    }
    return os.apply(this, arguments);
  };
  console.info('[instatheft] captura de respostas ativa em ' + location.host + location.pathname);
})();
"""
