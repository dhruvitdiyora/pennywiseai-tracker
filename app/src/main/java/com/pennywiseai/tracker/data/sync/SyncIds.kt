package com.pennywiseai.tracker.data.sync

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

/** Sync ids (pennywise-web-app/docs/sync-protocol.md, Ids). Always lower case. */
internal object SyncIds {
    /** Fixed for good: the server's import and every phone compute the same seed ids. */
    val NAMESPACE: UUID = UUID.fromString("3b0f6d0e-6b5a-4f43-9c1e-6e2f5d7a8c41")

    /** The one `preferences` row's id: seed("preferences", "settings"). */
    val PREFERENCES_ID: String = seed(SyncTables.PREFERENCES, "settings")

    /**
     * An existing row's id when sync is first set up: uuidV5(namespace, "<table>:<local key>"),
     * so a server already seeded from an imported backup gets the same row, not a copy.
     */
    fun seed(table: String, localKey: String): String = uuidV5(NAMESPACE, "$table:$localKey").toString()

    /** A row made after that. */
    fun random(): String = UUID.randomUUID().toString()

    /** RFC 9562 version 5: SHA-1 of the namespace's 16 bytes, then the name's UTF-8. */
    fun uuidV5(namespace: UUID, name: String): UUID {
        val ns = ByteBuffer.allocate(16).putLong(namespace.mostSignificantBits).putLong(namespace.leastSignificantBits).array()
        val hash = MessageDigest.getInstance("SHA-1").run {
            update(ns)
            update(name.toByteArray(Charsets.UTF_8))
            digest()
        }
        hash[6] = ((hash[6].toInt() and 0x0f) or 0x50).toByte()
        hash[8] = ((hash[8].toInt() and 0x3f) or 0x80).toByte()
        val buffer = ByteBuffer.wrap(hash, 0, 16)
        return UUID(buffer.long, buffer.long)
    }
}
