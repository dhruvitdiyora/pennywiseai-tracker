package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.repository.PersonLoanSummary
import com.pennywiseai.tracker.data.repository.PersonWithSummary
import com.pennywiseai.tracker.domain.review.CycleTotal
import com.pennywiseai.tracker.domain.spending.CardDueStatus
import com.pennywiseai.tracker.domain.spending.CardStatementCycles
import com.pennywiseai.tracker.presentation.accounts.balanceTrend
import com.pennywiseai.tracker.presentation.accounts.bills.CurrentBillCard
import com.pennywiseai.tracker.presentation.accounts.rewards.StatementDatesLine
import com.pennywiseai.tracker.presentation.analytics.SpendingBarChart
import com.pennywiseai.tracker.presentation.home.UpcomingSubscriptionsCard
import com.pennywiseai.tracker.presentation.insights.CycleBars
import com.pennywiseai.tracker.presentation.people.ContactsScreenContent
import com.pennywiseai.tracker.presentation.people.PeopleUiState
import com.pennywiseai.tracker.presentation.settings.SettingsSwitchRow
import com.pennywiseai.tracker.presentation.transactions.RECEIPT_DATE_CHIP_MAX_FRACTION
import com.pennywiseai.tracker.presentation.transactions.TxnReceiptChip
import com.pennywiseai.tracker.presentation.transactions.TxnReceiptChipIcon
import com.pennywiseai.tracker.presentation.transactions.TxnReceiptRow
import com.pennywiseai.tracker.ui.components.cards.BalanceSparkline
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.NetWorthTrendChart
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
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
import java.time.LocalTime

