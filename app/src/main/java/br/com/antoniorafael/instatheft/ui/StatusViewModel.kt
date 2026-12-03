package br.com.antoniorafael.instatheft.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.StatusItem
import br.com.antoniorafael.instatheft.data.WhatsAppApp
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StatusUiState(
    val app: WhatsAppApp = WhatsAppApp.WHATSAPP,
    val installed: Boolean = true,
    val granted: Boolean = false,
    val loading: Boolean = false,
    val items: List<StatusItem> = emptyList(),
    val saving: Set<Uri> = emptySet(),
    val saved: Set<Uri> = emptySet(),
)

/** Aba "Status": status do WhatsApp/WhatsApp Business já vistos no aparelho. */
class StatusViewModel(application: Application) : AndroidViewModel(application) {

    private val statuses = (application as InstatheftApp).statuses

    private val _state = MutableStateFlow(StatusUiState())
    val state: StateFlow<StatusUiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    init {
        // Abre no WhatsApp Business se só ele estiver instalado.
        val app = if (!statuses.isInstalled(WhatsAppApp.WHATSAPP) && statuses.isInstalled(WhatsAppApp.BUSINESS)) {
            WhatsAppApp.BUSINESS
        } else {
            WhatsAppApp.WHATSAPP
        }
        select(app)
    }

    fun select(app: WhatsAppApp) {
        _state.update { it.copy(app = app, items = emptyList(), saved = emptySet(), saving = emptySet()) }
        refresh()
    }

    fun initialUri(): Uri = statuses.initialUri(_state.value.app)

    fun refresh() {
        val app = _state.value.app
        val tree = statuses.grantedTree(app)
        _state.update { it.copy(installed = statuses.isInstalled(app), granted = tree != null) }
        if (tree == null) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val items = runCatching { statuses.list(tree) }.getOrElse {
                _messages.tryEmit(UiMessage(R.string.status_err_read))
                emptyList()
            }
            _state.update { it.copy(loading = false, items = items) }
        }
    }

    /** Resultado do seletor de pastas do sistema. */
    fun onFolderPicked(uri: Uri?) {
        if (uri == null) return
        val ok = runCatching { statuses.accept(uri, _state.value.app) }.getOrDefault(false)
        if (!ok) {
            _messages.tryEmit(UiMessage(R.string.status_err_wrong_folder))
            return
        }
        refresh()
    }

    fun save(item: StatusItem) {
        val current = _state.value
        if (item.uri in current.saving || item.uri in current.saved) return
        _state.update { it.copy(saving = it.saving + item.uri) }
        viewModelScope.launch {
            val ok = runCatching { statuses.save(item) }.isSuccess
            _state.update {
                it.copy(saving = it.saving - item.uri, saved = if (ok) it.saved + item.uri else it.saved)
            }
            _messages.tryEmit(UiMessage(if (ok) R.string.msg_saved_to_gallery else R.string.msg_download_failed))
        }
    }

    fun saveAll() {
        val pending = _state.value.items.filter { it.uri !in _state.value.saved && it.uri !in _state.value.saving }
        if (pending.isEmpty()) return
        _state.update { it.copy(saving = it.saving + pending.map(StatusItem::uri)) }
        viewModelScope.launch {
            var count = 0
            for (item in pending) {
                val ok = runCatching { statuses.save(item) }.isSuccess
                if (ok) count++
                _state.update {
                    it.copy(saving = it.saving - item.uri, saved = if (ok) it.saved + item.uri else it.saved)
                }
            }
            _messages.tryEmit(UiMessage(R.string.status_saved_count, count))
        }
    }
}
