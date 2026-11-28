package com.pennywiseai.tracker.presentation.loans

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.ListItemCardV2
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.parseProfileColor
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ImportArrow01
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.format.FormatStyle

/**
 * The colour a loan direction reads in everywhere on the lend & borrow
 * screens: money owed to you is the income colour, money you owe the debt
 * colour (the same pairing Cashiro uses for its person rows).
 */
@Composable
internal fun loanDirectionColor(direction: LoanDirection): Color =
    if (direction == LoanDirection.LENT) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.debt

/** The colour for a per-currency net balance: positive = they owe you. */
@Composable
internal fun loanBalanceColor(money: Money): Color =
    if (money.isOwedToYou) MaterialTheme.colorScheme.income else MaterialTheme.colorScheme.debt

/** How much of [loan] has been paid back, 0..1. */
internal fun loanRepaidFraction(loan: LoanEntity): Float =
    if (loan.originalAmount > BigDecimal.ZERO) {
        (BigDecimal.ONE - loan.remainingAmount.divide(loan.originalAmount, 2, RoundingMode.HALF_UP))
            .toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }

/**
 * A person's avatar on the lend & borrow screens: the app's identity avatar,
 * filled with the linked contact's own colour when they picked one, else the
 * name's stable hue, so the same person looks the same on every screen.
 */
@Composable
internal fun LoanPersonAvatar(
    name: String,
    contact: LoanContactStyle?,
    modifier: Modifier = Modifier,
    size: Dp = Dimensions.Icon.avatar,
    shape: Shape = MaterialShapes.Cookie9Sided.toShape(),
) {
    IdentityAvatar(
        name = name,
        modifier = modifier,
        size = size,
        colorHex = contact?.color,
        shape = shape,
    )
}

/** One face in a [LoanAvatarStack]. */
internal data class LoanAvatarFace(
    val name: String,
    val contact: LoanContactStyle?,
)

/**
 * Cashiro's overlapping avatar stack (its `PersonIconsStack`): up to [maxFaces]
 * small avatars, each ringed in the surface colour, then a "+n" chip.
 */
