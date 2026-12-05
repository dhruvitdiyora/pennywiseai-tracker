package com.pennywiseai.tracker.presentation.plan

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.BudgetEntity
import com.pennywiseai.tracker.data.database.entity.BudgetPeriodType
import com.pennywiseai.tracker.data.database.entity.BudgetWithCategories
import com.pennywiseai.tracker.data.database.entity.GoalEntity
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.data.repository.BudgetCategorySpending
import com.pennywiseai.tracker.data.repository.BudgetGroupSpending
import com.pennywiseai.tracker.data.repository.BudgetOverallSummary
import com.pennywiseai.tracker.data.repository.BudgetWindow
import com.pennywiseai.tracker.data.repository.GoalProgress
import com.pennywiseai.tracker.data.repository.GoalStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.challenges.ChallengeDay
import com.pennywiseai.tracker.domain.challenges.ChallengeKind
import com.pennywiseai.tracker.domain.challenges.ChallengeOutcome
import com.pennywiseai.tracker.domain.challenges.ChallengeProgress
import com.pennywiseai.tracker.domain.challenges.ChallengeRow
import com.pennywiseai.tracker.domain.challenges.ChallengeRun
import com.pennywiseai.tracker.domain.challenges.DayStatus
import com.pennywiseai.tracker.navigation.PlanSection
import com.pennywiseai.tracker.presentation.budgetgroups.BudgetGroupsScreen
import com.pennywiseai.tracker.presentation.budgetgroups.BudgetGroupsUiState
import com.pennywiseai.tracker.presentation.budgetgroups.BudgetGroupsViewModel
import com.pennywiseai.tracker.presentation.budgetgroups.MonthUnderBudget
import com.pennywiseai.tracker.presentation.budgetgroups.MonthUnderBudgetCard
import com.pennywiseai.tracker.presentation.budgetgroups.UnderBudgetCardState
import com.pennywiseai.tracker.presentation.goals.GoalsViewModel
import com.pennywiseai.tracker.domain.review.WeeklyGuessQuestion
import com.pennywiseai.tracker.presentation.home.WeeklyGuessCard
import com.pennywiseai.tracker.presentation.reimbursements.ReimbursementsContent
import com.pennywiseai.tracker.presentation.reimbursements.ReimbursementsUiState
import com.pennywiseai.tracker.presentation.settings.SettingsSearchBar
import com.pennywiseai.tracker.presentation.settings.SettingsSearchResults
import com.pennywiseai.tracker.presentation.subscriptions.SubscriptionsScreen
import com.pennywiseai.tracker.presentation.subscriptions.SubscriptionsUiState
import com.pennywiseai.tracker.presentation.subscriptions.SubscriptionsViewModel
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.utils.Money
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate

