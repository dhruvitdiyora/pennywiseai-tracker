package com.pennywiseai.tracker.domain.rewards

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Works out what each transaction on one card earned.
 *
 * Earnings are derived, never stored: [evaluate] replays the card's
 * transactions in date order, matches each to a tier (first match wins),
 * fills the cap buckets of the period it falls in and reports per
 * transaction what it earned, plus the state of every bucket and spend goal
 * as of a date.
 *
 * Deciding a transaction, in order: the user's per-transaction override, a
 * learned hint for the merchant on this card, the program's rules. When the
 * rules need something the app can't see (the channel, the UPI app) the
 * result is [RewardConfidence.NEEDS_INPUT] with a conservative best guess.
 *
 * All amounts are in [currency], the card's billing currency. A transaction
 * in another currency earns nothing here and is flagged for input: the
 * engine never converts.
 */
class RewardEngine(
    private val program: RewardProgram,
    private val currency: String,
    private val context: CardContext = CardContext()
) {
    private val tiers = program.tiers
    private val bucketsById = program.capBuckets.associateBy { it.id }
    private val unitValue = program.unitValue.bd()
    private val rounding = program.rounding
        ?: if (program.unit == RewardUnit.CASHBACK) RewardRounding.EXACT else RewardRounding.FLOOR_PER_BLOCK

    // Replay state. Keys carry the window start so each period has its own tally.
    private val bucketUsed = HashMap<String, BigDecimal>()
    private val slabSpend = HashMap<String, BigDecimal>()

    fun evaluate(
        transactions: List<RewardTxn>,
        hints: List<RewardHint> = emptyList(),
        goals: List<SpendGoalSpec> = emptyList(),
        asOf: LocalDate
    ): RewardSnapshot {
        bucketUsed.clear()
        slabSpend.clear()
        val hintsByMerchant = hints.associateBy { it.merchant }
        val ordered = transactions.sortedWith(compareBy<RewardTxn> { it.dateTime }.thenBy { it.id })
        val results = LinkedHashMap<Long, TxnReward>()
        for (txn in ordered) {
            results[txn.id] = evaluateOne(txn, hintsByMerchant[RewardSignals.normalizeMerchant(txn.merchant)])
        }

        val cycle = RewardPeriods.statementCycle(asOf, context.statementDay)
        val inCycle = ordered.filter { it.dateTime.toLocalDate() in cycle }
        val tierSummaries = tiers.mapNotNull { tier ->
            val parts = inCycle.flatMap { results.getValue(it.id).parts }.filter { it.tierId == tier.id }
            if (parts.isEmpty()) null
            else TierSummary(tier.id, tier.label, parts.sumOf { it.spend }, parts.sumOf { it.earned })
        }
        val bucketStates = program.capBuckets
            .filter { it.period != RewardPeriod.TRANSACTION }
            .map { bucket ->
                val period = RewardPeriods.effectivePeriod(bucket.period, context)
                val window = RewardPeriods.windowFor(period, asOf, context)
                BucketState(
                    bucket = bucket,
                    period = period,
                    window = window,
                    used = window?.let { bucketUsed[key(bucket.id, it.start)] } ?: BigDecimal.ZERO,
                    limit = bucket.limit.bd()
                )
            }

        return RewardSnapshot(
            currency = currency,
            unit = program.unit,
            unitValue = unitValue,
            asOf = asOf,
            cycle = cycle,
            perTxn = results,
            buckets = bucketStates,
            tiers = tierSummaries,
            earnedInCycle = inCycle.sumOf { results.getValue(it.id).earned },
            goals = goals.map { goalProgress(it, ordered, results, asOf) },
            needsInputCount = inCycle.count { results.getValue(it.id).confidence == RewardConfidence.NEEDS_INPUT }
        )
    }

    // ---- one transaction ---------------------------------------------------

    private fun evaluateOne(txn: RewardTxn, hint: RewardHint?): TxnReward {
        if (!txn.currency.equals(currency, ignoreCase = true)) {
            return noEarn(
                txn, excluded = false, confidence = RewardConfidence.NEEDS_INPUT,
                question = RewardQuestion(RewardQuestionKind.CURRENCY, emptyList())
            )
        }
        val override = txn.override?.takeUnless { it.isEmpty }
        val signedAmount = if (txn.isRefund) txn.amount.negate() else txn.amount

        when (val excluded = decideExcluded(txn, override, hint)) {
            null -> Unit
            else -> return noEarn(txn, excluded = true, confidence = excluded)
        }

        val decision = decideTier(txn, override, hint)
        val tierIndex = decision.tierIndex
            ?: return noEarn(
                txn, excluded = false, confidence = decision.confidence,
                question = decision.question, goalSpend = signedAmount
            )
        val tier = tiers[tierIndex]
        val date = txn.dateTime.toLocalDate()
        val parts = mutableListOf<EarnPart>()
        val gross: BigDecimal
        var cappedBy: String? = null
        if (txn.isRefund) {
            gross = reverse(tier, txn, date, parts)
        } else {
            gross = grossFor(tier, txn.amount, date, commit = false)
            cappedBy = earn(tierIndex, txn.amount, txn, date, decision, parts)
        }
        val earned = parts.sumOf { it.earned }
        return TxnReward(
            txnId = txn.id,
            tierId = tier.id,
            tierLabel = tier.label,
            parts = parts,
            earned = earned,
            earnedValue = money(earned * unitValue),
            gross = if (txn.isRefund) gross.negate() else gross,
            cappedBy = cappedBy,
            excluded = false,
            confidence = decision.confidence,
            question = decision.question,
            goalSpend = signedAmount
        )
    }

    private fun noEarn(
        txn: RewardTxn,
        excluded: Boolean,
        confidence: RewardConfidence,
        question: RewardQuestion? = null,
        goalSpend: BigDecimal = BigDecimal.ZERO
    ) = TxnReward(
        txnId = txn.id, tierId = null, tierLabel = null, parts = emptyList(),
        earned = BigDecimal.ZERO, earnedValue = BigDecimal.ZERO, gross = BigDecimal.ZERO,
        cappedBy = null, excluded = excluded, confidence = confidence, question = question,
        goalSpend = goalSpend
    )

    /** The confidence of an exclusion, or null when the spend is not excluded. */
    private fun decideExcluded(txn: RewardTxn, override: RewardOverride?, hint: RewardHint?): RewardConfidence? {
        override?.excluded?.let { return if (it) RewardConfidence.ELIGIBLE else null }
        hint?.excluded?.let { return if (it) RewardConfidence.LEARNED else null }
        val rules = program.exclusions
        if (txn.mcc != null && txn.mcc in rules.mcc) return RewardConfidence.ELIGIBLE
        val categories = RewardSignals.catalogCategories(txn.category, txn.merchant, txn.text)
        if (rules.categories.any { it in categories }) return RewardConfidence.LIKELY
        if (rules.keywords.isNotEmpty()) {
            val haystack = RewardSignals.normalizeMerchant("${txn.merchant} ${txn.text}")
            if (rules.keywords.any { haystack.contains(it.lowercase()) }) return RewardConfidence.LIKELY
        }
        return null
    }

    private class TierDecision(
        val tierIndex: Int?,
        val confidence: RewardConfidence,
        val question: RewardQuestion? = null,
        val channel: RewardChannel?,
        val upiAppSettled: Boolean
    )

    private fun decideTier(txn: RewardTxn, override: RewardOverride?, hint: RewardHint?): TierDecision {
        val channel = override?.channel ?: hint?.channel ?: txn.channel
        val channelInferred = override?.channel == null && hint?.channel == null && txn.channelInferred
        val answered = when {
            override?.tierId != null || override?.channel != null -> RewardConfidence.ELIGIBLE
            hint?.tierId != null || hint?.channel != null -> RewardConfidence.LEARNED
            else -> null
        }

        // A tier the user (or a hint) named wins outright, unless the amount
        // falls outside it: "paid via the app" still can't earn the 3% tier
        // below its minimum. Then the answer settles the unknowns as "no".
        val forcedId = override?.tierId ?: hint?.tierId.takeIf { override?.tierId == null && override?.channel == null }
        val forcedIndex = forcedId?.let { id -> tiers.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
        if (forcedIndex != null) {
            val confidence = if (override?.tierId != null) RewardConfidence.ELIGIBLE else RewardConfidence.LEARNED
            if (amountInRange(tiers[forcedIndex].match, txn.amount)) {
                return TierDecision(forcedIndex, confidence, null, channel, upiAppSettled = true)
            }
            val fallback = tiers.indices.firstOrNull { it != forcedIndex && match(tiers[it], txn, channel).first == Tri.YES }
            return TierDecision(fallback, confidence, null, channel, upiAppSettled = true)
        }

        var chosen: Int? = null
        var inferred = channelInferred
        val unknown = mutableListOf<Int>()
        var unknownKind: Unknown? = null
        for (i in tiers.indices) {
            val (tri, detail) = match(tiers[i], txn, channel)
            when (tri) {
                Tri.NO -> Unit
                Tri.UNKNOWN -> {
                    unknown += i
                    if (unknownKind == null) unknownKind = detail.unknown
                }
                Tri.YES -> {
                    chosen = i
                    inferred = inferred || detail.inferred
                }
            }
            if (chosen != null) break
        }

        if (unknown.isEmpty()) {
            val confidence = answered ?: if (inferred && chosen != null) RewardConfidence.LIKELY else RewardConfidence.ELIGIBLE
            return TierDecision(chosen, confidence, null, channel, upiAppSettled = false)
        }
        // Best guess while waiting for an answer: the tier that certainly
        // applies, or failing that the last (lowest) candidate.
        val guess = chosen ?: unknown.last()
        val candidates = (unknown + listOfNotNull(chosen)).distinct().map { tiers[it].id }
        val question = RewardQuestion(
            kind = if (unknownKind == Unknown.UPI_APP) RewardQuestionKind.UPI_APP else RewardQuestionKind.CHANNEL,
            candidateTierIds = candidates,
            upiApp = unknown.firstNotNullOfOrNull { tiers[it].match.upiApp }
        )
        return TierDecision(guess, RewardConfidence.NEEDS_INPUT, question, channel, upiAppSettled = false)
    }

    private enum class Tri { YES, NO, UNKNOWN }
    private enum class Unknown { CHANNEL, UPI_APP }
    private class MatchDetail(val inferred: Boolean, val unknown: Unknown?)

    private fun amountInRange(match: TierMatch, amount: BigDecimal): Boolean {
        match.minTxn?.let { if (amount < it.bd()) return false }
        match.maxTxn?.let { if (amount > it.bd()) return false }
        return true
    }

    private fun match(tier: RewardTier, txn: RewardTxn, channel: RewardChannel?): Pair<Tri, MatchDetail> {
        val m = tier.match
        val no = Tri.NO to MatchDetail(false, null)
        if (!amountInRange(m, txn.amount)) return no
        var inferred = false
        var unknown: Unknown? = null

        if (m.categories.isNotEmpty()) {
            val categories = RewardSignals.catalogCategories(txn.category, txn.merchant, txn.text)
            val byCategory = m.categories.any { it in categories }
            // The catalog's "online" category is really a channel.
            val wantsOnline = "online" in m.categories
            when {
                byCategory -> inferred = true
                wantsOnline && channel == RewardChannel.ONLINE -> Unit
                wantsOnline && channel == null -> unknown = Unknown.CHANNEL
                else -> return no
            }
        }
        if (m.merchants.isNotEmpty()) {
            val name = RewardSignals.normalizeMerchant(txn.merchant)
            if (m.merchants.none { name.contains(RewardSignals.normalizeMerchant(it)) }) return no
            inferred = true
        }
        if (m.mcc.isNotEmpty()) {
            val mcc = txn.mcc
            // SMS almost never carries an MCC. When it is unknown the other
            // conditions decide; an MCC-only tier can't be matched.
            if (mcc != null) {
                if (mcc !in m.mcc) return no
            } else if (m.categories.isEmpty() && m.merchants.isEmpty()) {
                return no
            }
        }
        if (m.channels.isNotEmpty() && RewardChannel.ANY !in m.channels) {
            when {
                channel == null -> unknown = unknown ?: Unknown.CHANNEL
                !channelMatches(channel, m.channels) -> return no
            }
        }
        if (m.upiApp != null) {
            val app = txn.upiApp
            when {
                app != null -> if (!app.equals(m.upiApp, ignoreCase = true)) return no
                else -> unknown = unknown ?: Unknown.UPI_APP
            }
        }
        return if (unknown != null) Tri.UNKNOWN to MatchDetail(inferred, unknown)
        else Tri.YES to MatchDetail(inferred, null)
    }

    private fun channelMatches(channel: RewardChannel, wanted: List<RewardChannel>): Boolean =
        channel in wanted ||
            // A tap is still a card-present payment.
            (channel == RewardChannel.CONTACTLESS && RewardChannel.OFFLINE in wanted)

    // ---- earning -----------------------------------------------------------

    /**
     * Earns [spend] in tier [index], spilling what the caps cut into the next
     * matching tier unless the tier says overflow earns nothing. Returns the
     * bucket that capped the first tier, if any.
     */
    private fun earn(
        index: Int,
        spend: BigDecimal,
        txn: RewardTxn,
        date: LocalDate,
        decision: TierDecision,
        parts: MutableList<EarnPart>
    ): String? {
        val tier = tiers[index]
        val buckets = tier.capBuckets.mapNotNull { bucketsById[it] }
        var cappedBy: String? = null

        var qualifying = spend
        for (bucket in buckets.filter { it.unit == CapUnit.SPEND }) {
            val left = remaining(bucket, txn, date)
            if (left < qualifying) {
                qualifying = left
                cappedBy = bucket.id
            }
        }
        val gross = grossFor(tier, qualifying, date, commit = false)
        var earned = gross
        for (bucket in buckets.filter { it.unit == CapUnit.REWARD }) {
            val left = remaining(bucket, txn, date)
            if (left < earned) {
                earned = left
                cappedBy = bucket.id
            }
        }
        // The share of the spend that was actually rewarded.
        val rewarded = when {
            gross.signum() == 0 -> qualifying
            else -> qualifying.multiply(earned, MC).divide(gross, MC)
        }.let(::money)
        val overflow = (spend - rewarded).max(BigDecimal.ZERO)

        grossFor(tier, qualifying, date, commit = true)
        for (bucket in buckets) {
            val add = if (bucket.unit == CapUnit.SPEND) qualifying else earned
            val k = bucketKey(bucket, txn, date)
            bucketUsed[k] = (bucketUsed[k] ?: BigDecimal.ZERO) + add
        }

        val next = if (overflow.signum() > 0 && tier.overflow == TierOverflow.NEXT_TIER) {
            ((index + 1) until tiers.size).firstOrNull { matchesForOverflow(tiers[it], txn, decision) }
        } else null
        // Spend the caps cut that has nowhere to go stays on this tier, earning nothing.
        parts += EarnPart(tier.id, if (next != null) rewarded else spend, earned)
        if (next != null) earn(next, overflow, txn, date, decision, parts)
        return cappedBy
    }

    private fun matchesForOverflow(tier: RewardTier, txn: RewardTxn, decision: TierDecision): Boolean =
        match(tier, txn, decision.channel).first == Tri.YES

    /** Reverses a refund in the tier it would have earned in. Returns the gross reversed. */
    private fun reverse(tier: RewardTier, txn: RewardTxn, date: LocalDate, parts: MutableList<EarnPart>): BigDecimal {
        val buckets = tier.capBuckets.mapNotNull { bucketsById[it] }
        val gross = if (tier.slabs.isNotEmpty()) {
            val k = slabKey(tier, date)
            val before = slabSpend[k] ?: BigDecimal.ZERO
            val after = (before - txn.amount).max(BigDecimal.ZERO)
            slabSpend[k] = after
            slabEarn(tier, before) - slabEarn(tier, after)
        } else {
            flatGross(tier, txn.amount)
        }
        // Never take back more than the bucket holds: the original spend may
        // have been capped, or sit in an earlier period.
        var reversal = gross
        for (bucket in buckets.filter { it.unit == CapUnit.REWARD }) {
            reversal = reversal.min(bucketUsed[bucketKey(bucket, txn, date)] ?: BigDecimal.ZERO)
        }
        for (bucket in buckets) {
            val take = if (bucket.unit == CapUnit.SPEND) txn.amount else reversal
            val k = bucketKey(bucket, txn, date)
            bucketUsed[k] = ((bucketUsed[k] ?: BigDecimal.ZERO) - take).max(BigDecimal.ZERO)
        }
        parts += EarnPart(tier.id, txn.amount.negate(), reversal.negate())
        return gross
    }

    private fun grossFor(tier: RewardTier, amount: BigDecimal, date: LocalDate, commit: Boolean): BigDecimal {
        if (tier.slabs.isEmpty()) return flatGross(tier, amount)
        val k = slabKey(tier, date)
        val before = slabSpend[k] ?: BigDecimal.ZERO
        val after = before + amount
        if (commit) slabSpend[k] = after
        return slabEarn(tier, after) - slabEarn(tier, before)
    }

    private fun flatGross(tier: RewardTier, amount: BigDecimal): BigDecimal {
        val units = tier.earn.units.bd()
        val per = tier.earn.perAmount.bd()
        if (per.signum() <= 0) return BigDecimal.ZERO
        return when (rounding) {
            RewardRounding.EXACT -> money(amount.multiply(units, MC).divide(per, MC))
            RewardRounding.FLOOR_PER_BLOCK ->
                amount.divideToIntegralValue(per).multiply(units).stripTrailingZeros().let {
                    if (it.scale() < 0) it.setScale(0) else it
                }
            RewardRounding.ROUND_PER_TRANSACTION ->
                amount.multiply(units, MC).divide(per, MC).setScale(0, RoundingMode.HALF_UP)
        }
    }

    /** Total earn on [spend] of period spend across the tier's marginal slabs. */
    private fun slabEarn(tier: RewardTier, spend: BigDecimal): BigDecimal {
        var total = BigDecimal.ZERO
        var lower = BigDecimal.ZERO
        for (slab in tier.slabs) {
            if (spend <= lower) break
            val upper = slab.uptoSpend?.bd()
            val inSlab = (if (upper == null) spend else spend.min(upper)) - lower
            var value = inSlab.multiply(slab.percent.bd(), MC).divide(HUNDRED, MC)
            slab.maxValue?.let { value = value.min(it.bd()) }
            total += value
            lower = upper ?: break
        }
        return money(total)
    }

    private fun remaining(bucket: CapBucket, txn: RewardTxn, date: LocalDate): BigDecimal =
        (bucket.limit.bd() - (bucketUsed[bucketKey(bucket, txn, date)] ?: BigDecimal.ZERO)).max(BigDecimal.ZERO)

    private fun bucketKey(bucket: CapBucket, txn: RewardTxn, date: LocalDate): String {
        val period = RewardPeriods.effectivePeriod(bucket.period, context)
        val window = RewardPeriods.windowFor(period, date, context)
            ?: return "${bucket.id}|txn:${txn.id}" // per-transaction cap, or no first card year
        return key(bucket.id, window.start)
    }

    private fun slabKey(tier: RewardTier, date: LocalDate): String {
        val period = RewardPeriods.effectivePeriod(tier.slabPeriod ?: RewardPeriod.STATEMENT_CYCLE, context)
        val window = RewardPeriods.windowFor(period, date, context)
        return key("slab:${tier.id}", window?.start ?: date)
    }

    private fun key(id: String, start: LocalDate) = "$id|$start"

    // ---- goals -------------------------------------------------------------

    private fun goalProgress(
        goal: SpendGoalSpec,
        txns: List<RewardTxn>,
        results: Map<Long, TxnReward>,
        asOf: LocalDate
    ): GoalProgress {
        val window = RewardPeriods.windowFor(goal.period, asOf, context)
            ?: return GoalProgress(goal, null, BigDecimal.ZERO, 0, BigDecimal.ZERO)
        val spent = txns
            .filter { it.dateTime.toLocalDate() in window }
            .sumOf { results.getValue(it.id).goalSpend }
            .max(BigDecimal.ZERO)
        val daysLeft = window.daysLeft(asOf)
        val remaining = (goal.target - spent).max(BigDecimal.ZERO)
        // Less than a month left: the whole remainder is due this month.
        val months = (daysLeft / DAYS_PER_MONTH).coerceAtLeast(1.0)
        val pace = if (remaining.signum() == 0 || daysLeft == 0L) BigDecimal.ZERO
        else remaining.divide(BigDecimal.valueOf(months), 0, RoundingMode.CEILING)
        return GoalProgress(
            goal = goal,
            window = window,
            spent = spent,
            daysLeft = daysLeft,
            requiredMonthlyPace = pace,
            expired = asOf.isAfter(window.end)
        )
    }

    companion object {
        private val MC = MathContext.DECIMAL64
        private val HUNDRED = BigDecimal(100)
        private const val DAYS_PER_MONTH = 30.4375

        /** Two decimals, the precision rewards are shown and capped at. */
        fun money(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)

        /** Goals a catalog card comes with, in engine form. */
        fun goalsOf(card: CatalogCard): List<SpendGoalSpec> = card.spendGoals.map {
            SpendGoalSpec(it.id, it.kind, it.target.bd(), it.period, it.benefit, it.repeatable)
        }
    }
}
