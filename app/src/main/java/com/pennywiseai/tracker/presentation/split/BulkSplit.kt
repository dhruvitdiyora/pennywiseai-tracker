package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.domain.loan.SplitRules
import com.pennywiseai.tracker.domain.loan.SplitShare
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BulkSplitViewModel @Inject constructor(
    private val loans: LoanRepository,
    private val groupRepository: PeopleGroupRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {
    val groups: StateFlow<List<PeopleGroup>> = groupRepository.groups.map { all -> all.filter { it.members.isNotEmpty() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val knownNames: StateFlow<List<String>> = groupRepository.knownNames
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Splits each of [ids] equally between you and [people], each bill in its own
     * currency. Bills that can't be split (or already are) are skipped.
     */
    fun split(ids: Set<Long>, people: List<String>, groupId: Long?, onDone: (done: Int, skipped: Int, undo: () -> Unit) -> Unit) {
        viewModelScope.launch {
            val split = ArrayList<Long>()
            for (id in ids) {
                val txn = transactions.getTransactionById(id) ?: continue
                if (!canSplit(txn) || txn.lentSharesTotal != null) continue
                val shares = SplitRules.equalShares(txn.amount, people.size, txn.currency)
                try {
                    loans.saveSplit(id, people.zip(shares) { name, amount -> SplitShare(name, amount) })
                    groupRepository.setBillGroup(id, groupId)
                    split += id
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Too small to split, or somebody else paid it: counted as skipped.
                }
            }
            onDone(split.size, ids.size - split.size) { undo(split) }
        }
    }

    private fun undo(ids: List<Long>) {
        viewModelScope.launch {
            ids.forEach { id ->
                loans.saveSplit(id, emptyList())
                groupRepository.setBillGroup(id, null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkSplitSheet(
    ids: Set<Long>,
    onDismiss: () -> Unit,
    onDone: (done: Int, skipped: Int, undo: () -> Unit) -> Unit,
    viewModel: BulkSplitViewModel = hiltViewModel(),
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val known by viewModel.knownNames.collectAsStateWithLifecycle()
    var people by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var groupId by rememberSaveable { mutableStateOf<Long?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }
    PennyWiseBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(R.string.bulk_split_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.bulk_split_message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SplitGroupChips(groups, groupId) { group ->
                if (groupId == group.id) {
                    groupId = null
                } else {
                    groupId = group.id
                    people = ArrayList(group.members.fold(people.toList()) { acc, p -> withPerson(acc, p.name) })
                }
            }
            PeoplePicker(people, known) { people = ArrayList(it) }
            Button(
                onClick = {
                    saving = true
                    viewModel.split(ids, people, groupId, onDone)
                },
                enabled = people.isNotEmpty() && !saving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.split_mode_equal)) }
        }
    }
}
