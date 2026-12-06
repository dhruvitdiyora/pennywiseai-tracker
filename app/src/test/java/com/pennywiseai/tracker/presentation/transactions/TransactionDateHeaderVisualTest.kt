package com.pennywiseai.tracker.presentation.transactions

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.TransactionItem
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.max

/**
 * #401: on Transactions, a pinned date header sits over the rows of its group. Rows
 * passing under it must not show through: the header has a solid page-colour band and
 * the rows fade out under its bottom edge.
 *
 * Renders the real list ([TransactionListColumn], [transactionDateHeader], the real
 * [TransactionItem] rows), scrolls so a row sits half under the pinned "Yesterday"
 * header, and checks that no pixel inside the header band, beside its label, differs
 * from the page colour.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h600dp-440dpi")
class TransactionDateHeaderVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun pinnedHeaderCoversRows_light() = check(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun pinnedHeaderCoversRows_dark() = check(dark = true)

    private lateinit var listState: LazyListState
    private lateinit var scope: CoroutineScope
    private var background = Color.Unspecified

    private fun check(dark: Boolean) {
        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = dark,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = true,
            ) {
                background = MaterialTheme.colorScheme.background
                listState = rememberLazyListState()
                scope = rememberCoroutineScope()
                Surface(color = background) {
                    TransactionListColumn(listState = listState, bottomPadding = 400.dp) {
                        listOf(
                            "Yesterday" to yesterday,
                            "Mon, Nov 10" to thisWeek,
                        ).forEach { (title, rows) ->
                            transactionDateHeader(key = "day_$title", title = { title }, net = null, listState = listState)
                            itemsIndexed(rows, key = { _, t -> t.id }) { index, t ->
                                TransactionItem(
                                    transaction = t,
                                    listItemPosition = ListItemPosition.from(index, rows.size),
                                    showDate = false,
                                    modifier = Modifier.testTag("row_${t.id}"),
                                )
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Scroll so the "Cafe" row sits partly under the pinned "Yesterday" header.
        listOf(0.5f, 0.85f).forEach { cut ->
            composeTestRule.runOnIdle { scope.launch { listState.scrollToItem(0) } }
            composeTestRule.waitForIdle()
            // First pin the header, then line the row up against its bottom edge.
            repeat(2) { step ->
                val header = headerBounds()
                val row = rowBounds()
                val headerBottom = header.bottom + HEADER_BOTTOM_PAD_PX
                val delta = row.top - headerBottom + if (step == 1) cut * row.height else 0f
                composeTestRule.runOnIdle { scope.launch { listState.scrollBy(delta) } }
                composeTestRule.waitForIdle()
            }

            val pinned = headerBounds()
            val leak = leakInBand(pinned)
            println("TransactionDateHeader ${if (dark) "dark" else "light"} cut $cut: leak ${"%.3f".format(leak)}")
            composeTestRule.onRoot().captureRoboImage(
                "TransactionDateHeader_${(cut * 100).toInt()}_${if (dark) "dark" else "light"}.png"
            )
            assertTrue("rows show through the pinned header: $leak", leak <= MAX_LEAK)
        }
    }

    private fun rowBounds(): Rect =
        composeTestRule.onNodeWithTag("row_2", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun headerBounds(): Rect =
        composeTestRule.onNodeWithText("Yesterday", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /**
     * Strongest difference from the page colour across the header band to the right of
     * its label, where a row's amount and icon would show through.
     */
    private fun leakInBand(label: Rect): Float {
        val pixels = composeTestRule.onRoot().captureToImage().toPixelMap()
        val top = (label.top - 4).toInt().coerceAtLeast(0)
        val bottom = (label.bottom + 4).toInt().coerceAtMost(pixels.height - 1)
        val left = (label.right + 24).toInt()
        var worst = 0f
        for (y in top..bottom) {
            for (x in left until pixels.width - 8) {
                val p = pixels[x, y]
                worst = max(worst, max(abs(p.red - background.red), max(abs(p.green - background.green), abs(p.blue - background.blue))))
            }
        }
        return worst
    }

    private companion object {
        const val MAX_LEAK = 0.02f
        /** Roughly the header's 8dp bottom padding at 440dpi. */
        const val HEADER_BOTTOM_PAD_PX = 22f

        fun txn(id: Long, name: String, amount: String, day: Int, hour: Int, category: String) = TransactionEntity(
            id = id,
            amount = BigDecimal(amount),
            merchantName = name,
            category = category,
            transactionType = TransactionType.EXPENSE,
            dateTime = LocalDateTime.of(2026, 11, day, hour, 15),
            transactionHash = "demo_$id",
        )

        val yesterday = listOf(
            txn(1, "Railway Tickets", "2400", 29, 11, "Travel"),
            txn(2, "Cafe", "1200", 29, 10, "Food & Dining"),
            txn(3, "Grocer", "500", 29, 9, "Groceries"),
            txn(4, "Bakery", "100", 29, 8, "Food & Dining"),
        )
        val thisWeek = (5L..12L).map { txn(it, "Shop $it", "${it * 100}", 27, 12, "Shopping") }
    }
}
