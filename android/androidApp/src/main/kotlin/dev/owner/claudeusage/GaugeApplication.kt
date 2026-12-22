package dev.owner.claudeusage

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.owner.claudeusage.data.DataStoreText
import dev.owner.claudeusage.data.KeystoreVault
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
        )
    }

    val model by lazy {
        GaugeModel(repository, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { RefreshWorker.schedule(this) }
    }

    private fun isOnline(): Boolean {
        val network = getSystemService(ConnectivityManager::class.java)
        return network.getNetworkCapabilities(network.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
}
