package com.pennywiseai.tracker.domain.rewards

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Fixture tests against the bundled catalog: one per card shape. */
class RewardEngineTest {

    private val catalog: CardCatalog by lazy {
        val file = listOf("src/main/assets/rewards/in.min.json", "app/src/main/assets/rewards/in.min.json")
            .map(::File).first { it.exists() }
        CardCatalogParser.parse(file.readText())
    }

    private fun card(id: String) = catalog.cards.first { it.id == id }

    private var nextId = 1L

    private fun txn(
        amount: String,
        day: Int,
        channel: RewardChannel? = null,
        merchant: String = "Sample Store",
        category: String = "Shopping",
        month: Int = 6,
        refund: Boolean = false,
        upiApp: String? = null,
        override: RewardOverride? = null,
        currency: String = "INR",
        channelInferred: Boolean = false
    ) = RewardTxn(
        id = nextId++, amount = BigDecimal(amount), currency = currency,
        dateTime = LocalDateTime.of(2026, month, day, 12, 0), merchant = merchant,
        category = category, isRefund = refund, channel = channel, upiApp = upiApp,
        override = override, channelInferred = channelInferred
    )

    private fun assertAmount(expected: String, actual: BigDecimal) =
        assertEquals("expected $expected but was $actual", 0, BigDecimal(expected).compareTo(actual))

    private val asOf = LocalDate.of(2026, 6, 20)

    // ---- catalog -----------------------------------------------------------

    @Test
    fun `catalog loads every card with a usable program`() {
        assertEquals(321, catalog.cards.size)
        assertEquals("INR", catalog.currency)
        catalog.cards.forEach { card ->
            assertTrue(card.id, card.reward.tiers.isNotEmpty())
            card.reward.tiers.forEach { tier ->
                tier.capBuckets.forEach { id ->
                    assertNotNull("${card.id}: bucket $id", card.reward.capBuckets.firstOrNull { it.id == id })
                }
            }
        }
    }

    @Test
    fun `every catalog card evaluates without throwing`() {
        val txns = listOf(
            txn("1234.50", 3, RewardChannel.ONLINE, merchant = "Amazon"),
            txn("250", 5, RewardChannel.UPI, category = "Food & Dining"),
            txn("99999", 7, RewardChannel.OFFLINE, category = "Travel"),
            txn("400", 9, null, category = "Groceries"),
            txn("250", 11, RewardChannel.UPI, category = "Food & Dining", refund = true)
        )
        catalog.cards.forEach { card ->
            val context = CardContext(statementDay = 12, anniversaryDate = LocalDate.of(2025, 2, 10))
            val snapshot = RewardEngine(card.reward, card.currency, context)
                .evaluate(txns, goals = RewardEngine.goalsOf(card), asOf = asOf)
            assertEquals(card.id, txns.size, snapshot.perTxn.size)
            snapshot.buckets.forEach { assertTrue(card.id, it.used <= it.limit) }
        }
    }

    // ---- SBI Cashback: 5% online / 1% offline, caps 2,000 + 2,000, total 4,000 ----

    @Test
    fun `sbi cashback pays 5 percent online and 1 percent offline`() {
        val sbi = card("sbi-cashback")
        val online = txn("1000", 2, RewardChannel.ONLINE)
        val offline = txn("1000", 3, RewardChannel.OFFLINE)
        val snapshot = RewardEngine(sbi.reward, sbi.currency, CardContext(statementDay = 25))
            .evaluate(listOf(online, offline), asOf = asOf)

        assertAmount("50", snapshot.perTxn.getValue(online.id).earned)
        assertEquals("online-spend", snapshot.perTxn.getValue(online.id).tierId)
        assertEquals(RewardConfidence.ELIGIBLE, snapshot.perTxn.getValue(online.id).confidence)
        assertAmount("10", snapshot.perTxn.getValue(offline.id).earned)
        assertEquals("base", snapshot.perTxn.getValue(offline.id).tierId)
        assertAmount("60", snapshot.earnedInCycle)
    }

