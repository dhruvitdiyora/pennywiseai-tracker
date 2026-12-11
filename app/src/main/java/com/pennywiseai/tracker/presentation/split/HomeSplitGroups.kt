package com.pennywiseai.tracker.presentation.split

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroup
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.math.BigDecimal
import javax.inject.Inject

/** A people group on Home: its members and what is open with them, per currency. */
data class SplitGroupSummary(val group: PeopleGroup, val net: Map<String, BigDecimal>)

/**
 * What [balances]' people owe you (positive) or you owe them (negative), per currency.
 * Each currency is its own figure: currencies are never added together. A currency
 * that nets to zero is left out, so an empty map means settled up.
 */
fun groupNet(balances: List<MemberBalance>): Map<String, BigDecimal> {
    val net = sortedMapOf<String, BigDecimal>()
    for (member in balances) {
        member.owesYou.forEach { (currency, amount) -> net.merge(currency.uppercase(), amount, BigDecimal::add) }
        member.youOwe.forEach { (currency, amount) -> net.merge(currency.uppercase(), amount.negate(), BigDecimal::add) }
    }
    return net.filterValues { it.signum() != 0 }
}

/** The Home "Split groups" card's data: every people group with its open balances. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeSplitGroupsViewModel @Inject constructor(
    groups: PeopleGroupRepository,
    private val loans: LoanRepository,
) : ViewModel() {
    val summaries: StateFlow<List<SplitGroupSummary>> = groups.groups.flatMapLatest { all ->
        if (all.isEmpty()) return@flatMapLatest flowOf(emptyList())
        combine(all.map { group -> balances(group).map { SplitGroupSummary(group, groupNet(it)) } }) { it.toList() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun balances(group: PeopleGroup) =
        if (group.members.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                group.members.map { person ->
                    loans.observePersonSummary(person.id, person.name).map { s ->
                        MemberBalance(person.id, person.name, s.lentByCurrency, s.borrowedByCurrency)
                    }
                },
            ) { it.toList() }
        }
}

/**
 * Home's "Split groups" card: the first few people groups, each with its members'
 * avatars and what is open with them per currency (green when they owe you, the debt
 * colour when you owe). A group opens its page; "View all" opens the list. Not the
 * "Groups" rail, which is transaction groups. Draws nothing without a group.
 */
@Composable
fun HomeSplitGroupsCard(
    summaries: List<SplitGroupSummary>,
    onOpenGroup: (Long) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (summaries.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)) {
        SectionHeaderV2(
            title = stringResource(R.string.people_groups_title),
            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
            action = {
                TextButton(onClick = onViewAll, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.home_view_all))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.small),
                    )
                }
            },
        )
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content),
            contentPadding = Spacing.sm,
        ) {
            summaries.take(HOME_SPLIT_GROUPS_MAX).forEach { summary ->
                SplitGroupRow(summary, onClick = { onOpenGroup(summary.group.id) })
            }
        }
    }
}

@Composable
private fun SplitGroupRow(summary: SplitGroupSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimensions.Glass.heroRadius - Spacing.sm))
            .clickable(onClick = onClick)
            .padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                summary.group.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MemberStack(summary.group.members.map { it.name })
                Text(
                    pluralStringResource(R.plurals.people_group_member_count, summary.group.members.size, summary.group.members.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (summary.net.isEmpty()) {
                Text(
                    stringResource(R.string.people_group_settled),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // One line per currency, never added across currencies.
            summary.net.forEach { (currency, amount) ->
                val owed = amount.signum() > 0
                val formatted = CurrencyFormatter.formatCurrency(amount.abs(), currency)
                AmountText(
                    text = stringResource(if (owed) R.string.people_group_owes_you else R.string.people_group_you_owe, formatted),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (owed) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.debt,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** Up to four overlapping member avatars, then "+N", each in a ring of the card's surface. */
@Composable
private fun MemberStack(names: List<String>) {
    if (names.isEmpty()) return
    val shown = names.take(MEMBER_STACK_MAX)
    val extra = names.size - shown.size
    val circles = shown.size + if (extra > 0) 1 else 0
    val step = MEMBER_SIZE * 0.7f
    val ring = MaterialTheme.colorScheme.surfaceContainerLow
    Box(Modifier.width(step * (circles - 1) + MEMBER_SIZE + 2.dp)) {
        shown.forEachIndexed { index, name ->
            Box(
                Modifier
                    .offset(x = step * index)
                    .clip(CircleShape)
                    .background(ring)
                    .padding(1.dp),
            ) {
                IdentityAvatar(name = name, size = MEMBER_SIZE, shape = CircleShape)
            }
        }
        if (extra > 0) {
            Box(
                Modifier
                    .offset(x = step * shown.size)
                    .clip(CircleShape)
                    .background(ring)
                    .padding(1.dp)
                    .size(MEMBER_SIZE)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+$extra",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val HOME_SPLIT_GROUPS_MAX = 3
private const val MEMBER_STACK_MAX = 4
private val MEMBER_SIZE = 24.dp
