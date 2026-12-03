package br.com.antoniorafael.instatheft.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.antoniorafael.instatheft.ui.screens.StatusScreen
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.ui.screens.AboutScreen
import br.com.antoniorafael.instatheft.ui.screens.HistoryScreen
import br.com.antoniorafael.instatheft.ui.screens.HomeScreen
import br.com.antoniorafael.instatheft.ui.screens.ImportSessionDialog
import br.com.antoniorafael.instatheft.ui.screens.LoginDialog
import br.com.antoniorafael.instatheft.ui.screens.WhatsAppWebDialog
import br.com.antoniorafael.instatheft.ui.theme.BrandMark

private data class TabSpec(val tab: AppTab, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    TabSpec(AppTab.HOME, R.string.tab_download, Icons.Outlined.Download, Icons.Rounded.Download),
    TabSpec(AppTab.STATUS, R.string.tab_status, Icons.Outlined.DonutLarge, Icons.Rounded.DonutLarge),
    TabSpec(AppTab.HISTORY, R.string.tab_history, Icons.Outlined.History, Icons.Rounded.History),
    TabSpec(AppTab.ABOUT, R.string.tab_about, Icons.Outlined.Info, Icons.Rounded.Info),
)

/** Raiz do app: barra inferior em telas compactas, trilho lateral em tablets/paisagem. */
@Composable
fun InstatheftRoot(viewModel: MainViewModel) {
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showWhatsAppWeb by rememberSaveable { mutableStateOf(false) }

    if (showWhatsAppWeb) {
        WhatsAppWebDialog(onClose = { showWhatsAppWeb = false })
    }

    val statusViewModel: StatusViewModel = viewModel()
    LaunchedEffect(Unit) {
        statusViewModel.messages.collect { msg ->
            val text = if (msg.arg != null) context.getString(msg.text, msg.arg) else context.getString(msg.text)
            snackbar.showSnackbar(text)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            val text = if (msg.arg != null) context.getString(msg.text, msg.arg) else context.getString(msg.text)
            snackbar.showSnackbar(text)
        }
    }

    val hasUpdate = update is UpdateUiState.Available
    val showLogin by viewModel.showLogin.collectAsStateWithLifecycle()

    if (showLogin) {
        LoginDialog(
            userAgent = viewModel.sessionUserAgent,
            onPageLoaded = viewModel::onLoginPageLoaded,
            cookieFlags = viewModel::loginCookieFlags,
            onImport = viewModel::openImport,
            onClose = viewModel::closeLogin,
        )
    }

    val importState by viewModel.importState.collectAsStateWithLifecycle()
    if (importState.visible) {
        ImportSessionDialog(
            busy = importState.busy,
            error = importState.error,
            onSubmit = viewModel::importSession,
            onClose = viewModel::closeImport,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!expanded) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        tabs.forEach { spec ->
                            NavigationBarItem(
                                selected = tab == spec.tab,
                                onClick = { viewModel.selectTab(spec.tab) },
                                icon = { TabIcon(spec, tab == spec.tab, hasUpdate && spec.tab == AppTab.ABOUT) },
                                label = { Text(stringResource(spec.label)) },
                            )
                        }
                    }
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { padding ->
            Row(Modifier.fillMaxSize()) {
                if (expanded) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            Spacer(Modifier.height(12.dp))
                            BrandMark(size = 44.dp)
                        },
                        modifier = Modifier.padding(top = padding.calculateTopPadding()),
                    ) {
                        Spacer(Modifier.height(24.dp))
                        tabs.forEach { spec ->
                            NavigationRailItem(
                                selected = tab == spec.tab,
                                onClick = { viewModel.selectTab(spec.tab) },
                                icon = { TabIcon(spec, tab == spec.tab, hasUpdate && spec.tab == AppTab.ABOUT) },
                                label = { Text(stringResource(spec.label)) },
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        modifier = Modifier.widthIn(max = 1100.dp),
                        label = "tab",
                    ) { current ->
                        when (current) {
                            AppTab.HOME -> HomeScreen(viewModel)
                            AppTab.STATUS -> StatusScreen(statusViewModel, onOpenWhatsAppWeb = { showWhatsAppWeb = true })
                            AppTab.HISTORY -> HistoryScreen(viewModel)
                            AppTab.ABOUT -> AboutScreen(viewModel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(spec: TabSpec, selected: Boolean, badge: Boolean) {
    BadgedBox(badge = { if (badge) Badge() }) {
        Icon(if (selected) spec.selectedIcon else spec.icon, contentDescription = null)
    }
}
