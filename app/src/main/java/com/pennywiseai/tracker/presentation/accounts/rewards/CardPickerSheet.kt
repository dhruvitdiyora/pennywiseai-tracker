package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.domain.rewards.CapUnit
import com.pennywiseai.tracker.domain.rewards.CatalogCard
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import com.pennywiseai.tracker.presentation.accounts.AccountChoiceRow
import com.pennywiseai.tracker.presentation.accounts.AccountPickerField
import com.pennywiseai.tracker.presentation.accounts.glassSheetContainerColor
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.time.LocalDate

private const val MILLIS_PER_DAY = 86_400_000L
private val RateInputPattern = Regex("^\\d{0,2}(\\.\\d{0,2})?$")
private val AmountInputPattern = Regex("^\\d{0,9}(\\.\\d{0,2})?$")

/** Where the sheet is: browsing the catalog, or confirming one choice. */
private sealed interface PickerStage {
    data object Browse : PickerStage
    data class Setup(val card: CatalogCard) : PickerStage
    data object Custom : PickerStage
}

/**
 * The searchable card catalog. The user finds their card (issuer filter,
 * network chips, free-text search), then confirms it with the card's
 * anniversary date; or falls back to "Custom rules". [onConfirm] reports the
 * choice and leaves closing the sheet to the caller.
 *
 * [currency] is the account's currency, used for the custom cap's symbol.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardPickerSheet(
    catalog: List<CatalogCard>,
    currency: String,
    onConfirm: (CardRewardsChoice) -> Unit,
    onDismiss: () -> Unit,
    /** Preselects the issuer whose name the account's bank name contains. */
    bankNameHint: String = "",
    initialAnniversary: LocalDate? = null,
    /** Shown as "Stop tracking rewards" when the card is already set up. */
    onStopTracking: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stage by remember { mutableStateOf<PickerStage>(PickerStage.Browse) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glassSheetContainerColor(),
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "cardPickerStage",
        ) { current ->
            when (current) {
                PickerStage.Browse -> BrowseStage(
                    catalog = catalog,
                    bankNameHint = bankNameHint,
                    onPick = { stage = PickerStage.Setup(it) },
                    onCustom = { stage = PickerStage.Custom },
                    onStopTracking = onStopTracking,
                )
                is PickerStage.Setup -> CatalogSetupStage(
                    card = current.card,
                    initialAnniversary = initialAnniversary,
                    onBack = { stage = PickerStage.Browse },
                    onConfirm = { date -> onConfirm(CardRewardsChoice.Catalog(current.card, date)) },
                )
                PickerStage.Custom -> CustomSetupStage(
                    currency = currency,
                    initialAnniversary = initialAnniversary,
                    onBack = { stage = PickerStage.Browse },
                    onConfirm = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun BrowseStage(
    catalog: List<CatalogCard>,
    bankNameHint: String,
    onPick: (CatalogCard) -> Unit,
    onCustom: () -> Unit,
    onStopTracking: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var issuer by rememberSaveable { mutableStateOf<String?>(null) }
    var network by rememberSaveable { mutableStateOf<String?>(null) }

    // Issuers in catalog order of size, so the big banks come first.
    val issuers = remember(catalog) {
        catalog.groupingBy { it.issuer }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val networks = remember(catalog) {
        catalog.flatMap { it.networks }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    // Open on the account's own bank when its name names one.
    LaunchedEffect(issuers, bankNameHint) {
        if (issuer == null && bankNameHint.isNotBlank()) {
            val hint = bankNameHint.lowercase()
            issuer = issuers.firstOrNull { slug ->
                val words = issuerDisplayName(slug).lowercase().split(' ')
                hint.split(' ', '-').any { it.length > 1 && it == slug } || words.first().let { it.length > 2 && hint.contains(it) }
            }
        }
    }
    val results = remember(catalog, query, issuer, network) {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        catalog.filter { card ->
            (issuer == null || card.issuer == issuer) &&
                (network == null || network in card.networks) &&
                words.all { word ->
                    card.name.lowercase().contains(word) ||
                        card.issuer.contains(word) ||
                        issuerDisplayName(card.issuer).lowercase().contains(word) ||
                        card.coBrand?.lowercase()?.contains(word) == true
                }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .imePadding(),
        contentPadding = PaddingValues(bottom = Spacing.lg),
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimensions.Padding.dialog),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.card_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.card_picker_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(Spacing.sm))
                TonalTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(R.string.card_picker_search),
                    placeholder = stringResource(R.string.card_picker_search_hint),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.card_setup_anniversary_clear),
                                )
                            }
                        }
                    } else null,
                )
            }
        }
        item(key = "issuers") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimensions.Padding.dialog),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.padding(top = Spacing.sm),
            ) {
                item(key = "all") {
                    PickerChip(
                        selected = issuer == null,
                        label = stringResource(R.string.card_picker_all_issuers),
                        onClick = { issuer = null },
                    )
                }
                items(issuers, key = { it }) { slug ->
                    PickerChip(
                        selected = issuer == slug,
                        label = issuerDisplayName(slug),
                        onClick = { issuer = if (issuer == slug) null else slug },
                    )
                }
            }
        }
        item(key = "networks") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimensions.Padding.dialog),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item(key = "any") {
                    PickerChip(
                        selected = network == null,
                        label = stringResource(R.string.card_picker_all_networks),
                        onClick = { network = null },
                    )
                }
                items(networks, key = { it }) { name ->
                    PickerChip(
                        selected = network == name,
                        label = networkDisplayName(name),
                        onClick = { network = if (network == name) null else name },
                    )
                }
            }
        }
        item(key = "count") {
            Text(
                text = pluralStringResource(R.plurals.card_picker_count, results.size, results.size),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = Dimensions.Padding.dialog + Spacing.sm,
                    end = Dimensions.Padding.dialog,
                    top = Spacing.sm,
                    bottom = Spacing.sm,
                ),
            )
        }
        if (results.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.card_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimensions.Padding.dialog, vertical = Spacing.lg),
                )
            }
        }
        itemsIndexed(results, key = { _, card -> card.id }) { index, card ->
            CatalogCardRow(
                card = card,
                position = ListItemPosition.from(index, results.size),
                onClick = { onPick(card) },
                modifier = Modifier
                    .padding(horizontal = Dimensions.Padding.dialog)
                    .padding(bottom = Spacing.Layout.groupedListGap)
                    .animateItem(),
            )
        }
        item(key = "custom") {
            AccountChoiceRow(
                selected = false,
                onClick = onCustom,
                position = ListItemPosition.Single,
                modifier = Modifier
                    .padding(horizontal = Dimensions.Padding.dialog)
                    .padding(top = Spacing.md),
            ) { titleColor, supportingColor ->
                Icon(Iconax.Edit2, contentDescription = null, tint = supportingColor)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.card_picker_custom_title),
                        style = PennyWiseText.rowTitle,
                        color = titleColor,
                    )
                    Text(
                        text = stringResource(R.string.card_picker_custom_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = supportingColor,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = supportingColor)
            }
        }
        if (onStopTracking != null) {
            item(key = "stop") {
                TextButton(
                    onClick = onStopTracking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimensions.Padding.dialog)
                        .padding(top = Spacing.sm),
                ) {
                    Text(stringResource(R.string.card_setup_remove), color = scheme.error)
                }
            }
        }
    }
}

