package com.pennywiseai.tracker.data.sync

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/**
 * An in-memory stand-in for the web app's sync API, following docs/sync-protocol.md: one global
 * rev, tombstones, last write wins per row (then the larger device id), idempotent batches,
 * own changes left out of pulls, `cursor_ahead`, 401 after unpairing, and the log of versions that
 * lost.
 */
internal class FakeSyncServer {
    data class Row(
        val tbl: String,
        val syncId: String,
        val data: JsonObject?,
        val changedAt: Long,
        val deviceId: String?,
        val rev: Long,
        /** A tombstone that keeps the row's last data (the site keeps it for transactions, for its Trash). */
        val tombstone: Boolean = false,
    ) {
        val deleted get() = data == null || tombstone
    }

    val rows = linkedMapOf<String, Row>()
    var rev = 0L
        private set
    private val tokens = mutableMapOf<String, String>()
    private val batches = mutableMapOf<String, String>()
    private val codes = mutableSetOf(CODE)
    var requests = 0
        private set
    val pushedBodies = mutableListOf<JsonObject>()

    /** The versions that lost, as the site's Conflicts page lists them. */
    val conflicts = mutableListOf<Row>()
    private val lastPullRev = mutableMapOf<String, Long>()

    /** Runs once while the next pull's answer is on its way to the phone. */
    var duringNextPull: (() -> Unit)? = null

    /** The next push is applied, but its answer is lost (a 500 after commit). */
    var loseNextAnswer = false

    /** The next push fails before anything is stored. */
    var failNextPush = false

    val engine = MockEngine { request -> handle(request) }

    /** The last sign-in's body, as the phone sent it. */
    var lastClaim: JsonObject? = null
        private set

    /** A row as an import on the website seeds it: no device, `changedAt` 0. */
    fun seedImport(tbl: String, syncId: String, data: JsonObject) {
        rows[syncId] = Row(tbl, syncId, data, 0, null, ++rev)
    }

    fun live(tbl: String): List<Row> = rows.values.filter { it.tbl == tbl && !it.deleted }

    fun syncIdOf(tbl: String, id: Long): String? =
        rows.values.firstOrNull { it.tbl == tbl && it.data?.get("id")?.jsonPrimitive?.content == id.toString() }?.syncId

    fun row(syncId: String): Row? = rows[syncId]

    /** A change made on the site (phase 4) or by an import: no device. */
    fun webWrite(tbl: String, syncId: String, data: JsonObject?, changedAt: Long) {
        rows[syncId] = Row(tbl, syncId, data, changedAt, null, ++rev)
    }

    /** Everything here was pushed by another phone. */
    fun giveToOtherPhone() = rows.replaceAll { _, row -> row.copy(deviceId = OTHER_DEVICE) }

    /** A delete made on the site: a transaction's tombstone keeps its data, trashed as the phone trashes it. */
    fun webDelete(tbl: String, syncId: String, data: JsonObject, changedAt: Long) {
        rows[syncId] = Row(tbl, syncId, data, changedAt, null, ++rev, tombstone = true)
    }

    /** The server restored from an older copy: everything gone, revs start again. */
    fun reset() {
        rows.clear()
        lastPullRev.clear()
        rev = 0
    }

    fun revokeAll() = tokens.clear()

    /** The site's Google web client id (made up); null: Google sign-in off. */
    var googleClientId: String? = null

    /** A site from before sign-in on the phone: no `/api/sync/config`, no account in answers. */
    var oldServer = false

    /** How each paired device got its token, as the server records it. */
    val signInMethods = mutableMapOf<String, String>()

    // ── change history (the site's activity log), made up per test ──

    /** What `GET /api/sync/activity` answers: one page, the same for any query. */
    var activityPage: String = """{"entries":[],"nextBefore":null,"hasMore":false}"""

    /** A site from before the log: Next.js's own 404 page, no JSON. */
    var activityMissing = false

    /** The queries the activity list was asked, as `name=value&…`. */
    val activityQueries = mutableListOf<String>()