@Composable
internal fun LoanAvatarStack(
    faces: List<LoanAvatarFace>,
    modifier: Modifier = Modifier,
    faceSize: Dp = Dimensions.Icon.medium,
    maxFaces: Int = 4,
) {
    if (faces.isEmpty()) return
    val shown = faces.take(maxFaces)
    val extra = faces.size - shown.size
    val ring = Spacing.xxs
    val outer = faceSize + ring * 2
    val step = faceSize * AVATAR_OVERLAP
    val circles = shown.size + if (extra > 0) 1 else 0
    val surface = MaterialTheme.colorScheme.surface

    Box(modifier = modifier.width(step * (circles - 1) + outer)) {
        shown.forEachIndexed { index, face ->
            Box(
                modifier = Modifier
                    .offset(x = step * index)
                    .zIndex(index.toFloat())
                    .size(outer)
                    .shadow(Spacing.xxs, CircleShape)
                    .background(surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                LoanPersonAvatar(
                    name = face.name,
                    contact = face.contact,
                    size = faceSize,
                    shape = CircleShape,
                )
            }
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .offset(x = step * shown.size)
                    .zIndex(shown.size.toFloat())
                    .size(outer)
                    .background(surface, CircleShape)
                    .padding(ring)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.loans_avatar_more, extra),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val AVATAR_OVERLAP = 0.55f

/**
 * One loan as a Cashiro list row: direction-tinted initials, the person, a
 * direction tag, and the amount still open (or the original amount once
 * settled). While open, a thin repayment track runs under the tag. [shape] and
 * [containerColor] let a caller stack rows as a grouped list or nest them
 * inside another surface.
 */
@Composable
fun LoanListItem(
    loan: LoanEntity,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = MaterialTheme.shapes.large,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    showPerson: Boolean = true,
) {
    val directionColor = loanDirectionColor(loan.direction)
    val settled = loan.status == LoanStatus.SETTLED
    val progress = loanRepaidFraction(loan)
    val directionLabel = stringResource(
        if (loan.direction == LoanDirection.LENT) R.string.loans_direction_lent else R.string.loans_direction_borrowed,
    )
    val settledLabel = stringResource(R.string.loans_status_settled)
    val shownAmount = CurrencyFormatter.formatCurrency(
        // Settled loans show what the loan was; zero remaining says nothing.
        if (settled) loan.originalAmount else loan.remainingAmount,
        loan.currency,
    )

    // Under a person (their expanded row or their own screen) every row would
    // repeat the same name and initials, so name the loan by its note or date.
    val title = if (showPerson) {
        loan.personName
    } else {
        loan.note?.trim()?.takeIf { it.isNotEmpty() }
            ?: loan.createdAt.format(AppDates.dateFormatter())
    }

    ListItemCardV2(
        title = title,
        subtitle = if (settled) "$directionLabel, $settledLabel" else directionLabel,
        amount = shownAmount,
        modifier = modifier,
        shape = shape,
        containerColor = containerColor,
        onClick = onClick,
        leadingContent = {
            if (showPerson) {
                IdentityAvatar(name = loan.personName, size = Dimensions.Icon.avatar)
            } else {
                Box(
                    modifier = Modifier
                        .size(Dimensions.Icon.avatar)
                        .clip(CircleShape)
                        .background(directionColor.copy(alpha = Dimensions.Alpha.tonalIconContainer)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (loan.direction == LoanDirection.LENT) {
                            Iconax.ExportArrow01
                        } else {
                            Iconax.ImportArrow01
                        },
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                        tint = directionColor,
                    )
                }
            }
        },
        subtitleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SubtitleTag(text = directionLabel, color = directionColor)
                    if (settled) {
                        SubtitleTag(text = settledLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!settled) {
                    BudgetProgressTrack(
                        progress = progress,
                        color = directionColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = shownAmount,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (settled) MaterialTheme.colorScheme.onSurfaceVariant else directionColor,
                    maxLines = 1,
                )
                if (!settled) {
                    Text(
                        text = stringResource(
                            R.string.loans_of_original,
                            CurrencyFormatter.formatCurrency(loan.originalAmount, loan.currency),
                        ),
                        style = PennyWiseText.metadata,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        },
    )
}

/**
 * One person on the Lend & Borrow overview, drawn as Cashiro's person row:
 * avatar, name, a tag line, and where they stand on the trailing edge ("Owes
 * you ₹500" / "You owe $10", one line per currency — never added together).
 * Tapping the row opens the person's loans in place, with a Settle up action
 * while anything is open. The whole block is one surface so [position] shapes
 * it as part of a connected list.
 */
@Composable
internal fun LoanPersonBlock(
    person: LoanPerson,
    contact: LoanContactStyle?,
    position: ListItemPosition,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenLoan: (Long) -> Unit,
    onSettleUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(Dimensions.Animation.medium),
        label = "loanPersonChevron",
    )
    val expandedState = stringResource(
        if (expanded) R.string.loans_person_expanded else R.string.loans_person_collapsed,
    )
    val openCount = person.activeLoans.size

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = scheme.surfaceContainerLow,
        shape = position.toShape(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .semantics { stateDescription = expandedState }
                    .defaultMinSize(minHeight = Dimensions.Component.listItemMinHeightTwoLine)
                    .padding(horizontal = Spacing.md, vertical = Dimensions.Padding.listRowVertical),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoanPersonAvatar(
                    name = person.name,
                    contact = contact,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        contact?.category?.let { category ->
                            SubtitleTag(
                                text = category,
                                color = parseProfileColor(contact.color, scheme.primary),
                            )
                        }
                        SubtitleTag(
                            text = if (person.hasActive) {
                                pluralStringResource(R.plurals.loans_person_open_count, openCount, openCount)
                            } else {
                                stringResource(R.string.loans_status_settled)
                            },
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                // Half the row, so a long balance never squeezes the name into
                // breaking mid-word (the figure shrinks to fit instead), and every
                // row's chevron lines up at the end whatever its figure's width.
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    if (person.net.isEmpty()) {
                        // Empty net with open loans = lent and borrowed cancel out.
                        Text(
                            text = stringResource(
                                if (person.hasActive) R.string.loans_person_even else R.string.loans_person_all_settled,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    } else {
                        // One line per currency: balances in different currencies are never added.
                        person.net.values.forEach { money ->
                            val formatted = CurrencyFormatter.formatCurrency(money.amount.abs(), money.currency)
                            // The figure carries the colour; the direction is a quiet
                            // label under it, not a second coloured figure-sized line.
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier.semantics(mergeDescendants = true) {},
                            ) {
                                Text(
                                    text = formatted,
                                    style = PennyWiseText.amountRow,
                                    fontWeight = FontWeight.SemiBold,
                                    color = loanBalanceColor(money),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                )
                                Text(
                                    text = stringResource(
                                        if (money.isOwedToYou) R.string.home_loans_label_owed_to_you else R.string.home_loans_label_you_owe,
                                    ),
                                    style = PennyWiseText.metadata,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier
                        .size(Dimensions.Icon.inline)
                        .rotate(chevronRotation),
                    tint = scheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.padding(start = Spacing.smd, end = Spacing.smd, bottom = Spacing.smd),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
                ) {
                    person.loans.forEachIndexed { index, loan ->
                        LoanListItem(
                            loan = loan,
                            onClick = { onOpenLoan(loan.id) },
                            shape = ListItemPosition.from(index, person.loans.size).toShape(),
                            // Rows of this block, not cards inside it: no fill of their own.
                            containerColor = Color.Transparent,
                            showPerson = false,
                        )
                    }
                    if (person.hasActive) {
                        // Cashiro's Settle up: a filled, softly squared button.
                        Button(
                            colors = pennyWiseWideButtonColors(),
                            onClick = onSettleUp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Spacing.sm)
                                .heightIn(min = Dimensions.Component.minTouchTarget),
                            shape = RoundedCornerShape(Dimensions.CornerRadius.card),
                        ) {
                            Text(
                                text = stringResource(R.string.loans_settle_up),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}
