package com.pennywiseai.tracker.ui.theme

import androidx.compose.ui.graphics.Color

// Light Theme Colors - Blue Owl Theme
val md_theme_light_primary = Color(0xFF1565C0)  // Darker blue for better contrast
val md_theme_light_onPrimary = Color(0xFFFFFFFF)  // White on blue - good contrast
val md_theme_light_primaryContainer = Color(0xFFD1E4FF)  // Light blue container
val md_theme_light_onPrimaryContainer = Color(0xFF001D36)  // Very dark blue for text
val md_theme_light_secondary = Color(0xFFF57C00)  // Darker orange for better contrast
val md_theme_light_onSecondary = Color(0xFF000000)  // Black: white on this orange is only 2.7:1
val md_theme_light_secondaryContainer = Color(0xFFFFE0B2)  // Light gold
val md_theme_light_onSecondaryContainer = Color(0xFF2C1600)  // Very dark brown for text
val md_theme_light_tertiary = Color(0xFF0277BD)  // Darker cyan blue for contrast
val md_theme_light_onTertiary = Color(0xFFFFFFFF)  // White on tertiary
val md_theme_light_tertiaryContainer = Color(0xFFCAE6FF)  // Light cyan container
val md_theme_light_onTertiaryContainer = Color(0xFF001E30)  // Very dark blue for text
val md_theme_light_error = Color(0xFFBA1A1A)
val md_theme_light_onError = Color(0xFFFFFFFF)
val md_theme_light_errorContainer = Color(0xFFFFDAD6)
val md_theme_light_onErrorContainer = Color(0xFF410002)
val md_theme_light_outline = Color(0xFF757780)
val md_theme_light_background = Color(0xFFE2E2E9)  // Cashiro's neutral page (= surfaceContainerHighest)
val md_theme_light_onBackground = Color(0xFF1C1B1F)
val md_theme_light_surface = Color(0xFFF9F9FF)  // Sheets and bars
val md_theme_light_onSurface = Color(0xFF1C1B1F)
val md_theme_light_surfaceVariant = Color(0xFFE1E2EC)
val md_theme_light_onSurfaceVariant = Color(0xFF45464F)
val md_theme_light_inverseSurface = Color(0xFF2F3036)
val md_theme_light_inverseOnSurface = Color(0xFFF4EFF4)
val md_theme_light_inversePrimary = Color(0xFF90CAF9)  // Light blue
val md_theme_light_surfaceTint = Color(0xFF1565C0)  // Updated primary blue
val md_theme_light_outlineVariant = Color(0xFFC5C6D0)
val md_theme_light_scrim = Color(0xFF000000)
// Cashiro's neutral surface ramp (light runs Lowest → Highest, lightest → darkest).
val md_theme_light_surfaceContainerLowest = Color(0xFFFFFFFF)
val md_theme_light_surfaceContainerLow = Color(0xFFF9F9FF)
val md_theme_light_surfaceContainer = Color(0xFFF3F3FA)
val md_theme_light_surfaceContainerHigh = Color(0xFFE8E7EE)
val md_theme_light_surfaceContainerHighest = Color(0xFFE2E2E9)
val md_theme_light_surfaceBright = Color(0xFFF9F9FF)
val md_theme_light_surfaceDim = Color(0xFFD9D9E0)

