package dev.owner.claudeusage.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** What `GET /usage` returns (design §7). Anything the Worker doesn't know is null. */
@Serializable
data class UsageSnapshot(
    val schemaVersion: Int,
    val generatedAt: Instant,
    val laptopLastSeen: Instant? = null,
    val accounts: List<Account>,
)

@Serializable
data class Account(
    val alias: String,
    val email: String? = null,
    val plan: String? = null,
    val source: Source,
    val fetchedAt: Instant? = null,
    val cloudBackup: CloudBackup,
    val loginExpiresAt: Instant? = null,
    val usableAt: Instant? = null,
    val limits: Limits,
)

@Serializable
data class Limits(
    val fiveHour: Limit? = null,
    val sevenDay: Limit? = null,
    val fable: Limit? = null,
) {
    operator fun get(kind: LimitKind): Limit? = when (kind) {
        LimitKind.FiveHour -> fiveHour
        LimitKind.SevenDay -> sevenDay
        LimitKind.Fable -> fable
    }
}

@Serializable
data class Limit(
    val pct: Double,
    val resetsAt: Instant? = null,
    val expectedPct: Double? = null,
    val projectedExhaustionAt: Instant? = null,
    val willLastToReset: Boolean? = null,
)

@Serializable
enum class LimitKind(val label: String) { FiveHour("5h"), SevenDay("7d"), Fable("Fable") }

@Serializable
enum class Source {
    @SerialName("laptop") Laptop,
    @SerialName("cloud") Cloud,
}

@Serializable
enum class CloudBackup {
    @SerialName("ready") Ready,
    @SerialName("none") None,
    @SerialName("token invalid") TokenInvalid,
}

val UsageJson = Json { ignoreUnknownKeys = true }

/** Throws [IllegalArgumentException] on anything that isn't a version 1 snapshot. */
fun decodeSnapshot(text: String): UsageSnapshot =
    UsageJson.decodeFromString<UsageSnapshot>(text).also {
        require(it.schemaVersion == 1) { "Unsupported schemaVersion ${it.schemaVersion}" }
    }
