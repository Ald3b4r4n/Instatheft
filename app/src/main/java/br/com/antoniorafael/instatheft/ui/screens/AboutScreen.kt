package br.com.antoniorafael.instatheft.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import br.com.antoniorafael.instatheft.ui.theme.GradientText
import br.com.antoniorafael.instatheft.ui.theme.MonoStyle
import br.com.antoniorafael.instatheft.ui.theme.SectionCard

private const val SITE_URL = "https://antoniorafael.com.br"
private const val GITHUB_URL = "https://github.com/Ald3b4r4n"
private const val LINKEDIN_URL = "https://www.linkedin.com/in/antonio-rafael-souza-cruz-de-noronha-249539111/"
private const val REPO_URL = "https://github.com/" + BuildConfig.GITHUB_REPO
private const val RELEASES_URL = "$REPO_URL/releases"

private val Gold = Color(0xFFF5C76B)
private val AndroidAccent @Composable get() = MaterialTheme.colorScheme.primary
private val DesktopAccent @Composable get() = MaterialTheme.colorScheme.secondary

/** Tela "Sobre", no mesmo modelo do Nephalem, do Vortex e do Zipt, mais os cartões próprios do Instatheft. */
@Composable
fun AboutScreen(viewModel: MainViewModel) {
    val update by viewModel.update.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    fun open(url: String) {
        runCatching { uri.openUri(url) }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
            DeveloperHeader()
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                UpdateCard(update, onCheck = { viewModel.checkForUpdates() })

                Text(stringResource(R.string.about_dev_bio), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.about_dev_bio_more),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                StackCard(
                    Icons.Rounded.PhoneAndroid, "Android", stringResource(R.string.about_stack_android),
                    listOf("Kotlin", "Jetpack Compose", "Flutter", "Dart", "Room"), AndroidAccent,
                )
                StackCard(
                    Icons.Rounded.Computer, "Desktop", stringResource(R.string.about_stack_desktop),
                    listOf("C++", "C#", "Python", "Kotlin", "Compose Multiplatform", "CMake"), DesktopAccent,
                )

                SectionTitle(R.string.about_links)
                LinkRow(Icons.Rounded.Language, stringResource(R.string.about_link_site), "antoniorafael.com.br") { open(SITE_URL) }
                LinkRow(Icons.Rounded.Code, stringResource(R.string.about_link_repo), REPO_URL.removePrefix("https://")) { open(REPO_URL) }
                LinkRow(Icons.Rounded.Code, "GitHub", GITHUB_URL.removePrefix("https://")) { open(GITHUB_URL) }
                LinkRow(Icons.Rounded.Work, "LinkedIn", "Antônio Rafael Souza Cruz de Noronha") { open(LINKEDIN_URL) }

                SectionTitle(R.string.about_app_title)
                SectionCard {
                    Text(stringResource(R.string.about_app_description), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.about_legal_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppearanceCard(themeMode, viewModel::setThemeMode)
                ChangelogCard()

                Footer()
            }
        }
    }
}

// ---------------------------------------------------------------------------- desenvolvedor

@Composable
private fun DeveloperHeader() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
            .background(Brand.heroGradient)
            .padding(top = 40.dp, bottom = 28.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(R.drawable.about_photo),
            contentDescription = "Antônio Rafael",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(112.dp).clip(CircleShape).border(3.dp, Gold, CircleShape),
        )
        Spacer(Modifier.height(16.dp))
        Text("Antônio Rafael", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Text(
            stringResource(R.string.about_dev_role),
            style = MaterialTheme.typography.titleMedium,
            color = Gold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "CEO — A&R Software Development",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StackCard(icon: ImageVector, title: String, lead: String, tech: List<String>, accent: Color) {
    SectionCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = accent) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(lead, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tech.forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    SectionCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
}

// ---------------------------------------------------------------------------- atualização

@Composable
private fun UpdateCard(update: UpdateUiState, onCheck: () -> Unit) {
    if (update is UpdateUiState.Available) {
        UpdatePanel(update.release)
        return
    }
    val installed = stringResource(R.string.update_installed, BuildConfig.VERSION_NAME)
    SectionCard(Modifier.animateContentSize(), contentPadding = PaddingValues(18.dp)) {
        when (update) {
            UpdateUiState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.update_checking))
            }
            UpdateUiState.UpToDate -> {
                UpdateHeader(Icons.Rounded.CheckCircle, stringResource(R.string.update_up_to_date), installed)
                OutlinedButton(onClick = onCheck) { Text(stringResource(R.string.update_check_again)) }
            }
            UpdateUiState.Failed -> {
                UpdateHeader(Icons.Rounded.ErrorOutline, stringResource(R.string.update_failed), installed)
                Button(onClick = onCheck) { Text(stringResource(R.string.update_retry)) }
            }
            else -> {
                UpdateHeader(
                    Icons.Rounded.SystemUpdate,
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    stringResource(R.string.update_source),
                )
                Button(onClick = onCheck) { Text(stringResource(R.string.update_check)) }
            }
        }
    }
}

@Composable
private fun UpdateHeader(icon: ImageVector, title: String, subtitle: String) {
    Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
    val current = BuildConfig.VERSION_NAME.substringBefore('-')
    // Cada versão abre e fecha ao tocar; só a atual começa aberta. As antigas ficam escondidas.
    var expanded by rememberSaveable { mutableStateOf(setOf(current)) }
    var showOlder by rememberSaveable { mutableStateOf(false) }
    val visible = if (showOlder) CHANGELOG else CHANGELOG.take(RECENT_VERSIONS)
    SectionCard {
        CardTitle(Icons.Rounded.NewReleases, R.string.about_changelog)
        Spacer(Modifier.height(8.dp))
        visible.forEach { entry ->
            val open = entry.version in expanded
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { expanded = if (open) expanded - entry.version else expanded + entry.version }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.clip(CircleShape).background(Brand.horizontalGradient).padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text("v${entry.version}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.width(10.dp))
                Text(entry.date, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.version == current) {
                    Spacer(Modifier.width(8.dp))
                    GradientText(stringResource(R.string.about_current), style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(if (open) R.string.about_collapse else R.string.about_expand),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    stringArrayResource(entry.notes).forEach { note ->
                        Row(Modifier.padding(vertical = 2.dp)) {
                            Text("•", color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(16.dp))
                            Text(note, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (CHANGELOG.size > RECENT_VERSIONS) {
            TextButton(onClick = { showOlder = !showOlder }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (showOlder) stringResource(R.string.about_hide_older)
                    else stringResource(R.string.about_show_older, CHANGELOG.size - RECENT_VERSIONS),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { uri.openUri(RELEASES_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_all_releases))
        }
    }
}

private const val RECENT_VERSIONS = 5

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
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        BrandMark(size = 40.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Kotlin + Compose · OkHttp, Coil, GeckoView",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Text(
        stringResource(R.string.about_footer) + "\nMIT License · © 2026",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
    )
}
