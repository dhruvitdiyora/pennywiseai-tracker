package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.repository.CardRewardsRepository.Companion.toHint
import com.pennywiseai.tracker.data.repository.CardRewardsRepository.Companion.toRewardTxn
import com.pennywiseai.tracker.data.repository.CardRewardsRepository.Companion.toSpec
import com.pennywiseai.tracker.domain.rewards.RewardChannel
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

/** How stored rows become engine input. */
class CardRewardsRepositoryMappingTest {

    private fun transaction(
        type: TransactionType = TransactionType.CREDIT,
        merchant: String = "Sample Store",
        sms: String? = null,
        account: String? = "0000",
        deleted: Boolean = false,
        tierId: String? = null,
        channel: String? = null,
        excluded: Boolean? = null
    ) = TransactionEntity(
        id = 5, amount = BigDecimal("500"), merchantName = merchant, category = "Shopping",
        transactionType = type, dateTime = LocalDateTime.of(2026, 6, 2, 9, 0),
        smsBody = sms, bankName = "Example Bank", accountNumber = account,
        transactionHash = "synthetic-mapping", isDeleted = deleted,
        rewardTierId = tierId, rewardChannel = channel, rewardExcluded = excluded
    )

    @Test
    fun cardSpendMapsWithTheChannelTheSmsStates() {
        val txn = transaction(sms = "Rs 500 spent via UPI on your card")
            .toRewardTxn("0000")
        assertNotNull(txn)
        assertEquals(RewardChannel.UPI, txn!!.channel)
        assertFalse(txn.channelInferred)
        assertFalse(txn.isRefund)
        assertNull(txn.override)
    }

    @Test
    fun onlineMerchantIsOnlyAGuess() {
        val txn = transaction(merchant = "Amazon", sms = "Rs 500 spent on your card").toRewardTxn("0000")!!
        assertEquals(RewardChannel.ONLINE, txn.channel)
        assertTrue(txn.channelInferred)
    }

    @Test
    fun billPaymentsTransfersAndOtherAccountsAreLeftOut() {
        assertNull(transaction(type = TransactionType.INCOME, merchant = "Payment received").toRewardTxn("0000"))
        assertNull(transaction(type = TransactionType.TRANSFER).toRewardTxn("0000"))
        assertNull(transaction(type = TransactionType.INVESTMENT).toRewardTxn("0000"))
        assertNull(transaction(account = null).toRewardTxn("0000"))
        assertNull(transaction(account = "1111").toRewardTxn("0000"))
        assertNull(transaction(deleted = true).toRewardTxn("0000"))
    }

    @Test
    fun refundOnTheCardReversesEarn() {
        val txn = transaction(type = TransactionType.INCOME, sms = "Refund of Rs 500 credited to your card")
            .toRewardTxn("0000")
        assertTrue(txn!!.isRefund)
    }

    @Test
    fun storedAnswerBecomesAnOverride() {
        val txn = transaction(tierId = "base", channel = "OFFLINE", excluded = false).toRewardTxn("0000")!!
        assertEquals("base", txn.override?.tierId)
        assertEquals(RewardChannel.OFFLINE, txn.override?.channel)
        assertEquals(false, txn.override?.excluded)
        // An unknown stored value is ignored rather than crashing.
        assertNull(transaction(channel = "CARRIER_PIGEON").toRewardTxn("0000")!!.override)
    }

    @Test
    fun hintAndGoalRowsMapToEngineTypes() {
        val hint = RewardHintEntity(cardId = 1, merchant = "corner cafe", tierId = "base", channel = "UPI", timesConfirmed = 3)
            .toHint()
        assertEquals("corner cafe", hint.merchant)
        assertEquals(RewardChannel.UPI, hint.channel)
        assertEquals(3, hint.timesConfirmed)

        val goal = CardSpendGoalEntity(
            cardId = 1, goalKey = "fee-waiver", kind = "FEE_WAIVER", target = BigDecimal("100000"), period = "CARD_YEAR"
        ).toSpec()
        assertEquals(SpendGoalKind.FEE_WAIVER, goal.kind)
        assertEquals(RewardPeriod.CARD_YEAR, goal.period)
        // Unknown names fall back instead of throwing.
        val odd = CardSpendGoalEntity(cardId = 1, goalKey = "x", kind = "??", period = "??").toSpec()
        assertEquals(SpendGoalKind.MILESTONE, odd.kind)
        assertEquals(RewardPeriod.CARD_YEAR, odd.period)
    }
}
