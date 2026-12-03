package br.com.antoniorafael.instatheft.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import br.com.antoniorafael.instatheft.data.SessionState
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.BuildConfig
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.data.ThemeMode
import br.com.antoniorafael.instatheft.ui.CHANGELOG
import br.com.antoniorafael.instatheft.ui.MainViewModel
import br.com.antoniorafael.instatheft.ui.UpdateUiState
import br.com.antoniorafael.instatheft.ui.theme.Brand
import br.com.antoniorafael.instatheft.ui.theme.BrandMark
import br.com.antoniorafael.instatheft.ui.theme.GradientButton
import br.com.antoniorafael.instatheft.ui.theme.GradientText
import br.com.antoniorafael.instatheft.ui.theme.MonoStyle
import br.com.antoniorafael.instatheft.ui.theme.SectionCard

private const val PORTFOLIO_URL = "https://www.antoniorafael.com.br/"
private const val COMPANY_URL = "https://www.arsoftwaredevelopment.com.br/"
private const val REPO_URL = "https://github.com/" + BuildConfig.GITHUB_REPO
private const val RELEASES_URL = "$REPO_URL/releases"

@Composable
fun AboutScreen(viewModel: MainViewModel) {
    val update by viewModel.update.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 360.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { AppCard(update, onCheck = { viewModel.checkForUpdates() }) }
        item { AccountCard(session, onLogin = viewModel::openLogin, onImport = viewModel::openImport, onLogout = { viewModel.logout() }) }
        item { DeveloperCard() }
        item { AppearanceCard(themeMode, viewModel::setThemeMode) }
        item { ChangelogCard() }
        item { LegalCard() }
        item(span = { GridItemSpan(maxLineSpan) }) { Footer() }
    }
}

// ---------------------------------------------------------------------------- app + versão

@Composable
private fun AppCard(update: UpdateUiState, onCheck: () -> Unit) {
    val uri = LocalUriHandler.current
    Surface(shape = MaterialTheme.shapes.extraLarge, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.background(Brand.gradient)) {
            Column(Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) { BrandMark(size = 56.dp) }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text(
                            stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                            style = MonoStyle,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.about_app_description), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(18.dp))

                when (update) {
                    is UpdateUiState.Available -> UpdateBanner(update) {
                        uri.openUri(update.release.apkUrl ?: update.release.pageUrl)
                    }
                    else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = onCheck, enabled = update != UpdateUiState.Checking) {
                            if (update == UpdateUiState.Checking) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Update, contentDescription = null, Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    when (update) {
                                        UpdateUiState.Checking -> R.string.update_checking
                                        UpdateUiState.UpToDate -> R.string.update_up_to_date
                                        UpdateUiState.Failed -> R.string.update_failed
                                        else -> R.string.update_check
                                    },
                                ),
                            )
                        }
                        FilledTonalButton(onClick = { uri.openUri(REPO_URL) }) {
                            Icon(Icons.Rounded.Code, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.about_source_code))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateBanner(update: UpdateUiState.Available, onDownload: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = Color.White, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.NewReleases, contentDescription = null, tint = Brand.Pink)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.update_available, update.release.version.toString()),
                    style = MaterialTheme.typography.titleSmall,
                    color = Brand.Ink,
                )
                Text(stringResource(R.string.update_available_body), style = MaterialTheme.typography.bodySmall, color = Brand.Ink.copy(alpha = 0.7f))
            }
            FilledTonalButton(onClick = onDownload) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_download))
            }
        }
    }
}

// ---------------------------------------------------------------------------- conta do Instagram

@Composable
private fun AccountCard(session: SessionState, onLogin: () -> Unit, onImport: () -> Unit, onLogout: () -> Unit) {
    SectionCard {
        CardTitle(Icons.Rounded.AccountCircle, R.string.account_title)
        Spacer(Modifier.height(12.dp))
        when (session) {
            is SessionState.LoggedIn -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF22C55E)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        session.username?.let { stringResource(R.string.account_logged_in_as, it) }
                            ?: stringResource(R.string.account_logged_in),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.account_logged_in_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.account_logout))
                }
            }
            SessionState.LoggedOut -> {
                Text(
                    stringResource(R.string.account_logged_out_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = stringResource(R.string.account_login),
                    onClick = onLogin,
                    icon = Icons.AutoMirrored.Rounded.Login,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Key, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.account_import))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.account_risk),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

// ---------------------------------------------------------------------------- desenvolvedor

@Composable
private fun DeveloperCard() {
    val uri = LocalUriHandler.current
    SectionCard {
        CardTitle(Icons.Rounded.Person, R.string.about_dev_title)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Brand.gradient),
                contentAlignment = Alignment.Center,
            ) {
                Text("AR", color = Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Antônio Rafael", style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.about_dev_role),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.about_dev_bio), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        LinkRow(Icons.Rounded.Public, R.string.about_dev_portfolio, "antoniorafael.com.br") { uri.openUri(PORTFOLIO_URL) }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        LinkRow(Icons.Rounded.Business, R.string.about_dev_company, "arsoftwaredevelopment.com.br") { uri.openUri(COMPANY_URL) }
        Spacer(Modifier.height(16.dp))
        GradientButton(
            text = stringResource(R.string.about_dev_hire),
            onClick = { uri.openUri(COMPANY_URL) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: Int, host: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
            Text(host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------- aparência

@Composable
private fun AppearanceCard(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = listOf(
        Triple(ThemeMode.SYSTEM, R.string.theme_system, Icons.Rounded.SettingsBrightness),
        Triple(ThemeMode.LIGHT, R.string.theme_light, Icons.Rounded.LightMode),
        Triple(ThemeMode.DARK, R.string.theme_dark, Icons.Rounded.DarkMode),
    )
    SectionCard {
        CardTitle(Icons.Rounded.SettingsBrightness, R.string.about_appearance)
        Spacer(Modifier.height(16.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (mode, label, icon) ->
                SegmentedButton(
                    selected = current == mode,
                    onClick = { onSelect(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    icon = { Icon(icon, contentDescription = null, Modifier.size(18.dp)) },
                    label = { Text(stringResource(label), maxLines = 1) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------- novidades

@Composable
private fun ChangelogCard() {
    val uri = LocalUriHandler.current
    SectionCard {
        CardTitle(Icons.Rounded.NewReleases, R.string.about_changelog)
        CHANGELOG.forEach { entry ->
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(CircleShape).background(Brand.horizontalGradient).padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text("v${entry.version}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.width(10.dp))
                Text(entry.date, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.version == BuildConfig.VERSION_NAME.substringBefore('-')) {
                    Spacer(Modifier.width(8.dp))
                    GradientText(stringResource(R.string.about_current), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(8.dp))
            stringArrayResource(entry.notes).forEach { note ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text("•", color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(16.dp))
                    Text(note, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { uri.openUri(RELEASES_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_all_releases))
        }
    }
}

// ---------------------------------------------------------------------------- aviso legal

@Composable
private fun LegalCard() {
    SectionCard {
        CardTitle(Icons.Rounded.Gavel, R.string.about_legal_title)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.about_legal_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CardTitle(icon: ImageVector, text: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Footer() {
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.about_footer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("MIT License · © 2026 Antônio Rafael", style = MonoStyle, color = MaterialTheme.colorScheme.outline)
    }
}
