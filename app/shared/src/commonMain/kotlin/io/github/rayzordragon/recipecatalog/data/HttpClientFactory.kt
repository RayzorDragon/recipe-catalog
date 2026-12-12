package io.github.rayzordragon.recipecatalog.data

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Creates the app's HTTP client.
 *
 * Without an [engine], Ktor uses the platform's engine (OkHttp on Android,
 * Darwin on iOS). Tests pass a `MockEngine`.
 */
fun createHttpClient(engine: HttpClientEngine? = null): HttpClient {
    val config: HttpClientConfig<*>.() -> Unit = {
        // Treat non-2xx responses as errors instead of trying to parse them.
        expectSuccess = true
        install(ContentNegotiation) {
            // Newer servers may add fields; older apps should ignore them.
            json(Json { ignoreUnknownKeys = true })
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 15_000
        }
    }
    return if (engine != null) HttpClient(engine, config) else HttpClient(config)
}
