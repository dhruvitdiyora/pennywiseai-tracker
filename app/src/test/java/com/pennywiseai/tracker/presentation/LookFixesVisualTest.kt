package com.pennywiseai.tracker.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.GoalEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.repository.GoalProgress
import com.pennywiseai.tracker.data.repository.GoalStatus
import com.pennywiseai.tracker.domain.spending.CardBillStatus
import com.pennywiseai.tracker.domain.spending.NetWorthTotal
import com.pennywiseai.tracker.presentation.accounts.AccountAvatar
import com.pennywiseai.tracker.presentation.accounts.AccountItem
import com.pennywiseai.tracker.presentation.accounts.CardBillCard
import com.pennywiseai.tracker.presentation.accounts.SummaryCard
import com.pennywiseai.tracker.presentation.budgetgroups.EmptyBudgetState
import com.pennywiseai.tracker.presentation.goals.GoalCard
import com.pennywiseai.tracker.presentation.home.HomeOptionsMenuContent
import com.pennywiseai.tracker.presentation.settings.AppearanceChoiceTile
import com.pennywiseai.tracker.presentation.transactions.TransactionTotalsCard
import com.pennywiseai.tracker.ui.components.ConnectedChoiceRow
import com.pennywiseai.tracker.ui.components.cards.AccountCarousel
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The look fixes of the fifth pass, drawn in the Cashiro (branded) palette and the
 * Monochrome one, which stands in for a grey-wallpaper dynamic palette (the one that
 * turned primary fills into white / black slabs on the phone). Made-up data only.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class LookFixesVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    // --- Selected chips, segments, discs, net worth, totals ---

    @Test fun slabs_branded_light() = slabs(dark = false, style = ThemeStyle.BRANDED)

    @Test @Config(qualifiers = "+night")
    fun slabs_branded_dark() = slabs(dark = true, style = ThemeStyle.BRANDED)

    @Test fun slabs_mono_light() = slabs(dark = false, style = ThemeStyle.MONOCHROME)

    @Test @Config(qualifiers = "+night")
    fun slabs_mono_dark() = slabs(dark = true, style = ThemeStyle.MONOCHROME)

    // --- Account cards and the Home carousel: no tiled logo backdrop ---

    @Test fun accounts_branded_light() = accounts(dark = false, style = ThemeStyle.BRANDED)

    @Test @Config(qualifiers = "+night")
    fun accounts_branded_dark() = accounts(dark = true, style = ThemeStyle.BRANDED)

    @Test fun accounts_mono_light() = accounts(dark = false, style = ThemeStyle.MONOCHROME)

    // --- Budgets empty state and the goal card ---

    @Test fun budgets_branded_light() = budgets(dark = false)

    @Test @Config(qualifiers = "+night")
    fun budgets_branded_dark() = budgets(dark = true)

    // --- Card bill: the status line is shown in full, not cut at three lines ---

    @Test fun card_bill_branded_light() = cardBill(dark = false)

    @Test @Config(qualifiers = "+night")
    fun card_bill_branded_dark() = cardBill(dark = true)

    private fun cardBill(dark: Boolean) {
        render(dark, ThemeStyle.BRANDED, scroll = false) {
            CardBillCard(
                status = CardBillStatus(
                    card = account("Axis Bank", "5500", "42000", isCreditCard = true, creditLimit = "200000"),
                    bill = null,
                    needsBill = false,
                ),
                onSave = { _, _ -> },
                onClear = {},
                workedOutBill = CurrencyFormatter.formatCurrency(BigDecimal("42000"), "INR"),
            )
        }
    }

    // --- Home "More options": one Iconax bold icon set ---

    @Test fun home_menu_branded_light() = homeMenu(dark = false)

    @Test @Config(qualifiers = "+night")
    fun home_menu_branded_dark() = homeMenu(dark = true)

    private fun homeMenu(dark: Boolean) {
        render(dark, ThemeStyle.BRANDED, scroll = false) {
            HomeOptionsMenuContent(
                versionName = "1.0.0",
                showBannerImage = true,
                onShowBannerImageChange = {},
                onInsights = {},
                onReview = {},
                onAchievements = {},
                onShareCard = {},
                onSettings = {},
                onManageAccounts = {},
                onEditHome = {},
                onReadMessagesAgain = {},
                onDiscord = {},
                onRate = {},
            )
        }
    }

    private fun slabs(dark: Boolean, style: ThemeStyle) {
        render(dark, style) {
            ConnectedChoiceRow(
                options = listOf("INR", "USD", "EUR"),
                selected = "INR",
                onSelect = {},
                label = { it },
                fillMaxWidth = false,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Dimensions.Component.hairline)) {
                listOf("System", "Light", "Dark").forEachIndexed { index, title ->
                    AppearanceChoiceTile(
                        title = title,
                        subtitle = null,
                        selected = index == 0,
                        index = index,
                        count = 3,
                        onClick = {},
                        minHeight = Dimensions.Component.listItemMinHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimensions.Component.hairline)) {
                listOf("Floating" to "Modern", "Normal" to "Standard").forEachIndexed { index, (title, sub) ->
                    AppearanceChoiceTile(
                        title = title,
                        subtitle = sub,
                        selected = index == 0,
                        index = index,
                        count = 2,
                        onClick = {},
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Wallet avatar (208), bank-loan avatar (212), "Set a budget" disc (222).
                AccountAvatar(bankName = "Cash wallet", isCash = true)
                AccountAvatar(bankName = "Home loan", isCash = false, isLoan = true)
                IconTile(
                    icon = Iconax.WalletMoney,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            // Planning's intro hint (215).
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Iconax.Information,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimensions.Icon.inline),
                )
                Text(
                    "Set limits and see what's coming up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Net worth: Loans in the loan colour (212).
            SummaryCard(
                NetWorthTotal(
                    currency = "INR",
                    assets = BigDecimal("500000"),
                    cards = BigDecimal("20000"),
                    loans = BigDecimal("150000"),
                ),
            )
            // Card detail totals: the money-in tile at the same size as its neighbours (210).
            TransactionTotalsCard(
                income = BigDecimal("8600"),
                expenses = BigDecimal("19900"),
                netBalance = BigDecimal("-11300"),
                currency = "INR",
                incomeLabel = "Money in",
            )
        }
    }

    private fun accounts(dark: Boolean, style: ThemeStyle) {
        render(dark, style) {
            AccountCarousel(
                bankAccounts = listOf(account("ICICI Bank", "4321", "70800")),
                creditCards = emptyList(),
                selectedCurrency = "INR",
                isAmountHidden = false,
                modifier = Modifier.padding(horizontal = Spacing.none),
            )
            AccountItem(
                account = account("State Bank of India", "4007", "26900", isCreditCard = true, creditLimit = "349000"),
                isHidden = false,
                onToggleVisibility = {},
                onUpdateBalance = {},
                onViewHistory = {},
            )
            AccountItem(
                account = account("Home loan", "0001", "2860000", accountType = "LOAN"),
                isHidden = false,
                onToggleVisibility = {},
                onUpdateBalance = {},
                onViewHistory = {},
            )
            AccountItem(
                account = account("Cash wallet", "0000", "1200", accountType = "CASH", sourceType = "MANUAL"),
                isHidden = false,
                onToggleVisibility = {},
                onUpdateBalance = {},
                onViewHistory = {},
            )
        }
    }

    private fun budgets(dark: Boolean) {
        render(dark, ThemeStyle.BRANDED, scroll = false) {
            GoalCard(
                progress = GoalProgress(
                    goal = GoalEntity(
                        name = "Holiday fund",
                        targetAmount = BigDecimal("48000"),
                        currency = "INR",
                        dueDate = LocalDate.of(2027, 1, 31),
                        color = "#1565C0",
                    ),
                    saved = BigDecimal("12000"),
                    left = BigDecimal("36000"),
                    over = BigDecimal.ZERO,
                    status = GoalStatus.IN_PROGRESS,
                    monthsLeft = 2,
                    perMonth = BigDecimal("18000"),
                    behind = BigDecimal("4000"),
                ),
                onClick = {},
            )
            EmptyBudgetState(
                modifier = Modifier.fillMaxWidth().height(Dimensions.Component.fab * 8),
                onSmartDefaults = {},
                onCreateNew = {},
            )
        }
    }

    private fun render(dark: Boolean, style: ThemeStyle, scroll: Boolean = true, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = style, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                            .padding(Dimensions.Padding.content),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) { content() }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun account(
        bankName: String,
        last4: String,
        balance: String,
        isCreditCard: Boolean = false,
        creditLimit: String? = null,
        accountType: String? = null,
        sourceType: String = "SMS",
    ) = AccountBalanceEntity(
        bankName = bankName,
        accountLast4 = last4,
        balance = BigDecimal(balance),
        timestamp = LocalDateTime.of(2026, 11, 1, 10, 0),
        sourceType = sourceType,
        creditLimit = creditLimit?.let(::BigDecimal),
        isCreditCard = isCreditCard,
        currency = "INR",
        accountType = accountType,
    )
}
