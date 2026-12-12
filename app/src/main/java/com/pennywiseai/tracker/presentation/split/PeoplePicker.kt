package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.loan.SplitRules
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

private const val MAX_SHOWN_SUGGESTIONS = 12

/** Adds [raw] to [people] unless it's blank, already there, or the list is full. */
internal fun withPerson(people: List<String>, raw: String): List<String> {
    val name = raw.trim()
    if (name.isEmpty() || people.size >= SplitRules.MAX_PEOPLE || people.any { it.equals(name, ignoreCase = true) }) return people
    return people + name
}

/** Names as removable chips, a field to type one, and people you already know. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeoplePicker(people: List<String>, suggestions: List<String>, onChange: (List<String>) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (people.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                people.forEach { person ->
                    InputChip(
                        selected = true,
                        onClick = { onChange(people - person) },
                        label = { Text(person) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.split_remove_person, person),
                                modifier = Modifier.size(Dimensions.Icon.small),
                            )
                        },
                    )
                }
            }
        }
        if (people.size < SplitRules.MAX_PEOPLE) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                TonalTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.split_person_name),
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                IconButton(
                    onClick = {
                        onChange(withPerson(people, name))
                        name = ""
                    },
                    enabled = name.isNotBlank(),
                ) { Icon(Icons.Default.PersonAdd, contentDescription = stringResource(R.string.split_add_person)) }
            }
            val unused = suggestions.filter { s -> people.none { it.equals(s, ignoreCase = true) } }.take(MAX_SHOWN_SUGGESTIONS)
            if (unused.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    unused.forEach { s -> SuggestionChip(onClick = { onChange(withPerson(people, s)) }, label = { Text(s) }) }
                }
            }
        }
    }
}
