package br.com.antoniorafael.instatheft.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.antoniorafael.instatheft.BuildConfig
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.DownloadState
import br.com.antoniorafael.instatheft.data.ExtractionException
import br.com.antoniorafael.instatheft.data.HistoryEntry
import br.com.antoniorafael.instatheft.data.InstagramPost
import br.com.antoniorafael.instatheft.data.InstagramUrl
import br.com.antoniorafael.instatheft.data.MediaItem
import br.com.antoniorafael.instatheft.data.ReleaseInfo
import br.com.antoniorafael.instatheft.data.SemVer
import br.com.antoniorafael.instatheft.data.SessionState
import br.com.antoniorafael.instatheft.data.TikTokUrl
import br.com.antoniorafael.instatheft.data.XUrl
import kotlinx.coroutines.flow.first
import br.com.antoniorafael.instatheft.data.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** Estado de download por URL de mídia. */
    val downloads: Map<String, DownloadState> = emptyMap(),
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

    val session: StateFlow<SessionState> = app.session.state
    val sessionUserAgent: String get() = app.session.userAgent

    private val _showLogin = MutableStateFlow(false)
    val showLogin: StateFlow<Boolean> = _showLogin.asStateFlow()

    private var fetchJob: Job? = null
    private var pollJob: Job? = null
    private val activeDownloads = mutableMapOf<Long, String>() // downloadId -> url

    init {
        viewModelScope.launch {
            app.session.refresh(app.preferences.instagramUsername.first())
        }
        // Verificação silenciosa: só mostra algo se houver versão nova.
        checkForUpdates(silent = true)
    }

    // ------------------------------------------------------------------ conta do Instagram

    fun openLogin() {
        viewModelScope.launch {
            // Sessão expirada: limpa os cookies velhos para o Instagram mostrar a tela de login.
            if (_home.value.error == ExtractionException.Reason.SESSION_EXPIRED) app.session.logout()
            _showLogin.value = true
        }
    }

    fun closeLogin() {
        _showLogin.value = false
    }

    /** Chamado pela WebView a cada página: fecha o login assim que a sessão existir. */
    fun onLoginPageLoaded() {
        app.session.refresh()
        val state = app.session.state.value as? SessionState.LoggedIn ?: return
        if (!_showLogin.value) return
        app.session.flush()
        _showLogin.value = false
        _messages.tryEmit(UiMessage(R.string.msg_logged_in))
        viewModelScope.launch {
            val username = app.session.credentials()?.let { app.extractor.fetchUsername(it) }
            if (username != null) {
                app.session.setUsername(username)
                app.preferences.setInstagramUsername(username)
            }
        }
        // Volta para o post que pediu login.
        if (state.userId.isNotEmpty()) retryAfterLogin()
    }

    /** Diagnóstico da tela de login: só indica se cada cookie existe, nunca o valor. */
    fun loginCookieFlags(): Map<String, Boolean> = app.session.cookieFlags()

    // ------------------------------------------------------------------ importar sessão

    data class ImportUiState(val visible: Boolean = false, val busy: Boolean = false, val error: UiMessage? = null)

    private val _import = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _import.asStateFlow()

    fun openImport() {
        _showLogin.value = false
        _import.value = ImportUiState(visible = true)
    }

    fun closeImport() {
        _import.value = ImportUiState()
    }

    fun importSession(input: String) {
        if (_import.value.busy) return
        viewModelScope.launch {
            _import.update { it.copy(busy = true, error = null) }
            when (val result = app.session.importSession(input, app.httpClient)) {
                is br.com.antoniorafael.instatheft.data.InstagramSession.ImportResult.Success -> {
                    app.preferences.setInstagramUsername(result.username)
                    _import.value = ImportUiState()
                    _messages.tryEmit(UiMessage(R.string.msg_logged_in))
                    retryAfterLogin()
                }
                br.com.antoniorafael.instatheft.data.InstagramSession.ImportResult.InvalidFormat ->
                    _import.update { it.copy(busy = false, error = UiMessage(R.string.import_err_format)) }
                br.com.antoniorafael.instatheft.data.InstagramSession.ImportResult.Rejected ->
                    _import.update { it.copy(busy = false, error = UiMessage(R.string.import_err_rejected)) }
                is br.com.antoniorafael.instatheft.data.InstagramSession.ImportResult.Failed ->
                    _import.update { it.copy(busy = false, error = UiMessage(R.string.import_err_failed, result.detail)) }
            }
        }
    }

    /** Refaz a busca que pediu login, se houver. */
    private fun retryAfterLogin() {
        val error = _home.value.error
        if (_home.value.input.isNotBlank() &&
            (error == ExtractionException.Reason.PRIVATE || error == ExtractionException.Reason.SESSION_EXPIRED)
        ) {
            _tab.value = AppTab.HOME
            fetch()
        }
    }

    fun logout() = viewModelScope.launch {
        app.session.logout()
        app.preferences.setInstagramUsername(null)
        _messages.tryEmit(UiMessage(R.string.msg_logged_out))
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
            InstagramUrl.Parsed.Story -> return fail(ExtractionException.Reason.STORY_UNSUPPORTED)
            InstagramUrl.Parsed.Invalid -> return fail(ExtractionException.Reason.INVALID_LINK)
        }
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _home.update { it.copy(loading = true, error = null, errorDetail = null, post = null) }
            try {
                val credentials = app.session.credentials()
                val post = if (parsed is InstagramUrl.Parsed.Profile) {
                    app.extractor.fetchProfile(parsed.username, credentials)
                } else {
                    app.extractor.fetch(requireNotNull(shortcode), credentials)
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
            _home.update { it.copy(loading = true, error = null, errorDetail = null, post = null) }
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
