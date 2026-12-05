package com.pennywiseai.tracker.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Today, read again on every resume and at midnight while the screen stays open, so day-based
 * figures (days left, "Due today", the forecast) move on on time (upstream 13835e7d).
 */
@Composable
internal fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    LaunchedEffect(today) {
        val untilTomorrow = Duration.between(LocalDateTime.now(), today.plusDays(1).atStartOfDay())
        delay(untilTomorrow.toMillis().coerceAtLeast(0) + MIDNIGHT_SLACK_MILLIS)
        today = LocalDate.now()
    }
    return today
}

/** A second past midnight, so the clock has surely turned when the date is read again. */
private const val MIDNIGHT_SLACK_MILLIS = 1_000L
