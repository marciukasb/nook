package lt.nook.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.sync.Mutex
import lt.nook.app.auth.KeystoreTokenStore
import lt.nook.app.auth.Session
import lt.nook.app.auth.TokenStore
import lt.nook.app.data.CategoryMemory
import lt.nook.app.data.Kind
import lt.nook.app.data.MIGRATION_1_2
import lt.nook.app.data.NookDb
import lt.nook.app.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import lt.nook.app.sync.FlushWorker
import lt.nook.app.widget.WidgetActions
import lt.nook.app.widget.refreshWidgets
import lt.nook.app.sync.HttpTransport
import lt.nook.app.sync.SyncEngine
import lt.nook.app.sync.Transport

/** Wires the app together once (no DI framework needed for this size). */
class NookApplication : Application() {
    lateinit var db: NookDb
    lateinit var tokens: TokenStore
    lateinit var settings: Settings
    /** Whose items Tasks and Achievements show (remembered). */
    lateinit var filters: lt.nook.app.data.Filters
    lateinit var transport: Transport
    lateinit var memory: CategoryMemory
    lateinit var engine: SyncEngine
    lateinit var session: Session
    lateinit var widgetActions: WidgetActions
    /** Signed in or not, live (for the widget). MainActivity updates it on sign-in/out. */
    val signedIn = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val seeding = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        db = Room.databaseBuilder(this, NookDb::class.java, "nook.db").addMigrations(MIGRATION_1_2).build()
        tokens = KeystoreTokenStore(getSharedPreferences("auth", Context.MODE_PRIVATE))
        settings = Settings(getSharedPreferences("settings", Context.MODE_PRIVATE))
        filters = lt.nook.app.data.PrefsFilters(getSharedPreferences("filters", Context.MODE_PRIVATE))
        transport = HttpTransport()
        memory = CategoryMemory(db, System::currentTimeMillis)
        engine = SyncEngine(db, transport, tokens::get, settings::projectNames, System::currentTimeMillis, memory)
        session = Session(tokens, settings, db, engine)
        widgetActions = WidgetActions(engine, scope = scope) { refreshWidgets(this) }
        signedIn.value = tokens.get() != null
        // The home-screen widget follows every sync, and offline changes too.
        engine.onStillPending = { FlushWorker.schedule(this); scope.launch { refreshWidgets(this@NookApplication) } }
        engine.onSynced = {
            refreshWidgets(this)
            if (seeding.tryLock()) try {
                val token = tokens.get()
                if (token != null) for (k in Kind.entries - Kind.ACHIEVEMENTS) engine.projectId(k)?.let { memory.seedIfDue(k, transport, token, it) }
            } finally { seeding.unlock() }
        }
    }
}
