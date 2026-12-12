package com.pennywiseai.tracker.presentation.split

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDateTime

/** The split sheets' fields and buttons: split, bulk split, the group editor and the UPI ID. Made-up names. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SplitSheetVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val flatmates = PeopleGroup(1, "Flatmates", listOf(PersonEntity(id = 1, name = "Person A"), PersonEntity(id = 2, name = "Person B")))
    private val loans = mockk<LoanRepository>(relaxed = true) {
        every { observeSplit(any()) } returns flowOf(emptyList())
        every { getRecentPersonNames() } returns flowOf(listOf("Person C", "Person D"))
    }
    private val groups = mockk<PeopleGroupRepository>(relaxed = true) {
        every { groups } returns flowOf(listOf(flatmates))
        every { knownNames } returns flowOf(listOf("Person A", "Person B", "Person C"))
        every { observeBorrowedBill(any()) } returns flowOf(null)
        coEvery { groupIdOf(any()) } returns null
    }
    private val preferences = mockk<UserPreferencesRepository>(relaxed = true) {
        every { upiId } returns flowOf(null)
        every { userPreferences } returns emptyFlow()
    }

    private fun bill(currency: String) = TransactionEntity(
        id = 1, amount = BigDecimal("900"), merchantName = "Example dinner", category = "Food & Dining",
        transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 10, 1, 20, 0),
        transactionHash = "synthetic", currency = currency,
    )

    private fun showSplit(darkTheme: Boolean, mode: SplitMode, currency: String = "INR", people: List<String> = listOf("Person A", "Person B")) {
        val viewModel = SplitBillViewModel(loans, preferences, groups)
        viewModel.setTransaction(bill(currency))
        viewModel.openSheet()
        people.forEach(viewModel::addPerson)
        viewModel.setMode(mode)
        setContent(darkTheme) { SplitBillSheet(viewModel, bill(currency)) }
    }

    private fun capture() = composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()

    @Test
    fun equalSplit_light() {
        showSplit(darkTheme = false, SplitMode.EQUAL)
        composeTestRule.onNodeWithText("Save split").assertIsEnabled()
        capture()
    }

    @Test
    @Config(qualifiers = "+night")
    fun equalSplit_dark() {
        showSplit(darkTheme = true, SplitMode.EQUAL)
        capture()
    }

    @Test
    @Config(qualifiers = "+night")
    fun customShares_dark() {
        showSplit(darkTheme = true, SplitMode.CUSTOM, currency = "JOD")
        capture()
    }

    @Test
    fun customShares_light() {
        showSplit(darkTheme = false, SplitMode.CUSTOM)
        capture()
    }

    @Test
    fun nobodyYet() {
        showSplit(darkTheme = false, SplitMode.EQUAL, people = emptyList())
        composeTestRule.onNodeWithText("Save split").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "+night")
    fun bulkSplit_dark() {
        val viewModel = BulkSplitViewModel(loans, groups, mockk(relaxed = true))
        setContent(darkTheme = true) { BulkSplitSheet(setOf(1L, 2L), onDismiss = {}, onDone = { _, _, _ -> }, viewModel = viewModel) }
        capture()
    }

    @Test
    @Config(qualifiers = "+night")
    fun groupEditor_dark() {
        val viewModel = PeopleGroupsViewModel(groups, loans)
        setContent(darkTheme = true) { PeopleGroupEditor(flatmates, viewModel, onClose = {}, onDeleted = {}) }
        capture()
    }

    @Test
    @Config(qualifiers = "+night")
    fun upiId_dark() {
        setContent(darkTheme = true) { UpiIdDialog(initial = "", onDismiss = {}, onSave = { true }) }
        capture()
    }

    private fun setContent(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }
}