    /** What an undo or redo answers (status and body); [onUndo] runs first, as the site's edit. */
    var undoAnswer: Pair<HttpStatusCode, String> = HttpStatusCode.OK to """{"entry":{"id":900,"kind":"delete","action":"trashed","tbl":"transactions","undoOf":812},"rev":1}"""
    var onUndo: (() -> Unit)? = null
    val undoBodies = mutableListOf<String>()

    /** Every signed-in call in order, by its last path part: `push`, `pull`, `activity`, `undo`, `redo`, … */
    val calls = mutableListOf<String>()

    // ── one phone per account (protocol, One phone) ──

    /** Answers as a site with one phone per account; off, the older answers the other tests were written for. */
    var onePhone = false

    /** A device of the account, as the site keeps it. */
    data class Dev(val id: String, val key: String?, val name: String, var active: Boolean = true, var pushed: Boolean = false, var replacedBy: String? = null)

    val devices = mutableListOf<Dev>()

    /** The `X-Phone-Key` headers signed-in calls carried. */
    val phoneKeyHeaders = mutableListOf<String?>()

    /** Pull pages answered before every later pull fails with a 500 (null: none fail). */
    var pullPagesBeforeFailing: Int? = null

    /** The next sign-in (any way) fails with a 500 before anything is stored. */
    var failNextSignIn = false

    fun activeDevices() = devices.filter { it.active }

    /** The site made a new pairing code (the same text, for the tests). */
    fun newCode() = codes.add(CODE)

    private fun MockRequestHandleScope.json(status: HttpStatusCode, body: String): HttpResponseData =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.error(status: HttpStatusCode, code: String) =
        json(status, """{"error":"$code","message":"x"}""")

    private fun body(request: HttpRequestData): String =
        (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString() ?: ""

    private fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        requests++
        val path = request.url.encodedPath
        if (path.endsWith("/api/sync/pair")) {
            val o = Json.parseToJsonElement(body(request)).jsonObject
            val code = o.getValue("code").jsonPrimitive.content.uppercase().filter { it.isLetterOrDigit() }
            if (code !in codes) return error(HttpStatusCode.BadRequest, "code_invalid")
            val answer = device("code", withAccount = !oldServer, claim = o)
            if (answer.statusCode == HttpStatusCode.OK) codes.remove(code)
            return answer
        }
        if (path.endsWith("/api/sync/config")) {
            if (oldServer) return error(HttpStatusCode.NotFound, "not_found")
            val google = googleClientId?.let { """{"webClientId":"$it"}""" } ?: "null"
            return json(
                HttpStatusCode.OK,
                """{"server":"PennyWise","version":"0.1.0","protocol":1,"signIn":{"password":true,"google":${googleClientId != null},"code":true},"google":$google}""",
            )
        }
        if (path.endsWith("/api/sync/sign-in")) {
            val o = Json.parseToJsonElement(body(request)).jsonObject
            val ok = o.getValue("email").jsonPrimitive.content.trim().lowercase() == EMAIL &&
                o.getValue("password").jsonPrimitive.content == PASSWORD
            return if (ok) device("password", claim = o) else error(HttpStatusCode.Unauthorized, "sign_in_failed")
        }
        if (path.endsWith("/api/sync/sign-in/google")) {
            if (googleClientId == null) return error(HttpStatusCode.NotFound, "google_off")
            val o = Json.parseToJsonElement(body(request)).jsonObject
            return when (o.getValue("idToken").jsonPrimitive.content) {
                GOOGLE_TOKEN -> device("google", claim = o)
                STRANGER_TOKEN -> error(HttpStatusCode.Forbidden, "needs_invite")
                else -> error(HttpStatusCode.Unauthorized, "google_token_invalid")
            }
        }
        val device = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")?.let { tokens[it] }
            ?: return error(HttpStatusCode.Unauthorized, "unauthorized")
        phoneKeyHeaders += request.headers["X-Phone-Key"]
        devices.firstOrNull { it.id == device }?.let { d ->
            if (!d.active) {
                val by = d.replacedBy ?: return error(HttpStatusCode.Unauthorized, "unauthorized")
                return json(HttpStatusCode.Unauthorized, buildJsonObject { put("error", "replaced"); put("message", "x"); put("by", by) }.toString())
            }
        }
        calls += path.substringAfterLast('/')
        return when {
            path.endsWith("/api/sync/activity") -> {
                activityQueries += request.url.parameters.entries().sortedBy { it.key }
                    .joinToString("&") { (k, v) -> "$k=${v.joinToString(",")}" }
                if (activityMissing) respond("<html>Not found</html>", HttpStatusCode.NotFound) else json(HttpStatusCode.OK, activityPage)
            }
            path.contains("/api/sync/activity/") && (path.endsWith("/undo") || path.endsWith("/redo")) -> {
                if (activityMissing) return respond("<html>Not found</html>", HttpStatusCode.NotFound)
                undoBodies += body(request)
                if (undoAnswer.first == HttpStatusCode.OK) onUndo?.invoke()
                json(undoAnswer.first, undoAnswer.second)
            }
            path.endsWith("/api/sync/push") -> push(device, Json.parseToJsonElement(body(request)).jsonObject)
            path.endsWith("/api/sync/pull") -> pull(
                device,
                request.url.parameters["since"]!!.toLong(),
                request.url.parameters["limit"]!!.toInt(),
                request.url.parameters["includeOwn"] != null,
            )
            path.endsWith("/api/sync/status") -> json(HttpStatusCode.OK, """{"rev":$rev,"account":{"email":"$EMAIL","name":"Test"}}""")
            path.endsWith("/api/sync/unpair") -> {
                tokens.entries.removeAll { it.value == device }
                devices.firstOrNull { it.id == device }?.active = false
                json(HttpStatusCode.OK, """{"ok":true}""")
            }
            else -> error(HttpStatusCode.NotFound, "not_found")
        }
    }

