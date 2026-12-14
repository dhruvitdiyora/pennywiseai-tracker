package com.pennywiseai.tracker.presentation.split

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.presentation.loans.LoanPersonAvatar
import com.pennywiseai.tracker.presentation.loans.LoanSheetButton
import com.pennywiseai.tracker.presentation.loans.contactStyle
import com.pennywiseai.tracker.presentation.loans.loanDirectionColor
import com.pennywiseai.tracker.presentation.people.PeopleExtendedFab
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.theme.Dimensions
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
    val listState = rememberLazyListState()
    val fabVisible by rememberFabStackVisible(listState)
    PennyWiseScaffold(
        containerColor = Color.Transparent,
        title = stringResource(R.string.people_groups_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.people_back),
        hazeState = hazeState,
        floatingActionButton = {
            // Hides while scrolling down (see rememberFabStackVisible).
            AnimatedVisibility(
                visible = !groups.isNullOrEmpty() && fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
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
            PeopleGroupsList(
                all,
                onOpenGroup,
                Modifier.hazeSource(hazeState),
                listPadding(padding),
                listState,
            )
        }
    }
    if (creating) PeopleGroupEditor(null, viewModel, onClose = { creating = false }, onDeleted = {})
}

/** The groups as rows, each like its row on Home's "Split groups" card. */
@Composable
internal fun PeopleGroupsList(
    groups: List<SplitGroupSummary>,
    onOpenGroup: (Long) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(Dimensions.Padding.content),
    listState: LazyListState = rememberLazyListState(),
) {
    LazyColumn(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
    ) {
        itemsIndexed(groups, key = { _, g -> g.group.id }) { i, summary ->
            GroupedRow(position = ListItemPosition.from(i, groups.size), onClick = { onOpenGroup(summary.group.id) }) {
                SplitGroupContent(summary)
            }
        }
    }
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
        Box(Modifier.fillMaxSize().hazeSource(hazeState).background(MaterialTheme.colorScheme.background)) {
            if (d != null) PeopleGroupDetailList(d, onOpenPerson, onOpenTransaction, contentPadding = listPadding(padding))
        }
    }
    if (editing && d != null) PeopleGroupEditor(d.group, viewModel, onClose = { editing = false }, onDeleted = onNavigateBack)
}

/** [detail]'s members with what's open with each, then the group's bills. */
@Composable
internal fun PeopleGroupDetailList(
    detail: PeopleGroupDetail,
    onOpenPerson: (Long) -> Unit,
    onOpenTransaction: (Long) -> Unit,
    contentPadding: PaddingValues = PaddingValues(Dimensions.Padding.content),
) {
    val dates = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val contacts = remember(detail.group) { detail.group.members.associate { it.id to it.contactStyle() } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
    ) {
        item(key = "balances") {
            Section(stringResource(R.string.people_group_balances), stringResource(R.string.people_group_balances_note))
        }
        itemsIndexed(detail.balances, key = { _, b -> "p${b.personId}" }) { i, b ->
            GroupedRow(position = ListItemPosition.from(i, detail.balances.size), onClick = { onOpenPerson(b.personId) }) {
                LoanPersonAvatar(name = b.name, contact = contacts[b.personId])
                RowLabels(title = b.name)
                OpenBalances(b.lines)
            }
        }
        item(key = "bills") {
            Section(
                stringResource(R.string.people_group_bills),
                if (detail.bills.isEmpty()) stringResource(R.string.people_group_no_bills) else null,
            )
        }
        itemsIndexed(detail.bills, key = { _, b -> "b${b.transaction.id}" }) { i, bill ->
            GroupedRow(position = ListItemPosition.from(i, detail.bills.size), onClick = { onOpenTransaction(bill.transaction.id) }) {
                val amount = CurrencyFormatter.formatCurrency(bill.amount, bill.transaction.currency)
                BrandIcon(merchantName = bill.transaction.merchantName, category = bill.transaction.category, size = Dimensions.Icon.list)
                RowLabels(title = bill.transaction.merchantName, subtitle = bill.transaction.dateTime.format(dates))
                AmountText(
                    stringResource(if (bill.lent) R.string.people_group_share_lent else R.string.people_group_share_borrowed, amount),
                    // The balances' size: a longer one took the merchant's room.
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = loanDirectionColor(if (bill.lent) LoanDirection.LENT else LoanDirection.BORROWED),
                )
            }
        }
    }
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
internal fun PeopleGroupEditor(group: PeopleGroup?, viewModel: PeopleGroupsViewModel, onClose: () -> Unit, onDeleted: () -> Unit) {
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
            TonalTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.people_group_name),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            Text(stringResource(R.string.people_group_members), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PeoplePicker(members, known) { members = ArrayList(it) }
            LoanSheetButton(
                label = stringResource(R.string.people_group_save),
                onClick = { viewModel.save(group?.id, name, members, onClose) },
                enabled = name.isNotBlank() && members.isNotEmpty(),
            )
            if (group != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.people_group_delete), color = MaterialTheme.colorScheme.error)
                }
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
