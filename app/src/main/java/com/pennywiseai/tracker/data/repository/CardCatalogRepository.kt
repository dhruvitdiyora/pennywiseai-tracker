package com.pennywiseai.tracker.data.repository

import android.content.Context
import com.pennywiseai.tracker.domain.rewards.CardCatalog
import com.pennywiseai.tracker.domain.rewards.CardCatalogParser
import com.pennywiseai.tracker.domain.rewards.CatalogCard
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The bundled credit-card catalog (`assets/rewards/in.min.json`): public
 * card terms only, read on first use and kept in memory. It ships with the
 * app and is refreshed by app updates; nothing is fetched.
 */
@Singleton
class CardCatalogRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val lock = Mutex()
    @Volatile
    private var cached: CardCatalog? = null
    @Volatile
    private var byId: Map<String, CatalogCard> = emptyMap()

    suspend fun catalog(): CardCatalog {
        cached?.let { return it }
        return lock.withLock {
            cached ?: withContext(Dispatchers.IO) {
                val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
                // A broken asset must not take the accounts screen down with it.
                runCatching { CardCatalogParser.parse(text) }.getOrDefault(CardCatalog())
            }.also { loaded ->
                byId = loaded.cards.associateBy { it.id }
                cached = loaded
            }
        }
    }

    suspend fun card(id: String?): CatalogCard? {
        if (id.isNullOrBlank()) return null
        catalog()
        return byId[id]
    }

    private companion object {
        const val ASSET = "rewards/in.min.json"
    }
}
