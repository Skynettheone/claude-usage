package dev.owner.claudeusage.ui.setup

import dev.owner.claudeusage.data.RefreshResult
import dev.owner.claudeusage.data.UsageRepository
import dev.owner.claudeusage.domain.UsageSnapshot
import dev.owner.claudeusage.domain.pairingOf
import dev.owner.claudeusage.domain.parsePairing
import dev.owner.claudeusage.domain.Pairing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PairingState {
    data class Start(val error: String? = null) : PairingState
    data class Manual(val error: String? = null) : PairingState
    data object Checking : PairingState
    data class Connected(val snapshot: UsageSnapshot) : PairingState
}

/** Scan or type a code, check it against the Worker, and keep it only if it works. */
class PairingFlow(private val repository: UsageRepository) {
    private val current = MutableStateFlow<PairingState>(PairingState.Start())
    val state: StateFlow<PairingState> = current.asStateFlow()

    fun enterManually() {
        current.value = PairingState.Manual()
    }

    fun back() {
        current.value = PairingState.Start()
    }

    suspend fun submit(code: String) = check(parsePairing(code), PairingState::Start)

    suspend fun submit(link: String, key: String) = check(pairingOf(link, key), PairingState::Manual)

    private suspend fun check(parsed: Result<Pairing>, failed: (String?) -> PairingState) {
        if (current.value == PairingState.Checking) return
        val pairing = parsed.getOrElse {
            current.value = failed(it.message)
            return
        }
        current.value = PairingState.Checking
        current.value = when (repository.connect(pairing)) {
            RefreshResult.Ok -> PairingState.Connected(repository.cached.value!!.snapshot)
            RefreshResult.Unauthorized, RefreshResult.NotPaired ->
                failed("Your Worker refused this key. Run usage-widget pair on the laptop and try again.")
            RefreshResult.Unreachable -> failed("Can't reach that address. Check it and try again.")
            RefreshResult.Offline -> failed("No internet. Connect the phone and try again.")
        }
    }
}
