package br.com.antoniorafael.instatheft

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.data.InstagramBrowserImport
import br.com.antoniorafael.instatheft.ui.InstatheftRoot
import br.com.antoniorafael.instatheft.ui.MainViewModel
import br.com.antoniorafael.instatheft.ui.theme.InstatheftTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            InstatheftTheme(mode = themeMode) {
                InstatheftRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> viewModel.onSharedText(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_VIEW -> if (intent.dataString == InstagramBrowserImport.ADDRESS) {
                val payload = runCatching { intent.getStringExtra(InstagramBrowserImport.EXTRA_MEDIA) }.getOrNull()
                viewModel.onInstagramBrowserMedia(payload)
            } else {
                viewModel.onSharedText(intent.dataString)
            }
        }
    }
}
