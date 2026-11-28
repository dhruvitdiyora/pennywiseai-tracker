package com.pennywiseai.tracker.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class IdentityInitialsTest {

    private val emoji = String(Character.toChars(0x1F3CB))

    @Test
    fun `two words give first and last initials`() {
        assertEquals("RF", identityInitials("Rent Fund"))
    }

    @Test
    fun `one word gives its first two letters`() {
        assertEquals("GY", identityInitials("gym"))
    }

    @Test
    fun `an emoji word is left out`() {
        assertEquals("GY", identityInitials("Gym $emoji"))
        assertEquals("HP", identityInitials("$emoji Home Plan"))
    }

    @Test
    fun `symbols inside a word are dropped`() {
        assertEquals("RE", identityInitials("* Rent"))
        assertEquals("TV", identityInitials("${emoji}TV"))
    }

    @Test
    fun `a name with no letters falls back to a question mark`() {
        assertEquals("?", identityInitials("$emoji !!"))
        assertEquals("?", identityInitials(""))
    }
}
