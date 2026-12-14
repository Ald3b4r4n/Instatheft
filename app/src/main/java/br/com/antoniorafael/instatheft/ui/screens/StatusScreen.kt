package br.com.antoniorafael.instatheft.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.AudioFolder
import br.com.antoniorafael.instatheft.data.StatusItem
import br.com.antoniorafael.instatheft.data.WhatsAppApp
import br.com.antoniorafael.instatheft.ui.StatusViewModel
import br.com.antoniorafael.instatheft.ui.VoiceNotesUiState
import br.com.antoniorafael.instatheft.ui.VoiceNotesViewModel
import br.com.antoniorafael.instatheft.ui.theme.GradientButton
import br.com.antoniorafael.instatheft.ui.theme.GradientText
import br.com.antoniorafael.instatheft.ui.theme.SectionCard
import coil3.compose.AsyncImage

@Composable
fun StatusScreen(viewModel: StatusViewModel, voice: VoiceNotesViewModel, onOpenWhatsAppWeb: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val voiceState by voice.state.collectAsStateWithLifecycle()
    var showVoice by rememberSaveable { mutableStateOf(false) }
    var audioFolder by rememberSaveable { mutableStateOf(AudioFolder.VOICE) }
    val context = LocalContext.current

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        viewModel.onFolderPicked(uri)
    }
    val pickVoiceFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        voice.onFolderPicked(uri, state.app, audioFolder)
    }
    // Android 8/9: gravar na galeria exige a permissão de armazenamento.
    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingSave?.invoke()
        pendingSave = null
    }
    fun withStorage(action: () -> Unit) {
        val needs = Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needs) {
            pendingSave = action
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action()
        }
    }

    // Status novos aparecem quando você os vê no WhatsApp: recarrega ao voltar para o app.
    LifecycleResumeEffect(state.app, showVoice, audioFolder) {
        if (showVoice) voice.refresh(state.app, audioFolder) else viewModel.refresh()
        onPauseOrDispose { voice.stop() }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fullSpan("title") {
            androidx.compose.foundation.layout.Column {
                GradientText(stringResource(if (showVoice) R.string.voice_title else R.string.status_title), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(if (showVoice) R.string.voice_subtitle else R.string.status_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenWhatsAppWeb) {
                    Icon(Icons.Rounded.Person, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.whatsapp_web_open))
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(R.string.status_section, R.string.voice_section).forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = showVoice == (i == 1),
                            onClick = { showVoice = i == 1 },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(stringResource(label)) }
                    }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    WhatsAppApp.entries.forEachIndexed { i, app ->
                        SegmentedButton(
                            selected = state.app == app,
                            onClick = { viewModel.select(app) },
                            shape = SegmentedButtonDefaults.itemShape(i, WhatsAppApp.entries.size),
                        ) {
                            Text(stringResource(if (app == WhatsAppApp.WHATSAPP) R.string.status_whatsapp else R.string.status_business))
                        }
                    }
                }
            }
        }

        when {
            !state.installed && !state.granted -> fullSpan("not-installed") {
                InfoCard(stringResource(R.string.status_not_installed))
            }
            showVoice -> voiceSection(
                // Durante a troca de app ou de pasta, o estado ainda pode ser o anterior.
                state = voiceState.takeIf { it.app == state.app && it.folder == audioFolder }
                    ?: VoiceNotesUiState(state.app, audioFolder, granted = true, loading = true),
                voice = voice,
                onFolder = { audioFolder = it },
                onGrant = { pickVoiceFolder.launch(voice.initialUri(state.app, audioFolder)) },
                withStorage = ::withStorage,
            )
            !state.granted -> fullSpan("grant") {
                GrantCard(R.string.status_grant_title, R.string.status_grant_body, R.string.status_grant_privacy) {
                    pickFolder.launch(viewModel.initialUri())
                }
            }
            state.loading && state.items.isEmpty() -> fullSpan("loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.items.isEmpty() -> fullSpan("empty") {
                InfoCard(stringResource(R.string.status_empty), onRefresh = viewModel::refresh)
            }
            else -> {
                fullSpan("actions") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.status_count, state.items.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.status_refresh))
                        }
                        TextButton(onClick = { withStorage(viewModel::saveAll) }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.status_save_all))
                        }
                    }
                }
                items(state.items, key = { it.uri.toString() }) { item ->
                    StatusTile(
                        item = item,
                        saving = item.uri in state.saving,
                        saved = item.uri in state.saved,
                        onOpen = {
                            val view = Intent(Intent.ACTION_VIEW)
                                .setDataAndType(item.uri, if (item.isVideo) "video/*" else "image/*")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            runCatching { context.startActivity(view) }
                        },
                        onSave = { withStorage { viewModel.save(item) } },
                    )
                }
                fullSpan("note") {
                    Text(
                        stringResource(R.string.status_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** Áudios já baixados pelo WhatsApp: mensagens de voz ou encaminhados e arquivos. */
private fun LazyGridScope.voiceSection(
    state: VoiceNotesUiState,
    voice: VoiceNotesViewModel,
    onFolder: (AudioFolder) -> Unit,
    onGrant: () -> Unit,
    withStorage: (() -> Unit) -> Unit,
) {
    val files = state.folder == AudioFolder.FILES
    fullSpan("voice-folders") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !files, onClick = { onFolder(AudioFolder.VOICE) }, label = { Text(stringResource(R.string.voice_folder_voice)) })
            FilterChip(selected = files, onClick = { onFolder(AudioFolder.FILES) }, label = { Text(stringResource(R.string.voice_folder_files)) })
        }
    }
    when {
        !state.granted -> fullSpan("voice-grant") {
            GrantCard(
                if (files) R.string.voice_grant_title_files else R.string.voice_grant_title,
                if (files) R.string.voice_grant_body_files else R.string.voice_grant_body,
                R.string.voice_grant_privacy,
                onGrant,
            )
        }
        state.loading && state.items.isEmpty() -> fullSpan("voice-loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        else -> {
            if (state.items.isEmpty()) {
                fullSpan("voice-empty") {
                    InfoCard(stringResource(R.string.voice_empty), onRefresh = { voice.refresh(state.app, state.folder) })
                }
            } else {
                fullSpan("voice-note") {
                    Text(
                        stringResource(R.string.voice_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
            items(state.items, key = { it.uri.toString() }, span = { GridItemSpan(maxLineSpan) }) { note ->
                VoiceNoteRow(
                    note = note,
                    playing = state.playing == note.uri,
                    saving = note.uri in state.saving,
                    saved = note.uri in state.saved,
                    loadDuration = voice::duration,
                    onToggle = { voice.toggle(note) },
                    onSave = { withStorage { voice.save(note) } },
                )
            }
            if (state.hasOlder) {
                fullSpan("voice-older") {
                    TextButton(onClick = voice::loadOlder, enabled = !state.loading) {
                        Icon(Icons.Rounded.ExpandMore, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.voice_older))
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.fullSpan(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun GrantCard(title: Int, body: Int, privacy: Int, onGrant: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Shield, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        GradientButton(
            text = stringResource(R.string.status_grant_button),
            onClick = onGrant,
            icon = Icons.Rounded.FolderOpen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun InfoCard(text: String, onRefresh: (() -> Unit)? = null) {
    SectionCard {
        Text(text, style = MaterialTheme.typography.bodyMedium)
        if (onRefresh != null) {
            TextButton(onClick = onRefresh, contentPadding = PaddingValues(0.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.status_refresh))
            }
        }
    }
}

@Composable
private fun StatusTile(item: StatusItem, saving: Boolean, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onOpen),
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.isVideo) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, Modifier.padding(4.dp).size(16.dp))
            }
        }
        Surface(
            onClick = onSave,
            enabled = !saving && !saved,
            shape = CircleShape,
            color = if (saved) Color(0xFF22C55E) else Color.Black.copy(alpha = 0.6f),
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    saving -> CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    saved -> Icon(Icons.Rounded.DownloadDone, contentDescription = stringResource(R.string.status_saved))
                    else -> Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.status_save))
                }
            }
        }
    }
}
