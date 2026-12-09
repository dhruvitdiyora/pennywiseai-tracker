package com.pennywiseai.tracker.data.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** A sync call that didn't work, by what the caller should do about it. */
internal class SyncException(val kind: Kind, val code: String) : Exception(code) {
    enum class Kind {
        /** The token was revoked (unpaired on the site) or never valid: stop and pair again. */
        UNAUTHORIZED,

        /** The server holds less than our cursor (restored from an older backup): start over from 0. */
        CURSOR_AHEAD,

        /** The batch was too big: send it in smaller pieces. */
        TOO_LARGE,

        /** Network, a server error or a rate limit: try again later. */
        RETRY,

        /** A refusal trying again won't change (a wrong pairing code, too many phones, a bad answer). */
        FATAL,
    }
}

@Serializable
internal data class PairResponse(val deviceId: String, val token: String)

@Serializable
internal data class PushResult(val syncId: String = "", val status: String = "", val reason: String? = null)

@Serializable
internal data class PushResponse(val rev: Long = 0, val results: List<PushResult> = emptyList())

@Serializable
internal data class PulledChange(
    val tbl: String,
    val syncId: String,
    val op: String,
    val changedAt: Long = 0,
    val data: JsonObject? = null,
    val rev: Long = 0,
    val deviceId: String? = null,
)

@Serializable
internal data class PullResponse(val changes: List<PulledChange> = emptyList(), val nextSince: Long = 0, val hasMore: Boolean = false)

@Serializable
private data class PairRequest(val code: String, val deviceName: String)

@Serializable
private data class ErrorBody(val error: String? = null)

/**
 * The phone's side of the web app's sync API (pennywise-web-app/docs/sync-protocol.md). The
 * token is only ever put in the Authorization header: never in a message, a log or an error.
 */
@Singleton
internal class SyncApi(engine: HttpClientEngine) {
    @Inject constructor() : this(OkHttp.create())

    private val client by lazy {
        HttpClient(engine) {
            followRedirects = false
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 60_000
            }
        }
    }

    suspend fun pair(url: String, code: String, deviceName: String): PairResponse = call {
        val response = client.post("$url/api/sync/pair") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PairRequest.serializer(), PairRequest(code, deviceName)))
        }
        json.decodeFromString(PairResponse.serializer(), response.okBody())
    }

    /** [body] is the push request's JSON, built by the engine so its batch id matches its bytes. */
    suspend fun push(url: String, token: String, body: String): PushResponse = call {
        val response = client.post("$url/api/sync/push") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        json.decodeFromString(PushResponse.serializer(), response.okBody())
    }

    suspend fun pull(url: String, token: String, since: Long, limit: Int, includeOwn: Boolean): PullResponse = call {
        val response = client.get("$url/api/sync/pull") {
            header(HttpHeaders.Authorization, "Bearer $token")
            parameter("since", since)
            parameter("limit", limit)
            if (includeOwn) parameter("includeOwn", 1)
        }
        json.decodeFromString(PullResponse.serializer(), response.okBody())
    }

    /** Tells the server to forget this phone (best effort: the token stops working). */
    suspend fun unpair(url: String, token: String) = call {
        client.post("$url/api/sync/unpair") { header(HttpHeaders.Authorization, "Bearer $token") }.okBody()
        Unit
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: SyncException) {
        throw e
    } catch (e: SerializationException) {
        throw SyncException(SyncException.Kind.FATAL, "bad_answer")
    } catch (e: IllegalArgumentException) {
        throw SyncException(SyncException.Kind.FATAL, "bad_answer")
    } catch (e: IOException) {
        throw SyncException(SyncException.Kind.RETRY, "network")
    } catch (e: Exception) {
        // OkHttp and Ktor wrap some network failures in their own types.
        throw SyncException(SyncException.Kind.RETRY, "network")
    }

    private suspend fun HttpResponse.okBody(): String {
        val code = status.value
        val text = bodyAsText()
        if (code in 200..299) return text
        val error = runCatching { json.decodeFromString(ErrorBody.serializer(), text).error }.getOrNull()
        val kind = when {
            code == 401 -> SyncException.Kind.UNAUTHORIZED
            code == 409 && error == "cursor_ahead" -> SyncException.Kind.CURSOR_AHEAD
            code == 413 -> SyncException.Kind.TOO_LARGE
            code == 429 || code == 408 || code >= 500 -> SyncException.Kind.RETRY
            else -> SyncException.Kind.FATAL
        }
        throw SyncException(kind, error ?: "http_$code")
    }

    companion object {
        internal val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