    private fun MockRequestHandleScope.device(method: String, withAccount: Boolean = true, claim: JsonObject? = null): HttpResponseData {
        if (failNextSignIn) {
            failNextSignIn = false
            return error(HttpStatusCode.InternalServerError, "server_error")
        }
        if (onePhone) return onePhoneDevice(method, claim ?: JsonObject(emptyMap()))
        val token = "pws_test_" + tokens.size
        tokens[token] = DEVICE
        signInMethods[DEVICE] = method
        val account = if (withAccount) ""","account":{"email":"$EMAIL","name":"Test"}""" else ""
        return json(HttpStatusCode.OK, """{"deviceId":"$DEVICE","token":"$token"$account}""")
    }

    /** The site's rule (protocol, One phone), on this server's rows and devices. */
    private fun MockRequestHandleScope.onePhoneDevice(method: String, claim: JsonObject): HttpResponseData {
        lastClaim = claim
        val key = (claim["phoneKey"] as? JsonPrimitive)?.contentOrNull
        val takeOver = key != null && (claim["takeOver"] as? JsonPrimitive)?.booleanOrNull == true
        val phoneTx = (claim["phoneTransactions"] as? JsonPrimitive)?.intOrNull ?: 0
        val name = (claim["deviceName"] as? JsonPrimitive)?.contentOrNull ?: "Phone"
        val active = activeDevices()
        val self = active.filter { key != null && it.key == key }
        val others = active - self.toSet()
        val phoneHasData = (claim["phoneHasData"] as? JsonPrimitive)?.booleanOrNull == true
        val lastPhone = key != null && devices.lastOrNull { it.pushed }?.key == key
        val firstPhone = devices.none { it.pushed }
        val accountEmpty = rows.values.none { it.tbl !in setOf("categories", "profiles", SyncTables.PREFERENCES) }
        // As the site's accountFacts: a first phone merges with an import only when it holds nothing or the import is its own.
        val imported = rows.values.any { it.deviceId == null && it.changedAt == 0L && it.tbl !in setOf("categories", "profiles", SyncTables.PREFERENCES) }
        val holdsNothing = key != null && phoneTx == 0 && !phoneHasData
        val foreignImport = firstPhone && !lastPhone && !accountEmpty && imported && !holdsNothing && !sameAsImport(claim["phoneSample"])
        val mode = if (lastPhone || accountEmpty || (firstPhone && !foreignImport)) "merge" else "replace"
        val facts: JsonObjectBuilder.() -> Unit = {
            put("lastPhone", lastPhone)
            put("firstPhone", firstPhone)
            put("foreignImport", foreignImport)
            put("accountEmpty", accountEmpty)
            put("accountTransactions", live("transactions").size)
            put("mode", mode)
        }
        if (others.isNotEmpty() && !takeOver) {
            if (key == null) return error(HttpStatusCode.Conflict, "too_many_devices")
            return json(HttpStatusCode.Conflict, buildJsonObject {
                put("error", "phone_in_use"); put("message", "x")
                put("phone", buildJsonObject { put("name", others.last().name); put("lastSyncedAt", "2026-12-15T08:30:00.000Z") })
                put("others", others.size)
                facts()
            }.toString())
        }
        if (others.isEmpty() && !takeOver && mode == "replace" && (phoneTx > 0 || phoneHasData || (key == null && foreignImport))) {
            return json(HttpStatusCode.Conflict, buildJsonObject { put("error", "replaces_phone_data"); put("message", "x"); facts() }.toString())
        }
        val id = "aaaaaaaa-0000-4000-8000-%012d".format(devices.size + 1)
        val dev = Dev(id, key, name)
        (self + if (takeOver) others else emptyList()).forEach { it.active = false; it.replacedBy = name }
        devices += dev
        val token = "pws_test_" + tokens.size
        tokens[token] = id
        signInMethods[id] = method
        return json(HttpStatusCode.OK, buildJsonObject {
            put("deviceId", id); put("token", token)
            put("account", buildJsonObject { put("email", EMAIL); put("name", "Test") })
            facts()
            put("replaced", buildJsonArray { if (takeOver) others.forEach { add(JsonPrimitive(it.name)) } })
        }.toString())
    }

