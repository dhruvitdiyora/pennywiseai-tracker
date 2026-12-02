package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.ui.theme.Spacing

@Composable
internal fun SplitGroupChips(groups: List<PeopleGroup>, selectedId: Long?, onToggle: (PeopleGroup) -> Unit) {
    if (groups.isEmpty()) return
    LabelledChips(stringResource(R.string.split_groups_label)) {
        groups.forEach { group ->
            FilterChip(selected = group.id == selectedId, onClick = { onToggle(group) }, label = { Text(group.name) })
        }
    }
}

/** Who paid the bill: you ([payer] null) or one of [people]. */
@Composable
internal fun SplitPayerChips(people: List<String>, payer: String?, onSelect: (String?) -> Unit) {
    LabelledChips(stringResource(R.string.split_paid_by)) {
        FilterChip(selected = payer == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.split_you)) })
        people.forEach { name ->
            FilterChip(selected = name == payer, onClick = { onSelect(name) }, label = { Text(name) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelledChips(label: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { chips() }
    }
}