    @Test
    fun `sbi cashback online overflow earns nothing and caps are separate`() {
        val sbi = card("sbi-cashback")
        val bigOnline = txn("50000", 2, RewardChannel.ONLINE)       // 2,500 gross, capped at 2,000
        val moreOnline = txn("10000", 3, RewardChannel.ONLINE)      // cap full: nothing
        val bigOffline = txn("300000", 4, RewardChannel.OFFLINE)    // 3,000 gross, capped at 2,000
        val snapshot = RewardEngine(sbi.reward, sbi.currency, CardContext(statementDay = 25))
            .evaluate(listOf(bigOnline, moreOnline, bigOffline), asOf = asOf)

        val first = snapshot.perTxn.getValue(bigOnline.id)
        assertAmount("2000", first.earned)
        assertAmount("2500", first.gross)
        assertEquals("online-spend-cap", first.cappedBy)
        // Overflow NONE: the capped part does not fall to the 1% tier.
        assertEquals(listOf("online-spend"), first.parts.map { it.tierId })
        assertAmount("0", snapshot.perTxn.getValue(moreOnline.id).earned)
        assertAmount("2000", snapshot.perTxn.getValue(bigOffline.id).earned)

        val buckets = snapshot.buckets.associateBy { it.bucket.id }
        assertAmount("2000", buckets.getValue("online-spend-cap").used)
        assertAmount("2000", buckets.getValue("base-cap").used)
        assertAmount("4000", buckets.getValue("total").used)
        assertAmount("0", buckets.getValue("total").remaining)
        assertAmount("4000", snapshot.earnedInCycle)
    }

    @Test
    fun `sbi cashback caps reset with the statement cycle`() {
        val sbi = card("sbi-cashback")
        val before = txn("50000", 10, RewardChannel.ONLINE, month = 5)  // cycle ending 25 May
        val after = txn("50000", 27, RewardChannel.ONLINE, month = 5)   // cycle ending 25 Jun
        val snapshot = RewardEngine(sbi.reward, sbi.currency, CardContext(statementDay = 25))
            .evaluate(listOf(before, after), asOf = asOf)

        assertAmount("2000", snapshot.perTxn.getValue(before.id).earned)
        assertAmount("2000", snapshot.perTxn.getValue(after.id).earned)
        assertEquals(LocalDate.of(2026, 5, 26), snapshot.cycle.start)
        assertEquals(LocalDate.of(2026, 6, 25), snapshot.cycle.end)
        assertAmount("2000", snapshot.earnedInCycle)
    }

    @Test
    fun `sbi cashback needs input when the channel is unknown and guesses the lower tier`() {
        val sbi = card("sbi-cashback")
        val unknown = txn("1000", 2, channel = null)
        val result = RewardEngine(sbi.reward, sbi.currency).evaluate(listOf(unknown), asOf = asOf)
            .perTxn.getValue(unknown.id)

        assertEquals(RewardConfidence.NEEDS_INPUT, result.confidence)
        assertEquals(RewardQuestionKind.CHANNEL, result.question?.kind)
        assertEquals(listOf("online-spend", "base"), result.question?.candidateTierIds)
        assertEquals("base", result.tierId)
        assertAmount("10", result.earned)
    }

    @Test
    fun `sbi cashback excludes fuel and keeps it out of the fee waiver`() {
        val sbi = card("sbi-cashback")
        val fuel = txn("3000", 2, RewardChannel.OFFLINE, merchant = "HPCL Petrol Pump")
        val shop = txn("3000", 3, RewardChannel.OFFLINE)
        val snapshot = RewardEngine(sbi.reward, sbi.currency, CardContext(anniversaryDate = LocalDate.of(2025, 1, 15)))
            .evaluate(listOf(fuel, shop), goals = RewardEngine.goalsOf(sbi), asOf = asOf)

        val fuelResult = snapshot.perTxn.getValue(fuel.id)
        assertTrue(fuelResult.excluded)
        assertAmount("0", fuelResult.earned)
        assertAmount("3000", snapshot.goals.single().spent)
    }

