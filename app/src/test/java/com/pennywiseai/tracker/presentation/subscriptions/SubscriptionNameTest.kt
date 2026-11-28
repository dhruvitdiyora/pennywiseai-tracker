package com.pennywiseai.tracker.presentation.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Test

class SubscriptionNameTest {

    @Test
    fun `a leading emoji and space are dropped from the shown name`() {
        assertEquals("Home loan", "🏠 Home loan".withoutLeadingSymbols())
    }

    @Test
    fun `a name without a leading symbol is unchanged`() {
        assertEquals("Music 2 Go", "Music 2 Go".withoutLeadingSymbols())
    }

    @Test
    fun `a name that is only symbols is kept as written`() {
        assertEquals("✨", "✨".withoutLeadingSymbols())
    }
}
