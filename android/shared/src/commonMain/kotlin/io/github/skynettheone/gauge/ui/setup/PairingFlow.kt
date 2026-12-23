package io.github.skynettheone.gauge.ui.setup

import io.github.skynettheone.gauge.data.RefreshResult
import io.github.skynettheone.gauge.data.UsageRepository
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.pairingOf
import io.github.skynettheone.gauge.domain.parsePairing
import io.github.skynettheone.gauge.domain.Pairing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PairingState {
    data class Start(val error: String? = null) : PairingState
    data class Manual(val error: String? = null) : PairingState
    data object Scanning : PairingState

    /** [typed] keeps the typed screen up, so a failed check doesn't lose what was entered. */
    data class Checking(val typed: Boolean) : PairingState
    data class Connected(val snapshot: UsageSnapshot) : PairingState
}

/** Scan or type a code, check it against the Worker, and keep it only if it works. */
class PairingFlow(private val repository: UsageRepository) {
    private val current = MutableStateFlow<PairingState>(PairingState.Start())
    val state: StateFlow<PairingState> = current.asStateFlow()

    fun scan() {
        current.value = PairingState.Scanning
    }

    fun cameraRefused() {
        current.value = PairingState.Start("Allow the camera to scan the code, or enter the link and key instead.")
    }

    fun cameraFailed() {
        current.value = PairingState.Start("The camera didn't open. Try again, or enter the link and key instead.")
    }

    fun enterManually() {
        current.value = PairingState.Manual()
    }

    fun back() {
        current.value = PairingState.Start()
    }

    suspend fun submit(code: String) = check(parsePairing(code), typed = false)

    suspend fun submit(link: String, key: String) = check(pairingOf(link, key), typed = true)

    private suspend fun check(parsed: Result<Pairing>, typed: Boolean) {
        if (current.value is PairingState.Checking) return
        val failed = { error: String? -> if (typed) PairingState.Manual(error) else PairingState.Start(error) }
        val pairing = parsed.getOrElse {
            current.value = failed(it.message)
            return
        }
        current.value = PairingState.Checking(typed)
        current.value = when (repository.connect(pairing)) {
            RefreshResult.Ok -> PairingState.Connected(repository.cached.value!!.snapshot)
            RefreshResult.Unauthorized, RefreshResult.NotPaired ->
                failed("Your Worker refused this key. Run `usage-widget pair` on the laptop and try again.")
            RefreshResult.Unreachable -> failed("Can't reach that address. Check it and try again.")
            RefreshResult.Offline -> failed("No internet. Connect the phone and try again.")
        }
    }
}