    @Test
    fun `refund reverses the earn and frees the cap`() {
        val sbi = card("sbi-cashback")
        val spend = txn("10000", 2, RewardChannel.ONLINE, merchant = "Amazon")
        val refund = txn("4000", 5, RewardChannel.ONLINE, merchant = "Amazon", refund = true)
        val snapshot = RewardEngine(sbi.reward, sbi.currency, CardContext(statementDay = 25))
            .evaluate(listOf(spend, refund), asOf = asOf)

        assertAmount("500", snapshot.perTxn.getValue(spend.id).earned)
        assertAmount("-200", snapshot.perTxn.getValue(refund.id).earned)
        assertAmount("300", snapshot.earnedInCycle)
        assertAmount("300", snapshot.buckets.first { it.bucket.id == "total" }.used)
        assertAmount("6000", snapshot.tiers.single().spend)
    }

    // ---- Axis Cashback: 2 / 5 / 7% marginal slabs on online spend ----------

    @Test
    fun `axis cashback applies marginal slabs across the cycle`() {
        val axis = card("axis-cashback")
        val first = txn("5000", 2, RewardChannel.ONLINE)    // 2% of 5,000 = 100
        val second = txn("35000", 3, RewardChannel.ONLINE)  // 5% of 35,000 = 1,750
        val third = txn("10000", 4, RewardChannel.ONLINE)   // 7% of 10,000 = 700
        val snapshot = RewardEngine(axis.reward, axis.currency, CardContext(statementDay = 25))
            .evaluate(listOf(first, second, third), asOf = asOf)

        assertAmount("100", snapshot.perTxn.getValue(first.id).earned)
        assertAmount("1750", snapshot.perTxn.getValue(second.id).earned)
        assertAmount("700", snapshot.perTxn.getValue(third.id).earned)
        assertAmount("2550", snapshot.earnedInCycle)
    }

    @Test
    fun `axis cashback one spend straddling slabs and the 4000 cap`() {
        val axis = card("axis-cashback")
        val straddle = txn("20000", 2, RewardChannel.ONLINE)  // 100 + 5% of 15,000 = 850
        val huge = txn("100000", 3, RewardChannel.ONLINE)     // would pass the 4,000 cap
        val later = txn("5000", 4, RewardChannel.ONLINE)      // cap full, overflow NONE
        val snapshot = RewardEngine(axis.reward, axis.currency, CardContext(statementDay = 25))
            .evaluate(listOf(straddle, huge, later), asOf = asOf)

        assertAmount("850", snapshot.perTxn.getValue(straddle.id).earned)
        assertAmount("3150", snapshot.perTxn.getValue(huge.id).earned)
        // The slab maximums (100 + 1,750 + 2,150) add up to the 4,000 bucket.
        assertAmount("4000", snapshot.buckets.first { it.bucket.id == "online-spends-cap" }.used)
        assertAmount("0", snapshot.perTxn.getValue(later.id).earned)
        assertAmount("4000", snapshot.earnedInCycle)
    }

    @Test
    fun `axis cashback offline earns the flat base rate`() {
        val axis = card("axis-cashback")
        val offline = txn("2000", 2, RewardChannel.OFFLINE)
        val result = RewardEngine(axis.reward, axis.currency).evaluate(listOf(offline), asOf = asOf)
            .perTxn.getValue(offline.id)
        assertEquals("base", result.tierId)
        assertAmount("15", result.earned)
    }

    // ---- Axis SuperMoney: 3% UPI via the app (min 100), else 1%, 500 cap ----

