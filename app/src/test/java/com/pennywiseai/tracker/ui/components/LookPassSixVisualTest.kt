package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.repository.GroupSummary
import com.pennywiseai.tracker.domain.rewards.BucketState
import com.pennywiseai.tracker.domain.rewards.CapBucket
import com.pennywiseai.tracker.domain.rewards.PeriodWindow
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.RewardSnapshot
import com.pennywiseai.tracker.domain.rewards.RewardUnit
import com.pennywiseai.tracker.domain.rewards.TierSummary
import com.pennywiseai.tracker.presentation.accounts.rewards.RewardsHero
import com.pennywiseai.tracker.presentation.add.AddModeSwitcher
import com.pennywiseai.tracker.presentation.add.AddTimeCard
import com.pennywiseai.tracker.presentation.groups.GroupRow
import com.pennywiseai.tracker.presentation.groups.GroupSummaryCard
import com.pennywiseai.tracker.presentation.subscriptions.EmiSummaryLine
import com.pennywiseai.tracker.presentation.subscriptions.SwipeableSubscriptionItem
import com.pennywiseai.tracker.ui.components.cards.HomeGroupCard
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.homeGroupAmountLines
import com.pennywiseai.tracker.ui.icons.iconax.Chart2
import com.pennywiseai.tracker.ui.icons.iconax.Folder2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.Money
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Proof images for the sixth look pass, each in light and dark, in the grey palette
 * (Monochrome, the stand-in for Dynamic on a grey wallpaper) and in Cashiro's branded
 * palette with dynamic colour off:
 * - 302 tonal icon discs (detail row tile, groups, Planning-style pastel)
 * - 303 calm switches, 306 the shared segmented control, 305 time tiles
 * - 307 yearly label and look-alike rows, 308 EMI values, 309 rewards panel, 311 groups.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h1400dp-440dpi")
class LookPassSixVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test fun controls_grey_light() = shot(ThemeStyle.MONOCHROME, dark = false) { Controls() }

    @Test @Config(qualifiers = "+night")
    fun controls_grey_dark() = shot(ThemeStyle.MONOCHROME, dark = true) { Controls() }

    @Test fun controls_cashiro_light() = shot(ThemeStyle.BRANDED, dark = false) { Controls() }

    @Test @Config(qualifiers = "+night")
    fun controls_cashiro_dark() = shot(ThemeStyle.BRANDED, dark = true) { Controls() }

    @Test fun cards_grey_light() = shot(ThemeStyle.MONOCHROME, dark = false) { Cards() }

    @Test @Config(qualifiers = "+night")
    fun cards_grey_dark() = shot(ThemeStyle.MONOCHROME, dark = true) { Cards() }

    @Test fun cards_cashiro_light() = shot(ThemeStyle.BRANDED, dark = false) { Cards() }

    @Test @Config(qualifiers = "+night")
    fun cards_cashiro_dark() = shot(ThemeStyle.BRANDED, dark = true) { Cards() }

    private fun shot(style: ThemeStyle, dark: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = style, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) { content() }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    /** 303 switches, 306 segmented controls, 305 time tiles, 302 a neutral row tile. */
    @Composable
    private fun Controls() {
        AddModeSwitcher(selectedTabIndex = 0, onSelectedTabChange = {})
        PennyWiseSegmentedSwitcher(
            options = listOf("All", "Owed to you", "You owe", "Settled"),
            selectedIndex = 1,
            onIndexChange = {},
            modifier = Modifier.fillMaxWidth(),
        )
        AddTimeCard(dateTime = LocalDateTime.of(2026, 11, 28, 9, 5), onClick = {})
        PreferenceSwitch(
            title = "Exclude from analytics",
            subtitle = "Kept in history and balance, ignored in spending stats",
            checked = true,
            onCheckedChange = {},
            position = ListItemPosition.Top,
            leadingIcon = {
                // What the detail row's tile passes; a grey palette's container role.
                IconTile(
                    icon = Iconax.Chart2,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            },
        )
        PreferenceSwitch(
            title = "Blur",
            checked = false,
            onCheckedChange = {},
            position = ListItemPosition.Bottom,
            leadingIcon = {
                IconTile(
                    icon = Iconax.Folder2,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            },
        )
    }

    /** 311 groups, 302 group discs, 307 subscriptions, 308 EMI values, 309 rewards. */
    @Composable
    private fun Cards() {
        val trip = GroupSummary(
            group = TransactionGroupEntity(id = 1, name = "Trip"),
            transactionCount = 13,
            expenseByCurrency = mapOf("INR" to Money(BigDecimal("4200"), "INR")),
            incomeByCurrency = emptyMap(),
        )
        val club = GroupSummary(
            group = TransactionGroupEntity(id = 2, name = "Club"),
            transactionCount = 26,
            expenseByCurrency = mapOf("INR" to Money(BigDecimal("1800"), "INR")),
            incomeByCurrency = mapOf("INR" to Money(BigDecimal("2500"), "INR")),
        )
        val lines = maxOf(homeGroupAmountLines(trip), homeGroupAmountLines(club))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
            HomeGroupCard(summary = trip, onClick = {}, amountLineSlots = lines, modifier = Modifier.weight(1f))
            HomeGroupCard(summary = club, onClick = {}, amountLineSlots = lines, modifier = Modifier.weight(1f))
        }
        GroupSummaryCard(
            title = "All groups",
            subtitle = "2 groups",
            expenseByCurrency = mapOf("INR" to Money(BigDecimal("6000"), "INR")),
            investedByCurrency = emptyMap(),
            incomeByCurrency = mapOf("INR" to Money(BigDecimal("2500"), "INR")),
        )
        Column {
            GroupRow(summary = trip, position = ListItemPosition.Top, onClick = {})
            GroupRow(summary = club, position = ListItemPosition.Bottom, onClick = {})
        }
        val salary = SubscriptionEntity(
            id = 10,
            merchantName = "Salary",
            amount = BigDecimal("50000"),
            nextPaymentDate = LocalDate.of(2026, 12, 1),
            direction = SubscriptionDirection.INCOME,
            bankName = "Demo Bank",
            accountLast4 = "1234",
            createdAt = LocalDateTime.of(2026, 1, 5, 10, 0),
        )
        SwipeableSubscriptionItem(subscription = salary, onHide = {}, today = LocalDate.of(2026, 11, 28), showIdentityLine = true)
        SwipeableSubscriptionItem(
            subscription = salary.copy(id = 11, bankName = null, accountLast4 = null, billingCycle = "Annual"),
            onHide = {},
            today = LocalDate.of(2026, 11, 28),
            showIdentityLine = true,
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            EmiSummaryLine("Interest paid", "₹12,400")
            EmiSummaryLine("EMI now", "₹8,500")
            EmiSummaryLine("Rate now", "7.4% p.a.")
            EmiSummaryLine("Paid off on", "Mar 7, 2038")
        }
        RewardsHero(
            snapshot = RewardSnapshot(
                currency = "INR",
                unit = RewardUnit.CASHBACK,
                unitValue = BigDecimal.ONE,
                asOf = LocalDate.of(2026, 11, 28),
                cycle = PeriodWindow(LocalDate.of(2026, 11, 17), LocalDate.of(2026, 12, 16)),
                perTxn = emptyMap(),
                buckets = listOf(
                    BucketState(
                        bucket = CapBucket(id = "cap", limit = 500.0),
                        period = RewardPeriod.STATEMENT_CYCLE,
                        window = null,
                        used = BigDecimal("120"),
                        limit = BigDecimal("500"),
                    )
                ),
                tiers = listOf(TierSummary("all", "Everything else (1%)", BigDecimal("4000"), BigDecimal("40"))),
                earnedInCycle = BigDecimal("120"),
                goals = emptyList(),
                needsInputCount = 0,
            ),
            cardName = "Demo Bank Supermoney Rupay Credit Card",
        )
        Text(" ", modifier = Modifier.padding(bottom = 8.dp))
    }
}
