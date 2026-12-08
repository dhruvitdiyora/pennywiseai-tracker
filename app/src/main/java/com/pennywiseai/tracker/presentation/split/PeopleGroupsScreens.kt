package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.presentation.people.PeopleExtendedFab
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Saved people groups: tap one for its balances and bills. */
@Composable
fun PeopleGroupsScreen(
    onNavigateBack: () -> Unit,
    onOpenGroup: (Long) -> Unit,
    viewModel: PeopleGroupsViewModel = hiltViewModel(),
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val hazeState = remember { HazeState() }
    PennyWiseScaffold(
        containerColor = Color.Transparent,
        title = stringResource(R.string.people_groups_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.people_back),
        hazeState = hazeState,
        floatingActionButton = {
            if (!groups.isNullOrEmpty()) {
                PeopleExtendedFab(label = stringResource(R.string.people_group_new), onClick = { creating = true }, expanded = true)
            }
        },
    ) { padding ->
        val all = groups.orEmpty()
        if (groups != null && all.isEmpty()) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding), contentAlignment = Alignment.Center) {
                PennyWiseEmptyState(
                    icon = Iconax.Profile2User,
                    headline = stringResource(R.string.people_groups_empty_title),
                    description = stringResource(R.string.people_groups_empty_message),
                    actionLabel = stringResource(R.string.people_group_new),
                    onAction = { creating = true },
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().hazeSource(hazeState).background(MaterialTheme.colorScheme.background),
                contentPadding = listPadding(padding),
                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
            ) {
                itemsIndexed(all, key = { _, g -> g.id }) { i, group ->
                    GroupedRow(position = ListItemPosition.from(i, all.size), onClick = { onOpenGroup(group.id) }) {
                        RowLabels(
                            title = group.name,
                            subtitle = pluralStringResource(R.plurals.people_group_member_count, group.members.size, group.members.size),
                        )
                    }
                }
            }
        }
    }
    if (creating) PeopleGroupEditor(null, viewModel, onClose = { creating = false }, onDeleted = {})
}

/** One group: what's open with each member per currency, and the bills split with it. */
@Composable
fun PeopleGroupDetailScreen(
    groupId: Long,
    onNavigateBack: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenTransaction: (Long) -> Unit,
    viewModel: PeopleGroupsViewModel = hiltViewModel(),
) {
    LaunchedEffect(groupId) { viewModel.open(groupId) }
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    val hazeState = remember { HazeState() }
    val dates = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val d = detail
    PennyWiseScaffold(
        containerColor = Color.Transparent,
        title = d?.group?.name.orEmpty(),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.people_back),
        hazeState = hazeState,
        actions = {
            PeopleTonalActionButton(
                onClick = { editing = true },
                icon = Iconax.Edit2,
                contentDescription = stringResource(R.string.people_group_edit),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(hazeState).background(MaterialTheme.colorScheme.background),
            contentPadding = listPadding(padding),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
        ) {
            if (d == null) return@LazyColumn
            item(key = "balances") {
                Section(stringResource(R.string.people_group_balances), stringResource(R.string.people_group_balances_note))
            }
            itemsIndexed(d.balances, key = { _, b -> "p${b.personId}" }) { i, b ->
                GroupedRow(position = ListItemPosition.from(i, d.balances.size), onClick = { onOpenPerson(b.personId) }) {
                    val owesYou = b.owesYou.map { (c, a) -> stringResource(R.string.people_group_owes_you, CurrencyFormatter.formatCurrency(a, c)) }
                    val youOwe = b.youOwe.map { (c, a) -> stringResource(R.string.people_group_you_owe, CurrencyFormatter.formatCurrency(a, c)) }
                    val lines = (owesYou + youOwe).ifEmpty { listOf(stringResource(R.string.people_group_settled)) }
                    RowLabels(title = b.name, subtitle = lines.joinToString("\n"))
                }
            }
            item(key = "bills") {
                Section(
                    stringResource(R.string.people_group_bills),
                    if (d.bills.isEmpty()) stringResource(R.string.people_group_no_bills) else null,
                )
            }
            itemsIndexed(d.bills, key = { _, b -> "b${b.transaction.id}" }) { i, bill ->
                GroupedRow(position = ListItemPosition.from(i, d.bills.size), onClick = { onOpenTransaction(bill.transaction.id) }) {
                    val amount = CurrencyFormatter.formatCurrency(bill.amount, bill.transaction.currency)
                    RowLabels(title = bill.transaction.merchantName, subtitle = bill.transaction.dateTime.format(dates))
                    Text(
                        stringResource(if (bill.lent) R.string.people_group_share_lent else R.string.people_group_share_borrowed, amount),
                        style = PennyWiseText.amountRow,
                    )
                }
            }
        }
    }
    if (editing && d != null) PeopleGroupEditor(d.group, viewModel, onClose = { editing = false }, onDeleted = onNavigateBack)
}

private fun listPadding(padding: PaddingValues) = PaddingValues(
    start = Dimensions.Padding.content,
    end = Dimensions.Padding.content,
    top = Dimensions.Padding.content + padding.calculateTopPadding(),
    bottom = padding.calculateBottomPadding() + Dimensions.Component.fabStackScrollClearance,
)

@Composable
private fun Section(title: String, note: String?) {
    Column(Modifier.padding(top = Spacing.md, bottom = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeopleGroupEditor(group: PeopleGroup?, viewModel: PeopleGroupsViewModel, onClose: () -> Unit, onDeleted: () -> Unit) {
    val known by viewModel.knownNames.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(group?.name.orEmpty()) }
    var members by rememberSaveable { mutableStateOf(ArrayList(group?.members.orEmpty().map { it.name })) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    PennyWiseBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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
            Text(
                stringResource(if (group == null) R.string.people_group_new else R.string.people_group_edit),
                style = MaterialTheme.typography.titleMedium,
            )
            TonalTextField(value = name, onValueChange = { name = it }, label = stringResource(R.string.people_group_name), modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.people_group_members), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PeoplePicker(members, known) { members = ArrayList(it) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (group != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.people_group_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                Box(Modifier.weight(1f))
                Button(
                    onClick = { viewModel.save(group?.id, name, members, onClose) },
                    enabled = name.isNotBlank() && members.isNotEmpty(),
                ) { Text(stringResource(R.string.people_group_save)) }
            }
        }
    }
    if (confirmDelete && group != null) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.people_group_delete_title),
            message = stringResource(R.string.people_group_delete_message),
            confirmLabel = stringResource(R.string.people_group_delete),
            onConfirm = {
                confirmDelete = false
                viewModel.delete(group.id) {
                    onClose()
                    onDeleted()
                }
            },
            dismissLabel = stringResource(R.string.txn_detail_action_cancel),
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
}
