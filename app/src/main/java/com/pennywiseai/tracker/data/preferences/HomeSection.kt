package com.pennywiseai.tracker.data.preferences

/**
 * The toggleable / reorderable sections of the Home screen (#770). Declaration
 * order is where a section new to a saved layout is inserted; the default display
 * order for a blank layout is [HomeSectionLayout.DEFAULT]. The fixed header (balance
 * card) is deliberately not here. Shortcuts sit right under it, so upgraders get the
 * row there too.
 * Sections with [visibleByDefault] set to false start hidden until enabled in Edit home.
 */
enum class HomeSection(val label: String, val visibleByDefault: Boolean = true) {
    SAFE_TO_SPEND("Safe to spend"),
    SHORTCUTS("Shortcuts"),
    BUDGETS("Budgets"),
    UNSORTED("Needs a category"),
    INSIGHTS("Insights", visibleByDefault = false),
    RECENT_TRANSACTIONS("Recent"),
    ACCOUNTS("Accounts"),
    SUBSCRIPTIONS("Subscriptions"),
    LOANS("Loans"),
    // People groups to split bills with (split feature), not the transaction-groups rail.
    // Shown only once a group exists.
    SPLIT_GROUPS("Split groups"),
    // After split groups, so a saved layout in this fork's default order gains it right after Loans.
    REIMBURSEMENTS("Reimbursements"),
    GOALS("Goals"),
    GROUPS("Groups"),
    MONEY_IN_MOTION("Money in motion"),
    ACTIVITY("Activity"),
}

/**
 * Codec for the `home_sections` preference: comma-separated section names in
 * display order, a leading `!` marking a hidden one, e.g. `BUDGETS,!GROUPS,…`,
 * and the edits Home's section customisation makes to a layout.
 * Pure so it is unit-testable without DataStore.
 */
object HomeSectionLayout {
    /**
     * Order for installs with no saved layout (Cashiro's, this fork): recent
     * transactions right after the summary card and upstream's shortcut row, then goals, accounts and
     * subscriptions, then the rest. Upstream's "needs a category" card stays near
     * the top. Only affects a blank preference: a stored layout decodes as saved,
     * and a section new to it is inserted at its declaration position.
     */
    val DEFAULT: List<Pair<HomeSection, Boolean>> = listOf(
        HomeSection.SAFE_TO_SPEND,
        HomeSection.SHORTCUTS,
        HomeSection.UNSORTED,
        HomeSection.RECENT_TRANSACTIONS,
        HomeSection.GOALS,
        HomeSection.ACCOUNTS,
        HomeSection.SUBSCRIPTIONS,
        HomeSection.BUDGETS,
        HomeSection.INSIGHTS,
        HomeSection.LOANS,
        HomeSection.REIMBURSEMENTS,
        HomeSection.SPLIT_GROUPS,
        HomeSection.GROUPS,
        HomeSection.MONEY_IN_MOTION,
        HomeSection.ACTIVITY,
    ).map { it to it.visibleByDefault }.also { order ->
        check(order.size == HomeSection.entries.size) { "HomeSectionLayout.DEFAULT must list every section" }
    }

    /**
     * What a brand-new install starts with: [DEFAULT] minus the Activity heatmap, which
     * Insights already draws. Only ever written by [seedForFreshInstall]; an existing,
     * restored or absent-on-upgrade layout keeps decoding to [DEFAULT].
     */
    val FRESH_INSTALL: List<Pair<HomeSection, Boolean>> = withVisibility(DEFAULT, HomeSection.ACTIVITY, false)

    /**
     * The value to store when onboarding finishes on a fresh install, or null to leave
     * [stored] alone. Only an absent value is seeded: anything stored (even blank) is the
     * user's or a restore's, and is never overwritten.
     */
    fun seedForFreshInstall(stored: String?): String? = if (stored == null) encode(FRESH_INSTALL) else null

    fun encode(layout: List<Pair<HomeSection, Boolean>>): String =
        layout.joinToString(",") { (section, visible) -> (if (visible) "" else "!") + section.name }

    /**
     * Unknown names are dropped; enum values absent from the string are inserted
     * at their default position (clamped to the end) and visibility, so a section added
     * in a later version shows up where a new user would see it. Upstream's move of a
     * never-reordered layout to its regrouped order is left out: this fork keeps
     * Cashiro's order.
     */
    fun decode(raw: String?): List<Pair<HomeSection, Boolean>> {
        if (raw.isNullOrBlank()) return DEFAULT
        val parsed = raw.split(',').mapNotNull { token ->
            val t = token.trim()
            val hidden = t.startsWith("!")
            HomeSection.entries.firstOrNull { it.name == t.removePrefix("!") }?.let { it to !hidden }
        }.distinctBy { it.first }
        val seen = parsed.mapTo(HashSet()) { it.first }
        val layout = parsed.toMutableList()
        HomeSection.entries.filter { it !in seen }
            .forEach { layout.add(it.ordinal.coerceAtMost(layout.size), it to it.visibleByDefault) }
        return layout
    }

    /**
     * [section] swapped with the section [delta] places away. Unchanged when [section]
     * isn't in [layout] or the move would pass either end.
     */
    fun move(layout: List<Pair<HomeSection, Boolean>>, section: HomeSection, delta: Int): List<Pair<HomeSection, Boolean>> {
        val from = layout.indexOfFirst { it.first == section }
        val to = from + delta
        return if (from < 0 || to !in layout.indices) layout
        else layout.toMutableList().also { java.util.Collections.swap(it, from, to) }
    }

    /**
     * [layout] put in [order] (a drag-and-drop result), each section keeping its own
     * visibility. Sections missing from [order] keep their relative order at the end.
     */
    fun reorder(layout: List<Pair<HomeSection, Boolean>>, order: List<HomeSection>): List<Pair<HomeSection, Boolean>> =
        layout.sortedBy { order.indexOf(it.first).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }

    /** [section] shown or hidden in place. */
    fun withVisibility(layout: List<Pair<HomeSection, Boolean>>, section: HomeSection, visible: Boolean): List<Pair<HomeSection, Boolean>> =
        layout.map { if (it.first == section) section to visible else it }
}