/** The screens stage 3 of the December 2026 upstream merge added, in both themes. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class PlanScreenVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test fun budgets_light() = shot(false) { Budgets() }

    @Test @Config(qualifiers = "+night") fun budgets_dark() = shot(true) { Budgets() }

    @Test fun bills_light() = shot(false) { Bills() }

    @Test @Config(qualifiers = "+night") fun bills_dark() = shot(true) { Bills() }

    @Test fun goals_light() = shot(false) { Goals() }

    @Test @Config(qualifiers = "+night") fun goals_dark() = shot(true) { Goals() }

    @Test fun budgets_filled_light() = shot(false) { Budgets(filled = true) }

    @Test @Config(qualifiers = "+night") fun budgets_filled_dark() = shot(true) { Budgets(filled = true) }

    @Test fun bills_filled_light() = shot(false) { Bills(filled = true) }

    @Test @Config(qualifiers = "+night") fun bills_filled_dark() = shot(true) { Bills(filled = true) }

    @Test fun goals_filled_light() = shot(false) { Goals(filled = true) }

    @Test @Config(qualifiers = "+night") fun goals_filled_dark() = shot(true) { Goals(filled = true) }

    @Test fun challenges_start_light() = shot(false) { Challenges(start) }

    @Test @Config(qualifiers = "+night") fun challenges_start_dark() = shot(true) { Challenges(start) }

    @Test fun challenges_active_light() = shot(false) { Challenges(active) }

    @Test @Config(qualifiers = "+night") fun challenges_active_dark() = shot(true) { Challenges(active) }

    @Test fun challenges_result_light() = shot(false) { Challenges(result) }

    @Test @Config(qualifiers = "+night") fun challenges_result_dark() = shot(true) { Challenges(result) }

    @Test fun reimbursements_light() = shot(false) { ReimbursementsContent(reimbursements) }

    @Test @Config(qualifiers = "+night") fun reimbursements_dark() = shot(true) { ReimbursementsContent(reimbursements) }

    @Test fun reimbursements_empty_light() = shot(false) { ReimbursementsContent(ReimbursementsUiState(isLoading = false)) }

    @Test fun settings_search_light() = shot(false) { Search() }

    @Test @Config(qualifiers = "+night") fun settings_search_dark() = shot(true) { Search() }

    @Test fun month_under_budget_light() = shot(false) { UnderBudget() }

    @Test @Config(qualifiers = "+night") fun month_under_budget_dark() = shot(true) { UnderBudget() }

    @Test fun weekly_guess_light() = shot(false) { Guess() }

    @Test @Config(qualifiers = "+night") fun weekly_guess_dark() = shot(true) { Guess() }

    private fun host(section: PlanSection) = PlanHost(section) {}

    @Composable
    private fun Budgets(filled: Boolean = false) {
        val viewModel = mockk<BudgetGroupsViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(
                BudgetGroupsUiState(
                    isLoading = false, selectedYear = 2025, selectedMonth = 10,
                    hasGroups = filled,
                    summary = if (filled) budgetSummary else null,
                    summaryMonth = if (filled) java.time.YearMonth.of(2025, 10) else null,
                )
            )
            every { underBudget } returns MutableStateFlow(UnderBudgetCardState(ready = true))
            every { celebrate } returns MutableStateFlow(false)
        }
        BudgetGroupsScreen(viewModel = viewModel, planHost = host(PlanSection.BUDGETS))
    }

    @Composable
    private fun Bills(filled: Boolean = false) {
        val viewModel = mockk<SubscriptionsViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(
                SubscriptionsUiState(isLoading = false, activeSubscriptions = if (filled) bills else emptyList())
            )
            every { accounts } returns MutableStateFlow(emptyList())
            every { loanEvents } returns MutableStateFlow(emptyMap())
        }
        SubscriptionsScreen(viewModel = viewModel, planHost = host(PlanSection.BILLS))
    }

    @Composable
    private fun Goals(filled: Boolean = false) {
        val viewModel = mockk<GoalsViewModel>(relaxed = true) {
            every { activeGoals } returns MutableStateFlow(if (filled) goals else emptyList())
            every { archivedGoals } returns MutableStateFlow(emptyList())
        }
        PlanGoalsScreen(host(PlanSection.GOALS), onNavigateBack = {}, onOpenGoal = {}, onCreateGoal = {}, viewModel = viewModel)
    }

    @Composable
    private fun Challenges(state: ChallengesUiState) = PlanChallengesContent(host(PlanSection.CHALLENGES), state)

    @Composable
    private fun Search() {
        androidx.compose.foundation.layout.Column {
            SettingsSearchBar(TextFieldState("backup"), focus = false, onFocusChange = {}, focusRequester = FocusRequester(), onClose = {})
            SettingsSearchResults("backup", PaddingValues(16.dp), onNavigate = {})
        }
    }

    @Composable
    private fun UnderBudget() = androidx.compose.foundation.layout.Column(Modifier.padding(Dimensions.Padding.content)) {
        MonthUnderBudgetCard(
            MonthUnderBudget(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 31), "INR"), onDismiss = {},
        )
    }

    @Composable
    private fun Guess() = androidx.compose.foundation.layout.Column(Modifier.padding(Dimensions.Padding.content)) { WeeklyGuessCard(
        WeeklyGuessQuestion(
            weekStart = monday, weekEnd = monday.plusDays(6), category = "Food & Dining", currency = "INR",
            actual = BigDecimal("1800"), max = BigDecimal("4000"), step = BigDecimal("50"), chips = emptyList(),
        ),
        onOpen = {}, onDismiss = {}, onStop = {},
    ) }

    // Filled Plan pages: two budgets, three bills (one income), two goals. Made-up data.
    private fun budget(id: Long, name: String, limit: String, spent: String, category: String): BudgetGroupSpending {
        val start = LocalDate.of(2025, 10, 1)
        val end = LocalDate.of(2025, 10, 31)
        val used = BigDecimal(spent).divide(BigDecimal(limit), 4, java.math.RoundingMode.HALF_UP).toFloat() * 100f
        val entity = BudgetEntity(
            id = id, name = name, limitAmount = BigDecimal(limit), periodType = BudgetPeriodType.MONTHLY,
            startDate = start, endDate = end, monthStartDay = 1,
        )
        return BudgetGroupSpending(
            group = BudgetWithCategories(budget = entity, categories = emptyList()),
            categorySpending = listOf(
                BudgetCategorySpending(
                    categoryName = category, budgetAmount = BigDecimal(limit), actualAmount = BigDecimal(spent),
                    percentageUsed = used.coerceAtMost(100f), dailySpend = BigDecimal("120"),
                ),
            ),
            totalBudget = BigDecimal(limit), totalActual = BigDecimal(spent),
            remaining = BigDecimal(limit) - BigDecimal(spent), percentageUsed = used,
            dailyAllowance = BigDecimal("0"), daysRemaining = 0, daysElapsed = 31,
            windowStart = start, windowEnd = end, windowDays = 31, periodType = BudgetPeriodType.MONTHLY,
        )
    }

    private val budgetSummary = BudgetOverallSummary(
        groups = listOf(budget(1, "Essentials", "12000", "8400", "Groceries"), budget(2, "Eating out", "4000", "4600", "Food & Dining")),
        totalIncome = BigDecimal("60000"), totalLimitBudget = BigDecimal("16000"), totalLimitSpent = BigDecimal("13000"),
        totalTargetGoal = BigDecimal.ZERO, totalTargetActual = BigDecimal.ZERO,
        totalExpectedBudget = BigDecimal.ZERO, totalExpectedActual = BigDecimal.ZERO,
        netSavings = BigDecimal("47000"), savingsRate = 78f, dailyAllowance = BigDecimal.ZERO, daysRemaining = 0,
        currency = "INR",
        pageWindow = BudgetWindow(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 31), 31),
    )

    private val bills = listOf(
        SubscriptionEntity(id = 1, merchantName = "Netflix", amount = BigDecimal("649"), nextPaymentDate = LocalDate.of(2025, 11, 5), category = "Entertainment", currency = "INR"),
        SubscriptionEntity(id = 2, merchantName = "Electricity", amount = BigDecimal("1850"), nextPaymentDate = LocalDate.of(2025, 11, 12), category = "Bills & Utilities", currency = "INR"),
        SubscriptionEntity(
            id = 3, merchantName = "Salary", amount = BigDecimal("60000"), nextPaymentDate = LocalDate.of(2025, 11, 30),
            category = "Salary", currency = "INR", direction = SubscriptionDirection.INCOME,
        ),
    )

    private fun goal(id: Long, name: String, target: String, saved: String, color: String) = GoalProgress(
        goal = GoalEntity(id = id, name = name, targetAmount = BigDecimal(target), currency = "INR", dueDate = LocalDate.of(2026, 6, 30), color = color),
        saved = BigDecimal(saved), left = BigDecimal(target) - BigDecimal(saved), over = BigDecimal.ZERO,
        status = GoalStatus.IN_PROGRESS, monthsLeft = 8,
        perMonth = (BigDecimal(target) - BigDecimal(saved)).divide(BigDecimal(8), 0, java.math.RoundingMode.UP),
        behind = BigDecimal.ZERO,
    )

    private val goals = listOf(goal(1, "Emergency fund", "100000", "42000", "#1565C0"), goal(2, "New laptop", "80000", "61000", "#2E7D32"))

    private val monday: LocalDate = LocalDate.of(2025, 11, 17)
    private val run = ChallengeRun(id = "r", kind = ChallengeKind.NO_SPEND_DAYS, startEpochDay = monday.toEpochDay())

    private val start = ChallengesUiState(categories = listOf("Food & Dining", "Shopping", "Entertainment"))
    private val active = ChallengesUiState(
        active = ChallengeProgress(
            run = run,
            days = listOf(
                DayStatus.CLEAN, DayStatus.MISSED, DayStatus.CLEAN, DayStatus.PENDING,
                DayStatus.FUTURE, DayStatus.FUTURE, DayStatus.FUTURE,
            ).mapIndexed { i, status ->
                ChallengeDay(
                    monday.plusDays(i.toLong()),
                    status,
                    if (status == DayStatus.MISSED) listOf(ChallengeRow(1, monday, setOf("Shopping"), "Corner Shop")) else emptyList(),
                )
            },
            on = monday.plusDays(3),
        ),
    )
    private val result = start.copy(result = ChallengeOutcome(run, cleanDays = 3, won = true))

    private val reimbursements = ReimbursementsUiState(
        isLoading = false,
        pending = listOf(txn(1, "Taxi", "850", ReimbursementStatus.PENDING), txn(2, "Team lunch", "2400", ReimbursementStatus.PENDING)),
        reimbursed = listOf(txn(3, "Hotel", "6100", ReimbursementStatus.REIMBURSED)),
        pendingTotals = mapOf("INR" to Money(BigDecimal("3250"), "INR")),
    )

    private fun txn(id: Long, merchant: String, amount: String, status: ReimbursementStatus) = TransactionEntity(
        id = id,
        amount = BigDecimal(amount),
        merchantName = merchant,
        category = "Travel",
        transactionType = TransactionType.EXPENSE,
        dateTime = monday.atTime(10, 0),
        transactionHash = "h$id",
        reimbursementStatus = status,
    )

    private fun shot(dark: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage()
    }
}