    @Test
    fun `supermoney pays 3 percent for app upi above the minimum and 1 percent otherwise`() {
        val card = card("axis-supermoney-rupay")
        val viaApp = txn("1000", 2, RewardChannel.UPI, upiApp = "super.money")
        val small = txn("50", 3, RewardChannel.UPI, upiApp = "super.money")
        val otherApp = txn("1000", 4, RewardChannel.UPI, upiApp = "other")
        val swipe = txn("1000", 5, RewardChannel.OFFLINE)
        val snapshot = RewardEngine(card.reward, card.currency, CardContext(statementDay = 25))
            .evaluate(listOf(viaApp, small, otherApp, swipe), asOf = asOf)

        assertAmount("30", snapshot.perTxn.getValue(viaApp.id).earned)
        assertEquals("upi-scan-pay", snapshot.perTxn.getValue(viaApp.id).tierId)
        assertAmount("0.50", snapshot.perTxn.getValue(small.id).earned)
        assertEquals("base", snapshot.perTxn.getValue(small.id).tierId)
        assertAmount("10", snapshot.perTxn.getValue(otherApp.id).earned)
        assertAmount("10", snapshot.perTxn.getValue(swipe.id).earned)
        assertEquals(RewardConfidence.ELIGIBLE, snapshot.perTxn.getValue(swipe.id).confidence)
    }

    @Test
    fun `supermoney shares one 500 cap across both tiers`() {
        val card = card("axis-supermoney-rupay")
        val viaApp = txn("15000", 2, RewardChannel.UPI, upiApp = "super.money")  // 450
        val swipe = txn("10000", 3, RewardChannel.OFFLINE)                       // 100 gross, 50 left
        val more = txn("1000", 4, RewardChannel.UPI, upiApp = "super.money")     // nothing left
        val snapshot = RewardEngine(card.reward, card.currency, CardContext(statementDay = 25))
            .evaluate(listOf(viaApp, swipe, more), asOf = asOf)

        assertAmount("450", snapshot.perTxn.getValue(viaApp.id).earned)
        assertAmount("50", snapshot.perTxn.getValue(swipe.id).earned)
        assertEquals("total", snapshot.perTxn.getValue(swipe.id).cappedBy)
        assertAmount("0", snapshot.perTxn.getValue(more.id).earned)
        assertAmount("500", snapshot.earnedInCycle)
        assertAmount("0", snapshot.headlineBucket!!.remaining)
    }

    @Test
    fun `supermoney asks which app when it cannot tell, then learns the answer`() {
        val card = card("axis-supermoney-rupay")
        val engine = RewardEngine(card.reward, card.currency, CardContext(statementDay = 25))
        val upi = txn("1000", 2, RewardChannel.UPI, merchant = "Corner Cafe")

        val asked = engine.evaluate(listOf(upi), asOf = asOf).perTxn.getValue(upi.id)
        assertEquals(RewardConfidence.NEEDS_INPUT, asked.confidence)
        assertEquals(RewardQuestionKind.UPI_APP, asked.question?.kind)
        assertEquals("super.money", asked.question?.upiApp)
        assertAmount("10", asked.earned) // best guess: the base tier

        val hint = RewardHint(RewardSignals.normalizeMerchant("Corner Cafe"), tierId = "upi-scan-pay")
        val learned = engine.evaluate(listOf(upi), hints = listOf(hint), asOf = asOf).perTxn.getValue(upi.id)
        assertEquals(RewardConfidence.LEARNED, learned.confidence)
        assertNull(learned.question)
        assertAmount("30", learned.earned)

        // A learned "yes" still can't beat the tier's minimum transaction.
        val small = txn("60", 3, RewardChannel.UPI, merchant = "Corner Cafe")
        val smallResult = engine.evaluate(listOf(small), hints = listOf(hint), asOf = asOf).perTxn.getValue(small.id)
        assertEquals("base", smallResult.tierId)
        assertAmount("0.60", smallResult.earned)
    }

