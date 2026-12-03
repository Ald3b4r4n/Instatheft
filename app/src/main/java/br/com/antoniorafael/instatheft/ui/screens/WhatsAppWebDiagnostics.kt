package br.com.antoniorafael.instatheft.ui.screens

import android.os.SystemClock
import androidx.compose.runtime.mutableStateListOf

internal const val WHATSAPP_DIAGNOSTIC_BRIDGE = "InstatheftDiagnostics"

internal class WhatsAppWebDiagnostics {
    private val lines = mutableStateListOf<String>()
    private var started = SystemClock.elapsedRealtime()
    private var lastEvent: String? = null

    fun reset() {
        lines.clear()
        lastEvent = null
        started = SystemClock.elapsedRealtime()
    }

    fun record(event: String) {
        if (event == lastEvent) return
        lastEvent = event
        val elapsed = SystemClock.elapsedRealtime() - started
        if (lines.size == 120) lines.removeAt(0)
        lines.add("+$elapsed ms $event")
    }

    fun recordBrowserEvent(event: String) {
        safeWhatsAppBrowserEvent(event)?.let { record("web $it") }
    }

    fun text(): String = lines.joinToString("\n")
}

private val browserEvents = setOf(
    "page visible", "page hidden", "network online", "network offline",
    "credential API present", "credential API absent", "IndexedDB present", "IndexedDB absent",
    "JavaScript error", "rejection not allowed", "rejection security", "rejection network",
    "rejection invalid state", "rejection other",
    "timers stopped 3-10 s", "timers stopped 10-60 s", "timers stopped over 60 s",
)

/** Faixa de tempo, sem valores exatos, para o log. */
internal fun gapLabel(millis: Long): String = when {
    millis < 10_000 -> "3-10 s"
    millis < 60_000 -> "10-60 s"
    else -> "over 60 s"
}

internal fun safeWhatsAppBrowserEvent(event: String): String? = event.takeIf { it in browserEvents }

internal fun whatsappConsoleCategory(message: String): String? {
    val text = message.lowercase()
    return when {
        listOf("webauthn", "passkey", "publickeycredential", "credentials.get").any(text::contains) -> "credential API"
        listOf("indexeddb", "quotaexceeded", "storage access").any(text::contains) -> "storage"
        listOf("websocket", "wss://").any(text::contains) -> "WebSocket"
        listOf("net::err_", "failed to fetch", "networkerror").any(text::contains) -> "network"
        else -> null
    }
}

// Forward only fixed event labels. Leave browser APIs, requests, and page contents untouched.
internal const val WHATSAPP_DIAGNOSTIC_SCRIPT = """
(() => {
    if (window.top !== window || window.__instatheftDiagnostics) return;
    const bridge = window.InstatheftDiagnostics;
    if (!bridge) return;
    window.__instatheftDiagnostics = true;
    const send = label => bridge.postMessage(label);
    const visibility = () => send(document.hidden ? 'page hidden' : 'page visible');
    const connectivity = () => send(navigator.onLine ? 'network online' : 'network offline');
    visibility();
    connectivity();
    send(window.PublicKeyCredential && navigator.credentials ? 'credential API present' : 'credential API absent');
    send(window.indexedDB ? 'IndexedDB present' : 'IndexedDB absent');
    document.addEventListener('visibilitychange', visibility);
    // Detecta se a página ficou parada (app congelado em segundo plano): o relógio anda, os timers não.
    let lastTick = Date.now();
    setInterval(() => {
        const now = Date.now();
        const gap = now - lastTick;
        lastTick = now;
        if (gap > 60000) send('timers stopped over 60 s');
        else if (gap > 10000) send('timers stopped 10-60 s');
        else if (gap > 3000) send('timers stopped 3-10 s');
    }, 1000);
    window.addEventListener('online', connectivity);
    window.addEventListener('offline', connectivity);
    window.addEventListener('error', event => {
        if (event instanceof ErrorEvent) send('JavaScript error');
    });
    window.addEventListener('unhandledrejection', event => {
        switch (event.reason?.name) {
            case 'NotAllowedError': send('rejection not allowed'); break;
            case 'SecurityError': send('rejection security'); break;
            case 'NetworkError': send('rejection network'); break;
            case 'InvalidStateError': send('rejection invalid state'); break;
            default: send('rejection other');
        }
    });
})();
"""
