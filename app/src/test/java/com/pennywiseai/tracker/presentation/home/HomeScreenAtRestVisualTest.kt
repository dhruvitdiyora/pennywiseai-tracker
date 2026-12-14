package com.pennywiseai.tracker.presentation.home

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.HomeSection
import com.pennywiseai.tracker.data.preferences.NavBarStyle
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.navigation.BottomNavItem
import com.pennywiseai.tracker.navigation.PennyWiseBottomNavigation
import com.pennywiseai.tracker.presentation.insights.InsightsViewModel
import com.pennywiseai.tracker.presentation.settings.BackgroundAccessViewModel
import com.pennywiseai.tracker.presentation.split.HomeSplitGroupsViewModel
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

/** The whole Home screen with the bottom bar over it: what's reachable before any scrolling. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class HomeScreenAtRestVisualTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val openedBills = mutableListOf<Long>()

    private val bills = listOf(
        bill(1, "Office Rent", "18000", -1),
        bill(2, "Sample Cloud", "9.99", 1, currency = "USD"),
        bill(3, "Alpha Gym Yearly Membership", "1250", 6),
    )

    @Test fun normalBar_light() = atRest(dark = false, NavBarStyle.NORMAL)

    @Test @Config(qualifiers = "+night")
    fun normalBar_dark() = atRest(dark = true, NavBarStyle.NORMAL)

    @Test fun floatingBar_light() = atRest(dark = false, NavBarStyle.FLOATING)

    @Test @Config(qualifiers = "+night")
    fun floatingBar_dark() = atRest(dark = true, NavBarStyle.FLOATING)

    @Test @Config(qualifiers = "w393dp-h1500dp-440dpi")
    fun noMessageAccess_light() = noAccess(dark = false)

    @Test @Config(qualifiers = "w393dp-h1500dp-night-440dpi")
    fun noMessageAccess_dark() = noAccess(dark = true)

    /** Each bill on the card opens itself, not only the next one due. */
    @Test @Config(qualifiers = "w393dp-h1500dp-440dpi")
    fun eachUpcomingBillOpensItself() {
        grantSms()
        show(dark = false, NavBarStyle.NORMAL)
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sample Cloud", substring = true))
        bills.forEach { rule.onNodeWithText(it.merchantName).performClick() }
        assertEquals(listOf(1L, 2L, 3L), openedBills)
    }

    private fun atRest(dark: Boolean, style: NavBarStyle) {
        grantSms()
        show(dark, style)
        rule.onNodeWithContentDescription(app.getString(R.string.home_fab_add)).assertIsDisplayed()
        rule.onNodeWithContentDescription(app.getString(R.string.home_fab_sync)).assertIsDisplayed()
        rule.onRoot().captureRoboImage()
    }

    private fun noAccess(dark: Boolean) {
        show(dark, NavBarStyle.NORMAL, state().copy(recentItems = emptyList()))
        rule.onAllNodesWithText(app.getString(R.string.home_empty_action)).assertCountEqualsZero()
        rule.onRoot().captureRoboImage()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEqualsZero() =
        assertEquals(0, fetchSemanticsNodes().size)

    private fun grantSms() = shadowOf(app).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)

    private fun bill(id: Long, name: String, amount: String, inDays: Long, currency: String = "INR") = SubscriptionEntity(
        id = id,
        merchantName = name,
        amount = BigDecimal(amount),
        nextPaymentDate = LocalDate.now().plusDays(inDays),
        currency = currency,
    )

    private fun state() = HomeUiState(
        isLoading = false,
        isBalanceReady = true,
        isMonthReady = true,
        isBalanceHidden = false,
        budgetSummary = mockk(relaxed = true) { every { groups } returns emptyList() },
        currentMonthExpenses = BigDecimal("24350"),
        currentMonthIncome = BigDecimal("60000"),
        currentMonthTotal = BigDecimal("35650"),
        recentItems = List(3) {
            HomeRecentItem.SingleTransaction(tx("${250 + it * 90}", TransactionType.EXPENSE, date = LocalDate.now()))
        },
        upcomingSubscriptions = bills,
        upcomingSubscriptionsTotal = BigDecimal("19250"),
        nextDueSubscriptions = bills,
        isUnifiedMode = true,
    )

    private fun show(dark: Boolean, style: NavBarStyle, uiState: HomeUiState = state()) {
        val home = mockk<HomeViewModel>(relaxed = true) {
            every { this@mockk.uiState } returns MutableStateFlow(uiState)
            every { currentCycleWindow } returns MutableStateFlow(LocalDate.now().withDayOfMonth(1) to LocalDate.now())
            every { deletedTransaction } returns MutableStateFlow(null)
            every { smsScanWorkInfo } returns MutableStateFlow(null)
            every { groupSummaries } returns MutableStateFlow(emptyList())
            every { splitCounts } returns MutableStateFlow(emptyMap())
            every { goals } returns MutableStateFlow(emptyList())
            every { homeSectionLayout } returns MutableStateFlow(
                listOf(HomeSection.RECENT_TRANSACTIONS to true, HomeSection.SUBSCRIPTIONS to true),
            )
            every { reviewPrompt } returns MutableStateFlow(null)
            every { unsorted } returns MutableStateFlow(emptyList())
            every { homeShortcuts } returns MutableStateFlow(emptyList())
            every { paydaySuggestion } returns MutableStateFlow(null)
            every { recurringSuggestions } returns MutableStateFlow(null)
            every { safeToSpend } returns MutableStateFlow(null)
            every { weeklyGuess } returns MutableStateFlow(null)
            every { guessSheet } returns MutableStateFlow(null)
            every { lastScanAt } returns MutableStateFlow(null)
            every { trackingCardSnoozedUntil } returns MutableStateFlow(Long.MAX_VALUE)
        }
        val splitGroups = mockk<HomeSplitGroupsViewModel>(relaxed = true) { every { summaries } returns MutableStateFlow(emptyList()) }
        val background = mockk<BackgroundAccessViewModel>(relaxed = true) { every { state } returns MutableStateFlow(null) }
        val insights = mockk<InsightsViewModel>(relaxed = true) { every { active } returns MutableStateFlow(emptyList()) }

        rule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box {
                        HomeScreen(
                            viewModel = home,
                            splitGroupsViewModel = splitGroups,
                            backgroundAccess = background,
                            insightsViewModel = insights,
                            onAccountClick = { _, _ -> },
                            onBillClick = { openedBills += it },
                        )
                        PennyWiseBottomNavigation(
                            selectedRoute = BottomNavItem.Home.route,
                            onTabSelected = {},
                            navBarStyle = style,
                            blurEffects = false,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }
}
