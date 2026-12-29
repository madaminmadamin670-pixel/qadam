package uz.qadam.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.adapted
import uz.qadam.app.lang.current
import uz.qadam.app.ui.AppModel
import uz.qadam.app.ui.LocalHost
import uz.qadam.app.ui.Root
import uz.qadam.app.ui.theme.QadamTheme

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels { viewModelFactory { initializer { AppModel(graph) } } }
    private val host = ActivityHost(this) { model }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.adapted())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) model.open(intent.action) else model.languageChanged()
        val lang = Lang.current(this)
        val hours24 = DateFormat.is24HourFormat(this)
        setContent {
            val prefs by model.prefs.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalHost provides host) {
                QadamTheme(lang, prefs.units, hours24) { Root(model) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        model.open(intent.action)
    }

    override fun onStart() {
        super.onStart()
        model.onVisible()
    }

    override fun onStop() {
        // A turn of the phone also passes here, but then the next screen is already on its way.
        if (!isChangingConfigurations) model.onHidden()
        super.onStop()
    }
}
