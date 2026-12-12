package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

/**
 * Home's "Split groups" card: owed to you, you owe in two currencies, settled; three, six
 * and two members, one of them (Person B) in a colour picked for them. Made-up names.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class HomeSplitGroupsVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun splitGroupsCard_light() {
        setContent(darkTheme = false)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun splitGroupsCard_dark() {
        setContent(darkTheme = true)
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun people(vararg names: String) = names.mapIndexed { i, n ->
        PersonEntity(id = i + 1L, name = n).let { if (n == "Person B") it.copy(color = "#7E57C2") else it }
    }

    private fun setContent(darkTheme: Boolean) {
        val summaries = listOf(
            SplitGroupSummary(PeopleGroup(1, "Flatmates", people("Person A", "Person B", "Person C")), mapOf("INR" to BigDecimal("1250"))),
            SplitGroupSummary(
                PeopleGroup(2, "Weekend trip", people("Person D", "Person E", "Person F", "Person G", "Person H", "Person I")),
                mapOf("EUR" to BigDecimal("-42.50"), "INR" to BigDecimal("300")),
            ),
            SplitGroupSummary(PeopleGroup(3, "Office lunch", people("Person J", "Person K")), emptyMap()),
        )
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.padding(vertical = Spacing.md)) {
                        HomeSplitGroupsCard(summaries, onOpenGroup = {}, onViewAll = {})
                    }
                }
            }
        }
    }
}
