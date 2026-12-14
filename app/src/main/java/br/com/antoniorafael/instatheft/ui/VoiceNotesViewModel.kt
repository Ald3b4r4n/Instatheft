package br.com.antoniorafael.instatheft.ui

import android.app.Application
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.AudioFolder
import br.com.antoniorafael.instatheft.data.VoiceNote
import br.com.antoniorafael.instatheft.data.VoiceNotePage
import br.com.antoniorafael.instatheft.data.WhatsAppApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceNotesUiState(
    val app: WhatsAppApp = WhatsAppApp.WHATSAPP,
    val folder: AudioFolder = AudioFolder.VOICE,
    val granted: Boolean = false,
    val loading: Boolean = false,
    val items: List<VoiceNote> = emptyList(),
    val hasOlder: Boolean = false,
    val playing: Uri? = null,
    val saving: Set<Uri> = emptySet(),
    val saved: Set<Uri> = emptySet(),
)

/** Seção "Áudios" da aba WhatsApp: ouve e salva os áudios já baixados pelo WhatsApp. */
class VoiceNotesViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as InstatheftApp
    private val notes = app.voiceNotes

    private val _state = MutableStateFlow(VoiceNotesUiState())
    val state: StateFlow<VoiceNotesUiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private var pages = 1
    private var listing: Job? = null
    private var player: MediaPlayer? = null
    private val durations = mutableMapOf<Uri, Long?>()

    fun initialUri(target: WhatsAppApp, folder: AudioFolder): Uri = notes.initialUri(target, folder)

    fun refresh(target: WhatsAppApp, folder: AudioFolder) {
        if (target != _state.value.app || folder != _state.value.folder) {
            stop()
            pages = 1
            _state.update { VoiceNotesUiState(app = target, folder = folder, saved = it.saved, saving = it.saving) }
        }
        listing?.cancel()
        val tree = notes.grantedTree(target, folder)
        _state.update { it.copy(granted = tree != null, loading = tree != null) }
        if (tree == null) return
        listing = viewModelScope.launch {
            val page = try {
                notes.list(tree, folder, pages)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _messages.tryEmit(UiMessage(R.string.voice_err_read))
                VoiceNotePage(emptyList(), hasOlder = false)
            }
            _state.update { it.copy(loading = false, items = page.items, hasOlder = page.hasOlder) }
        }
    }

    fun loadOlder() {
        pages++
        refresh(_state.value.app, _state.value.folder)
    }

    /** Resultado do seletor de pastas do sistema. */
    fun onFolderPicked(uri: Uri?, target: WhatsAppApp, folder: AudioFolder) {
        if (uri == null) return
        if (!runCatching { notes.accept(uri, target, folder) }.getOrDefault(false)) {
            _messages.tryEmit(UiMessage(R.string.voice_err_wrong_folder))
            return
        }
        refresh(target, folder)
    }

    suspend fun duration(note: VoiceNote): Long? =
        if (note.uri in durations) durations[note.uri] else notes.duration(note.uri).also { durations[note.uri] = it }

    /** Toca o áudio, ou para se ele já estiver tocando. */
    fun toggle(note: VoiceNote) {
        val wasPlaying = _state.value.playing == note.uri
        stop()
        if (wasPlaying) return
        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            next.setOnPreparedListener { if (player === it) it.start() }
            next.setOnCompletionListener { if (player === it) stop() }
            next.setOnErrorListener { failed, _, _ ->
                if (player === failed) playFailed()
                true
            }
            next.setDataSource(app, note.uri)
            next.prepareAsync()
            _state.update { it.copy(playing = note.uri) }
        } catch (_: Exception) {
            playFailed()
        }
    }

    private fun playFailed() {
        stop()
        _messages.tryEmit(UiMessage(R.string.voice_err_play))
    }

    fun stop() {
        player?.release()
        player = null
        _state.update { it.copy(playing = null) }
    }

    fun save(note: VoiceNote) {
        val current = _state.value
        if (note.uri in current.saving || note.uri in current.saved) return
        _state.update { it.copy(saving = it.saving + note.uri) }
        viewModelScope.launch {
            val ok = try {
                app.whatsAppAudios.saveShared(note.uri)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            _state.update { it.copy(saving = it.saving - note.uri, saved = if (ok) it.saved + note.uri else it.saved) }
            _messages.tryEmit(UiMessage(if (ok) R.string.msg_audio_saved else R.string.msg_audio_failed))
        }
    }

    override fun onCleared() = stop()
}
