package com.pennywiseai.tracker.presentation.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.components.ActiveFilter
import com.pennywiseai.tracker.ui.components.ActiveFiltersRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.TransactionItem
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Tag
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

/**
 * Transactions cut into days (upstream #1489 on our list): each day under our accent-bar
 * heading with its net on the right, a busy two-way day with its In/Out line, a lone row
 * with no figures, and the removable filter chips above the list.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class TransactionDayTotalsVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun dayHeadingsWithTotalsAndChips_light() = render(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun dayHeadingsWithTotalsAndChips_dark() = render(dark = true)

    private fun render(dark: Boolean) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = dark, dynamicColor = false, themeStyle = ThemeStyle.BRANDED) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column {
                        ActiveFiltersRow(
                            filters = listOf(
                                ActiveFilter("category", "Food & Dining", Iconax.Category2, category = "Food & Dining") {},
                                ActiveFilter("tag", "work", Iconax.Tag, kind = "Tag") {},
                            ),
                            onClearAll = {},
                            modifier = Modifier.padding(top = Spacing.sm)
                        )
                        val listState = rememberLazyListState()
                        TransactionListColumn(listState = listState, bottomPadding = 16.dp) {
                            daySections(rows, SortOption.DATE_NEWEST).forEach { section ->
                                val day = section.date!!
                                val subtotals = if (section.rows.size < 2) null
                                else daySubtotals(section.rows, null, emptyMap(), null)
                                transactionDateHeader(
                                    key = "day_$day",
                                    title = { dayTitle(day, TODAY) },
                                    net = subtotals?.net,
                                    listState = listState
                                )
                                val inOut = subtotals?.inOut.orEmpty()
                                if (inOut.isNotEmpty()) {
                                    item(key = "dayInOut_$day") { ActivityDayInOut(inOut = inOut) }
                                }
                                itemsIndexed(section.rows, key = { _, t -> t.id }) { index, t ->
                                    TransactionItem(
                                        transaction = t,
                                        listItemPosition = ListItemPosition.from(index, section.rows.size),
                                        showDate = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Clear filters").assertExists()
        composeTestRule.onRoot().captureRoboImage()
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 11, 30)

        fun txn(
            id: Long,
            name: String,
            amount: String,
            day: Int,
            hour: Int,
            category: String,
            type: TransactionType = TransactionType.EXPENSE,
        ) = TransactionEntity(
            id = id,
            amount = BigDecimal(amount),
            merchantName = name,
            category = category,
            transactionType = type,
            dateTime = LocalDateTime.of(2026, 11, day, hour, 15),
            transactionHash = "days_$id",
            currency = "INR",
        )

        val rows = listOf(
            // Today: money both ways, so a net and an In/Out line.
            txn(1, "Salary", "5000", 30, 12, "Salary", TransactionType.INCOME),
            txn(2, "Cafe", "240", 30, 11, "Food & Dining"),
            txn(3, "Grocer", "1500", 30, 9, "Groceries"),
            // Yesterday: one row, no figures.
            txn(4, "Railway Tickets", "2400", 29, 10, "Travel"),
            // An earlier day, spend only: a net, no In/Out line.
            txn(5, "Bakery", "100", 26, 8, "Food & Dining"),
            txn(6, "Pharmacy", "350", 26, 7, "Healthcare"),
        )
    }
}
