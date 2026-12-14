package com.pennywiseai.tracker.presentation.transactions

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionSplitEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.NavBarStyle
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.repository.CardRepository
import com.pennywiseai.tracker.data.repository.CategoryRepository
import com.pennywiseai.tracker.data.repository.MerchantAliasRepository
import com.pennywiseai.tracker.data.repository.ProfileRepository
import com.pennywiseai.tracker.data.repository.TagRepository
import com.pennywiseai.tracker.data.repository.TransactionGroupRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.data.preferences.IgnoredAccountsStore
import com.pennywiseai.tracker.navigation.BottomNavItem
import com.pennywiseai.tracker.navigation.PennyWiseBottomNavigation
import com.pennywiseai.tracker.presentation.common.TimePeriod
import com.pennywiseai.tracker.ui.components.LocalHideNavBar
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

/** The whole Transactions tab with the bottom bar over it, at rest at the top, split and empty. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class TransactionsScreenAtRestVisualTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun normalBar_light() = atRest(dark = false, NavBarStyle.NORMAL)

    @Test @Config(qualifiers = "+night")
    fun normalBar_dark() = atRest(dark = true, NavBarStyle.NORMAL)

    @Test fun floatingBar_light() = atRest(dark = false, NavBarStyle.FLOATING)

    @Test @Config(qualifiers = "+night")
    fun floatingBar_dark() = atRest(dark = true, NavBarStyle.FLOATING)

    @Test fun splitShare_light() = splitShare(dark = false)

    @Test @Config(qualifiers = "+night")
    fun splitShare_dark() = splitShare(dark = true)

    @Test fun nothingMatches_light() = nothingMatches(dark = false)

    @Test @Config(qualifiers = "+night")
    fun nothingMatches_dark() = nothingMatches(dark = true)

    @Test fun selecting_light() = selecting(dark = false, NavBarStyle.NORMAL)

    @Test @Config(qualifiers = "+night")
    fun selecting_dark() = selecting(dark = true, NavBarStyle.FLOATING)

    @Test @Config(fontScale = 2f)
    fun selecting_largeFont() = selecting(dark = false, NavBarStyle.NORMAL)

    /** Long press picks a row: the bar takes the nav bar's place and the filters fold away. */
    private fun selecting(dark: Boolean, style: NavBarStyle) {
        val viewModel = show(dark, style)
        rule.onAllNodesWithText("Corner Cafe", substring = true, useUnmergedTree = true).onFirst().performTouchInput { longClick() }
        settle()
        assertEquals(setOf(2L), viewModel.selectedIds.value)
        assertTrue(navBarHidden.value)
        rule.onNodeWithText(context.getString(R.string.txn_detail_action_delete)).assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText(context.getString(R.string.filter_row_more)).fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithContentDescription(context.getString(R.string.txn_list_add_transaction)).fetchSemanticsNodes().size)
        rule.onRoot().captureRoboImage()
    }

    @Test
    fun aDayHeadingPicksTheWholeDay_andSelectAllTurnsIntoUnselectAll() {
        val viewModel = show(dark = false, NavBarStyle.NORMAL) { it.toggleSelection(2L) }
        val day = rule.onNode(isToggleable() and hasText(context.getString(R.string.txn_list_group_today), ignoreCase = true))
        day.performClick()
        settle()
        assertEquals(setOf(1L, 2L, 3L, 4L), viewModel.selectedIds.value)
        viewModel.toggleSelection(5L)
        settle()
        day.performClick()
        settle()
        assertEquals("only that day is cleared", setOf(5L), viewModel.selectedIds.value)

        rule.onNodeWithContentDescription(context.getString(R.string.txn_list_select_all)).performClick()
        settle()
        assertEquals(ROWS, viewModel.selectedIds.value.size)
        rule.onNodeWithContentDescription(context.getString(R.string.txn_list_unselect_all)).performClick()
        settle()
        assertEquals(emptySet<Long>(), viewModel.selectedIds.value)
        assertFalse("the nav bar is back", navBarHidden.value)
    }

    @Test fun moreMenu_onePicked() = moreMenu(2L)

    @Test fun moreMenu_twoPicked() = moreMenu(2L, 3L)

    private fun moreMenu(vararg ids: Long) {
        show(dark = false, NavBarStyle.NORMAL) { viewModel -> ids.forEach(viewModel::toggleSelection) }
        rule.onNodeWithText(context.getString(R.string.group_detail_more)).performClick()
        settle()
        val transfer = rule.onNodeWithText(context.getString(R.string.txn_list_mark_as_transfer), substring = true)
        if (ids.size == 2) transfer.assertIsEnabled() else transfer.assertIsNotEnabled()
        rule.onNode(isPopup()).captureRoboImage()
    }

    private val navBarHidden = mutableStateOf(false)

    private fun atRest(dark: Boolean, style: NavBarStyle) {
        show(dark, style)
        rule.onNodeWithContentDescription(context.getString(R.string.txn_list_add_transaction)).assertIsDisplayed()
        rule.onNodeWithContentDescription(context.getString(R.string.txn_list_export_csv)).assertIsDisplayed()
        rule.onRoot().captureRoboImage()
    }

    private fun splitShare(dark: Boolean) {
        show(dark, NavBarStyle.NORMAL) { it.setCategoryFilter("Groceries") }
        rule.onRoot().captureRoboImage()
    }

    private fun nothingMatches(dark: Boolean) {
        val viewModel = show(dark, NavBarStyle.NORMAL) { it.setTransactionTypeFilter(TransactionTypeFilter.INVESTMENT) }
        assertEquals(emptyList<TransactionEntity>(), viewModel.uiState.value.transactions)
        rule.onRoot().captureRoboImage()
        rule.onAllNodesWithText(context.getString(R.string.txn_list_clear_filters)).onFirst().performClick()
        settle()
        assertEquals(ROWS, viewModel.uiState.value.transactions.size)
        assertEquals(0, rule.onAllNodesWithText(context.getString(R.string.txn_list_clear_filters)).fetchSemanticsNodes().size)
    }

    private fun rows() = List(ROWS) { i ->
        TransactionEntity(
            id = i + 1L,
            amount = BigDecimal(180 + i * 45),
            merchantName = listOf("Fresh Market", "Corner Cafe", "City Metro", "Alpha Gym")[i % 4],
            category = "Food",
            currency = "INR",
            transactionType = TransactionType.EXPENSE,
            dateTime = LocalDate.now().minusDays(i / 4L).atTime(12, 0),
            transactionHash = "rest-$i",
            bankName = "Demo Bank",
            accountNumber = "1234",
        )
    }

    private fun show(
        dark: Boolean,
        style: NavBarStyle,
        prepare: (TransactionsViewModel) -> Unit = {},
    ): TransactionsViewModel {
        val rows = rows()
        val transactions = mockk<TransactionRepository>(relaxed = true) {
            every { getAllTransactions() } returns flowOf(rows)
            every { getTransactionsBetweenDates(any<java.time.LocalDateTime>(), any<java.time.LocalDateTime>()) } returns flowOf(rows)
            every { observeSplitsForActiveTransactions() } returns flowOf(
                listOf(
                    TransactionSplitEntity(transactionId = 1, category = "Groceries", amount = BigDecimal("60")),
                    TransactionSplitEntity(transactionId = 1, category = "Food", amount = BigDecimal("120")),
                    TransactionSplitEntity(transactionId = 6, category = "Groceries", amount = BigDecimal("100")),
                    TransactionSplitEntity(transactionId = 6, category = "Food", amount = BigDecimal("305")),
                ),
            )
            every { observeSplitCounts() } returns flowOf(mapOf(1L to 2, 6L to 2))
            every { observeLinkedElsewhereIds() } returns flowOf(emptySet())
            every { getAllCurrencies() } returns flowOf(listOf("INR"))
            every { getCurrenciesForPeriod(any(), any()) } returns flowOf(listOf("INR"))
            every { observeRecentCategoryUsage() } returns flowOf(emptyList())
        }
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { baseCurrency } returns flowOf("INR")
            every { displayCurrency } returns flowOf("INR")
            every { unifiedCurrencyMode } returns flowOf(false)
            every { selectedProfileId } returns flowOf(null)
            every { budgetCycleStartDay } returns flowOf(1)
            coEvery { getBudgetCycleStartDay() } returns 1
        }
        val viewModel = TransactionsViewModel(
            transactions,
            mockk<CategoryRepository>(relaxed = true) {
                every { getAllCategories() } returns flowOf(listOf(CategoryEntity(name = "Food", color = "#FF7043")))
            },
            mockk<TagRepository>(relaxed = true) {
                every { observeTransactionTagNames() } returns flowOf(emptyMap())
                every { observeAllTagNames() } returns flowOf(emptyList())
            },
            mockk<MerchantAliasRepository> { every { getAllAliases() } returns flowOf(emptyList()) },
            prefs,
            mockk(relaxed = true),
            mockk<AccountBalanceRepository>(relaxed = true) { every { getAllLatestBalances() } returns flowOf(emptyList()) },
            mockk<CardRepository>(relaxed = true) { every { getAllCards() } returns flowOf(emptyList()) },
            mockk<IgnoredAccountsStore> { every { keysFlow } returns flowOf(emptySet()) },
            mockk<ProfileRepository>(relaxed = true) { every { observeAllProfiles() } returns flowOf(emptyList()) },
            mockk<TransactionGroupRepository>(relaxed = true) { every { getAllGroups() } returns flowOf(emptyList()) },
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
            SavedStateHandle(),
            context,
            Dispatchers.Unconfined,
        )
        viewModel.selectPeriod(TimePeriod.ALL)
        rule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box {
                        CompositionLocalProvider(LocalHideNavBar provides navBarHidden) {
                            TransactionsScreen(viewModel = viewModel, showBackButton = false, reserveBottomBarSpace = true)
                        }
                        PennyWiseBottomNavigation(
                            selectedRoute = BottomNavItem.Transactions.route,
                            onTabSelected = {},
                            navBarStyle = style,
                            visible = !navBarHidden.value,
                            blurEffects = false,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        settle()
        prepare(viewModel)
        settle()
        return viewModel
    }

    /** The search debounce and the entrances run on real and frame clocks: let both pass. */
    private fun settle() {
        repeat(6) {
            rule.waitForIdle()
            Thread.sleep(80)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
            rule.mainClock.advanceTimeBy(400)
        }
        rule.waitForIdle()
    }

    private companion object {
        const val ROWS = 24
    }
}
