package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.preferences.ThemeStyle
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
import com.pennywiseai.tracker.ui.icons.iconax.Split
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseTheme
import com.pennywiseai.tracker.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The transaction menu's blocked actions (one model per bill): "Split with…" and "Mark as
 * reimbursable" with the reason under them, on the menu's own surface, next to an action
 * that works.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
class BillBlockMenuVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun blockedMenuItems_light() {
        setContent(darkTheme = false)
        composeTestRule.onRoot().captureRoboImage()
    }

    @Test
    @Config(qualifiers = "+night")
    fun blockedMenuItems_dark() {
        setContent(darkTheme = true)
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun setContent(darkTheme: Boolean) {
        composeTestRule.setContent {
            PennyWiseTheme(darkTheme = darkTheme, dynamicColor = false, themeStyle = ThemeStyle.BRANDED, blurEffects = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.padding(Dimensions.Padding.content), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        // The same container PennyWiseDropdownMenu draws, at the menu's widest.
                        Surface(
                            modifier = Modifier.width(280.dp),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Column {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.split_menu_split)) },
                                    leadingIcon = { Icon(Iconax.Split, contentDescription = null) },
                                    onClick = {},
                                )
                                BlockedMenuItem(stringResource(R.string.split_menu_split), Iconax.Split, BillBlock.MONEY_BACK.splitReason)
                                BlockedMenuItem(stringResource(R.string.split_menu_split), Iconax.Split, BillBlock.REIMBURSABLE.splitReason)
                                BlockedMenuItem(stringResource(R.string.split_menu_split), Iconax.Split, BillBlock.PAID_BY_OTHER.splitReason)
                                BlockedMenuItem(stringResource(R.string.reimburse_menu_mark), Iconax.ReceiptItem, BillBlock.SPLIT.reimburseReason)
                                BlockedMenuItem(stringResource(R.string.reimburse_menu_mark), Iconax.ReceiptItem, BillBlock.MONEY_BACK.reimburseReason)
                            }
                        }
                    }
                }
            }
        }
    }
}