// Dark Theme Colors - Blue Owl Theme
val md_theme_dark_primary = Color(0xFF90CAF9)  // Light blue for dark mode
val md_theme_dark_onPrimary = Color(0xFF003258)  // Dark blue on light blue
val md_theme_dark_primaryContainer = Color(0xFF1E3A5F)  // Slightly lighter blue container for better contrast
val md_theme_dark_onPrimaryContainer = Color(0xFFD1E4FF)  // Light blue on dark
val md_theme_dark_secondary = Color(0xFFFFB74D)  // Light orange for dark mode
val md_theme_dark_onSecondary = Color(0xFF4A2800)  // Dark brown on orange
val md_theme_dark_secondaryContainer = Color(0xFF5D3200)  // Slightly lighter orange container
val md_theme_dark_onSecondaryContainer = Color(0xFFFFDDB3)  // Light orange on dark
val md_theme_dark_tertiary = Color(0xFF5DD4FC)  // Bright cyan for dark mode
val md_theme_dark_onTertiary = Color(0xFF00344F)  // Dark blue on cyan
val md_theme_dark_tertiaryContainer = Color(0xFF004C6F)  // Dark cyan container
val md_theme_dark_onTertiaryContainer = Color(0xFFCAE6FF)  // Light cyan on dark
val md_theme_dark_error = Color(0xFFFFB4AB)
val md_theme_dark_onError = Color(0xFF690005)
val md_theme_dark_errorContainer = Color(0xFF93000A)
val md_theme_dark_onErrorContainer = Color(0xFFFFDAD6)
val md_theme_dark_outline = Color(0xFF8F9099)
val md_theme_dark_background = Color(0xFF111318)  // Near-black page; AMOLED mode swaps in true black
val md_theme_dark_onBackground = Color(0xFFE6E1E5)
val md_theme_dark_surface = Color(0xFF111318)  // Sheets and bars, on the page tone
val md_theme_dark_onSurface = Color(0xFFE6E1E5)
val md_theme_dark_surfaceVariant = Color(0xFF33353A)
val md_theme_dark_onSurfaceVariant = Color(0xFFC5C6D0)
val md_theme_dark_inverseSurface = Color(0xFFE2E2E9)
val md_theme_dark_inverseOnSurface = Color(0xFF313033)
val md_theme_dark_inversePrimary = Color(0xFF1565C0)  // Medium blue
val md_theme_dark_surfaceTint = Color(0xFF90CAF9)  // Light blue
val md_theme_dark_outlineVariant = Color(0xFF44464F)
val md_theme_dark_scrim = Color(0xFF000000)
// Cashiro's neutral dark ramp: cards (Low) 1E1F25 on a 111318 page.
val md_theme_dark_surfaceContainerLowest = Color(0xFF0C0E13)
val md_theme_dark_surfaceContainerLow = Color(0xFF1E1F25)
val md_theme_dark_surfaceContainer = Color(0xFF1E1F25)
val md_theme_dark_surfaceContainerHigh = Color(0xFF282A2F)
val md_theme_dark_surfaceContainerHighest = Color(0xFF33353A)
val md_theme_dark_surfaceBright = Color(0xFF37393E)
val md_theme_dark_surfaceDim = Color(0xFF111318)

// Semantic colours (status + transaction kinds). Bases clear 4.5:1 untouched on the
// default, Cashiro-like and dynamic surfaces (cards and pages, light and dark), one hue
// family each: green income, red expense, violet transfer, grey neutral, amber warning,
// orange credit, blue loan, teal investment. ColorScheme.income & co. (Theme.kt) nudge
// them toward black/white only on mid-tone palettes that need it. Use those getters —
// these constants are internal to the theme module; Glance widgets read
// WidgetSemanticColors.
internal val success_light = Color(0xFF286F2C)
internal val success_dark = Color(0xFF81C784)
internal val warning_light = Color(0xFF8A4E00)
internal val warning_dark = Color(0xFFFFB547)

internal val income_light = Color(0xFF1B6E2A)
internal val income_dark = Color(0xFF81C784)
internal val expense_light = Color(0xFFB42318)
internal val expense_dark = Color(0xFFFF8A80)
internal val credit_light = Color(0xFFA3410A)
internal val credit_dark = Color(0xFFFF9E64)
internal val transfer_light = Color(0xFF5B45B0)
internal val transfer_dark = Color(0xFFB7A6F5)
/** Self-transfers and excluded rows: money that moved but isn't income or spending. */
internal val neutral_light = Color(0xFF5F6368)
internal val neutral_dark = Color(0xFFB0B3BA)
internal val investment_light = Color(0xFF00695C)
internal val investment_dark = Color(0xFF5CC5BA)

// Loans (lent / borrowed, bank loans): Cashiro's blue family.
internal val loan_light = Color(0xFF2F55A4)
internal val loan_dark = Color(0xFF8FB0FF)

/**
 * Day/night pairs for surfaces with no [androidx.compose.material3.ColorScheme] (Glance
 * widgets). Same bases as the in-app getters, without the per-palette nudge.
 */
