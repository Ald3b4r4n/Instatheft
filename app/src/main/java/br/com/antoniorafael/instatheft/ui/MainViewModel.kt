package br.com.antoniorafael.instatheft.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.antoniorafael.instatheft.BuildConfig
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.DownloadState
import br.com.antoniorafael.instatheft.data.ExtractionException
import br.com.antoniorafael.instatheft.data.HistoryEntry
import br.com.antoniorafael.instatheft.data.InstagramBrowserImport
import br.com.antoniorafael.instatheft.data.InstagramPost
import br.com.antoniorafael.instatheft.data.InstagramUrl
import br.com.antoniorafael.instatheft.data.MediaItem
import br.com.antoniorafael.instatheft.data.ReleaseInfo
import br.com.antoniorafael.instatheft.data.SemVer
import br.com.antoniorafael.instatheft.data.TikTokUrl
import br.com.antoniorafael.instatheft.data.XUrl
import br.com.antoniorafael.instatheft.data.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppTab { HOME, STATUS, HISTORY, ABOUT }

data class HomeUiState(
    val input: String = "",
    val loading: Boolean = false,
    val post: InstagramPost? = null,
    val error: ExtractionException.Reason? = null,
    /** Detalhe técnico curto do erro (ex.: "HTTP 403"), útil para relatar problemas. */
    val errorDetail: String? = null,
    val fromInstagramBrowser: Boolean = false,
    /** Estado de download por URL de mídia. */
    val downloads: Map<String, DownloadState> = emptyMap(),
    /** Mídias sendo copiadas para a área de transferência (por URL). */
    val copying: Set<String> = emptySet(),
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data object Failed : UpdateUiState
}

