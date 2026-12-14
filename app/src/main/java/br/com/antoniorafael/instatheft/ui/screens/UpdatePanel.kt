package br.com.antoniorafael.instatheft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.InstatheftApp
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.ReleaseInfo
import br.com.antoniorafael.instatheft.data.UpdateDownloads
import br.com.antoniorafael.instatheft.data.UpdateInstaller
import br.com.antoniorafael.instatheft.ui.theme.GradientButton
import java.util.Locale

/** Baixa, confere e instala a nova versão sem sair do app. O download continua fora desta tela. */
@Composable
internal fun UpdatePanel(release: ReleaseInfo) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val app = remember(context) { context.applicationContext as InstatheftApp }
    val installer = app.updateInstaller
    val downloads = app.updateDownloads
    val version = release.version.toString()
    val current by downloads.state.collectAsStateWithLifecycle()
    // Estado de outra versão (ex.: download antigo) não vale para esta release.
    val state = current.takeIf {
        when (it) {
            UpdateDownloads.State.Idle -> true
            is UpdateDownloads.State.Downloading -> it.version == version
            is UpdateDownloads.State.Verifying -> it.version == version
            is UpdateDownloads.State.Ready -> it.version == version
            is UpdateDownloads.State.Failed -> it.version == version
        }
    } ?: UpdateDownloads.State.Idle
    var canInstall by remember { mutableStateOf(installer.canInstall()) }

    // Volta das configurações (ou do segundo plano): confere a permissão de novo.
    LifecycleResumeEffect(Unit) {
        canInstall = installer.canInstall()
        onPauseOrDispose { }
    }

    // Download concluído e conferido: abre o instalador uma vez, como antes.
    LaunchedEffect(state, canInstall) {
        val ready = state as? UpdateDownloads.State.Ready ?: return@LaunchedEffect
        if (canInstall && downloads.autoInstalled != ready.version) {
            downloads.autoInstalled = ready.version
            runCatching { installer.install(ready.apk) }
        }
    }

    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    val muted = ink.copy(alpha = 0.8f)
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.update_available, release.version.toString()),
                        style = MaterialTheme.typography.titleSmall,
                        color = ink,
                    )
                    val size = release.apkSize.takeIf { it > 0 }?.let {
                        " · " + stringResource(R.string.update_size, String.format(Locale.getDefault(), "%.1f", it / 1_048_576f))
                    }.orEmpty()
                    Text(stringResource(R.string.update_available_body) + size, style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }

            when (val s = state) {
                UpdateDownloads.State.Idle -> GradientButton(
                    text = stringResource(R.string.update_install),
                    onClick = { downloads.start(release) },
                    icon = Icons.Rounded.Download,
                    enabled = release.apkUrl != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                is UpdateDownloads.State.Downloading, is UpdateDownloads.State.Verifying -> {
                    val progress = (s as? UpdateDownloads.State.Downloading)?.progress
                    Text(
                        progress?.let { stringResource(R.string.update_downloading, (it * 100).toInt()) }
                            ?: stringResource(R.string.update_downloading_unknown),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                    }
                    Text(stringResource(R.string.update_background_hint), style = MaterialTheme.typography.bodySmall, color = muted)
                    if (s is UpdateDownloads.State.Downloading) {
                        TextButton(onClick = downloads::cancel) { Text(stringResource(R.string.update_cancel)) }
                    }
                }
                is UpdateDownloads.State.Ready -> if (!canInstall) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Security, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.update_permission_text), style = MaterialTheme.typography.bodyMedium, color = ink)
                    }
                    GradientButton(
                        text = stringResource(R.string.update_permission_button),
                        onClick = installer::openInstallPermission,
                        icon = Icons.Rounded.InstallMobile,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_verified), style = MaterialTheme.typography.labelLarge, color = ink)
                    }
                    Text(stringResource(R.string.update_ready), style = MaterialTheme.typography.bodyMedium, color = muted)
                    GradientButton(
                        text = stringResource(R.string.update_install_now),
                        onClick = { runCatching { installer.install(s.apk) } },
                        icon = Icons.Rounded.InstallMobile,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UpdateDownloads.State.Failed -> {
                    Text(
                        stringResource(
                            when (s.reason) {
                                UpdateInstaller.Reason.CHECKSUM -> R.string.update_fail_checksum
                                UpdateInstaller.Reason.WRONG_PACKAGE -> R.string.update_fail_package
                                UpdateInstaller.Reason.SIGNATURE -> R.string.update_fail_signature
                                UpdateInstaller.Reason.NOT_NEWER -> R.string.update_fail_not_newer
                                UpdateInstaller.Reason.NETWORK, UpdateInstaller.Reason.NO_APK -> R.string.update_fail_network
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    GradientButton(
                        text = stringResource(R.string.update_retry),
                        onClick = { downloads.start(release) },
                        icon = Icons.Rounded.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            TextButton(onClick = { uri.openUri(release.pageUrl) }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, Modifier.size(16.dp), tint = muted)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.update_open_github), color = muted)
            }
        }
    }
}
