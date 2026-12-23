package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.data.KeyVault
import io.github.skynettheone.gauge.data.TextStore
import io.github.skynettheone.gauge.domain.Account
import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Limit
import io.github.skynettheone.gauge.domain.Limits
import io.github.skynettheone.gauge.domain.Pairing
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.UsageSnapshot
import kotlin.time.Instant

val NOW = Instant.parse("2026-12-21T10:00:00Z")

fun at(iso: String) = Instant.parse(iso)

fun account(
    alias: String,
    fiveHour: Limit? = null,
    sevenDay: Limit? = null,
    fable: Limit? = null,
    usableAt: Instant? = null,
    loginExpiresAt: Instant? = null,
) = Account(
    alias = alias,
    email = "$alias@example.com",
    plan = "Team",
    source = Source.Laptop,
    fetchedAt = NOW,
    cloudBackup = CloudBackup.Ready,
    loginExpiresAt = loginExpiresAt,
    usableAt = usableAt,
    limits = Limits(fiveHour, sevenDay, fable),
)

fun snapshot(vararg accounts: Account) = UsageSnapshot(1, NOW, NOW, accounts.toList())

class MemoryStore(var text: String? = null) : TextStore {
    override suspend fun read() = text
    override suspend fun write(text: String) {
        this.text = text
    }
}

class MemoryVault(var pairing: Pairing? = null) : KeyVault {
    override suspend fun load() = pairing
    override suspend fun save(pairing: Pairing) {
        this.pairing = pairing
    }

    override suspend fun clear() {
        pairing = null
    }
}

const val USAGE_BODY = """{"schemaVersion":1,"generatedAt":"2026-12-21T09:59:00Z","accounts":[
{"alias":"alpha","source":"laptop","cloudBackup":"none","limits":{"fiveHour":{"pct":12}}}]}"""
