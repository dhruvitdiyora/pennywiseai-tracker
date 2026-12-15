package com.pennywiseai.tracker.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.preferences.UserPreferences
import com.pennywiseai.tracker.presentation.accounts.AccountDetailScreen
import com.pennywiseai.tracker.presentation.accounts.AccountDetailUiState
import com.pennywiseai.tracker.presentation.accounts.AccountDetailViewModel
import com.pennywiseai.tracker.presentation.accounts.DateRange
import com.pennywiseai.tracker.presentation.accounts.ManageAccountsUiState
import com.pennywiseai.tracker.presentation.accounts.ManageAccountsViewModel
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsViewModel
import com.pennywiseai.tracker.presentation.settings.NotificationsPermissionRow
import com.pennywiseai.tracker.presentation.settings.SettingsScreen
import com.pennywiseai.tracker.presentation.settings.SettingsViewModel
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.viewmodel.ThemeUiState
import com.pennywiseai.tracker.ui.viewmodel.ThemeViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Proof images for what earlier merges had dropped and this fork put back. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class RestoredWaysInVisualTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manageAccounts = mockk<ManageAccountsViewModel>(relaxed = true) {
        every { uiState } returns MutableStateFlow(ManageAccountsUiState())
        every { pendingProfileReassign } returns MutableStateFlow(null)
        every { isAccountHidden(any(), any()) } returns false
    }

    @Test fun accountPageMenu_light() = accountPageMenu(dark = false, card = false)

    @Test @Config(qualifiers = "+night")
    fun accountPageMenu_dark() = accountPageMenu(dark = true, card = false)

    @Test fun cardPageMenu_light() = accountPageMenu(dark = false, card = true)

    @Test @Config(qualifiers = "+night")
    fun cardPageMenu_dark() = accountPageMenu(dark = true, card = true)

    @Test
    fun accountPage_deleteAsksFirst() {
        showAccount(dark = false, card = false)
        openMenu()
        rule.onNodeWithText(context.getString(R.string.accounts_action_delete)).performClick()
        rule.waitForIdle()
        verify(exactly = 0) { manageAccounts.deleteAccount(any(), any()) }
        rule.onNode(isDialog()).assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w393dp-h2400dp-440dpi")
    fun settingsValues_light() = settings(dark = false)

    @Test @Config(qualifiers = "w393dp-h2400dp-night-440dpi")
    fun settingsValues_dark() = settings(dark = true)

    @Test fun notificationsBlockedRow_light() = shot(dark = false) { NotificationsBlocked() }

    @Test @Config(qualifiers = "+night")
    fun notificationsBlockedRow_dark() = shot(dark = true) { NotificationsBlocked() }

    @Test fun categoryNameTaken_light() = categoryNameTaken(dark = false)

    @Test @Config(qualifiers = "+night")
    fun categoryNameTaken_dark() = categoryNameTaken(dark = true)

    private fun accountPageMenu(dark: Boolean, card: Boolean) {
        showAccount(dark, card)
        openMenu()
        rule.onNode(isPopup()).captureRoboImage()
    }

    private fun openMenu() {
        rule.onNodeWithContentDescription(context.getString(R.string.manage_accounts_more_options)).performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    private fun showAccount(dark: Boolean, card: Boolean) {
        val account = AccountBalanceEntity(
            id = 1,
            bankName = "Demo Bank",
            accountLast4 = "1234",
            balance = BigDecimal("42500"),
            timestamp = LocalDateTime.of(2026, 3, 10, 12, 0),
            creditLimit = if (card) BigDecimal("100000") else null,
            isCreditCard = card,
            currency = "INR",
        )
        val detail = mockk<AccountDetailViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(
                AccountDetailUiState(
                    bankName = "Demo Bank",
                    accountLast4 = "1234",
                    currentBalance = account,
                    transactions = List(3) { i ->
                        TransactionEntity(
                            id = i + 1L,
                            amount = BigDecimal(200 + i * 75),
                            merchantName = "Corner Cafe",
                            category = "Food",
                            transactionType = TransactionType.EXPENSE,
                            dateTime = LocalDate.now().atTime(12, 0),
                            transactionHash = "acc-$i",
                            currency = "INR",
                        )
                    },
                    totalExpenses = BigDecimal("825"),
                    isLoading = false,
                ),
            )
            every { splitCounts } returns MutableStateFlow(emptyMap())
            every { selectedDateRange } returns MutableStateFlow(DateRange.LAST_30_DAYS)
        }
        val rewards = mockk<CardRewardsViewModel>(relaxed = true) {
            every { rewardsByAccount } returns MutableStateFlow(emptyMap())
            every { catalog } returns MutableStateFlow(emptyList())
        }
        setThemed(dark) {
            AccountDetailScreen(
                onNavigateBack = {},
                onTransactionClick = {},
                viewModel = detail,
                rewardsViewModel = rewards,
                accountsViewModel = manageAccounts,
                onOpenCardBills = { _, _ -> },
            )
        }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    private fun settings(dark: Boolean) {
        val theme = mockk<ThemeViewModel>(relaxed = true) {
            every { themeUiState } returns MutableStateFlow(ThemeUiState(isLoading = false, isDarkTheme = dark))
        }
        val settings = mockk<SettingsViewModel>(relaxed = true) {
            every { userPreferences } returns MutableStateFlow(UserPreferences())
            every { baseCurrency } returns flowOf("INR")
            every { transactionCount } returns MutableStateFlow(24)
        }
        setThemed(dark) { SettingsScreen(themeViewModel = theme, settingsViewModel = settings, onNavigateBack = {}) }
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        val mode = context.getString(if (dark) R.string.appearance_mode_dark else R.string.appearance_mode_light)
        rule.onNodeWithText(mode, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("INR", useUnmergedTree = true).assertExists()
        rule.onRoot().captureRoboImage()
    }

    @Composable
    private fun NotificationsBlocked() {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
            NotificationsPermissionRow(onClick = {})
        }
    }

    private fun categoryNameTaken(dark: Boolean) {
        setThemed(dark) {
            CategoryEditDialog(
                initialName = "Food",
                onDismiss = {},
                onSave = { _, _, _, _, _ -> },
                saveError = context.getString(R.string.categories_msg_already_exists, "Food"),
            )
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText(context.getString(R.string.category_edit_add)).performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText(context.getString(R.string.categories_msg_already_exists, "Food")).assertIsDisplayed()
        rule.onNode(isDialog()).captureRoboImage()
    }

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        setThemed(dark, content)
        rule.onRoot().captureRoboImage()
    }

    private fun setThemed(dark: Boolean, content: @Composable () -> Unit) {
        rule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
            }
        }
    }
}
