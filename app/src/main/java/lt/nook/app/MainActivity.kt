package lt.nook.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import lt.nook.app.auth.testConnection
import lt.nook.app.data.Kind
import lt.nook.app.widget.refreshWidgets
import lt.nook.app.ui.NookApp
import lt.nook.app.ui.SignInScreen
import lt.nook.app.ui.UpdateBanner
import lt.nook.app.ui.UpdateSection
import lt.nook.app.ui.rememberUpdate
import lt.nook.app.update.Release
import lt.nook.app.update.Updater

/** Opened from the widget: show a tab, maybe with the add sheet or one achievement's details open. */
data class OpenRequest(val tab: Kind, val add: Boolean, val itemId: String? = null)

class MainActivity : ComponentActivity() {
    private var request by mutableStateOf<OpenRequest?>(null)

    private fun readRequest(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return   // reopened from Recents
        val tab = intent.getStringExtra(EXTRA_TAB)?.let { t -> Kind.entries.firstOrNull { it.name == t } } ?: return
        request = OpenRequest(tab, intent.getBooleanExtra(EXTRA_ADD, false), intent.getStringExtra(EXTRA_ITEM))
        intent.removeExtra(EXTRA_TAB); intent.removeExtra(EXTRA_ADD); intent.removeExtra(EXTRA_ITEM)   // used once
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readRequest(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readRequest(intent)
        val app = application as NookApplication
        val updater = Updater(Updater::httpGet, getSharedPreferences("update", MODE_PRIVATE), System::currentTimeMillis,
            BuildConfig.VERSION_CODE, BuildConfig.UPDATE_REPO)
        setContent {
            NookTheme {
                var signedIn by remember { mutableStateOf(app.tokens.get() != null) }
                var settingsOpen by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                var update by rememberUpdate(updater)
                fun install(r: Release) = scope.launch { Updater.downloadAndInstall(this@MainActivity, r) }
                if (!signedIn || settingsOpen) {
                    if (signedIn) BackHandler { settingsOpen = false }
                    if (request != null) request = null    // a widget tap while signed out / in Settings isn't kept for later
                    Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                        SignInScreen(app.settings.projectNames(),
                            onTest = { t, n -> testConnection(app.transport, t, n) },
                            onSave = { t, n ->
                                app.session.signIn(t, n)
                                signedIn = true; settingsOpen = false
                                app.signedIn.value = true
                                scope.launch { app.engine.resetSync(); app.engine.flush(force = true); refreshWidgets(app) }
                            },
                            footer = {
                                UpdateSection(BuildConfig.VERSION_NAME, onCheck = { updater.checkNow().also { update = updater.pending() } },
                                    onInstall = { install(it) })
                            })
                    }
                } else {
                    NookApp(app.engine, app.memory,
                        onSettings = { settingsOpen = true },
                        onSignOut = { scope.launch {
                            app.widgetActions.clear(); app.session.signOut(); signedIn = false
                            app.signedIn.value = false; refreshWidgets(app)
                        } },
                        openRequest = request, onRequestHandled = { request = null }, filters = app.filters,
                        updateBanner = {
                            update?.let { r ->
                                UpdateBanner(r,
                                    onInstall = { install(r) },
                                    onLater = { updater.later(r); update = null })
                            }
                        })
                }
            }
        }
    }

    companion object {
        const val EXTRA_TAB = "lt.nook.app.TAB"
        const val EXTRA_ADD = "lt.nook.app.ADD"
        const val EXTRA_ITEM = "lt.nook.app.ITEM"
    }
}

@Composable
fun NookTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
