package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The split sheet's group, payer and people pieces under the merged Cashiro theme. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SplitPiecesVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun splitPieces_light() {
        setContent(darkTheme = false)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun splitPieces_dark() {
        setContent(darkTheme = true)
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun setContent(darkTheme: Boolean) {
        val people = listOf("Person A", "Person B", "Person C")
        val groups = listOf(
            PeopleGroup(1, "Flatmates", people.mapIndexed { i, n -> PersonEntity(id = i + 1L, name = n) }),
            PeopleGroup(2, "Trip", emptyList()),
        )
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(Dimensions.Padding.content),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        SplitGroupChips(groups, selectedId = 1) {}
                        SplitPayerChips(people, payer = "Person B") {}
                        PeoplePicker(people, suggestions = listOf("Person D")) {}
                    }
                }
            }
        }
    }
}
