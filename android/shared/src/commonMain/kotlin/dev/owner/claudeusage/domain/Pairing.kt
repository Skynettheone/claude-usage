package dev.owner.claudeusage.domain

/** The Worker's address and the phone's read-only key. The key never appears in [toString]. */
data class Pairing(val url: String, val phoneKey: String) {
    override fun toString() = "Pairing(url=$url)"
}

private const val PREFIX = "cuw1:"
private val HTTPS_URL = Regex("""https://[A-Za-z0-9.-]+(:\d+)?(/[^\s#?]*)?""")

/** Reads the QR code from `usage-widget pair`: `cuw1:<https url>#<key>`. */
fun parsePairing(text: String): Result<Pairing> = runCatching {
    val code = text.trim()
    require(code.startsWith(PREFIX)) { "This isn't a Claude Gauge pairing code." }
    val url = code.removePrefix(PREFIX).substringBefore('#')
    val key = code.substringAfter('#', "")
    require(HTTPS_URL.matches(url)) { "The address must start with https://." }
    require(key.isNotEmpty() && key.none(Char::isWhitespace)) { "The pairing code has no key." }
    Pairing(url.trimEnd('/'), key)
}
