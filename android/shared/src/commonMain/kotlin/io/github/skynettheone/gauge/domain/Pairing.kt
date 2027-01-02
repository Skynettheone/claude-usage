package io.github.skynettheone.gauge.domain

/** The Worker's address and the phone's key, which can read usage and ask the laptop for new numbers. The key never appears in [toString]. */
data class Pairing(val url: String, val phoneKey: String) {
    override fun toString() = "Pairing(url=$url)"
}

private const val PREFIX = "cuw1:"
private val HTTPS_URL = Regex("""https://[A-Za-z0-9.-]+(:\d+)?(/[^\s#?]*)?""")

/** Reads the QR code from `usage-widget pair`: `cuw1:<https url>#<key>`. */
fun parsePairing(text: String): Result<Pairing> = runCatching {
    val code = text.trim()
    require(code.startsWith(PREFIX)) { "This isn't a Claude Usage pairing code." }
    pairingOf(code.removePrefix(PREFIX).substringBefore('#'), code.substringAfter('#', "")).getOrThrow()
}

/** The same checks for a link and key typed by hand. */
fun pairingOf(link: String, key: String): Result<Pairing> = runCatching {
    val url = link.trim()
    val secret = key.trim()
    require(HTTPS_URL.matches(url)) { "The address must start with https://." }
    require(secret.isNotEmpty() && secret.none(Char::isWhitespace)) { "The key is missing." }
    Pairing(url.trimEnd('/'), secret)
}
