package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.presentation.transactions.TxnDetailReceipt
import com.pennywiseai.tracker.presentation.transactions.TxnReceiptChip
import com.pennywiseai.tracker.presentation.transactions.TxnReceiptRow
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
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
 * #101 / #301 on the real bars: a row the collapsed top bar cuts must dissolve under it,
 * not be sliced with its lower half left at full contrast.
 *
 * Each case renders the real bar (PennyWiseScaffold's [CustomTitleTopAppBar], Home's
 * [HomeTopBar], the Transaction details bar over the real receipt rows), collapses it with
 * a swipe, then scrolls so a section header or receipt row is cut at 25%, 50% and 75% of
 * its height. In the 12dp band just under the bar, no pixel may differ from the page
 * colour by more than [MAX_BAND_ALPHA] of the text colour's difference: the scrim must
 * cover at least 65% there.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h400dp-440dpi")
class CollapsedBarScrimVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun scaffoldHeaderDissolves_light() = check(Case.SCAFFOLD, dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun scaffoldHeaderDissolves_dark() = check(Case.SCAFFOLD, dark = true)

    @Test
    fun homeHeaderDissolves_light() = check(Case.HOME, dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun homeHeaderDissolves_dark() = check(Case.HOME, dark = true)

    @Test
    fun detailRowDissolves_light() = check(Case.DETAIL, dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun detailRowDissolves_dark() = check(Case.DETAIL, dark = true)

    private enum class Case { SCAFFOLD, HOME, DETAIL }

    private var barBottomPx = 0f
    private var background = Color.Unspecified
    private var foreground = Color.Unspecified
    private lateinit var scope: CoroutineScope
    private lateinit var listState: LazyListState
    private lateinit var scrollState: ScrollState

    private fun check(case: Case, dark: Boolean) {
        composeTestRule.setContent {
            PennyWiseTheme(
                darkTheme = dark,
                dynamicColor = false,
                themeStyle = ThemeStyle.BRANDED,
                blurEffects = true,
            ) {
                background = MaterialTheme.colorScheme.background
                foreground = MaterialTheme.colorScheme.onSurface
                scope = rememberCoroutineScope()
                listState = rememberLazyListState()
                scrollState = rememberScrollState()
                when (case) {
                    Case.SCAFFOLD -> PennyWiseScaffold(title = "Transaction groups", onNavigateBack = {}, backContentDescription = "Back") { padding ->
                        SectionList(padding)
                    }
                    Case.HOME -> HomeScreenFrame()
                    Case.DETAIL -> DetailScreenFrame()
                }
            }
        }
        // Collapse the bar the way a user does: a swipe through the nested scroll.
        composeTestRule.onNodeWithTag(SCROLLER).performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()

        val worst = mutableListOf<String>()
        var maxAlpha = 0f
        listOf(0.25f, 0.5f, 0.75f).forEach { cut ->
            placeTargetCut(case, cut)
            val target = composeTestRule.onNodeWithTag(TARGET, useUnmergedTree = true).fetchSemanticsNodeBounds()
            val alpha = bandAlpha(target)
            maxAlpha = max(maxAlpha, alpha)
            worst += "cut ${(cut * 100).toInt()}%: max band alpha ${"%.2f".format(alpha)}"
            composeTestRule.onRoot().captureRoboImage(
                "CollapsedBarScrim_${case.name.lowercase()}_${(cut * 100).toInt()}_${if (dark) "dark" else "light"}.png"
            )
        }
        println("CollapsedBarScrim ${case.name} ${if (dark) "dark" else "light"}: $worst")
        assertTrue(
            "${case.name}: content under the bar reads through: $worst (limit $MAX_BAND_ALPHA)",
            maxAlpha <= MAX_BAND_ALPHA,
        )
    }

    /** Scrolls so [cut] of the target's height sits under the bar's bottom edge. */
    private fun placeTargetCut(case: Case, cut: Float) {
        // Back to a known start (a programmatic scroll leaves the collapsed bar alone):
        // the swipe that collapsed the bar may have carried the target out of view.
        composeTestRule.runOnIdle {
            scope.launch {
                if (case == Case.DETAIL) scrollState.scrollTo(0) else listState.scrollToItem(TARGET_INDEX)
            }
        }
        composeTestRule.waitForIdle()
        val bounds = composeTestRule.onNodeWithTag(TARGET, useUnmergedTree = true).fetchSemanticsNodeBounds()
        val delta = bounds.top - barBottomPx + cut * bounds.height
        composeTestRule.runOnIdle {
            scope.launch {
                if (case == Case.DETAIL) scrollState.scrollBy(delta) else listState.scrollBy(delta)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.fetchSemanticsNodeBounds(): Rect =
        fetchSemanticsNode().boundsInRoot

    /**
     * The strongest content pixel in the 12dp band under the bar, as a share of the
     * text colour's difference from the page: 1 = full contrast, 0 = invisible.
     */
    private fun bandAlpha(target: Rect): Float {
        val pixels = composeTestRule.onRoot().captureToImage().toPixelMap()
        val density = composeTestRule.density.density
        val top = barBottomPx.toInt() + 1
        val bottom = (barBottomPx + BAND_DP * density).toInt().coerceAtMost(pixels.height - 1)
        val textDiff = diff(foreground, background)
        var worst = 0f
        val left = target.left.toInt().coerceAtLeast(0)
        val right = target.right.toInt().coerceAtMost(pixels.width - 1)
        for (y in top..bottom) {
            for (x in left..right) {
                worst = max(worst, diff(pixels[x, y], background) / textDiff)
            }
        }
        return worst
    }

    private fun diff(a: Color, b: Color): Float =
        max(abs(a.red - b.red), max(abs(a.green - b.green), abs(a.blue - b.blue)))

    @Composable
    private fun RecordBarBottom(padding: PaddingValues) {
        val px = with(LocalDensity.current) { padding.calculateTopPadding().toPx() }
        SideEffect { barBottomPx = px }
    }

    /** Home-like sections: a card, a "Groups · View all" header, cards, more headers. */
    @Composable
    private fun SectionList(padding: PaddingValues) {
        RecordBarBottom(padding)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 600.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent),
            modifier = Modifier.fillMaxSize().testTag(SCROLLER),
        ) {
            items(TARGET_INDEX) { DemoCard("Grocer ${it + 1}") }
            item {
                SectionHeaderV2(
                    title = "Groups",
                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content).testTag(TARGET),
                    action = { TextButton(onClick = {}) { Text("View all") } },
                )
            }
            items(4) { DemoCard("Trip ${it + 1}") }
            item {
                SectionHeaderV2(
                    title = "Insights",
                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                    action = { TextButton(onClick = {}) { Text("View all") } },
                )
            }
            items(6) { DemoCard("Cafe ${it + 1}") }
        }
    }

    @Composable
    private fun DemoCard(name: String) {
        Row(
            Modifier
                .padding(horizontal = Dimensions.Padding.content)
                .fillMaxWidth()
                .height(72.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
                .padding(Spacing.md),
        ) {
            Column {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text("13 transactions", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun HomeScreenFrame() {
        val small = TopAppBarDefaults.pinnedScrollBehavior()
        val large = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(large.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                HomeTopBar(
                    title = "Kharcha Paani",
                    scrollBehaviorSmall = small,
                    scrollBehaviorLarge = large,
                    hazeState = dev.chrisbanes.haze.HazeState(),
                    blurEffects = true,
                    navigationContent = {},
                    actionContent = {},
                    expandedContent = { Text("Good evening", style = MaterialTheme.typography.headlineSmall) },
                )
            },
        ) { padding -> SectionList(padding) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun DetailScreenFrame() {
        val small = TopAppBarDefaults.pinnedScrollBehavior()
        val large = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val txn = TransactionEntity(
            amount = BigDecimal("240"),
            merchantName = "Grocer",
            category = "Food & Dining",
            transactionType = TransactionType.EXPENSE,
            dateTime = LocalDateTime.of(2026, 11, 28, 12, 40),
            transactionHash = "demo",
        )
        Scaffold(
            modifier = Modifier.nestedScroll(large.nestedScrollConnection),
            containerColor = Color.Transparent,
            topBar = {
                CustomTitleTopAppBar(
                    scrollBehaviorSmall = small,
                    scrollBehaviorLarge = large,
                    title = "Transaction details",
                    hasBackButton = true,
                    navigationContent = { TonalNavigationButton(onClick = {}, contentDescription = "Back") },
                )
            },
        ) { padding ->
            RecordBarBottom(padding)
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag(SCROLLER)
                        .verticalScroll(scrollState)
                        .padding(horizontal = Dimensions.Padding.content)
                        .padding(top = Dimensions.Padding.content + padding.calculateTopPadding(), bottom = 600.dp),
                ) {
                    TxnDetailReceipt(
                        transaction = txn,
                        merchantTitle = "Grocer",
                        primaryCurrency = "INR",
                        convertedAmount = null,
                    ) {
                        listOf("Date", "Type").forEach { label ->
                            TxnReceiptRow(label = label) { TxnReceiptChip(text = "Expense") }
                        }
                        TxnReceiptRow(label = "Category", modifier = Modifier.testTag(TARGET)) {
                            TxnReceiptChip(text = "Food & Dining")
                        }
                        listOf("Bank" to "Demo Bank", "Account" to "1234", "Classification" to "Personal").forEach { (label, chip) ->
                            TxnReceiptRow(label = label) { TxnReceiptChip(text = chip) }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val SCROLLER = "scroller"
        const val TARGET = "target"
        const val TARGET_INDEX = 2
        const val BAND_DP = 12f
        const val MAX_BAND_ALPHA = 0.35f
    }
}
