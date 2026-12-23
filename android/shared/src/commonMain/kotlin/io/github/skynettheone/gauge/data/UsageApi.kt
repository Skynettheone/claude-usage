package io.github.skynettheone.gauge.data

import io.github.skynettheone.gauge.domain.Pairing
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode

/** `GET /usage`, the only thing the phone ever asks the Worker. */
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
