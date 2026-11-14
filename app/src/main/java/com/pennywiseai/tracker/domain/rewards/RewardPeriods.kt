package com.pennywiseai.tracker.domain.rewards

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** A reward period as dates, both ends inclusive. */
data class PeriodWindow(
    val start: LocalDate,
    val end: LocalDate,
    /**
     * True when the window is a stand-in: no statement day (calendar month
     * used) or no anniversary date (calendar year/quarter used).
     */
    val approximate: Boolean = false
) {
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    /** Days left in the window counting [asOf] itself; 0 once it has passed. */
    fun daysLeft(asOf: LocalDate): Long =
        if (asOf.isAfter(end)) 0 else ChronoUnit.DAYS.between(asOf, end) + 1
}

/** What the engine needs to know about the user's own card. */
data class CardContext(
    /** Day of month the statement is generated (1..31); the cycle ends on it. */
    val statementDay: Int? = null,
    /** Card issue / renewal date; drives the `CARD_*` periods. */
    val anniversaryDate: LocalDate? = null,
    /**
     * The dataset turns upstream "monthly" caps into `CALENDAR_MONTH`, while
     * many issuers mean the statement month. When set to `STATEMENT_CYCLE` or
     * `CALENDAR_MONTH`, every monthly cap and slab period uses it instead.
     */
    val capPeriodOverride: RewardPeriod? = null
)

object RewardPeriods {

    /**
     * The window of [period] that holds [date], or null when it can't be
     * placed (`TRANSACTION`, or `FIRST_CARD_YEAR` without an anniversary).
     */
    fun windowFor(period: RewardPeriod, date: LocalDate, context: CardContext): PeriodWindow? =
        when (period) {
            RewardPeriod.TRANSACTION -> null
            RewardPeriod.STATEMENT_CYCLE -> statementCycle(date, context.statementDay)
            RewardPeriod.CALENDAR_MONTH -> calendarMonth(date)
            RewardPeriod.CALENDAR_QUARTER -> calendarQuarter(date)
            RewardPeriod.CALENDAR_YEAR -> calendarYear(date)
            RewardPeriod.CARD_YEAR -> context.anniversaryDate
                ?.let { cardYear(date, it) }
                ?: calendarYear(date).copy(approximate = true)
            RewardPeriod.CARD_QUARTER -> context.anniversaryDate
                ?.let { cardQuarter(date, it) }
                ?: calendarQuarter(date).copy(approximate = true)
            RewardPeriod.FIRST_CARD_YEAR -> context.anniversaryDate?.let {
                PeriodWindow(it, it.plusYears(1).minusDays(1))
            }
        }

    /** A monthly period after applying [CardContext.capPeriodOverride]. */
    fun effectivePeriod(period: RewardPeriod, context: CardContext): RewardPeriod {
        val override = context.capPeriodOverride ?: return period
        val monthly = period == RewardPeriod.STATEMENT_CYCLE || period == RewardPeriod.CALENDAR_MONTH
        val overrideMonthly = override == RewardPeriod.STATEMENT_CYCLE || override == RewardPeriod.CALENDAR_MONTH
        return if (monthly && overrideMonthly) override else period
    }

    /** The cycle ends on the statement day; a 31 in a short month means its last day. */
    fun statementCycle(date: LocalDate, statementDay: Int?): PeriodWindow {
        if (statementDay == null || statementDay !in 1..31) {
            return calendarMonth(date).copy(approximate = true)
        }
        fun closing(ym: YearMonth): LocalDate = ym.atDay(minOf(statementDay, ym.lengthOfMonth()))
        val ym = YearMonth.from(date)
        val thisClose = closing(ym)
        return if (!date.isAfter(thisClose)) {
            PeriodWindow(closing(ym.minusMonths(1)).plusDays(1), thisClose)
        } else {
            PeriodWindow(thisClose.plusDays(1), closing(ym.plusMonths(1)))
        }
    }

    fun calendarMonth(date: LocalDate): PeriodWindow {
        val ym = YearMonth.from(date)
        return PeriodWindow(ym.atDay(1), ym.atEndOfMonth())
    }

    fun calendarQuarter(date: LocalDate): PeriodWindow {
        val firstMonth = ((date.monthValue - 1) / 3) * 3 + 1
        val start = LocalDate.of(date.year, firstMonth, 1)
        return PeriodWindow(start, start.plusMonths(3).minusDays(1))
    }

    fun calendarYear(date: LocalDate): PeriodWindow =
        PeriodWindow(LocalDate.of(date.year, 1, 1), LocalDate.of(date.year, 12, 31))

    fun cardYear(date: LocalDate, anniversary: LocalDate): PeriodWindow {
        val start = cardYearStart(date, anniversary)
        return PeriodWindow(start, nextAnniversary(start, anniversary).minusDays(1))
    }

    fun cardQuarter(date: LocalDate, anniversary: LocalDate): PeriodWindow {
        val yearStart = cardYearStart(date, anniversary)
        val quarter = (ChronoUnit.MONTHS.between(yearStart, date) / 3).coerceIn(0L, 3L)
        val start = yearStart.plusMonths(quarter * 3)
        return PeriodWindow(start, yearStart.plusMonths((quarter + 1) * 3).minusDays(1))
    }

    // plusYears from the original date keeps a 29 Feb anniversary on 28 Feb in
    // common years instead of drifting.
    private fun cardYearStart(date: LocalDate, anniversary: LocalDate): LocalDate {
        val years = (date.year - anniversary.year).toLong()
        val candidate = anniversary.plusYears(years)
        return if (candidate.isAfter(date)) anniversary.plusYears(years - 1) else candidate
    }

    private fun nextAnniversary(start: LocalDate, anniversary: LocalDate): LocalDate =
        anniversary.plusYears((start.year - anniversary.year + 1).toLong())
}
