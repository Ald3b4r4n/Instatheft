package br.com.antoniorafael.instatheft

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.data.InstagramBrowserImport
import br.com.antoniorafael.instatheft.ui.InstatheftRoot
import br.com.antoniorafael.instatheft.ui.MainViewModel
import br.com.antoniorafael.instatheft.ui.theme.InstatheftTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var pendingAudio = emptyList<Uri>()
    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onSharedAudio(pendingAudio)
        pendingAudio = emptyList()
    }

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
            Intent.ACTION_SEND -> if (intent.type?.startsWith("audio/") == true) {
                saveAudio(intent, listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)))
            } else {
                viewModel.onSharedText(intent.getStringExtra(Intent.EXTRA_TEXT))
            }
            Intent.ACTION_SEND_MULTIPLE ->
                saveAudio(intent, IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty())
            Intent.ACTION_VIEW -> if (intent.dataString == InstagramBrowserImport.ADDRESS) {
                val payload = runCatching { intent.getStringExtra(InstagramBrowserImport.EXTRA_MEDIA) }.getOrNull()
                viewModel.onInstagramBrowserMedia(payload)
            } else {
                viewModel.onSharedText(intent.dataString)
            }
        }
    }

    private fun saveAudio(intent: Intent, uris: List<Uri>) {
        // Reabrir pelos recentes repete o intent, mas o áudio já foi salvo (e o acesso, revogado).
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val needsPermission = Build.VERSION.SDK_INT < 29 && uris.isNotEmpty() &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingAudio = uris
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.onSharedAudio(uris)
        }
    }
}
