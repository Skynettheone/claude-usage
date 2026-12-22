package dev.owner.claudeusage

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.owner.claudeusage.data.DataStoreText
import dev.owner.claudeusage.data.HistoryStore
import dev.owner.claudeusage.data.KeystoreVault
import dev.owner.claudeusage.data.Recorder
import dev.owner.claudeusage.data.SettingsStore
import dev.owner.claudeusage.data.UsageApi
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.ui.GaugeModel
import dev.owner.claudeusage.work.RefreshWorker
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** One repository for the app, the widget and the background job. */
class GaugeApplication : Application() {
    val repository by lazy {
        UsageRepository(
            api = UsageApi(OkHttp.create()),
            vault = KeystoreVault(DataStoreText(this, "pairing")),
            store = DataStoreText(this, "usage"),
            isOnline = ::isOnline,
            onFresh = { prev, next, now -> recorder.record(prev, next, now) },
        )
    }

    val settings by lazy { SettingsStore(DataStoreText(this, "settings")) }

    private val recorder by lazy {
        Recorder(HistoryStore(DataStoreText(this, "history")), DataStoreText(this, "burn"), DataStoreText(this, "sent"), settings)
    }

    val model by lazy {
        GaugeModel(
            repository, recorder, settings, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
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
