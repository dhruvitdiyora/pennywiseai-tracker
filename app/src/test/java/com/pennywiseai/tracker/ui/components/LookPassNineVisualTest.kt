package com.pennywiseai.tracker.ui.components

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
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.repository.PersonLoanSummary
import com.pennywiseai.tracker.data.repository.PersonWithSummary
import com.pennywiseai.tracker.domain.spending.CardStatementCycles
import com.pennywiseai.tracker.presentation.accounts.bills.CurrentBillCard
import com.pennywiseai.tracker.presentation.accounts.rewards.StatementDatesLine
import com.pennywiseai.tracker.presentation.people.PersonalDashboardContent
import com.pennywiseai.tracker.presentation.people.PersonalDashboardUiState
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/** Proof images for 601-603: people tiles, an overdue carried-over bill, chart date labels. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h1500dp-440dpi")
class LookPassNineVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = LocalDate.of(2026, 3, 20)

    @Test fun people_light() = shot(dark = false) { People() }

    @Test @Config(qualifiers = "+night")
    fun people_dark() = shot(dark = true) { People() }

    @Test fun bills_light() = shot(dark = false) { Padded { Bills() } }

    @Test @Config(qualifiers = "+night")
    fun bills_dark() = shot(dark = true) { Padded { Bills() } }

    @Test fun charts_light() = shot(dark = false) { Padded { Charts() } }

    @Test @Config(qualifiers = "+night")
    fun charts_dark() = shot(dark = true) { Padded { Charts() } }

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Composable
    private fun Padded(content: @Composable () -> Unit) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) { content() }
    }

    private fun d(amount: String) = BigDecimal(amount)

    /** 601: short, long and very long amounts. */
    @Composable
    private fun People() {
        val balances = listOf("Asha" to "34000.55", "Ben" to "-12345678900.75", "Chris" to "-120000.75")
        PersonalDashboardContent(
            state = PersonalDashboardUiState(
                userName = "App user",
                people = balances.mapIndexed { i, (name, net) ->
                    PersonWithSummary(
                        person = PersonEntity(id = i + 1L, name = name, normalizedName = name.lowercase()),
                        summary = PersonLoanSummary(
                            personId = i + 1L,
                            personName = name,
                            netByCurrency = mapOf("INR" to d(net)),
                        ),
                    )
                },
                isLoading = false,
            ),
            onNavigateBack = {},
            onNavigateToContacts = {},
            onNavigateToLoans = {},
            onNavigateToPerson = {},
        )
    }

    /** 602: the Accounts tile's line and Card bills, for a bill carried over past its due date. */
    @Composable
    private fun Bills() {
        listOf(
            // Only the earlier bill is unpaid; then the current one too, not due yet.
            listOf("2026-01-20" to "700", "2026-03-18" to "300") to "1000",
            listOf("2026-01-20" to "700", "2026-02-20" to "500") to "1200",
        ).forEach { (charges, owed) ->
            val card = AccountBalanceEntity(
                bankName = "Demo Card",
                accountLast4 = "1234",
                balance = d(owed),
                creditLimit = d("100000"),
                timestamp = today.atStartOfDay(),
                isCreditCard = true,
                currency = "INR",
                statementDay = 12,
                cardDueDay = 2,
            )
            val rows = charges.mapIndexed { i, (on, amount) ->
                TransactionEntity(
                    id = i + 1L,
                    amount = d(amount),
                    merchantName = "Grocer",
                    category = "Groceries",
                    transactionType = TransactionType.CREDIT,
                    dateTime = LocalDate.parse(on).atTime(LocalTime.NOON),
                    transactionHash = "demo$i",
                    bankName = "Demo Card",
                    accountNumber = "1234",
                    currency = "INR",
                )
            }
            val statements = CardStatementCycles.build(card, rows, today)
            StatementDatesLine(
                statementDay = card.statementDay,
                onSetStatementDay = {},
                dueDay = card.cardDueDay,
                dueStatus = statements.dueStatus(today),
                today = today,
            )
            CurrentBillCard(statements = statements, bill = statements.current!!, today = today, onPay = {})
        }
    }

    /** 603: two, four, nine and thirty points, each date under its point. */
    @Composable
    private fun Charts() {
        listOf(2 to 200, 4 to 180, 9 to 180, 30 to 260).forEach { (count, height) ->
            GlassCard {
                BalanceChart(
                    primaryCurrency = "INR",
                    balanceHistory = (0 until count).map { i ->
                        BalancePoint(today.minusDays(count - 1L - i).atStartOfDay(), d("${20000 + i % 5 * 4000}"))
                    },
                    height = height,
                    scaleToData = height < 260,
                )
            }
        }
    }
}
