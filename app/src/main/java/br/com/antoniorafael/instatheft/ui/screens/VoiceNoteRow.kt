package br.com.antoniorafael.instatheft.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.VoiceNote
import br.com.antoniorafael.instatheft.ui.theme.SectionCard

/** Uma mensagem de voz: data e duração (o arquivo não traz o contato), ouvir e salvar. */
@Composable
internal fun VoiceNoteRow(
    note: VoiceNote,
    playing: Boolean,
    saving: Boolean,
    saved: Boolean,
    loadDuration: suspend (VoiceNote) -> Long?,
    onToggle: () -> Unit,
    onSave: () -> Unit,
) {
    val context = LocalContext.current
    val duration by produceState<Long?>(null, note.uri) { value = loadDuration(note) }
    val date = if (note.modified > 0) {
        DateUtils.formatDateTime(
            context, note.modified,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
        )
    } else {
        note.name
    }
    SectionCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = onToggle) {
                Icon(
                    if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.voice_stop else R.string.voice_play),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(date, style = MaterialTheme.typography.titleSmall)
                Text(
                    duration?.let { DateUtils.formatElapsedTime((it + 500) / 1000) } ?: "–",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onSave, enabled = !saving && !saved) {
                when {
                    saving -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    saved -> Icon(
                        Icons.Rounded.DownloadDone,
                        contentDescription = stringResource(R.string.status_saved),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    else -> Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.status_save))
                }
            }
        }
    }
}
