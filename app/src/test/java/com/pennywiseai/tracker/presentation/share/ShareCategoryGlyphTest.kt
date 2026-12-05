package com.pennywiseai.tracker.presentation.share

import com.pennywiseai.tracker.ui.icons.CategoryIcons
import com.pennywiseai.tracker.ui.icons.CategoryMapping
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareCategoryGlyphTest {

    @After
    fun tearDown() = CategoryMapping.userStyles.clear()

    @Test
    fun `a built-in keeps its own illustration`() {
        assertEquals(ShareGlyph.Illustrated(CategoryIcons.all.getValue("travel_transport_airplane")), categoryGlyph("Travel"))
    }

    @Test
    fun `the user's emoji or picked illustration wins`() {
        CategoryMapping.userStyles["Pets"] = CategoryMapping.UserStyle("#E53935", "\uD83E\uDD84") // unicorn: no illustration
        CategoryMapping.userStyles["Travel"] = CategoryMapping.UserStyle("#00BCD4", "\uD83C\uDF55", isBuiltin = true) // pizza

        assertEquals(ShareGlyph.Emoji("\uD83E\uDD84"), categoryGlyph("Pets"))
        assertEquals(ShareGlyph.Illustrated(CategoryIcons.all.getValue("food_pizza")), categoryGlyph("Travel"))
    }

    @Test
    fun `a renamed built-in keeps its illustration`() {
        CategoryMapping.userStyles["Trips"] = CategoryMapping.UserStyle("#00BCD4", null, builtinKey = "Travel")

        assertEquals(categoryGlyph("Travel"), categoryGlyph("Trips"))
    }
}