/** Proof images for 501-509 and 419: chart labels, balance trends, card bills, people tiles, references. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h1600dp-440dpi")
class LookPassEightVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = LocalDate.of(2026, 3, 20)

    @Test fun charts_light() = shot(dark = false) { Charts() }

    @Test @Config(qualifiers = "+night")
    fun charts_dark() = shot(dark = true) { Charts() }

    @Test fun cards_light() = shot(dark = false) { Cards() }

    @Test @Config(qualifiers = "+night")
    fun cards_dark() = shot(dark = true) { Cards() }

    @Test fun contacts_light() = shot(dark = false, scroll = false) { Contacts() }

    @Test @Config(qualifiers = "+night")
    fun contacts_dark() = shot(dark = true, scroll = false) { Contacts() }

    private fun shot(dark: Boolean, scroll: Boolean = true, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (scroll) {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()).padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) { content() }
                    } else {
                        content()
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun d(amount: String) = BigDecimal(amount)

    private fun account(balance: String, on: LocalDate, hour: Int = 9) = AccountBalanceEntity(
        bankName = "Test Bank",
        accountLast4 = "0000",
        balance = d(balance),
        timestamp = on.atTime(hour, 0),
        currency = "INR",
    )

    @Composable
    private fun Charts() {
        // 508: high and low on the axis, the dates alone under the plot.
        NetWorthTrendChart(
            values = listOf("3040000", "3035000", "3030000", "3025000", "3060000", "3035000", "3010000").map(::d),
            endDate = today,
            currency = "INR",
            isBalanceHidden = false,
            isApproximate = false,
            pointRingColor = MaterialTheme.colorScheme.background,
        )
        // 503: the Net worth trend, a 1% move.
        BalanceChart(
            primaryCurrency = "INR",
            balanceHistory = listOf("3060000", "3040000", "3010000").mapIndexed { i, v ->
                BalancePoint(today.minusDays(4L - 2 * i).atStartOfDay(), d(v))
            },
            scaleToData = true,
        )
        // 502: ends today at the current balance, one date each.
        val latest = account("700", today.minusDays(5), 18)
        BalanceChart(
            primaryCurrency = "INR",
            balanceHistory = balanceTrend(
                listOf(latest, account("16000", today.minusDays(5)), account("0", today.minusDays(7))),
                latest,
                today,
            ),
            height = 180,
            scaleToData = true,
        )
        // A negative balance keeps its sign.
        BalanceChart(
            primaryCurrency = "USD",
            balanceHistory = listOf("-4000", "-2500", "-3000").mapIndexed { i, v ->
                BalancePoint(today.minusDays(4L - 2 * i).atStartOfDay(), d(v), "USD")
            },
            height = 180,
            scaleToData = true,
        )
        // 501: one unit per chart.
        BalanceSparkline(
            data = listOf("92000", "110000", "140000").map(::d),
            lineColor = MaterialTheme.colorScheme.error,
            modifier = Modifier.fillMaxWidth().height(80.dp),
            currency = "INR",
        )
        val spent = listOf("65000", "90000", "64000", "99000", "68000", "140000").map(::d)
        CycleBars(
            cycles = spent.mapIndexed { i, v ->
                val start = LocalDate.of(2025, 10, 1).plusMonths(i.toLong())
                CycleTotal(start, start.plusMonths(1).minusDays(1), BigDecimal.ZERO, v, emptyMap())
            },
            currency = "INR",
        )
        SpendingBarChart(
            primaryCurrency = "INR",
            data = spent.mapIndexed { i, v ->
                BalancePoint(LocalDate.of(2025, 10, 1).plusMonths(i.toLong()).atStartOfDay(), v)
            },
        )
    }

    @Composable
    private fun Cards() {
        // 504: nothing to pay, so no "Bill due"; then a card that has a bill.
        val card = AccountBalanceEntity(
            bankName = "Demo Card",
            accountLast4 = "1234",
            balance = BigDecimal.ZERO,
            creditLimit = d("100000"),
            timestamp = today.atStartOfDay(),
            isCreditCard = true,
            currency = "INR",
            statementDay = 12,
            cardDueDay = 2,
        )
        listOf(CardDueStatus.NothingToPay, CardDueStatus.Due(LocalDate.of(2026, 4, 2))).forEach { status ->
            StatementDatesLine(statementDay = 12, onSetStatementDay = {}, dueDay = 2, dueStatus = status, today = today)
        }
        // 505: the earlier bill is due with the current one.
        val rows = listOf("2026-01-20" to "700", "2026-03-18" to "300").mapIndexed { i, (on, amount) ->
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
        val statements = CardStatementCycles.build(
            card.copy(balance = d("1000")),
            rows,
            today,
        )
        CurrentBillCard(statements = statements, bill = statements.current!!, today = today, onPay = {})
        // 507
        val names = listOf("Office Rent", "Ivy Tower", "Alpha Gym", "Sample Plan", "Grocer Box")
        val subscriptions = names.mapIndexed { i, name ->
            SubscriptionEntity(
                id = i + 1L,
                merchantName = name,
                amount = d("500"),
                nextPaymentDate = LocalDate.now().minusDays(1),
                createdAt = LocalDateTime.of(2026, 1, 5, 10, 0),
            )
        }
        UpcomingSubscriptionsCard(
            subscriptions = subscriptions,
            totalAmount = d("75000"),
            nextDue = subscriptions.first(),
            isUnified = true,
            currency = "INR",
        )
        // 509
        listOf("DEMO00AB1C0012345678", "DEMO00AB1C0012345678901234567890ABCDEF").forEach { reference ->
            TxnReceiptRow(label = "Reference", chipMaxFraction = RECEIPT_DATE_CHIP_MAX_FRACTION) {
                TxnReceiptChip(
                    text = reference,
                    leading = { TxnReceiptChipIcon(Iconax.ReceiptItem) },
                    singleLine = true,
                )
            }
        }
        // 419: the whole subtitle, beside its switch.
        SettingsSwitchRow(
            icon = Iconax.Profile2User,
            iconBgColor = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
            title = stringResource(R.string.settings_contacts_vpa_title),
            subtitle = stringResource(R.string.settings_contacts_vpa_subtitle),
            checked = false,
            onCheckedChange = {},
            position = ListItemPosition.Single,
        )
    }

    /** 506: a long "Owed to you" pill beside a short one. */
    @Composable
    private fun Contacts() {
        val balances = listOf("Asha" to "34000.55", "Ben" to "-120000.75", "Chris" to "1234567.89", "Dee" to null)
        val people = balances.mapIndexed { i, (name, net) ->
            PersonWithSummary(
                person = PersonEntity(id = i + 1L, name = name, normalizedName = name.lowercase()),
                summary = PersonLoanSummary(
                    personId = i + 1L,
                    personName = name,
                    netByCurrency = net?.let { mapOf("INR" to d(it)) } ?: emptyMap(),
                ),
            )
        }
        ContactsScreenContent(
            state = PeopleUiState(people = people, isLoading = false),
            onQueryChanged = {},
            onNavigateBack = {},
            onAddPerson = {},
            onEditPerson = {},
            onPersonClick = {},
        )
    }
}
