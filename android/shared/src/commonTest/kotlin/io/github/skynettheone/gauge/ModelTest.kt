package io.github.skynettheone.gauge

import io.github.skynettheone.gauge.domain.CloudBackup
import io.github.skynettheone.gauge.domain.Source
import io.github.skynettheone.gauge.domain.decodeSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Instant

class ModelTest {
    @Test
    fun decodesAnExampleAndIgnoresUnknownFields() {
        val s = decodeSnapshot(
            """{"schemaVersion":1,"generatedAt":"2026-12-21T05:31:00Z","laptopLastSeen":"2026-12-21T05:29:12Z","new":1,
            "accounts":[{"alias":"alpha","email":"alpha@example.com","plan":"Team","source":"laptop","extra":{},
            "fetchedAt":"2026-12-21T05:29:12Z","cloudBackup":"ready","loginExpiresAt":"2026-12-23T00:00:00Z","usableAt":null,
            "limits":{"fiveHour":{"pct":0,"resetsAt":null},
            "sevenDay":{"pct":72.5,"resetsAt":"2026-12-27T05:30:00Z","expectedPct":18,"projectedExhaustionAt":null,"willLastToReset":false},
            "fable":null}}]}""",
        )
        val a = s.accounts.single()
        assertEquals(Source.Laptop, a.source)
        assertEquals(CloudBackup.Ready, a.cloudBackup)
        assertEquals(72.5, a.limits.sevenDay?.pct)
        assertEquals(false, a.limits.sevenDay?.willLastToReset)
        assertEquals(Instant.parse("2026-12-27T05:30:00Z"), a.limits.sevenDay?.resetsAt)
        assertNull(a.limits.fable)
        assertNull(a.limits.fiveHour?.resetsAt)
    }

    @Test
    fun missingFieldsBecomeNullAndAllCloudStatesDecode() {
        val s = decodeSnapshot(
            """{"schemaVersion":1,"generatedAt":"2026-12-21T05:31:00Z","accounts":[
            {"alias":"a","source":"cloud","cloudBackup":"token invalid","limits":{}},
            {"alias":"b","source":"laptop","cloudBackup":"none","limits":{}}]}""",
        )
        assertNull(s.laptopLastSeen)
        assertNull(s.accounts[0].email)
        assertNull(s.accounts[0].limits.fiveHour)
        assertEquals(listOf(CloudBackup.TokenInvalid, CloudBackup.None), s.accounts.map { it.cloudBackup })
    }

    @Test
    fun refusesAnUnknownSchemaVersion() {
        assertFailsWith<IllegalArgumentException> {
            decodeSnapshot("""{"schemaVersion":2,"generatedAt":"2026-12-21T05:31:00Z","accounts":[]}""")
        }
    }
}
