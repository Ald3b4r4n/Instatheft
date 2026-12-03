package br.com.antoniorafael.instatheft

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.data.ThemeMode
import br.com.antoniorafael.instatheft.ui.screens.WhatsAppWebScreen
import br.com.antoniorafael.instatheft.ui.theme.InstatheftTheme

class WhatsAppWebActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = (application as InstatheftApp).preferences
        setContent {
            val theme by preferences.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            InstatheftTheme(mode = theme) {
                WhatsAppWebScreen(onClose = ::finish)
            }
        }
    }
}
