package com.pennywiseai.tracker.ui.icons

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategoryIconsTest {

    private fun key(name: String) = CategoryIcons.keywordKeyFor(name)

    @Test
    fun englishAndIndianKeywordsPickTheirIcon() {
        assertEquals("groceries_basket", key("Kirana"))
        assertEquals("groceries_basket", key("Groceries & Household"))
        assertEquals("travel_transport_fuel_pump", key("Petrol"))
        assertEquals("travel_transport_fuel_pump", key("Fuel / Diesel"))
        assertEquals("finance_money_with_wings", key("Home Loan EMI"))
        assertEquals("event_and_place_house", key("Rent"))
        assertEquals("finance_money_bag", key("Salary"))
        assertEquals("beverages_tea", key("Chai & snacks"))
        assertEquals("beverages_coffee", key("Café"))
        assertEquals("finance_credit_card", key("Credit Card Bill"))
        assertEquals("stationary_clipboard", key("Car Insurance"))
        assertEquals("food_takeout", key("Swiggy"))
        assertEquals("tool_electronic_mobile_phone", key("Mobile Recharge"))
        assertEquals("tool_electronic_high_voltage", key("Electricity"))
        assertEquals("animal_dog_face", key("Pets"))
        assertEquals("human_baby", key("Kids"))
        assertEquals("event_and_place_graduation_cap", key("School Fees"))
        assertEquals("stationary_memo", key("Income Tax"))
    }

    @Test
    fun shortAndExactKeywordsDoNotFireInsideOtherWords() {
        // "emi" must not match "premium" (which is insurance), "bus" not "business".
        assertEquals("stationary_clipboard", key("Premium"))
        assertEquals("shopping_briefcase", key("Business"))
        // "work!" is exact: a workout is fitness, not the office.
        assertEquals("sports_man_lifting_weights", key("Workout"))
        assertEquals("shopping_briefcase", key("Work"))
        // "auto!" is exact: an autopay is not a rickshaw.
        assertNotEquals("travel_transport_auto_rickshaw", key("Autopay"))
        assertEquals("travel_transport_auto_rickshaw", key("Auto"))
    }

    @Test
    fun matchingIsCaseInsensitiveAndAllowsPlurals() {
        assertEquals(key("medicine"), key("MEDICINES"))
        assertEquals("tool_electronic_clapper_board", key("movies"))
    }

    @Test
    fun unknownNamesFallBackToANeutralIllustrationNeverNull() {
        assertNull(key("Zzqx"))
        val auto = CategoryIcons.autoKeyFor("Zzqx")
        assertTrue(auto in CategoryIcons.neutralKeys)
        assertEquals(auto, CategoryIcons.autoKeyFor("zzqx "), "stable across case and spacing")
    }

    @Test
    fun builtinsKeepTheirMeaning() {
        assertEquals("food_dining", CategoryIcons.autoKeyFor("Food & Dining"))
        // A renamed built-in keeps its built-in icon.
        assertEquals("travel_transport_airplane", CategoryIcons.autoKeyFor("Holidays abroad", builtinKey = "Travel"))
        CategoryIcons.builtinKeys.values.forEach { assertTrue(it in CategoryIcons.all, "missing $it") }
    }

    @Test
    fun everyKeywordTargetAndNeutralShips() {
        CategoryIcons.keywordTable.forEach { (k, _) -> assertTrue(k in CategoryIcons.all, "missing $k") }
        CategoryIcons.neutralKeys.forEach { assertTrue(it in CategoryIcons.all, "missing $it") }
    }

    @Test
    fun pickedIconsRoundTripThroughTheirEmoji() {
        CategoryIcons.entries.forEach { e ->
            assertEquals(e.key, CategoryIcons.keyOf(CategoryIcons.storedValueOf(e.key)))
            assertNull(CategoryIcons.emojiOf(e.emoji), "${e.key} draws as its illustration")
        }
        // Skin tone and variation selector don't matter.
        assertEquals("sports_flexed_biceps_light", CategoryIcons.keyOf("💪🏽"))
        assertEquals("travel_transport_airplane", CategoryIcons.keyOf("✈"))
        // An emoji without an illustration stays a text emoji.
        assertNull(CategoryIcons.keyOf("🦄"))
        assertEquals("🦄", CategoryIcons.emojiOf("🦄"))
        assertNull(CategoryIcons.keyOf(null))
        assertNull(CategoryIcons.emojiOf(""))
    }

    @Test
    fun searchFindsByFileNameAndKeyword() {
        assertTrue("travel_transport_fuel_pump" in CategoryIcons.search("petrol"))
        assertTrue("food_pizza" in CategoryIcons.search("Pizza"))
        assertEquals(CategoryIcons.all.size, CategoryIcons.search(" ").size)
        assertTrue(CategoryIcons.search("qqqq").isEmpty())
    }

    @Test
    fun sectionsCoverEveryIconOnce() {
        val sectioned = CategoryIcons.Section.entries.flatMap { it.keys }
        assertEquals(CategoryIcons.all.keys.toSet(), sectioned.toSet())
        assertEquals(sectioned.size, sectioned.toSet().size)
    }
}