data class UiMessage(@StringRes val text: Int, val arg: Any? = null)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as InstatheftApp

    private val _tab = MutableStateFlow(AppTab.HOME)
    val tab: StateFlow<AppTab> = _tab.asStateFlow()

    private val _home = MutableStateFlow(HomeUiState())
    val home: StateFlow<HomeUiState> = _home.asStateFlow()

    private val _update = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val update: StateFlow<UpdateUiState> = _update.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val history: StateFlow<List<HistoryEntry>> = app.preferences.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val themeMode: StateFlow<ThemeMode> = app.preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    private var fetchJob: Job? = null
    private var pollJob: Job? = null
    private val activeDownloads = mutableMapOf<Long, String>() // downloadId -> url

    init {
        // Limpa o que tiver sobrado do login antigo do Instagram (removido na 1.7.0).
        viewModelScope.launch {
            br.com.antoniorafael.instatheft.data.LegacySession.clearOnce(app)
            app.preferences.clearLegacyInstagramUsername()
        }
        // Verificação silenciosa: só mostra algo se houver versão nova.
        checkForUpdates(silent = true)
    }

    // ------------------------------------------------------------------ navegação

    fun selectTab(tab: AppTab) {
        _tab.value = tab
    }

    // ------------------------------------------------------------------ busca

    fun onInputChange(value: String) {
        _home.update { it.copy(input = value, error = null) }
    }

    /** Texto recebido via "Compartilhar" ou link aberto com o app. */
    fun onSharedText(text: String?) {
        val link = XUrl.extractLink(text) ?: TikTokUrl.extractLink(text) ?: InstagramUrl.extractLink(text) ?: return
        _tab.value = AppTab.HOME
        _home.update { it.copy(input = link, error = null) }
        fetch()
    }

    /** Áudios recebidos via "Compartilhar" (ex.: mensagem de voz do WhatsApp): salva direto em Música. */
    fun onSharedAudio(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var saved = 0
            for (uri in uris) {
                try {
                    app.whatsAppAudios.saveShared(uri)
                    saved++
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Sem acesso, sem espaço ou não é áudio: conta como falha no aviso.
                }
            }
            // Ao abrir pelo "Compartilhar", o salvamento pode terminar antes de a tela existir.
            _messages.subscriptionCount.first { it > 0 }
            _messages.emit(
                when {
                    saved == 0 -> UiMessage(R.string.msg_audio_failed)
                    uris.size == 1 -> UiMessage(R.string.msg_audio_saved)
                    else -> UiMessage(R.string.msg_audios_saved, "$saved/${uris.size}")
                },
            )
        }
    }

    fun onInstagramBrowserMedia(payload: String?) {
        val post = InstagramBrowserImport.parse(payload)
        _tab.value = AppTab.HOME
        fetchJob?.cancel()
        _home.update { state ->
            HomeUiState(
                input = post?.permalink.orEmpty(),
                post = post,
                error = if (post == null) ExtractionException.Reason.INSTAGRAM_BROWSER_IMPORT else null,
                fromInstagramBrowser = post != null,
                downloads = state.downloads,
            )
        }
    }

    fun openFromHistory(entry: HistoryEntry) {
        _tab.value = AppTab.HOME
        val link = entry.link
            ?: if (entry.isProfile && entry.ownerUsername != null) InstagramUrl.profileUrl(entry.ownerUsername)
            else "https://www.instagram.com/p/${entry.shortcode}/"
        _home.update { it.copy(input = link, error = null) }
        fetch()
    }

    fun clear() {
        fetchJob?.cancel()
        _home.update { HomeUiState(downloads = it.downloads) }
    }

    fun fetch() {
        val tiktok = TikTokUrl.parse(_home.value.input)
        if (tiktok != TikTokUrl.Parsed.Invalid) return fetchTikTok(tiktok)
        XUrl.parse(_home.value.input)?.let { return fetchOther { app.x.fetch(it) } }
        val parsed = InstagramUrl.parse(_home.value.input)
        val shortcode = when (parsed) {
            is InstagramUrl.Parsed.Post -> parsed.shortcode
            is InstagramUrl.Parsed.Profile -> null
            is InstagramUrl.Parsed.Story -> return fail(ExtractionException.Reason.STORY_UNSUPPORTED)
            InstagramUrl.Parsed.Invalid -> return fail(ExtractionException.Reason.INVALID_LINK)
        }
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _home.update { HomeUiState(input = it.input, loading = true, downloads = it.downloads) }
            try {
                val post = if (parsed is InstagramUrl.Parsed.Profile) {
                    app.extractor.fetchProfile(parsed.username)
                } else {
                    app.extractor.fetch(requireNotNull(shortcode))
                }
                _home.update { it.copy(loading = false, post = post) }
                app.preferences.addToHistory(post)
            } catch (e: ExtractionException) {
                fail(e.reason, e.message?.takeUnless { it == e.reason.name })
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(ExtractionException.Reason.NETWORK, e.javaClass.simpleName)
            }
        }
    }

    private fun fetchTikTok(parsed: TikTokUrl.Parsed) = fetchOther { app.tiktok.fetch(parsed) }

    /** Busca em outra rede (TikTok, X) e mostra o resultado como um post. */
    private fun fetchOther(load: suspend () -> InstagramPost) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _home.update { HomeUiState(input = it.input, loading = true, downloads = it.downloads) }
            try {
                val post = load()
                _home.update { it.copy(loading = false, post = post) }
                app.preferences.addToHistory(post)
            } catch (e: ExtractionException) {
                fail(e.reason, e.message?.takeUnless { it == e.reason.name })
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(ExtractionException.Reason.NETWORK, e.javaClass.simpleName)
            }
        }
    }

    private fun fail(reason: ExtractionException.Reason, detail: String? = null) {
        _home.update { it.copy(loading = false, error = reason, errorDetail = detail) }
    }

    // ------------------------------------------------------------------ downloads

    fun download(item: MediaItem) {
        val post = _home.value.post ?: return
        val state = _home.value.downloads[item.url]
        if (state is DownloadState.Queued || state is DownloadState.Running) return
        try {
            val id = app.downloader.enqueue(post, item, post.items.indexOf(item))
            activeDownloads[id] = item.url
            setDownloadState(item.url, DownloadState.Queued)
            startPolling()
        } catch (e: Exception) {
            setDownloadState(item.url, DownloadState.Failed)
            _messages.tryEmit(UiMessage(R.string.msg_download_failed))
        }
    }

    /** Copia a foto ou o vídeo para a área de transferência, para colar em outro app. */
    fun copy(item: MediaItem) {
        val post = _home.value.post ?: return
        if (item.url in _home.value.copying) return
        _home.update { it.copy(copying = it.copying + item.url) }
        viewModelScope.launch {
            try {
                app.clipboard.copy(post, item, post.items.indexOf(item))
                _messages.tryEmit(UiMessage(R.string.msg_copied))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _messages.tryEmit(UiMessage(R.string.msg_copy_failed))
            } finally {
                _home.update { it.copy(copying = it.copying - item.url) }
            }
        }
    }

    fun downloadAll() {
        val post = _home.value.post ?: return
        val pending = post.items.filter {
            val s = _home.value.downloads[it.url]
            s == null || s is DownloadState.Idle || s is DownloadState.Failed
        }
        pending.forEach(::download)
        if (pending.isNotEmpty()) _messages.tryEmit(UiMessage(R.string.msg_downloads_started, pending.size))
    }

    private fun setDownloadState(url: String, state: DownloadState) {
        _home.update { it.copy(downloads = it.downloads + (url to state)) }
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive && activeDownloads.isNotEmpty()) {
                val states = runCatching { app.downloader.query(activeDownloads.keys) }.getOrDefault(emptyMap())
                states.forEach { (id, state) ->
                    val url = activeDownloads[id] ?: return@forEach
                    setDownloadState(url, state)
                    if (state is DownloadState.Done || state is DownloadState.Failed) {
                        activeDownloads.remove(id)
                        if (state is DownloadState.Done && activeDownloads.isEmpty()) {
                            _messages.tryEmit(UiMessage(R.string.msg_saved_to_gallery))
                        }
                    }
                }
                delay(500)
            }
        }
    }

    // ------------------------------------------------------------------ histórico e tema

    fun removeFromHistory(entry: HistoryEntry) = viewModelScope.launch {
        app.preferences.removeFromHistory(entry.shortcode)
    }

    fun clearHistory() = viewModelScope.launch { app.preferences.clearHistory() }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { app.preferences.setThemeMode(mode) }

    // ------------------------------------------------------------------ atualizações

    fun checkForUpdates(silent: Boolean = false) {
        if (_update.value is UpdateUiState.Checking) return
        viewModelScope.launch {
            if (!silent) _update.value = UpdateUiState.Checking
            val current = SemVer.parse(BuildConfig.VERSION_NAME)
            val latest = runCatching { app.updateChecker.latest() }.getOrNull()
            _update.value = when {
                latest != null && current != null && latest.version > current -> UpdateUiState.Available(latest)
                silent -> UpdateUiState.Idle
                latest == null -> UpdateUiState.Failed
                else -> UpdateUiState.UpToDate
            }
        }
    }
}
