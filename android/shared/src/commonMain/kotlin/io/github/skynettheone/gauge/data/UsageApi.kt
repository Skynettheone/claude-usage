package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.Pairing
import io.github.skynettheone.gauge.domain.UsageJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** All the phone ever asks the Worker: the numbers, and for the laptop to send new ones. */
class UsageApi(engine: HttpClientEngine) {
    private val client = HttpClient(engine) {
        expectSuccess = false
        // A redirect would carry the phone key to another address.
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 20_000
        }
    }

    sealed interface Response {
        data class Body(val text: String) : Response
        data object Unauthorized : Response
        data object Failed : Response
    }

    @Serializable
    private data class Asked(val askedAt: Instant)

    /** Asks the laptop to send new numbers. Returns the Worker's time of asking, or null from a Worker too old to know. Throws like [usage]. */
    suspend fun askLaptop(pairing: Pairing): Instant? {
        val res = client.post("${pairing.url}/refresh") { bearerAuth(pairing.phoneKey) }
        if (res.status != HttpStatusCode.OK) return null
        return try {
            UsageJson.decodeFromString<Asked>(res.bodyAsText()).askedAt
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Throws when the Worker can't be reached. */
    suspend fun usage(pairing: Pairing): Response {
        val res = client.get("${pairing.url}/usage") { bearerAuth(pairing.phoneKey) }
        return when (res.status) {
            HttpStatusCode.OK -> Response.Body(res.bodyAsText())
            HttpStatusCode.Unauthorized -> Response.Unauthorized
            else -> Response.Failed
        }
    }
}
