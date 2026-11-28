package com.pennywiseai.tracker.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.ui.theme.colorscheme.CatppuccinColorScheme
import com.pennywiseai.tracker.ui.theme.colorscheme.MonochromeColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A grey palette's near-white (dark) / near-black (light) `primaryContainer` is the
 * slab behind wallet avatars, "Set a budget" discs and selected tiles: it is swapped
 * for the tonal `secondaryContainer`. Coloured palettes keep theirs.
 */
class CalmAchromaticContainersTest {

    @Test
    fun monochromeDark_whiteContainer_becomesTonal() {
        val scheme = MonochromeColorScheme.darkScheme.withCalmAchromaticContainers(darkTheme = true)
        assertEquals(scheme.secondaryContainer, scheme.primaryContainer)
        assertEquals(scheme.onSecondaryContainer, scheme.onPrimaryContainer)
    }

    @Test
    fun monochromeLight_blackContainer_becomesTonal() {
        val scheme = MonochromeColorScheme.lightScheme.withCalmAchromaticContainers(darkTheme = false)
        assertEquals(scheme.secondaryContainer, scheme.primaryContainer)
    }

    @Test
    fun greyWallpaperDynamicLike_becomesTonal() {
        val dark = darkColorScheme(
            primaryContainer = Color(0xFFE2E2E2),
            secondaryContainer = Color(0xFF474747),
        ).withCalmAchromaticContainers(darkTheme = true)
        assertEquals(Color(0xFF474747), dark.primaryContainer)
        val light = lightColorScheme(
            primaryContainer = Color(0xFF1B1B1B),
            secondaryContainer = Color(0xFFE2E2E2),
        ).withCalmAchromaticContainers(darkTheme = false)
        assertEquals(Color(0xFFE2E2E2), light.primaryContainer)
    }

    @Test
    fun monochrome_midGreySelectedFill_becomesLightTonal() {
        for (dark in listOf(true, false)) {
            val base = if (dark) MonochromeColorScheme.darkScheme else MonochromeColorScheme.lightScheme
            val scheme = base.withCalmAchromaticContainers(darkTheme = dark)
            assertEquals(base.calmSelectedFill(dark), scheme.secondaryContainer)
            assertEquals(base.onSurface, scheme.onSecondaryContainer)
            // The swapped primary container follows the same calm pair (discs, avatars).
            assertEquals(scheme.secondaryContainer, scheme.primaryContainer)
        }
    }

    @Test
    fun colouredPalettes_areUntouched() {
        val dark = CatppuccinColorScheme.darkScheme
        assertEquals(dark, dark.withCalmAchromaticContainers(darkTheme = true))
        val light = CatppuccinColorScheme.lightScheme
        assertEquals(light, light.withCalmAchromaticContainers(darkTheme = false))
        assertEquals(DarkColorScheme, DarkColorScheme.withCalmAchromaticContainers(darkTheme = true))
        assertEquals(LightColorScheme, LightColorScheme.withCalmAchromaticContainers(darkTheme = false))
    }

    @Test
    fun midToneGreyContainer_isLeftAlone() {
        val scheme = darkColorScheme(primaryContainer = Color(0xFF474747))
        assertEquals(scheme, scheme.withCalmAchromaticContainers(darkTheme = true))
    }
}
