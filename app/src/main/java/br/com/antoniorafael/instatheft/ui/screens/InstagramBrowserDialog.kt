package br.com.antoniorafael.instatheft.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import br.com.antoniorafael.instatheft.BuildConfig
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.InstagramBrowserImport
import br.com.antoniorafael.instatheft.data.InstagramUrl
import kotlinx.coroutines.launch

@Composable
internal fun InstagramBrowserDialog(post: InstagramUrl.Parsed.Post?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by rememberSaveable { mutableStateOf(false) }
    var chromeMissing by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.instagram_browser_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.instagram_browser_intro))
                Text(stringResource(R.string.instagram_browser_setup))
                Text(stringResource(R.string.instagram_browser_use))
                if (chromeMissing) Text(stringResource(R.string.instagram_browser_chrome_missing))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val target = post?.let(InstagramBrowserImport::postUrl) ?: "https://www.instagram.com/"
                val chrome = Intent(Intent.ACTION_VIEW, Uri.parse(target)).setPackage("com.android.chrome")
                try {
                    context.startActivity(chrome)
                    onDismiss()
                } catch (_: ActivityNotFoundException) {
                    chromeMissing = true
                }
            }) {
                Text(stringResource(R.string.instagram_browser_open_chrome))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                scope.launch {
                    val script = context.assets.open("instagram-browser.js").bufferedReader().use { it.readText() }
                    val bookmarklet = InstagramBrowserImport.bookmarklet(script, BuildConfig.APPLICATION_ID)
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Instatheft", bookmarklet)))
                    copied = true
                }
            }) {
                Text(stringResource(if (copied) R.string.instagram_browser_copied else R.string.instagram_browser_copy))
            }
        },
    )
}
