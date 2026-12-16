package com.pennywiseai.tracker.presentation.trash

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.domain.usecase.TrashRefusal
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** The Trash, its restore dialog, and the words after a delete. Made-up rows only. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TrashScreenVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 16)

    private fun row(id: Long, merchant: String, amount: String, currency: String, deleted: LocalDateTime, type: TransactionType = TransactionType.EXPENSE, category: String = "Food & Dining") =
        TransactionEntity(
            id = id,
            amount = BigDecimal(amount),
            merchantName = merchant,
            category = category,
            transactionType = type,
            dateTime = deleted.minusDays(3),
            transactionHash = "DELETED_${id}_h$id",
            currency = currency,
            isDeleted = true,
            updatedAt = deleted,
        )

    private val rows = listOf(
        row(1, "Example Cafe", "12.50", "EUR", today.atTime(14, 5)),
        row(2, "Example Grocer", "640", "INR", today.atTime(9, 30), category = "Groceries"),
        row(3, "Example Salary", "1500", "USD", today.minusDays(1).atTime(18, 0), TransactionType.INCOME, "Salary"),
        row(4, "Example Books", "23.99", "GBP", today.minusDays(9).atTime(11, 15), category = "Shopping"),
    )
    private val full = TrashUiState(loading = false, rows = rows, total = rows.size)

    @Test
    fun list_light() {
        setContent(darkTheme = false) { Screen(full) }
        composeTestRule.onNodeWithText("Deleted today").assertIsDisplayed()
        composeTestRule.onNodeWithText("Deleted yesterday").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun list_dark() {
        setContent(darkTheme = true) { Screen(full) }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun empty_light() {
        setContent(darkTheme = false) { Screen(TrashUiState(loading = false)) }
        composeTestRule.onNodeWithText("Trash is empty").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun noMatch_dark() {
        setContent(darkTheme = true) { Screen(TrashUiState(loading = false, total = 4, query = "taxi")) }
        composeTestRule.onNodeWithText("Nothing matches").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun selecting_dark() {
        setContent(darkTheme = true) { Screen(full.copy(selected = setOf(1, 2))) }
        composeTestRule.onNodeWithText("Restore").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    fun tapAsksBeforeRestoring_light() {
        var restored: List<Long>? = null
        setContent(darkTheme = false) { Screen(full, onRestore = { restored = it }) }
        composeTestRule.onNodeWithText("Example Cafe").performClick()
        composeTestRule.onNodeWithText("Restore this transaction?").assertIsDisplayed()
        assertEquals(null, restored)
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
        composeTestRule.onNodeWithText("Restore").performClick()
        assertEquals(listOf(1L), restored)
    }

    @Test
    fun restoreThatCannotHappenSaysWhy_light() {
        setContent(darkTheme = false) {
            Screen(full, notice = TrashNotice(restored = 1, kept = 1, reason = TrashRefusal.ALREADY_IN_LIST))
        }
        composeTestRule.onNodeWithText(
            "1 transaction restored. 1 stays in Trash: It's in your list again already, so restoring it would count it twice.",
        ).assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage()
    }

    /** The words after a delete (Home and Transactions) and the detail page's delete dialog, in both themes. */
    @Test
    fun deleteMessage_light() {
        setContent(darkTheme = false) { DeleteWords() }
        composeTestRule.onNodeWithText("Deleted. You can restore it from Trash.").assertIsDisplayed()
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun deleteMessage_dark() {
        setContent(darkTheme = true) { DeleteWords() }
        composeTestRule.onNodeWithText("Delete this transaction? It moves to Trash, where you can restore it.").assertIsDisplayed()
        composeTestRule.onAllNodes(isRoot()).onLast().captureRoboImage()
    }

    @Composable
    private fun DeleteWords() {
        Box(Modifier.fillMaxSize()) {
            Snackbar(
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                action = { Text(stringResource(R.string.txn_list_undo)) },
            ) { Text(stringResource(R.string.txn_moved_to_trash)) }
            PennyWiseConfirmDialog(
                title = stringResource(R.string.txn_detail_delete_title),
                message = stringResource(R.string.txn_detail_delete_to_trash),
                icon = Iconax.Trash,
                confirmLabel = stringResource(R.string.txn_detail_action_delete),
                onConfirm = {},
                dismissLabel = stringResource(R.string.txn_detail_action_cancel),
                onDismiss = {},
                destructive = true,
            )
        }
    }

    @Composable
    private fun Screen(state: TrashUiState, notice: TrashNotice? = null, onRestore: (List<Long>) -> Unit = {}) =
        TrashScreenContent(
            state = state,
            notice = notice,
            onNoticeShown = {},
            onNavigateBack = {},
            onSearch = {},
            onToggle = {},
            onSelectAll = {},
            onClearSelection = {},
            onRestore = onRestore,
            today = today,
        )

    private fun setContent(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
    }
}
