package com.pennywiseai.tracker.data.sync

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.SyncDao
import kotlinx.coroutines.CancellationException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Can the change history be read now, and why not. */
internal sealed interface HistoryAccess {
    data object NotPaired : HistoryAccess

    /** Paired, but this phone hasn't finished its first sync yet. */
    data object NeverSynced : HistoryAccess

    /** The website signed this phone out (unpaired it, or the token stopped working). */
    data object SignedOut : HistoryAccess
    data class Ready(val url: String, val deviceId: String?) : HistoryAccess
}

internal sealed interface HistoryLoad {
    data class Loaded(val page: ActivityPage) : HistoryLoad
    data class Unavailable(val access: HistoryAccess) : HistoryLoad
    data object Offline : HistoryLoad

    /** The website is from before the change history (it answers 404). */
    data object OldSite : HistoryLoad
    data class Failed(val code: String) : HistoryLoad
}

internal sealed interface UndoOutcome {
    /** Done on the site; [pulled] when this phone has it already (else at its next sync). */
    data class Done(val entry: ActivityEntry?, val pulled: Boolean) : UndoOutcome

    /** The site said no, and why (its words), when it said. */
    data class Refused(val reason: String?) : UndoOutcome

    /** Changes made here are still waiting to go up, so nothing was undone. */
    data object Waiting : UndoOutcome
    data object Offline : UndoOutcome

    /**
     * The undo was sent but no answer came back (a timeout, a lost connection, a server error), so
     * the site may or may not have done it.
     */
    data object Unknown : UndoOutcome
    data object Gone : UndoOutcome
    data class Unavailable(val access: HistoryAccess) : UndoOutcome
    data class Failed(val code: String) : UndoOutcome
}

/**
 * The website's change history, read with this phone's sync sign-in, and its Undo and Redo.
 *
 * Undo goes in three steps so it never works on a version the site hasn't got: sync first (this
 * phone's changes go up), check nothing is still waiting, ask the site, then sync again so this
 * phone gets the undone row at once. If the first sync fails or a change is still waiting,
 * nothing is undone. If the undo itself gets no answer, the site may have done it: that is
 * [UndoOutcome.Unknown], never "nothing was undone". The token goes only into the request header,
 * as in [SyncApi].
 */
@Singleton
internal class ChangeHistoryRepository(
    private val database: PennyWiseDatabase,
    private val api: SyncApi,
    private val tokens: SyncTokenStore,
    private val engine: SyncEngine,
    private val now: () -> LocalDateTime,
) {
    @Inject constructor(
        database: PennyWiseDatabase,
        api: SyncApi,
        tokens: SyncTokenStore,
        engine: SyncEngine,
    ) : this(database, api, tokens, engine, LocalDateTime::now)

    private val dao: SyncDao get() = database.syncDao()

    suspend fun access(): HistoryAccess {
        val url = dao.state(SyncState.URL) ?: return HistoryAccess.NotPaired
        return when {
            dao.state(SyncState.STATUS) == SyncState.REVOKED -> HistoryAccess.SignedOut
            dao.state(SyncState.STATUS) != SyncState.PAIRED -> HistoryAccess.NotPaired
            tokens.get() == null -> HistoryAccess.SignedOut
            dao.state(SyncState.LAST_SYNC) == null -> HistoryAccess.NeverSynced
            else -> HistoryAccess.Ready(url, dao.state(SyncState.DEVICE_ID))
        }
    }

    /** The website's sync id of transaction [id], for its own History; null before it has synced. */
    suspend fun transactionSyncId(id: Long): String? = dao.syncIdOf("transactions", id.toString())

    suspend fun load(query: ActivityQuery): HistoryLoad {
        val ready = access() as? HistoryAccess.Ready ?: return HistoryLoad.Unavailable(access())
        val token = tokens.get() ?: return HistoryLoad.Unavailable(HistoryAccess.SignedOut)
        return try {
            HistoryLoad.Loaded(api.activity(ready.url, token, query))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            when {
                e.kind == SyncException.Kind.UNAUTHORIZED -> {
                    engine.signedOutBySite(e)
                    HistoryLoad.Unavailable(HistoryAccess.SignedOut)
                }
                e.kind == SyncException.Kind.RETRY -> HistoryLoad.Offline
                e.code == "http_404" -> HistoryLoad.OldSite
                else -> HistoryLoad.Failed(e.code)
            }
        }
    }

    suspend fun undo(id: Long, redo: Boolean): UndoOutcome {
        val first = access()
        if (first !is HistoryAccess.Ready) return UndoOutcome.Unavailable(first)
        when (val sent = engine.run(SyncEngine.Reason.MANUAL)) {
            SyncEngine.Outcome.NotPaired -> return UndoOutcome.Unavailable(HistoryAccess.NotPaired)
            SyncEngine.Outcome.Revoked -> return UndoOutcome.Unavailable(HistoryAccess.SignedOut)
            is SyncEngine.Outcome.Retry -> return if (sent.code == "network") UndoOutcome.Offline else UndoOutcome.Waiting
            is SyncEngine.Outcome.Failed -> return UndoOutcome.Waiting
            SyncEngine.Outcome.Idle, is SyncEngine.Outcome.Synced, is SyncEngine.Outcome.Replaced -> Unit
        }
        if (dao.pendingCount() > 0) return UndoOutcome.Waiting
        val token = tokens.get() ?: return UndoOutcome.Unavailable(HistoryAccess.SignedOut)
        val answer = try {
            api.undo(first.url, token, id, redo, now().truncatedTo(ChronoUnit.SECONDS).format(CLIENT_TIME))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            return when {
                e.kind == SyncException.Kind.UNAUTHORIZED -> {
                    engine.signedOutBySite(e)
                    UndoOutcome.Unavailable(HistoryAccess.SignedOut)
                }
                e.code == "undo_refused" -> UndoOutcome.Refused(e.reason)
                e.code == "not_found" || e.code == "http_404" -> UndoOutcome.Gone
                // Turned away before the site looked at it: nothing was done.
                e.code in NOT_TRIED -> UndoOutcome.Failed(e.code)
                // Sent, but no readable answer: it may have been done. Sync, so the list shows which.
                e.kind == SyncException.Kind.RETRY || e.code == "bad_answer" -> {
                    engine.run(SyncEngine.Reason.MANUAL)
                    UndoOutcome.Unknown
                }
                else -> UndoOutcome.Failed(e.code)
            }
        }
        val after = engine.run(SyncEngine.Reason.MANUAL)
        return UndoOutcome.Done(answer.entry, pulled = after is SyncEngine.Outcome.Synced)
    }

    private companion object {
        val CLIENT_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

        /** Answers that come before the site acts: too many tries (429), or the request never arrived whole (408). */
        val NOT_TRIED = setOf("rate_limited", "http_429", "http_408")
    }
}
