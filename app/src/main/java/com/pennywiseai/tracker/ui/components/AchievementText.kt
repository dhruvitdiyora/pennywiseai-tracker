package com.pennywiseai.tracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.achievements.Achievement
import com.pennywiseai.tracker.domain.achievements.AchievementId
import com.pennywiseai.tracker.utils.formatCount

@Composable
fun achievementName(id: AchievementId): String = stringResource(
    when (id) {
        AchievementId.TRACKED -> R.string.achievement_tracked_name
        AchievementId.STREAK -> R.string.achievement_streak_name
        AchievementId.GOALS_REACHED -> R.string.achievement_goals_reached_name
    }
)

/** What the tier at [threshold] asks for, said as done: "500 transactions tracked". */
@Composable
fun achievementDescription(id: AchievementId, threshold: Int): String {
    val n = formatCount(threshold)
    return when (id) {
        AchievementId.TRACKED -> pluralStringResource(R.plurals.achievement_tracked_desc, threshold, n)
        AchievementId.STREAK -> pluralStringResource(R.plurals.achievement_streak_desc, threshold, n)
        AchievementId.GOALS_REACHED -> pluralStringResource(R.plurals.achievement_goals_reached_desc, threshold, n)
    }
}

/** What the tier at [threshold] asks for, said as a goal: "Reach 1 goal" (#422). */
@Composable
fun achievementGoal(id: AchievementId, threshold: Int): String {
    val n = formatCount(threshold)
    return when (id) {
        AchievementId.TRACKED -> pluralStringResource(R.plurals.achievement_tracked_goal, threshold, n)
        AchievementId.STREAK -> pluralStringResource(R.plurals.achievement_streak_goal, threshold, n)
        AchievementId.GOALS_REACHED -> pluralStringResource(R.plurals.achievement_goals_reached_goal, threshold, n)
    }
}

/**
 * The tier earned, said as done; while locked, the first tier said as a goal, so an
 * unearned badge never reads as if it were earned (#422).
 */
@Composable
fun achievementDescription(a: Achievement): String =
    if (a.earned) achievementDescription(a.id, a.threshold) else achievementGoal(a.id, a.threshold)

/** "Tier 2 of 4"; null for an achievement with a single tier. */
@Composable
fun tierLabel(a: Achievement): String? =
    if (a.maxTier > 1 && a.earned) stringResource(R.string.achievements_tier, a.tier, a.maxTier) else null

/** "120 / 500", or "Next tier: 4,888 / 5,000" under a tier already earned (#422). */
@Composable
fun progressLabel(a: Achievement): String? {
    val next = a.nextThreshold ?: return null
    return stringResource(
        if (a.earned) R.string.achievements_progress_next else R.string.achievements_progress,
        formatCount(a.progress.coerceAtMost(next)),
        formatCount(next),
    )
}
