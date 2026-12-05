package com.pennywiseai.tracker.presentation.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime

/** Trips (stage 4a): the group editor's trip rows and the group page's trip row, in both themes. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TripVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test fun trips_light() = shot(false) { Trips() }

    @Test @Config(qualifiers = "+night") fun trips_dark() = shot(true) { Trips() }

    @Composable
    private fun Trips() = Column(
        modifier = Modifier.padding(Dimensions.Padding.content),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // The editor with a trip on, dated, and with a refused overlap.
        TripFields(
            draft = TripDraft(enabled = true, start = LocalDate.of(2025, 12, 20), end = LocalDate.of(2025, 12, 28)),
            onChange = {}, error = stringResource(R.string.trip_overlap_error, "Weekend away"), onDatesChanged = {},
        )
        // The editor with the trip switch off.
        TripFields(draft = TripDraft(enabled = false, start = LocalDate.of(2025, 12, 20)), onChange = {}, error = null, onDatesChanged = {})
        // The group page: running (with Stop), scheduled, ended.
        TripRow(trip(LocalDate.of(2025, 12, 1), LocalDate.of(2025, 12, 10)), now = now, onStop = {})
        TripRow(trip(LocalDate.of(2025, 12, 20), null), now = now, onStop = {})
        TripRow(trip(LocalDate.of(2025, 11, 1), LocalDate.of(2025, 11, 4)), now = now, onStop = {})
    }

    private val now = LocalDateTime.of(2025, 12, 5, 12, 0)

    private fun trip(start: LocalDate, end: LocalDate?) = TransactionGroupEntity(
        name = "Trip",
        tripStart = start.atStartOfDay(),
        tripEnd = end?.atTime(23, 59),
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
