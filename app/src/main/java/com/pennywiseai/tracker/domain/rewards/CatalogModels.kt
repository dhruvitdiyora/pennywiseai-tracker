package com.pennywiseai.tracker.domain.rewards

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.math.BigDecimal

/**
 * The bundled card catalog (`assets/rewards/in.min.json`, built by the
 * pennywise-card-data dataset). Pure Kotlin: no Android types, so the engine
 * and its tests run on the JVM.
 *
 * Numbers are decoded as [Double] (the JSON holds plain numbers) and turned
 * into [BigDecimal] by the engine through [bd].
 */
@Serializable
data class CardCatalog(
    val schemaVersion: Int = 1,
    val country: String = "",
    val currency: String = "",
    val cards: List<CatalogCard> = emptyList()
)

@Serializable
data class CatalogCard(
    val id: String,
    val name: String,
    val issuer: String,
    val networks: List<String> = emptyList(),
    val status: String = "active",
    val tier: String? = null,
    val coBrand: String? = null,
    val currency: String = "INR",
    val fees: CardFees? = null,
    val reward: RewardProgram,
    val spendGoals: List<CatalogSpendGoal> = emptyList(),
    val validFrom: String? = null,
    val verifiedOn: String? = null,
    val confidence: String? = null,
    val needsReview: Boolean = false
)

@Serializable
data class CardFees(
    val joining: Double? = null,
    val annual: Double? = null,
    val forexMarkupPct: Double? = null,
    val taxApplicable: Boolean = false
)

@Serializable
enum class RewardUnit { CASHBACK, POINTS, MILES }

@Serializable
enum class RewardRounding { FLOOR_PER_BLOCK, ROUND_PER_TRANSACTION, EXACT }

@Serializable
enum class RewardPeriod {
    TRANSACTION, STATEMENT_CYCLE, CALENDAR_MONTH, CALENDAR_QUARTER, CARD_QUARTER,
    CALENDAR_YEAR, CARD_YEAR, FIRST_CARD_YEAR
}

@Serializable
enum class RewardChannel { ANY, ONLINE, OFFLINE, CONTACTLESS, UPI }

@Serializable
enum class TierOverflow { NEXT_TIER, NONE }

@Serializable
enum class CapUnit { REWARD, SPEND }

@Serializable
enum class SpendGoalKind { FEE_WAIVER, MILESTONE, TARGET }

@Serializable
data class RewardProgram(
    val unit: RewardUnit = RewardUnit.CASHBACK,
    val unitName: String? = null,
    /** Value of one unit in the card currency. */
    val unitValue: Double = 1.0,
    val unitValueRealized: Double? = null,
    val rounding: RewardRounding? = null,
    /** Checked in order; the first match wins. */
    val tiers: List<RewardTier> = emptyList(),
    val capBuckets: List<CapBucket> = emptyList(),
    val exclusions: RewardExclusions = RewardExclusions(),
    val calculator: String? = null,
    val notes: List<String> = emptyList()
)

@Serializable
data class RewardTier(
    val id: String,
    val label: String = "",
    val earn: EarnRate = EarnRate(),
    val match: TierMatch = TierMatch(),
    val capBuckets: List<String> = emptyList(),
    val slabs: List<RewardSlab> = emptyList(),
    val slabPeriod: RewardPeriod? = null,
    /** What happens to spend past this tier's caps. Absent means [TierOverflow.NEXT_TIER]. */
    val overflow: TierOverflow = TierOverflow.NEXT_TIER,
    val notes: String? = null
)

/** [units] reward units for every [perAmount] of spend. */
@Serializable
data class EarnRate(val units: Double = 0.0, val perAmount: Double = 100.0)

/** All present conditions must hold; an empty match accepts everything. */
@Serializable
data class TierMatch(
    val categories: List<String> = emptyList(),
    val merchants: List<String> = emptyList(),
    val mcc: List<String> = emptyList(),
    val channels: List<RewardChannel> = emptyList(),
    val upiApp: String? = null,
    val minTxn: Double? = null,
    val maxTxn: Double? = null
) {
    val isEmpty: Boolean
        get() = categories.isEmpty() && merchants.isEmpty() && mcc.isEmpty() &&
            channels.isEmpty() && upiApp == null && minTxn == null && maxTxn == null
}

/** Marginal slab on the period's qualifying spend in one tier. */
@Serializable
data class RewardSlab(
    val uptoSpend: Double? = null,
    val percent: Double = 0.0,
    val maxValue: Double? = null
)

@Serializable
data class CapBucket(
    val id: String,
    val label: String? = null,
    val limit: Double = 0.0,
    val unit: CapUnit = CapUnit.REWARD,
    val period: RewardPeriod = RewardPeriod.STATEMENT_CYCLE
)

@Serializable
data class RewardExclusions(
    val categories: List<String> = emptyList(),
    val mcc: List<String> = emptyList(),
    val keywords: List<String> = emptyList()
)

@Serializable
data class CatalogSpendGoal(
    val id: String,
    val kind: SpendGoalKind = SpendGoalKind.MILESTONE,
    val target: Double = 0.0,
    val period: RewardPeriod = RewardPeriod.CARD_YEAR,
    val benefit: String? = null,
    val value: Double? = null,
    val repeatable: Boolean = false
)

object CardCatalogParser {
    // A newer dataset may add keys or enum values; old app versions must still load it.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    fun parse(text: String): CardCatalog = json.decodeFromString(CardCatalog.serializer(), text)

    fun parseProgram(text: String): RewardProgram = json.decodeFromString(RewardProgram.serializer(), text)

    fun encodeProgram(program: RewardProgram): String = json.encodeToString(RewardProgram.serializer(), program)
}

internal fun Double.bd(): BigDecimal = BigDecimal.valueOf(this)