object WidgetSemanticColors {
    val incomeDay: Color get() = income_light
    val incomeNight: Color get() = income_dark
    val expenseDay: Color get() = expense_light
    val expenseNight: Color get() = expense_dark
}

// Budget Progress Colors
// Green: under 50% spent (safe)
val budget_safe_light = Color(0xFF2E7D32)   // Medium green - good contrast on white
val budget_safe_dark = Color(0xFF81C784)    // Light green - readable on dark

// Yellow/Amber: 50-80% spent (warning)
val budget_warning_light = Color(0xFFB36200)  // Amber - good contrast on white
val budget_warning_dark = Color(0xFFFFCA28)   // Light amber - readable on dark

// Red: over 80% spent (danger)
val budget_danger_light = Color(0xFFC62828)   // Red 800 - good contrast on white
val budget_danger_dark = Color(0xFFE57373)    // Red 300 - readable on dark

// Rose Pine Dawn (Light) - accent palettes
val Dawn_Rose = Color(0xFFD7827E)
val Dawn_Rose_secondary = Color(0xFFD4A373)
val Dawn_Rose_tertiary = Color(0xFFC49B9B)

val Dawn_Iris = Color(0xFF907AA9)
val Dawn_Iris_secondary = Color(0xFF7E9CB9)
val Dawn_Iris_tertiary = Color(0xFFB4637A)

val Dawn_Pine = Color(0xFF286983)
val Dawn_Pine_secondary = Color(0xFF56949F)
val Dawn_Pine_tertiary = Color(0xFF3B8686)

val Dawn_Gold = Color(0xFFEA9D34)
val Dawn_Gold_secondary = Color(0xFFD7827E)
val Dawn_Gold_tertiary = Color(0xFFC4956A)

val Dawn_Love = Color(0xFFB4637A)
val Dawn_Love_secondary = Color(0xFFD7827E)
val Dawn_Love_tertiary = Color(0xFF907AA9)

val Dawn_Foam = Color(0xFF56949F)
val Dawn_Foam_secondary = Color(0xFF286983)
val Dawn_Foam_tertiary = Color(0xFF6E9A6E)

val Dawn_Muted = Color(0xFF797593)
val Dawn_Muted_secondary = Color(0xFF9893A5)
val Dawn_Muted_tertiary = Color(0xFF6E6A86)

val Dawn_Subtle = Color(0xFF908CAA)
val Dawn_Subtle_secondary = Color(0xFF797593)
val Dawn_Subtle_tertiary = Color(0xFFA39FBF)

val Dawn_Text = Color(0xFF575279)
val Dawn_Text_secondary = Color(0xFF6E6A86)
val Dawn_Text_tertiary = Color(0xFF4A4568)

val Dawn_Highlight = Color(0xFFC4A7E7)
val Dawn_Highlight_secondary = Color(0xFF907AA9)
val Dawn_Highlight_tertiary = Color(0xFFB4A0D1)

val Dawn_Surface = Color(0xFF6E6A86)
val Dawn_Surface_secondary = Color(0xFF797593)
val Dawn_Surface_tertiary = Color(0xFF575279)

val Dawn_Overlay = Color(0xFF9893A5)
val Dawn_Overlay_secondary = Color(0xFF908CAA)
val Dawn_Overlay_tertiary = Color(0xFF7E7A96)

// Rose Pine Main (Dark) - accent palettes
val RosePine_Rose = Color(0xFFEBBCBA)
val RosePine_Rose_secondary = Color(0xFFF6C177)
val RosePine_Rose_tertiary = Color(0xFFE0AFA0)

val RosePine_Iris = Color(0xFFC4A7E7)
val RosePine_Iris_secondary = Color(0xFF9CCFD8)
val RosePine_Iris_tertiary = Color(0xFFEB6F92)

val RosePine_Pine = Color(0xFF31748F)
val RosePine_Pine_secondary = Color(0xFF9CCFD8)
val RosePine_Pine_tertiary = Color(0xFF569F9F)

val RosePine_Gold = Color(0xFFF6C177)
val RosePine_Gold_secondary = Color(0xFFEBBCBA)
val RosePine_Gold_tertiary = Color(0xFFE0B08A)

val RosePine_Love = Color(0xFFEB6F92)
val RosePine_Love_secondary = Color(0xFFEBBCBA)
val RosePine_Love_tertiary = Color(0xFFC4A7E7)

