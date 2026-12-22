package dev.owner.claudeusage

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.glance.appwidget.updateAll
import dev.owner.claudeusage.data.ActivityLog
import dev.owner.claudeusage.data.DataStoreText
import dev.owner.claudeusage.data.HistoryStore
import dev.owner.claudeusage.data.KeystoreVault
import dev.owner.claudeusage.data.Recorder
import dev.owner.claudeusage.data.SettingsStore
import dev.owner.claudeusage.data.UsageApi
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.notify.Notifier
import dev.owner.claudeusage.ui.GaugeModel
import dev.owner.claudeusage.widget.GaugeWidget
import dev.owner.claudeusage.work.RefreshWorker
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One repository for the app, the widget and the background job. */
class GaugeApplication : Application() {
    val repository by lazy {
        UsageRepository(
            api = UsageApi(OkHttp.create()),
            vault = KeystoreVault(DataStoreText(this, "pairing")),
            store = DataStoreText(this, "usage"),
            isOnline = ::isOnline,
            onFresh = { prev, next, now -> notifier.post(recorder.record(prev, next, now), next, now) },
        )
    }

    val settings by lazy { SettingsStore(DataStoreText(this, "settings")) }

    val log by lazy { ActivityLog(DataStoreText(this, "log")) }

    val notifier by lazy { Notifier(this, log) }

    private val recorder by lazy {
        Recorder(HistoryStore(DataStoreText(this, "history")), DataStoreText(this, "burn"), DataStoreText(this, "sent"), settings)
    }

    /** On from a tap on a widget until its refresh is over. */
    val updating = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        // Whatever changes the numbers or the widget settings, the widgets follow.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            combine(repository.cached, settings.settings.map { it.widget }.distinctUntilChanged(), ::Pair).drop(1).collectLatest {
                delay(200)
                redrawWidgets()
            }
        }
    }

    suspend fun redrawWidgets() {
        GaugeWidget().updateAll(this)
    }

    val model by lazy {
        GaugeModel(
            repository, recorder, settings, log, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            onPaired = { RefreshWorker.schedule(this) },
            onDisconnected = { RefreshWorker.cancel(this) },
        )
    }

    private fun isOnline(): Boolean {
        val network = getSystemService(ConnectivityManager::class.java)
        return network.getNetworkCapabilities(network.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}
