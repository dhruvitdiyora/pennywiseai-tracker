package com.pennywiseai.tracker.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.review.CycleTotal
import com.pennywiseai.tracker.presentation.insights.IncomeSpendCard
import com.pennywiseai.tracker.presentation.transactions.ExtraTotal
import com.pennywiseai.tracker.presentation.transactions.ExtraTotalKind
import com.pennywiseai.tracker.presentation.transactions.TransactionTotalsCard
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.TransactionItem
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What the December 2026 upstream merge (869ff2df) brought into Cashiro components: money back
 * on list rows (#1745), an account's transfers split into in and out (#1640), and Insights'
 * income beside spending (#1733). Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class MergeDecemberVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun moneyBackRows_light() = capture(dark = false) { MoneyBackRows() }

    @Test
    @Config(qualifiers = "+night")
    fun moneyBackRows_dark() = capture(dark = true) { MoneyBackRows() }

    @Test
    fun transferInOutTotals_light() = capture(dark = false) { TransferTotals() }

    @Test
    @Config(qualifiers = "+night")
    fun transferInOutTotals_dark() = capture(dark = true) { TransferTotals() }

    @Test
    fun incomeSpendCard_light() = capture(dark = false) { IncomeSpend() }

    @Test
    @Config(qualifiers = "+night")
    fun incomeSpendCard_dark() = capture(dark = true) { IncomeSpend() }

    @Composable
    private fun MoneyBackRows() {
        val purchase = txn(1, "Example Store", "Shopping", "1200", TransactionType.EXPENSE).copy(refundedTotal = BigDecimal("450"))
        val refund = txn(2, "Example Store refund", "Refunds", "450", TransactionType.INCOME).copy(refundLinkedTotal = BigDecimal("450"))
        val plain = txn(3, "Example Cafe", "Food & Dining", "180", TransactionType.EXPENSE)
        val rows = listOf(purchase, refund, plain)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            rows.forEachIndexed { index, row ->
                TransactionItem(transaction = row, listItemPosition = ListItemPosition.from(index, rows.size))
            }
        }
    }

    @Composable
    private fun TransferTotals() {
        TransactionTotalsCard(
            income = BigDecimal("52000"),
            expenses = BigDecimal("18450.75"),
            netBalance = BigDecimal("33549.25"),
            currency = "INR",
            extra = ExtraTotal(
                kind = ExtraTotalKind.TRANSFER,
                amount = BigDecimal("30000"),
                transferIn = BigDecimal("12000"),
                transferOut = BigDecimal("18000"),
            ),
        )
    }

    @Composable
    private fun IncomeSpend() {
        val first = LocalDate.of(2026, 7, 1)
        val cycles = listOf("48000" to "31000", "50000" to "52500", "50000" to "28000", "51000" to "36000", "52000" to "18450")
            .mapIndexed { i, (income, spent) ->
                val start = first.plusMonths(i.toLong())
                CycleTotal(start, start.plusMonths(1).minusDays(1), BigDecimal(income), BigDecimal(spent), mapOf("Shopping" to BigDecimal(spent)))
            }
        IncomeSpendCard(
            cycles = cycles,
            currency = "INR",
            selectedCycle = cycles[3].start,
            onSelectCycle = {},
            onSeeSpending = {},
            onSeeIncome = {},
        )
    }

    private fun capture(dark: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(modifier = Modifier.padding(Dimensions.Padding.content)) { content() }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun txn(id: Long, merchant: String, category: String, amount: String, type: TransactionType) = TransactionEntity(
        id = id,
        amount = BigDecimal(amount),
        merchantName = merchant,
        category = category,
        transactionType = type,
        dateTime = LocalDateTime.of(2026, 11, 20, 10, 30).plusHours(id),
        transactionHash = "h$id",
        currency = "INR",
    )
}