val RosePine_Foam = Color(0xFF9CCFD8)
val RosePine_Foam_secondary = Color(0xFF31748F)
val RosePine_Foam_tertiary = Color(0xFF8EC9A0)

val RosePine_Muted = Color(0xFF6E6A86)
val RosePine_Muted_secondary = Color(0xFF908CAA)
val RosePine_Muted_tertiary = Color(0xFF56526E)

val RosePine_Subtle = Color(0xFF908CAA)
val RosePine_Subtle_secondary = Color(0xFF6E6A86)
val RosePine_Subtle_tertiary = Color(0xFFABA6C4)

val RosePine_Text = Color(0xFFE0DEF4)
val RosePine_Text_secondary = Color(0xFF908CAA)
val RosePine_Text_tertiary = Color(0xFFC8C6DD)

val RosePine_Highlight = Color(0xFFC4A7E7)
val RosePine_Highlight_secondary = Color(0xFFEB6F92)
val RosePine_Highlight_tertiary = Color(0xFFB4A0D1)

val RosePine_Surface = Color(0xFF403D52)
val RosePine_Surface_secondary = Color(0xFF524F67)
val RosePine_Surface_tertiary = Color(0xFF2A2837)

val RosePine_Overlay = Color(0xFF524F67)
val RosePine_Overlay_secondary = Color(0xFF6E6A86)
val RosePine_Overlay_tertiary = Color(0xFF403D52)

// Settings icon tiles: Cashiro's tonal pairs (`*_light` tile, `*_dark` glyph). Each glyph
// reads at 4.5:1+ on its tile in light theme; in dark theme IconTile washes the glyph
// colour into the card and lifts the glyph, which keeps 4:1+ there too.
val amber_light = Color(0xFFFFE0A3)
val amber_dark = Color(0xFF8A5300)
val orange_light = Color(0xFFFFDBC3)
val orange_dark = Color(0xFFA3410A)
val green_light = Color(0xFFBBEFBA)
val green_dark = Color(0xFF1B6E2A)
val teal_light = Color(0xFFB2EBE2)
val teal_dark = Color(0xFF00695C)
val blue_light = Color(0xFFCEE3FE)
val blue_dark = Color(0xFF1A56B8)
val indigo_light = Color(0xFFDDE1FF)
val indigo_dark = Color(0xFF3442A8)
val red_light = Color(0xFFFFDAD6)
val red_dark = Color(0xFFB42318)
val pink_light = Color(0xFFFFD9E6)
val pink_dark = Color(0xFFA8174F)
val purple_light = Color(0xFFF3D9FF)
val purple_dark = Color(0xFF7B2FA0)
val cyan_light = Color(0xFFBEE7FD)
val cyan_dark = Color(0xFF00658A)
val yellow_light = Color(0xFFFBDE79)
val yellow_dark = Color(0xFF6B5000)
/** Body text on a [yellow_light] surface — readable in both themes since the surface never darkens. */
val yellow_on_light = Color(0xFF3A2B00)
/** Tonal card in dark theme: a deep gold surface so it sits with the other cards. */
val yellow_surface_dark = Color(0xFF2E2614)
/** Text on [yellow_surface_dark]. */
val yellow_on_dark = Color(0xFFFFE6A8)
/** Accent (icon, action) on [yellow_surface_dark]. */
val yellow_accent_dark = Color(0xFFFFC24A)
val grey_light = Color(0xFFE1E1E1)
val grey_dark = Color(0xFF4F5559)

// AMOLED Dark Mode Colors
val amoled_background = Color(0xFF000000)
val amoled_surface = Color(0xFF1A1A1A)
val amoled_surfaceVariant = Color(0xFF242424)
val amoled_surfaceContainerLowest = Color(0xFF000000)
val amoled_surfaceContainerLow = Color(0xFF141414)
val amoled_surfaceContainer = Color(0xFF1C1C1C)
val amoled_surfaceContainerHigh = Color(0xFF272727)
val amoled_surfaceContainerHighest = Color(0xFF323232)
val amoled_surfaceBright = Color(0xFF2A2A2A)
val amoled_surfaceDim = Color(0xFF0A0A0A)
