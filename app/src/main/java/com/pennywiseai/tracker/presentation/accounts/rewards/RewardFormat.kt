package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.rewards.CatalogCard
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.RewardUnit
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate

/*
 * How reward figures are written. Cashback is money in the card's currency
 * and always goes through CurrencyFormatter with that currency; points and
 * miles are counts, with their money value shown beside them where it helps.
 */

/**
 * Reward [units] as text: "₹420" for cashback, "1,250 pts" for points.
 * Counts follow amount privacy too: a hidden screen shows the same mask.
 */
@Composable
internal fun rewardText(units: BigDecimal, unit: RewardUnit, currency: String): String = when (unit) {
    RewardUnit.CASHBACK -> CurrencyFormatter.formatCurrency(units, currency)
    RewardUnit.POINTS -> stringResource(R.string.reward_points, countText(units, currency))
    RewardUnit.MILES -> stringResource(R.string.reward_miles, countText(units, currency))
}

/** [rewardText] with the money value of points or miles: "1,250 pts (about ₹312)". */
@Composable
internal fun rewardTextWithValue(units: BigDecimal, unit: RewardUnit, unitValue: BigDecimal, currency: String): String {
    val value = CurrencyFormatter.formatCurrency(units.multiply(unitValue).setScale(2, RoundingMode.HALF_UP), currency)
    return when (unit) {
        RewardUnit.CASHBACK -> CurrencyFormatter.formatCurrency(units, currency)
        RewardUnit.POINTS -> stringResource(R.string.reward_points_value, countText(units, currency), value)
        RewardUnit.MILES -> stringResource(R.string.reward_miles_value, countText(units, currency), value)
    }
}

/** A points count, masked like money while amounts are hidden. */
private fun countText(units: BigDecimal, currency: String): String {
    // Reuse the formatter's own mask rather than reading the privacy flag here.
    val probe = CurrencyFormatter.formatCurrency(BigDecimal.ZERO, currency)
    val unmasked = CurrencyFormatter.formatCurrency(BigDecimal.ZERO, currency, maskIfHidden = false)
    if (probe != unmasked) return probe
    return NumberFormat.getIntegerInstance().format(units.setScale(0, RoundingMode.HALF_UP))
}

@Composable
internal fun periodLabel(period: RewardPeriod): String = stringResource(
    when (period) {
        RewardPeriod.TRANSACTION -> R.string.reward_period_transaction
        RewardPeriod.STATEMENT_CYCLE -> R.string.reward_period_statement
        RewardPeriod.CALENDAR_MONTH -> R.string.reward_period_month
        RewardPeriod.CALENDAR_QUARTER -> R.string.reward_period_quarter
        RewardPeriod.CARD_QUARTER -> R.string.reward_period_card_quarter
        RewardPeriod.CALENDAR_YEAR -> R.string.reward_period_year
        RewardPeriod.CARD_YEAR -> R.string.reward_period_card_year
        RewardPeriod.FIRST_CARD_YEAR -> R.string.reward_period_first_year
    }
)

internal fun shortDate(date: LocalDate): String = AppDates.dateFormatter().format(date)

/** The bank's display name for a catalog issuer slug, used for logos and brand colour. */
internal fun issuerDisplayName(issuer: String): String = ISSUER_NAMES[issuer]
    ?: issuer.split('-').joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

internal fun networkDisplayName(network: String): String = when (network) {
    "visa" -> "Visa"
    "mastercard" -> "Mastercard"
    "rupay" -> "RuPay"
    "amex" -> "Amex"
    "diners" -> "Diners"
    "discover" -> "Discover"
    "jcb" -> "JCB"
    "unionpay" -> "UnionPay"
    else -> network.replaceFirstChar { it.uppercase() }
}

/** The best headline rate of a card, e.g. "5% online", from its first tier's label. */
internal fun CatalogCard.headline(): String =
    reward.tiers.firstOrNull()?.label?.takeIf { it.isNotBlank() } ?: name

private val ISSUER_NAMES = mapOf(
    "sbi" to "SBI Card",
    "axis" to "Axis Bank",
    "yes" to "Yes Bank",
    "hdfc" to "HDFC Bank",
    "bob" to "Bank of Baroda",
    "icici" to "ICICI Bank",
    "indusind" to "IndusInd Bank",
    "au" to "AU Small Finance Bank",
    "kotak" to "Kotak Mahindra Bank",
    "idfc-first" to "IDFC First Bank",
    "standard-chartered" to "Standard Chartered",
    "rbl" to "RBL Bank",
    "hsbc" to "HSBC",
    "amex" to "American Express",
    "federal" to "Federal Bank",
    "equitas" to "Equitas Small Finance Bank",
    "boi" to "Bank of India",
    "canara" to "Canara Bank",
    "idbi" to "IDBI Bank",
    "kvb" to "Karur Vysya Bank",
    "onecard" to "OneCard",
    "pnb" to "Punjab National Bank",
    "slice" to "Slice",
    "south-indian" to "South Indian Bank",
    "union" to "Union Bank of India"
)
