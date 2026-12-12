package com.pennywiseai.tracker.presentation.split

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDateTime

/** The split groups list and one group's page. Made-up names and bills. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class PeopleGroupsVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun d(v: String) = BigDecimal(v)

    private fun people(vararg names: String) = names.mapIndexed { i, n ->
        PersonEntity(id = i + 1L, name = n).let { if (n == "Person B") it.copy(color = "#7E57C2") else it }
    }

    private val groups = listOf(
        SplitGroupSummary(PeopleGroup(1, "Flatmates", people("Person A", "Person B", "Person C", "Person D")), mapOf("INR" to d("1250"))),
        SplitGroupSummary(
            PeopleGroup(2, "Weekend trip", people("Person E", "Person F", "Person G", "Person H", "Person I", "Person J")),
            mapOf("AED" to d("-42.50"), "INR" to d("300")),
        ),
        SplitGroupSummary(PeopleGroup(3, "Office lunch", people("Person K", "Person L")), emptyMap()),
    )

    private fun bill(id: Long, merchant: String, category: String, amount: String, lent: Boolean, currency: String = "INR") = GroupBill(
        TransactionEntity(
            id = id, amount = d("900"), merchantName = merchant, category = category, transactionType = TransactionType.EXPENSE,
            dateTime = LocalDateTime.of(2026, 10, id.toInt(), 20, 0), transactionHash = "synthetic-$id", currency = currency,
        ),
        d(amount),
        lent,
    )

    private val detail = PeopleGroupDetail(
        group = groups[0].group,
        balances = listOf(
            MemberBalance(1, "Person A", mapOf("INR" to d("950")), emptyMap()),
            MemberBalance(2, "Person B", mapOf("INR" to d("300")), mapOf("AED" to d("42.50"))),
            MemberBalance(3, "Person C", emptyMap(), mapOf("INR" to d("120"))),
            MemberBalance(4, "Person D", emptyMap(), emptyMap()),
        ),
        bills = listOf(
            bill(9, "Example dinner", "Food & Dining", "600", lent = true),
            bill(6, "Example taxi", "Transportation", "120", lent = false),
            bill(3, "Example groceries", "Groceries", "42.50", lent = false, currency = "AED"),
        ),
    )

    @Test
    fun groupsList_light() {
        setContent(darkTheme = false) { PeopleGroupsList(groups, onOpenGroup = {}) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun groupsList_dark() {
        setContent(darkTheme = true) { PeopleGroupsList(groups, onOpenGroup = {}) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun groupPage_light() {
        setContent(darkTheme = false) { PeopleGroupDetailList(detail, onOpenPerson = {}, onOpenTransaction = {}) }
        // One line per currency, each its own figure.
        composeTestRule.onNodeWithText("Owes you ₹300").assertIsDisplayed()
        composeTestRule.onNodeWithText("You owe AED 42.50").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun groupPage_dark() {
        setContent(darkTheme = true) { PeopleGroupDetailList(detail, onOpenPerson = {}, onOpenTransaction = {}) }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun setContent(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }
}