    @Test
    fun `per transaction override beats a learned hint`() {
        val card = card("axis-supermoney-rupay")
        val hint = RewardHint(RewardSignals.normalizeMerchant("Corner Cafe"), tierId = "upi-scan-pay")
        val upi = txn("1000", 2, RewardChannel.UPI, merchant = "Corner Cafe", override = RewardOverride(tierId = "base"))
        val excluded = txn("1000", 3, RewardChannel.UPI, merchant = "Corner Cafe", override = RewardOverride(excluded = true))
        val snapshot = RewardEngine(card.reward, card.currency)
            .evaluate(listOf(upi, excluded), hints = listOf(hint), asOf = asOf)

        assertEquals("base", snapshot.perTxn.getValue(upi.id).tierId)
        assertEquals(RewardConfidence.ELIGIBLE, snapshot.perTxn.getValue(upi.id).confidence)
        assertTrue(snapshot.perTxn.getValue(excluded.id).excluded)
        assertAmount("0", snapshot.perTxn.getValue(excluded.id).earned)
    }

    // ---- Points per 150 block ---------------------------------------------

    @Test
    fun `points card floors to whole 150 blocks`() {
        val card = card("bob-hpcl-energie")
        val small = txn("149", 2)                      // no full block
        val normal = txn("1000", 3)                    // 6 blocks x 2 = 12
        val grocery = txn("1000", 4, category = "Groceries") // 6 blocks x 10 = 60
        val snapshot = RewardEngine(card.reward, card.currency).evaluate(listOf(small, normal, grocery), asOf = asOf)

        assertAmount("0", snapshot.perTxn.getValue(small.id).earned)
        assertAmount("12", snapshot.perTxn.getValue(normal.id).earned)
        assertAmount("3", snapshot.perTxn.getValue(normal.id).earnedValue) // 12 x 0.25
        assertAmount("60", snapshot.perTxn.getValue(grocery.id).earned)
        assertEquals(RewardConfidence.LIKELY, snapshot.perTxn.getValue(grocery.id).confidence)
        assertEquals(RewardUnit.POINTS, snapshot.unit)
    }

    @Test
    fun `capped accelerated points overflow into the base tier`() {
        val program = RewardProgram(
            unit = RewardUnit.POINTS, unitValue = 0.25, rounding = RewardRounding.FLOOR_PER_BLOCK,
            tiers = listOf(
                RewardTier("dining", "Dining 10X", EarnRate(20.0, 150.0), TierMatch(categories = listOf("dining")), listOf("fast")),
                RewardTier("base", "Base", EarnRate(2.0, 150.0))
            ),
            capBuckets = listOf(CapBucket("fast", limit = 1000.0, period = RewardPeriod.CALENDAR_MONTH))
        )
        val dinner = txn("15000", 2, category = "Food & Dining") // 2,000 gross, 1,000 cap
        val result = RewardEngine(program, "INR").evaluate(listOf(dinner), asOf = asOf).perTxn.getValue(dinner.id)

        // Half the spend used the cap; the other 7,500 earns base: 50 blocks x 2.
        assertEquals(listOf("dining", "base"), result.parts.map { it.tierId })
        assertAmount("7500", result.parts[0].spend)
        assertAmount("1000", result.parts[0].earned)
        assertAmount("100", result.parts[1].earned)
        assertAmount("1100", result.earned)
        assertEquals("fast", result.cappedBy)
    }

    @Test
    fun `spend cap limits the qualifying amount`() {
        val program = RewardProgram(
            tiers = listOf(
                RewardTier("online", "Online 5%", EarnRate(5.0, 100.0), TierMatch(channels = listOf(RewardChannel.ONLINE)),
                    listOf("spend"), overflow = TierOverflow.NONE),
                RewardTier("base", "Base 1%", EarnRate(1.0, 100.0))
            ),
            capBuckets = listOf(CapBucket("spend", limit = 10000.0, unit = CapUnit.SPEND, period = RewardPeriod.CALENDAR_MONTH))
        )
        val big = txn("25000", 2, RewardChannel.ONLINE)
        val result = RewardEngine(program, "INR").evaluate(listOf(big), asOf = asOf).perTxn.getValue(big.id)
        assertAmount("500", result.earned)
        assertEquals("spend", result.cappedBy)
    }