    /** The site's sameAsImport: of the sampled ids the import holds, at least 80% and min(3, sample) carry the same hash. */
    private fun sameAsImport(sample: kotlinx.serialization.json.JsonElement?): Boolean {
        val items = (sample as? kotlinx.serialization.json.JsonArray)?.map {
            val o = it as JsonObject
            o["id"]!!.jsonPrimitive.content.toLong() to o["h"]!!.jsonPrimitive.content
        } ?: return false
        if (items.isEmpty()) return false
        val imported = rows.values.filter { it.tbl == "transactions" && it.deviceId == null && it.data != null }
            .associate { it.data!!["id"]!!.jsonPrimitive.content.toLong() to it.data!!["transactionHash"]!!.jsonPrimitive.content }
        val overlap = items.filter { it.first in imported }
        val matches = overlap.count { (id, h) -> sha256Hex(plainHash(imported.getValue(id))) == h }
        return overlap.isNotEmpty() && matches >= minOf(3, items.size) && matches * 5 >= overlap.size * 4
    }

    private fun sha256Hex(text: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun MockRequestHandleScope.push(device: String, body: JsonObject): HttpResponseData {
        if (failNextPush) {
            failNextPush = false
            return error(HttpStatusCode.InternalServerError, "server_error")
        }
        pushedBodies += body
        devices.firstOrNull { it.id == device }?.pushed = true
        val batchId = body.getValue("batchId").jsonPrimitive.content
        batches["$device/$batchId"]?.let { return json(HttpStatusCode.OK, it) }
        val seenRev = body["seenRev"]?.jsonPrimitive?.long?.takeIf { it in 0..rev } ?: 0
        val seen = maxOf(seenRev, lastPullRev[device] ?: 0)
        val results = buildJsonArray {
            for (change in body.getValue("changes").jsonArray.map { it.jsonObject }) {
                val tbl = change.getValue("tbl").jsonPrimitive.content
                val syncId = change.getValue("syncId").jsonPrimitive.content.lowercase()
                val op = change.getValue("op").jsonPrimitive.content
                val changedAt = change.getValue("changedAt").jsonPrimitive.long
                var data = if (op == "delete") null else change["data"] as? JsonObject
                // As the site keeps it (protocol, Model): a trashed transaction's tombstone holds its last version.
                val keptTrashed = onePhone && op == "delete" && tbl == "transactions" && rows[syncId]?.data != null
                if (keptTrashed) data = trashed(rows.getValue(syncId).data!!)
                if (tbl !in ALLOWED) {
                    add(buildJsonObject { put("syncId", syncId); put("status", "rejected"); put("reason", "unknown_table") })
                    continue
                }
                val old = rows[syncId]
                val wins = old == null || changedAt > old.changedAt ||
                    (changedAt == old.changedAt && device >= (old.deviceId ?: ""))
                val same = old != null && old.data == data && !old.tombstone
                if (!wins) {
                    if (!same) conflicts += Row(tbl, syncId, data, changedAt, device, 0)
                    add(buildJsonObject { put("syncId", syncId); put("status", "stale") })
                    continue
                }
                val seed = old?.deviceId == null && old?.changedAt == 0L
                if (old != null && !same && !seed && old.deviceId != device && old.rev > seen) conflicts += old
                if (!same) rows[syncId] = Row(tbl, syncId, data, changedAt, device, ++rev, tombstone = keptTrashed)
                else rows[syncId] = old!!.copy(changedAt = changedAt, deviceId = device)
                add(buildJsonObject { put("syncId", syncId); put("status", "applied") })
            }
        }
        val answer = buildJsonObject { put("rev", rev); put("results", results) }.toString()
        batches["$device/$batchId"] = answer
        if (loseNextAnswer) {
            loseNextAnswer = false
            return error(HttpStatusCode.InternalServerError, "server_error")
        }
        return json(HttpStatusCode.OK, answer)
    }

    private fun MockRequestHandleScope.pull(device: String, since: Long, limit: Int, includeOwn: Boolean): HttpResponseData {
        pullPagesBeforeFailing?.let { left ->
            if (left <= 0) return error(HttpStatusCode.InternalServerError, "server_error")
            pullPagesBeforeFailing = left - 1
        }
        if (since > rev) return error(HttpStatusCode.Conflict, "cursor_ahead")
        lastPullRev[device] = maxOf(since, lastPullRev[device] ?: 0)
        val after = rows.values.filter { it.rev > since }.sortedBy { it.rev }
        val page = mutableListOf<Row>()
        var next = since
        for (row in after) {
            if (page.size >= limit) break
            next = row.rev
            if (!includeOwn && row.deviceId == device) continue
            page += row
        }
        val hasMore = after.any { it.rev > next }
        if (!hasMore) next = rev
        val changes = buildJsonArray {
            for (r in page) {
                add(buildJsonObject {
                    put("tbl", r.tbl)
                    put("syncId", r.syncId)
                    put("op", if (r.deleted) "delete" else "upsert")
                    put("changedAt", r.changedAt)
                    if (r.data != null) put("data", r.data)
                    put("rev", r.rev)
                    put("deviceId", r.deviceId?.let { JsonPrimitive(it) } ?: JsonNull)
                })
            }
        }
        duringNextPull?.also { duringNextPull = null }?.invoke()
        return json(HttpStatusCode.OK, buildJsonObject { put("changes", changes); put("nextSince", next); put("hasMore", hasMore) }.toString())
    }

    /** The phone's trash marks, as the site's trashedRow writes them. */
    private fun trashed(last: JsonObject): JsonObject {
        if ((last["isDeleted"] as? JsonPrimitive)?.booleanOrNull == true) return last
        val hash = (last["transactionHash"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val id = (last["id"] as? JsonPrimitive)?.contentOrNull
        return JsonObject(last + mapOf("isDeleted" to JsonPrimitive(true), "transactionHash" to JsonPrimitive(if (id != null) "DELETED_${id}_$hash" else hash)))
    }

    companion object {
        const val CODE = "K7QM4XRT"
        const val DEVICE = "aaaaaaaa-0000-4000-8000-000000000001"
        const val OTHER_DEVICE = "aaaaaaaa-0000-4000-8000-000000000002"
        const val EMAIL = "owner@example.test"
        const val PASSWORD = "test-password-123"
        const val GOOGLE_TOKEN = "made.up.google-id-token"
        const val STRANGER_TOKEN = "made.up.stranger-token"
        val ALLOWED = SyncTables.ALL.map { it.name }.toSet() + SyncTables.PREFERENCES

        fun JsonObject.with(vararg pairs: Pair<String, JsonElement>) = JsonObject(this + pairs)

        fun strings(vararg values: String) = JsonArray(values.map { JsonPrimitive(it) })
    }
}
