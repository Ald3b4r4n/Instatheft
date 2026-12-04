package br.com.antoniorafael.instatheft.ui.screens

import android.content.ClipData
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.antoniorafael.instatheft.BuildConfig
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.InstagramLoginDiagnostics
import kotlinx.coroutines.launch

@Composable
internal fun InstagramLoginDiagnosticDialog(
    diagnostics: InstagramLoginDiagnostics,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val report = "Instatheft ${BuildConfig.VERSION_NAME} | Android SDK ${Build.VERSION.SDK_INT}\n${diagnostics.text()}"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.instagram_browser_diagnostic_title)) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.instagram_browser_diagnostic_help))
                if (diagnostics.active) Text(report, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            if (diagnostics.active) {
                TextButton(onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Instatheft", report)))
                        copied = true
                    }
                }) { Text(stringResource(if (copied) R.string.instagram_browser_diagnostic_copied else R.string.diagnostics_copy)) }
            } else {
                TextButton(onClick = onStart) { Text(stringResource(R.string.instagram_browser_diagnostic_start)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