    // ---- confidence, currency, periods, goals ------------------------------

    @Test
    fun `channel guessed from the merchant is only likely`() {
        val sbi = card("sbi-cashback")
        val guessed = txn("1000", 2, RewardChannel.ONLINE, merchant = "Amazon", channelInferred = true)
        val result = RewardEngine(sbi.reward, sbi.currency).evaluate(listOf(guessed), asOf = asOf).perTxn.getValue(guessed.id)
        assertEquals(RewardConfidence.LIKELY, result.confidence)
        assertAmount("50", result.earned)
    }

    @Test
    fun `foreign currency spend is never converted`() {
        val sbi = card("sbi-cashback")
        val usd = txn("100", 2, RewardChannel.ONLINE, currency = "USD")
        val snapshot = RewardEngine(sbi.reward, sbi.currency, CardContext(anniversaryDate = LocalDate.of(2025, 1, 15)))
            .evaluate(listOf(usd), goals = RewardEngine.goalsOf(sbi), asOf = asOf)
        val result = snapshot.perTxn.getValue(usd.id)
        assertEquals(RewardConfidence.NEEDS_INPUT, result.confidence)
        assertEquals(RewardQuestionKind.CURRENCY, result.question?.kind)
        assertAmount("0", result.earned)
        assertAmount("0", snapshot.goals.single().spent)
    }

    @Test
    fun `cap period override moves a calendar month cap onto the statement cycle`() {
        val program = RewardProgram(
            tiers = listOf(RewardTier("base", "5%", EarnRate(5.0, 100.0), capBuckets = listOf("cap"))),
            capBuckets = listOf(CapBucket("cap", limit = 100.0, period = RewardPeriod.CALENDAR_MONTH))
        )
        val lateMay = txn("2000", 28, month = 5)
        val earlyJune = txn("2000", 3)
        val calendar = RewardEngine(program, "INR", CardContext(statementDay = 25))
            .evaluate(listOf(lateMay, earlyJune), asOf = asOf)
        assertAmount("100", calendar.perTxn.getValue(earlyJune.id).earned) // new month, fresh cap

        val statement = RewardEngine(program, "INR", CardContext(statementDay = 25, capPeriodOverride = RewardPeriod.STATEMENT_CYCLE))
            .evaluate(listOf(lateMay, earlyJune), asOf = asOf)
        assertAmount("0", statement.perTxn.getValue(earlyJune.id).earned)  // same cycle, cap used
        assertEquals(RewardPeriod.STATEMENT_CYCLE, statement.buckets.single().period)
    }

