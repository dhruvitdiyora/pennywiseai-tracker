package com.pennywiseai.tracker.presentation.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.trip.TripStatus
import com.pennywiseai.tracker.data.trip.nextTripBoundary
import com.pennywiseai.tracker.data.trip.tripStatus
import com.pennywiseai.tracker.data.trip.tripWindowOf
import com.pennywiseai.tracker.presentation.accounts.glassRowColor
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.toUtcDate
import com.pennywiseai.tracker.utils.toUtcMillis
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** The Trip switch's state while a group is being created or edited; [end] null is "until I stop it". */
data class TripDraft(
    val enabled: Boolean = false,
    val start: LocalDate = LocalDate.now(),
    val end: LocalDate? = null,
    // The stored timestamps, kept exactly while their date isn't changed in the dialog.
    val storedStart: LocalDateTime? = null,
    val storedEnd: LocalDateTime? = null
) {
    val window: Pair<LocalDateTime?, LocalDateTime?>
        get() = if (enabled) tripWindowOf(start, end, storedStart, storedEnd) else null to null

    companion object {
        /** Keeps the switch and dates through a rotation or theme change. */
        val Saver = androidx.compose.runtime.saveable.listSaver<TripDraft, String>(
            save = {
                listOf(it.enabled, it.start, it.end ?: "", it.storedStart ?: "", it.storedEnd ?: "").map(Any::toString)
            },
            restore = {
                TripDraft(
                    enabled = it[0].toBoolean(),
                    start = LocalDate.parse(it[1]),
                    end = it[2].takeIf(String::isNotEmpty)?.let(LocalDate::parse),
                    storedStart = it[3].takeIf(String::isNotEmpty)?.let(LocalDateTime::parse),
                    storedEnd = it[4].takeIf(String::isNotEmpty)?.let(LocalDateTime::parse)
                )
            }
        )

        fun of(group: TransactionGroupEntity) = TripDraft(
            enabled = group.tripStart != null,
            start = group.tripStart?.toLocalDate() ?: LocalDate.now(),
            end = group.tripEnd?.toLocalDate(),
            storedStart = group.tripStart,
            storedEnd = group.tripEnd
        )
    }
}

/** Trip switch with its dates, as one connected block of rows. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TripFields(
    draft: TripDraft,
    onChange: (TripDraft) -> Unit,
    error: String?,
    onDatesChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Changing a date makes a refused-overlap message stale, so it goes.
    val changeDates = { next: TripDraft ->
        if (next.start != draft.start || next.end != draft.end) onDatesChanged()
        onChange(next)
    }
    var picking by remember { mutableStateOf<PickTarget?>(null) }
    val dates = AppDates.dateFormatter()
    val rowColor = glassRowColor()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
    ) {
        GroupedRow(
            position = if (draft.enabled) ListItemPosition.Top else ListItemPosition.Single,
            containerColor = rowColor,
            modifier = Modifier.toggleable(value = draft.enabled, role = Role.Switch) {
                onDatesChanged()
                onChange(draft.copy(enabled = it))
            }
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    stringResource(R.string.trip_switch_title),
                    style = PennyWiseText.rowTitle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (draft.enabled) {
                    Text(
                        stringResource(R.string.trip_switch_hint),
                        style = PennyWiseText.metadata,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(checked = draft.enabled, onCheckedChange = null, colors = pennyWiseSwitchColors())
        }
        if (draft.enabled) {
            DateRow(
                label = stringResource(R.string.trip_starts),
                value = draft.start.format(dates),
                position = ListItemPosition.Middle
            ) { picking = PickTarget.START }
            DateRow(
                label = stringResource(R.string.trip_ends),
                value = draft.end?.format(dates) ?: stringResource(R.string.trip_until_stopped),
                position = ListItemPosition.Bottom
            ) { picking = PickTarget.END }
            if (draft.end != null) {
                TextButton(
                    onClick = { changeDates(draft.copy(end = null)) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.trip_until_stopped))
                }
            }
            if (error != null) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
                )
            }
        }
    }

    picking?.let { target ->
        val initial = if (target == PickTarget.START) draft.start else draft.end ?: draft.start
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial.toUtcMillis()
        )
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val date = ms.toUtcDate()
                        changeDates(
                            if (target == PickTarget.START) {
                                draft.copy(start = date, end = draft.end?.takeIf { !it.isBefore(date) })
                            } else {
                                draft.copy(end = date.takeIf { !it.isBefore(draft.start) } ?: draft.start)
                            }
                        )
                    }
                    picking = null
                }, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.trip_picker_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = null }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.group_cancel))
                }
            }
        ) { DatePicker(state = pickerState) }
    }
}

/**
 * The current time for trip status, refreshed when the app resumes and when the next start or
 * end of any of [groups] passes, so a Scheduled/Running/Ended label never goes stale on screen.
 */
@Composable
fun rememberTripNow(groups: List<TransactionGroupEntity>): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleResumeEffect(Unit) {
        now = LocalDateTime.now()
        onPauseOrDispose {}
    }
    val next = nextTripBoundary(groups, now)
    LaunchedEffect(next, now) {
        if (next != null) {
            delay(Duration.between(LocalDateTime.now(), next).toMillis().coerceAtLeast(0) + 50)
            now = LocalDateTime.now()
        }
    }
    return now
}

/** "3 Dec – 9 Dec", or "From 3 Dec" for a trip with no end yet. */
@Composable
fun tripWindowText(group: TransactionGroupEntity): String {
    val dates = AppDates.dayMonthFormatter()
    val start = group.tripStart?.toLocalDate()?.format(dates) ?: return ""
    val end = group.tripEnd?.toLocalDate()?.format(dates)
    return if (end == null) stringResource(R.string.trip_window_open, start) else stringResource(R.string.trip_window, start, end)
}

private enum class PickTarget { START, END }

/** A trip's dates and status on the group's page, with Stop while it runs. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TripRow(
    group: TransactionGroupEntity,
    now: LocalDateTime,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = group.tripStatus(now)
    GroupedRow(position = ListItemPosition.Single, containerColor = glassRowColor(), modifier = modifier) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                tripWindowText(group),
                style = PennyWiseText.rowTitle,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                stringResource(
                    when (status) {
                        TripStatus.SCHEDULED -> R.string.trip_status_scheduled
                        TripStatus.RUNNING -> R.string.trip_status_running
                        else -> R.string.trip_status_ended
                    }
                ),
                style = PennyWiseText.metadata,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (status == TripStatus.RUNNING) {
            TextButton(onClick = onStop, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.trip_stop))
            }
        }
    }
}

@Composable
private fun DateRow(label: String, value: String, position: ListItemPosition, onClick: () -> Unit) {
    GroupedRow(
        position = position,
        containerColor = glassRowColor(),
        onClick = onClick,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