@Composable
private fun PickerChip(selected: Boolean, label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.surfaceContainerLow,
            selectedContainerColor = scheme.secondaryContainer,
            selectedLabelColor = scheme.onSecondaryContainer,
        ),
        // The tonal fill is the container; no outline.
        border = null,
    )
}

@Composable
private fun CatalogCardRow(
    card: CatalogCard,
    position: ListItemPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AccountChoiceRow(
        selected = false,
        onClick = onClick,
        position = position,
        modifier = modifier,
    ) { titleColor, supportingColor ->
        BrandIcon(
            merchantName = issuerDisplayName(card.issuer),
            size = Dimensions.Icon.avatar,
            showBackground = true,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = card.name,
                style = PennyWiseText.rowTitle,
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = card.metaLine(),
                style = MaterialTheme.typography.bodySmall,
                color = supportingColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = supportingColor)
    }
}

/** "Visa · Online (5%) · Discontinued" */
@Composable
private fun CatalogCard.metaLine(): String {
    val parts = buildList {
        if (networks.isNotEmpty()) add(networks.joinToString("/") { networkDisplayName(it) })
        add(headline())
        if (status == "discontinued") add(stringResource(R.string.card_picker_discontinued))
    }
    return parts.joinToString(" · ")
}

// ---- stage 2: confirm --------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogSetupStage(
    card: CatalogCard,
    initialAnniversary: LocalDate?,
    onBack: () -> Unit,
    onConfirm: (LocalDate?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var anniversary by remember { mutableStateOf(initialAnniversary) }
    val needsAnniversary = card.spendGoals.any { it.period.name.contains("CARD") } ||
        card.reward.capBuckets.any { it.period.name.contains("CARD") }

    SetupScaffold(
        title = card.name,
        subtitle = buildString {
            append(issuerDisplayName(card.issuer))
            if (card.networks.isNotEmpty()) append(" · ").append(card.networks.joinToString("/") { networkDisplayName(it) })
        },
        avatarName = issuerDisplayName(card.issuer),
        onBack = onBack,
        confirmLabel = stringResource(R.string.card_setup_save),
        confirmEnabled = true,
        onConfirm = { onConfirm(anniversary) },
    ) {
        val rowColor = scheme.surfaceContainer
        SetupLabel(stringResource(R.string.card_setup_tiers_title))
        GroupedList {
            card.reward.tiers.forEachIndexed { index, tier ->
                GroupedRow(position = ListItemPosition.from(index, card.reward.tiers.size), containerColor = rowColor) {
                    IconTile(icon = Iconax.StatusUp, containerColor = scheme.success.copy(alpha = 0.14f), contentColor = scheme.success)
                    RowLabels(title = tier.label.ifBlank { tier.id }, subtitle = card.tierCapLine(tier.capBuckets))
                }
            }
        }

        if (card.spendGoals.isNotEmpty()) {
            SetupLabel(stringResource(R.string.card_setup_goals_title))
            GroupedList {
                card.spendGoals.forEachIndexed { index, goal ->
                    GroupedRow(position = ListItemPosition.from(index, card.spendGoals.size), containerColor = rowColor) {
                        IconTile(icon = Iconax.MedalStar, containerColor = scheme.tertiary.copy(alpha = 0.14f), contentColor = scheme.tertiary)
                        RowLabels(
                            title = when (goal.kind) {
                                SpendGoalKind.FEE_WAIVER -> stringResource(R.string.card_tile_fee_waiver)
                                SpendGoalKind.MILESTONE -> stringResource(R.string.card_tile_milestone)
                                SpendGoalKind.TARGET -> stringResource(R.string.card_tile_target)
                            },
                            subtitle = listOfNotNull(
                                CurrencyFormatter.formatCurrency(BigDecimal.valueOf(goal.target), card.currency),
                                goal.benefit,
                            ).joinToString(" · "),
                        )
                    }
                }
            }
        }

        var pickAnniversary by remember { mutableStateOf(false) }
        GroupedList {
            GroupedRow(position = ListItemPosition.Single, onClick = { pickAnniversary = true }, containerColor = rowColor) {
                IconTile(icon = Iconax.Calendar, containerColor = scheme.tertiary.copy(alpha = 0.14f), contentColor = scheme.tertiary)
                RowLabels(
                    title = stringResource(R.string.card_setup_anniversary_label),
                    subtitle = anniversary?.let { shortDate(it) }
                        ?: stringResource(R.string.card_setup_anniversary_none),
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
            }
        }
        Text(
            text = stringResource(R.string.card_setup_anniversary_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (needsAnniversary && anniversary == null) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.sm),
        )
        if (pickAnniversary) {
            AnniversaryPickerDialog(date = anniversary, onChange = { anniversary = it }, onDismiss = { pickAnniversary = false })
        }

        val notes = buildList {
            if (card.needsReview) add(stringResource(R.string.card_picker_needs_review))
            card.verifiedOn?.let { add(stringResource(R.string.card_setup_terms_note, it)) }
        }
        if (notes.isNotEmpty()) {
            Text(
                text = notes.joinToString(" "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** "Capped at ₹2,000 per statement" for the tightest bucket a tier uses, or the earn rate. */
@Composable
private fun CatalogCard.tierCapLine(bucketIds: List<String>): String {
    val bucket = reward.capBuckets.filter { it.id in bucketIds }.minByOrNull { it.limit }
        ?: return stringResource(R.string.card_setup_no_cap)
    val limit = BigDecimal.valueOf(bucket.limit)
    val amount = if (bucket.unit == CapUnit.SPEND) {
        CurrencyFormatter.formatCurrency(limit, currency) + " " + stringResource(R.string.card_rewards_cap_spend_suffix)
    } else {
        rewardText(limit, reward.unit, currency)
    }
    return stringResource(R.string.card_setup_cap_line, amount, periodLabel(bucket.period))
}

@Composable
private fun CustomSetupStage(
    currency: String,
    initialAnniversary: LocalDate?,
    onBack: () -> Unit,
    onConfirm: (CardRewardsChoice) -> Unit,
) {
    var rateText by rememberSaveable { mutableStateOf("1") }
    var capText by rememberSaveable { mutableStateOf("") }
    var anniversary by remember { mutableStateOf(initialAnniversary) }
    val rate = rateText.toBigDecimalOrNull()
    val tierLabel = stringResource(R.string.card_setup_custom_tier_label, rateText)
    val capLabel = stringResource(R.string.card_setup_custom_cap_name)

    SetupScaffold(
        title = stringResource(R.string.card_picker_custom_title),
        subtitle = stringResource(R.string.card_picker_custom_subtitle),
        avatarName = null,
        onBack = onBack,
        confirmLabel = stringResource(R.string.card_setup_save),
        confirmEnabled = rate != null && rate.signum() >= 0,
        onConfirm = {
            onConfirm(
                CardRewardsChoice.Custom(
                    ratePercent = rate ?: BigDecimal.ZERO,
                    capPerStatement = capText.toBigDecimalOrNull(),
                    tierLabel = tierLabel,
                    capLabel = capLabel,
                    anniversaryDate = anniversary,
                )
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
            TonalTextField(
                value = rateText,
                onValueChange = { if (it.matches(RateInputPattern)) rateText = it },
                label = stringResource(R.string.card_setup_custom_rate_label),
                supportingText = stringResource(R.string.card_setup_custom_rate_hint),
                trailingIcon = { Text("%") },
                position = ListItemPosition.from(0, 2),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            TonalTextField(
                value = capText,
                onValueChange = { if (it.matches(AmountInputPattern)) capText = it },
                label = stringResource(R.string.card_setup_custom_cap_label),
                supportingText = stringResource(R.string.card_setup_custom_cap_hint),
                prefix = { Text(CurrencyFormatter.getCurrencySymbol(currency)) },
                position = ListItemPosition.from(1, 2),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        AnniversaryField(date = anniversary, onChange = { anniversary = it }, emphasise = false)
    }
}

@Composable
private fun SetupScaffold(
    title: String,
    subtitle: String,
    avatarName: String?,
    onBack: () -> Unit,
    confirmLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(
                start = Dimensions.Padding.dialog,
                end = Dimensions.Padding.dialog,
                bottom = Spacing.lg,
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (avatarName != null) {
                BrandIcon(merchantName = avatarName, size = Dimensions.Icon.avatarLarge, showBackground = true)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        content()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FilledTonalButton(
                onClick = onBack,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Dimensions.Component.fab),
            ) {
                Text(stringResource(R.string.card_setup_change))
            }
            Button(
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Dimensions.Component.fab),
            ) {
                Text(confirmLabel)
            }
        }
    }
}

@Composable
private fun SetupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = Spacing.sm),
    )
}

/** The anniversary date as a tappable field that opens a date picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnniversaryField(
    date: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    emphasise: Boolean,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        AccountPickerField(
            label = stringResource(R.string.card_setup_anniversary_label),
            value = date?.let { shortDate(it) } ?: stringResource(R.string.card_setup_anniversary_none),
            leadingIcon = Iconax.CalendarEdit,
            trailingIcon = Icons.Default.KeyboardArrowDown,
            onClick = { showPicker = true },
        )
        Text(
            text = stringResource(R.string.card_setup_anniversary_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (emphasise && date == null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.sm),
        )
    }
    if (showPicker) {
        AnniversaryPickerDialog(date = date, onChange = onChange, onDismiss = { showPicker = false })
    }
}

/** Date picker for the card anniversary, with Clear when one is set. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnniversaryPickerDialog(
    date: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (date ?: LocalDate.now()).toEpochDay() * MILLIS_PER_DAY
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onChange(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) }
                onDismiss()
            }) { Text(stringResource(R.string.accounts_action_save)) }
        },
        dismissButton = {
            Row {
                if (date != null) {
                    TextButton(onClick = {
                        onChange(null)
                        onDismiss()
                    }) { Text(stringResource(R.string.card_setup_anniversary_clear)) }
                    Spacer(Modifier.width(Spacing.xs))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.accounts_action_cancel))
                }
            }
        },
    ) {
        DatePicker(state = state)
    }
}