    @Test
    fun `period windows`() {
        val june20 = LocalDate.of(2026, 6, 20)
        assertEquals(
            PeriodWindow(LocalDate.of(2026, 5, 26), LocalDate.of(2026, 6, 25)),
            RewardPeriods.statementCycle(june20, 25)
        )
        assertEquals(
            PeriodWindow(LocalDate.of(2026, 6, 16), LocalDate.of(2026, 7, 15)),
            RewardPeriods.statementCycle(june20, 15)
        )
        // Statement day 31 closes on the last day of a short month.
        assertEquals(
            PeriodWindow(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)),
            RewardPeriods.statementCycle(LocalDate.of(2026, 2, 10), 31)
        )
        assertTrue(RewardPeriods.statementCycle(june20, null).approximate)
        assertEquals(
            PeriodWindow(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30)),
            RewardPeriods.calendarQuarter(june20)
        )
        val anniversary = LocalDate.of(2024, 8, 10)
        assertEquals(
            PeriodWindow(LocalDate.of(2025, 8, 10), LocalDate.of(2026, 8, 9)),
            RewardPeriods.cardYear(june20, anniversary)
        )
        assertEquals(
            PeriodWindow(LocalDate.of(2026, 5, 10), LocalDate.of(2026, 8, 9)),
            RewardPeriods.cardQuarter(june20, anniversary)
        )
        val context = CardContext(anniversaryDate = anniversary)
        assertEquals(
            PeriodWindow(anniversary, LocalDate.of(2025, 8, 9)),
            RewardPeriods.windowFor(RewardPeriod.FIRST_CARD_YEAR, june20, context)
        )
        assertNull(RewardPeriods.windowFor(RewardPeriod.FIRST_CARD_YEAR, june20, CardContext()))
        assertTrue(RewardPeriods.windowFor(RewardPeriod.CARD_YEAR, june20, CardContext())!!.approximate)
    }

    @Test
    fun `fee waiver progress and required monthly pace`() {
        val goal = SpendGoalSpec("fee-waiver", SpendGoalKind.FEE_WAIVER, BigDecimal("100000"), RewardPeriod.CARD_YEAR)
        val program = RewardProgram(tiers = listOf(RewardTier("base", "1%", EarnRate(1.0, 100.0))))
        val context = CardContext(anniversaryDate = LocalDate.of(2024, 9, 22))
        val txns = listOf(
            txn("40000", 2, month = 1),
            txn("22400", 3, month = 3),
            txn("5000", 9, month = 3, refund = true)
        )
        val progress = RewardEngine(program, "INR", context)
            .evaluate(txns, goals = listOf(goal), asOf = asOf).goals.single()

        assertAmount("57400", progress.spent)
        assertAmount("42600", progress.remaining)
        assertEquals(LocalDate.of(2026, 9, 21), progress.window!!.end)
        assertEquals(94, progress.daysLeft)
        // 42,600 over 94 days (3.09 months) = 13,794.2, rounded up to the rupee.
        assertAmount("13795", progress.requiredMonthlyPace)
        assertFalse(progress.achieved)
        assertFalse(progress.needsAnniversary)
    }

    @Test
    fun `goal without an anniversary falls back to the calendar year and says so`() {
        val goal = SpendGoalSpec("fee-waiver", SpendGoalKind.FEE_WAIVER, BigDecimal("1000"), RewardPeriod.CARD_YEAR)
        val program = RewardProgram(tiers = listOf(RewardTier("base", "1%", EarnRate(1.0, 100.0))))
        val progress = RewardEngine(program, "INR")
            .evaluate(listOf(txn("1500", 2)), goals = listOf(goal), asOf = asOf).goals.single()
        assertTrue(progress.achieved)
        assertTrue(progress.needsAnniversary)
        assertAmount("0", progress.requiredMonthlyPace)
    }

    // ---- signals -----------------------------------------------------------

    @Test
    fun `signals read the channel from sms wording`() {
        assertEquals(RewardChannel.UPI, RewardSignals.detectChannel("Spent Rs.250 via UPI on card XX1234"))
        assertEquals(RewardChannel.ONLINE, RewardSignals.detectChannel("Online transaction of Rs 999 on your card"))
        assertEquals(RewardChannel.OFFLINE, RewardSignals.detectChannel("Rs 500 spent at POS terminal"))
        assertNull(RewardSignals.detectChannel("Rs 500 spent on your card at a store"))
        assertEquals(RewardChannel.ONLINE, RewardSignals.inferChannel("AMAZON PAY INDIA"))
        assertNull(RewardSignals.inferChannel("Corner Cafe"))
        assertEquals("corner cafe", RewardSignals.normalizeMerchant("  Corner-Cafe!! "))
        assertTrue(RewardSignals.looksLikeRefund("Amazon", "Refund of Rs 500 credited to your card"))
        assertFalse(RewardSignals.looksLikeRefund("Payment received", "Thank you for your payment"))
        assertEquals(emptySet<String>(), RewardSignals.catalogCategories("Others", "Corner Cafe"))
    }
}
