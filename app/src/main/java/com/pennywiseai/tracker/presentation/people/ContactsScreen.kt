package com.pennywiseai.tracker.presentation.people

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.repository.PersonWithSummary
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun ContactsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToPerson: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PeopleViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    var editedPerson by remember { mutableStateOf<PersonEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    ContactsScreenContent(
        state = uiState,
        onQueryChanged = viewModel::updateQuery,
        onNavigateBack = onNavigateBack,
        onAddPerson = {
            viewModel.clearEditorError()
            editedPerson = null
            showEditor = true
        },
        onEditPerson = { person ->
            viewModel.clearEditorError()
            editedPerson = person
            showEditor = true
        },
        onPersonClick = { onNavigateToPerson(it.person.id) },
        modifier = modifier,
    )

    if (showEditor) {
        PersonEditorSheet(
            person = editedPerson,
            state = editorState,
            onInputChanged = viewModel::clearEditorError,
            onDismiss = {
                viewModel.clearEditorError()
                showEditor = false
            },
            onSave = { name, phone, notes, category, color ->
                viewModel.savePerson(
                    person = editedPerson,
                    name = name,
                    phoneNumber = phone,
                    notes = notes,
                    category = category,
                    color = color,
                    onSaved = { showEditor = false },
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContactsScreenContent(
    state: PeopleUiState,
    onQueryChanged: (String) -> Unit,
    onNavigateBack: () -> Unit,
    onAddPerson: () -> Unit,
    onEditPerson: (PersonEntity) -> Unit,
    onPersonClick: (PersonWithSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val gridState = rememberLazyGridState()
    // The add button carries its label only while the grid is at the top.
    val fabExpanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
    val fabVisible by rememberFabStackVisible(gridState, overRows = false)

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.people_contacts_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.people_back),
                    )
                },
                hazeState = hazeState,
            )
        },
        floatingActionButton = {
            // Shown only at the end of the list, where its bottom padding leaves room,
            // so it never rests on a row's amount or control.
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                PeopleExtendedFab(
                    label = stringResource(R.string.people_add_person),
                    onClick = onAddPerson,
                    expanded = fabExpanded,
                )
            }
        },
    ) { paddingValues ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) { LoadingIndicator() }
            }

            state.people.isEmpty() && state.query.isBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    PennyWiseEmptyState(
                        icon = Iconax.Profile2User,
                        headline = stringResource(R.string.people_empty_title),
                        description = stringResource(R.string.people_empty_description),
                        actionLabel = stringResource(R.string.people_add_person),
                        onAction = onAddPerson,
                    )
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(hazeState)
                        .background(MaterialTheme.colorScheme.background)
                        .overScrollVertical(),
                    contentPadding = PaddingValues(
                        start = Dimensions.Padding.content,
                        end = Dimensions.Padding.content,
                        top = paddingValues.calculateTopPadding() + Spacing.md,
                        bottom = paddingValues.calculateBottomPadding() + Dimensions.Component.fabScrollClearance,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    flingBehavior = rememberOverscrollFlingBehavior { gridState },
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        PeopleSearchField(
                            query = state.query,
                            onQueryChange = onQueryChanged,
                            placeholder = stringResource(R.string.people_search),
                            clearDescription = stringResource(R.string.people_clear_search),
                            modifier = Modifier.padding(bottom = Spacing.sm),
                        )
                    }

                    if (state.people.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PennyWiseEmptyState(
                                icon = Iconax.Search,
                                headline = stringResource(R.string.people_no_results),
                                description = stringResource(R.string.people_no_results_description),
                            )
                        }
                    } else {
                        items(state.people, key = { it.person.id }) { row ->
                            PersonCard(
                                row = row,
                                onClick = { onPersonClick(row) },
                                onEdit = { onEditPerson(row.person) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** How many currency balances a tile spells out before summarising the rest. */
private const val TILE_MAX_BALANCES = 2

/**
 * One contact as a glass tile: their identity avatar (the colour they picked,
 * else their name's own hue), the name and relationship at the bottom, and the
 * open balance as pills (one per currency, never added together). A tap opens
 * the contact; a long press edits it (a pencil on every tile was noise).
 */
@Composable
private fun PersonCard(
    row: PersonWithSummary,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    val person = row.person
    val onColor = MaterialTheme.colorScheme.onSurface

    val shape = RoundedCornerShape(Dimensions.Glass.heroRadius)
    val editLabel = stringResource(R.string.people_edit_named, person.name)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onEdit,
                onLongClickLabel = editLabel,
            ),
        shape = shape,
        contentPadding = Dimensions.Padding.none,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.Component.listItemMinHeightTwoLine * TILE_HEIGHT_MULTIPLIER)
                .padding(Dimensions.Padding.cardCompact),
            horizontalAlignment = Alignment.CenterHorizontally,
            // Avatar and name kept together, centred: spread apart, a tall tile left a
            // hole between the face and whose face it is.
            verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically),
        ) {
            IdentityAvatar(
                name = person.name,
                modifier = Modifier.padding(top = Spacing.sm),
                size = Dimensions.Icon.avatarLarge,
                colorHex = person.color,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(
                    text = person.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = onColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The relationship when the user set one; "Contact" under every name on
                // the Contacts screen said nothing.
                person.category?.takeIf { it.isNotBlank() }?.let { category ->
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelMedium,
                        color = onColor.copy(alpha = Dimensions.Alpha.subtitle),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier.padding(top = Spacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    PersonBalancePills(row)
                }
            }
        }
    }
}

/** Tile height as a multiple of a two-line row: even rows, without Cashiro's 190dp of air. */
private const val TILE_HEIGHT_MULTIPLIER = 2f

@Composable
private fun PersonBalancePills(row: PersonWithSummary) {
    val entries = row.summary.netByCurrency.entries.sortedBy { it.key }
    if (entries.isEmpty()) {
        BalancePill(
            text = stringResource(R.string.people_settled_up),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    entries.take(TILE_MAX_BALANCES).forEach { (currency, amount) ->
        val positive = amount.signum() > 0
        BalancePill(
            text = stringResource(
                if (positive) R.string.people_owed_to_you_amount else R.string.people_you_owe_amount,
                CurrencyFormatter.formatCurrency(amount.abs(), currency),
            ),
            // Owed to you is the income colour, what you owe the debt colour.
            color = if (positive) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.debt,
        )
    }
    // A third open currency is never silently dropped.
    val hidden = entries.size - TILE_MAX_BALANCES
    if (hidden > 0) {
        BalancePill(
            text = stringResource(R.string.people_more_balances, hidden),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A balance on a coloured tile: a near-opaque surface pill, so it reads on any contact colour. */
@Composable
private fun BalancePill(text: String, color: Color) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = Dimensions.Alpha.high),
    ) {
        Text(
            text = text,
            modifier = Modifier
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
                .heightIn(min = with(LocalDensity.current) { PennyWiseText.amountSmall.lineHeight.toDp() })
                .wrapContentHeight(),
            style = PennyWiseText.amountSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            textAlign = TextAlign.Center,
            // One line, so every tile keeps its height and the faces line up (#506).
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(
                minFontSize = PennyWiseText.autoSizeFloor,
                maxFontSize = PennyWiseText.amountSmall.fontSize,
            ),
        )
    }
}
