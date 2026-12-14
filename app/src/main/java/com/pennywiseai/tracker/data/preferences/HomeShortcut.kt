package com.pennywiseai.tracker.data.preferences

/**
 * What Home's shortcut row can hold: one tap to a place that's otherwise a tab and a
 * section, or Settings, away. Declaration order is the order Edit home offers them in.
 */
enum class HomeShortcut {
    UNSORTED,
    SEARCH,
    BILLS,
    CALENDAR,
    ACCOUNTS,
    BUDGETS,
    GOALS,
    REVIEW,
    RECURRING,
    CHECKUP,
}

/**
 * Codec for the `home_shortcuts` preference: the picked shortcuts' names in display
 * order, comma-separated. Pure so it is unit-testable without DataStore.
 */
object HomeShortcutLayout {
    /** The row holds this many at most; four fill a phone's width at the tile size. */
    const val MAX = 4

    /**
     * What a user who never picked any sees: the daily job (sorting), the lookup the
     * tab takes two taps for, and the two views a menu or toolbar deep. Budgets,
     * Insights and Ask are already a tab, and Home's Coming up already opens Bills,
     * so they're picks, not defaults.
     */
    val DEFAULT: List<HomeShortcut> = listOf(
        HomeShortcut.UNSORTED,
        HomeShortcut.SEARCH,
        HomeShortcut.REVIEW,
        HomeShortcut.CALENDAR,
    )

    fun encode(shortcuts: List<HomeShortcut>): String = shortcuts.joinToString(",") { it.name }

    /**
     * Absent is [DEFAULT]; anything stored (even empty, every shortcut turned off) is
     * the user's. Unknown names and repeats are dropped, and it's cut to [MAX].
     */
    fun decode(raw: String?): List<HomeShortcut> {
        if (raw == null) return DEFAULT
        return raw.split(',')
            .mapNotNull { token -> HomeShortcut.entries.firstOrNull { it.name == token.trim() } }
            .distinct()
            .take(MAX)
    }

    /** [shortcut] at the end. A full row stays as it is: a pick never silently drops another. */
    fun add(shortcuts: List<HomeShortcut>, shortcut: HomeShortcut): List<HomeShortcut> =
        if (shortcut in shortcuts || shortcuts.size >= MAX) shortcuts else shortcuts + shortcut

    /** [new] in [old]'s place. */
    fun replace(shortcuts: List<HomeShortcut>, old: HomeShortcut, new: HomeShortcut): List<HomeShortcut> =
        if (new in shortcuts) shortcuts else shortcuts.map { if (it == old) new else it }

    /** [shortcut] moved [by] places, or the same list when it can't go there. */
    fun move(shortcuts: List<HomeShortcut>, shortcut: HomeShortcut, by: Int): List<HomeShortcut> {
        val from = shortcuts.indexOf(shortcut)
        val to = from + by
        if (from < 0 || to !in shortcuts.indices) return shortcuts
        return shortcuts.toMutableList().apply { add(to, removeAt(from)) }
    }
}
