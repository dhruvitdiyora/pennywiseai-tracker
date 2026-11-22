package com.pennywiseai.tracker.presentation.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.ChatMessage
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.model.ChatLink
import com.pennywiseai.tracker.data.model.PendingChatAction
import com.pennywiseai.tracker.data.model.PlanLink
import com.pennywiseai.tracker.data.model.ReplyLink
import com.pennywiseai.tracker.data.repository.ChatSuggestion
import com.pennywiseai.tracker.data.repository.QuickAction
import com.pennywiseai.tracker.ui.animations.pwFadeIn
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.glassFill
import com.pennywiseai.tracker.ui.components.mascot.Mascot
import com.pennywiseai.tracker.ui.components.mascot.MascotMood
import com.pennywiseai.tracker.ui.components.mascot.typingGaze
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Copy
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Widest a chat bubble grows; shorter messages wrap their content, like Cashiro's. */
private val ChatBubbleMaxWidth = 300.dp

/**
 * Cashiro's bubble silhouette: generous corners with one tight "tail" corner on
 * the sender's side (bottom-end for the user, bottom-start for the assistant).
 * Start/end based, so it mirrors in RTL.
 */
internal fun chatBubbleShape(isUser: Boolean): RoundedCornerShape {
    val radius = Spacing.lg
    val tail = Dimensions.CornerRadius.medium
    return if (isUser) {
        RoundedCornerShape(topStart = radius, topEnd = radius, bottomStart = radius, bottomEnd = tail)
    } else {
        RoundedCornerShape(topStart = radius, topEnd = radius, bottomStart = tail, bottomEnd = radius)
    }
}

/** One status line per request is picked from these while the model is thinking. */
internal val THINKING_LINES = listOf(
    R.string.chat_thinking_reading,
    R.string.chat_thinking_working,
    R.string.chat_thinking_checking,
    R.string.chat_thinking_crunching,
    R.string.chat_thinking_one_moment
)

// Keys for the list's non-message rows; message rows key on their saved id.
internal const val HERO_KEY = "chat-hero"
internal const val PENDING_KEY = "chat-pending-card"
internal const val REPLY_KEY = "chat-reply"

/** How long the model screen's owl is seen asleep before it wakes for LOADING. */
internal const val WAKE_DELAY_MS = 400L

/**
 * The hero shows on an empty chat: once the welcome has loaded (so history still loading
 * doesn't flash it), while nothing the user asked is in it and no request is running.
 */
internal fun showsHero(messages: List<ChatMessage>, isLoading: Boolean): Boolean =
    !isLoading && messages.isNotEmpty() && messages.none { it.isUser }

/**
 * The empty chat's owl: a tap pokes it, a drag has it look around, and while the user
 * types it watches the input below. Decorative: TalkBack skips it.
 */
@Composable
internal fun ChatHero(happy: Boolean, typedLength: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.lg),
        contentAlignment = Alignment.Center
    ) {
        Mascot(
            size = Dimensions.Icon.extraLarge,
            mood = if (happy) MascotMood.Happy else MascotMood.Calm,
            look = if (typedLength > 0) typingGaze(typedLength) else null,
            interactive = true,
            alive = true
        )
    }
}

/**
 * A chat message. The user's sits at the end in a `primaryContainer` bubble; the
 * assistant's is plain text on the page (Cashiro). Both carry the time and copy in a
 * quiet footer. The latest assistant reply has a [topic]: its mascot stands at the
 * reply's start, with "Saved" by the time for a confirmed Add. [reserveMascot] keeps
 * that space for a reply still on its way, so the saved one lands without moving.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatMessageItem(
    message: ChatMessage,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false,
    topic: ReplyTopic? = null,
    reserveMascot: Boolean = false,
    celebrating: Boolean = false,
    links: List<ReplyLink> = emptyList(),
    onOpenLink: (ReplyLink) -> Unit = {},
    onCopy: (ChatMessage) -> Unit = {},
) {
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val isUser = message.isUser
    val containerColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onBackground
    }
    val metaColor = contentColor.copy(alpha = Dimensions.Alpha.subtitle)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        if (!isUser) ReplyMascotSlot(visible = reserveMascot || topic != null, topic = topic, celebrating = celebrating)
        Surface(
            // Cashiro: the assistant's reply is plain text on the page, full width, with
            // no bubble; only the user's own message keeps its accent bubble.
            modifier = (if (isUser) Modifier.widthIn(max = ChatBubbleMaxWidth) else Modifier.fillMaxWidth())
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            color = containerColor,
            contentColor = contentColor,
            shape = if (isUser) chatBubbleShape(true) else androidx.compose.ui.graphics.RectangleShape,
        ) {
            Column(
                modifier = if (isUser) Modifier.padding(
                    start = Dimensions.Padding.card,
                    end = Dimensions.Padding.card,
                    top = Spacing.smd,
                    bottom = Spacing.xs,
                ) else Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            ) {
                Text(
                    // Amounts are baked into the stored text; mask them on screen only.
                    text = CurrencyFormatter.maskAmountsIn(message.message),
                    // Direction from the text itself: an English reply in the Arabic UI was laid
                    // out right to left, so ".Hi! I'm PennyWise AI" put the full stop first (#1057).
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    color = contentColor,
                )

                // The transactions behind the figures above, for this session only.
                if (links.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        links.forEach { link -> ChatLinkChip(link, onClick = { onOpenLink(link) }) }
                    }
                }

                Row(
                    // As tall while streaming as once settled, so the bubble
                    // doesn't jump when streaming ends and copy appears.
                    modifier = Modifier.heightIn(min = Dimensions.Icon.large),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    if (isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(Dimensions.Icon.tiny),
                            strokeWidth = Spacing.xxs,
                            color = contentColor,
                        )
                    }
                    Text(
                        text = timeFormat.format(Date(message.timestamp)),
                        style = MaterialTheme.typography.labelMedium,
                        color = metaColor,
                    )
                    if (topic?.saved == true) SavedBadge()
                    if (!isStreaming) {
                        IconButton(
                            onClick = { onCopy(message) },
                            modifier = Modifier.size(Dimensions.Icon.large),
                        ) {
                            Icon(
                                imageVector = Iconax.Copy,
                                contentDescription = stringResource(R.string.chat_copy_message),
                                modifier = Modifier.size(Dimensions.Icon.small),
                                tint = metaColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatLinkChip(link: ReplyLink, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onBackground
    AssistChip(
        onClick = onClick,
        // A long category wraps to two lines: room above and below so they don't touch the border.
        label = { Text(link.label, modifier = Modifier.padding(vertical = Spacing.xs)) },
        leadingIcon = {
            Icon(
                when (link) {
                    is ChatLink -> Icons.AutoMirrored.Filled.ReceiptLong
                    is PlanLink -> if (link.plan == PlanLink.Plan.BUDGETS) Icons.Default.Savings else Icons.Default.Event
                },
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize)
            )
        },
        shape = RoundedCornerShape(Dimensions.CornerRadius.extraLarge),
        colors = AssistChipDefaults.assistChipColors(
            containerColor = glassFill(MaterialTheme.colorScheme.surfaceContainerHigh, blurLive = false),
            labelColor = color,
            leadingIconContentColor = MaterialTheme.colorScheme.primary
        ),
        border = null
    )
}

/**
 * The space at a reply's start for its mascot. It closes toward the start when the reply
 * stops being the latest (a new request), so the bubble slides back instead of jumping.
 */
@Composable
private fun ReplyMascotSlot(visible: Boolean, topic: ReplyTopic?, celebrating: Boolean) {
    // The mascot leaves with the slot, not before it.
    var shown by remember { mutableStateOf(topic) }
    if (topic != null && topic != shown) shown = topic
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandHorizontally(motion.fastSpatialSpec(), expandFrom = Alignment.Start) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkHorizontally(motion.fastSpatialSpec(), shrinkTowards = Alignment.Start) + fadeOut(motion.fastEffectsSpec())
    ) {
        Row {
            Box(modifier = Modifier.size(Dimensions.Icon.large)) {
                shown?.let { ReplyMascot(it, celebrating) }
            }
            Spacer(modifier = Modifier.width(Spacing.sm))
        }
    }
}

/**
 * The reply's mascot fades in as the reply lands. It starts calm, so a happy reply's
 * mood arrives as a change and its hop plays; outside the beat after a save it is calm.
 */
@Composable
private fun ReplyMascot(topic: ReplyTopic, celebrating: Boolean) {
    val target = if (topic.mood == MascotMood.Happy && !celebrating) MascotMood.Calm else topic.mood
    var mood by remember { mutableStateOf(MascotMood.Calm) }
    LaunchedEffect(target) { mood = target }
    val appear = remember { MutableTransitionState(false) }.apply { targetState = true }
    AnimatedVisibility(visibleState = appear, enter = pwFadeIn()) {
        Mascot(size = Dimensions.Icon.large, shape = topic.shape, mood = mood, value = topic.value)
    }
}

/** "Saved" by a confirmed Add's time. Silent to TalkBack: the reply's own text says the same. */
@Composable
private fun SavedBadge() {
    val text = stringResource(R.string.chat_badge_saved)
    val appear = remember { MutableTransitionState(false) }.apply { targetState = true }
    AnimatedVisibility(visibleState = appear, enter = pwFadeIn()) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            maxLines = 1,
            modifier = Modifier
                .clearAndSetSemantics {}
                .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
        )
    }
}

/** The assistant's "thinking" row: the owl thinking, an optional status line, a slim indeterminate bar. */
@Composable
fun TypingIndicator(
    modifier: Modifier = Modifier,
    status: String? = null
) {
    val waitingDescription = stringResource(R.string.chat_waiting_for_response)
    val contentColor = MaterialTheme.colorScheme.onBackground
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.semantics { contentDescription = waitingDescription },
            color = Color.Transparent,
            contentColor = contentColor,
            shape = chatBubbleShape(isUser = false),
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = Spacing.xs,
                    vertical = Spacing.smd,
                ),
                horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The owl thinks while the reply is on its way; with animations removed it
                // holds a still thinking pose.
                Mascot(size = Dimensions.Icon.large, mood = MascotMood.Thinking)
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (status != null) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor
                        )
                    }
                    // Indeterminate: it shows activity without implying a completion percentage.
                    LinearProgressIndicator(
                        modifier = Modifier.size(width = Dimensions.Icon.avatarLarge, height = Spacing.xxs),
                        color = contentColor,
                        trackColor = contentColor.copy(alpha = Dimensions.Alpha.divider)
                    )
                }
            }
        }
    }
}

/**
 * M8: one-tap prompts the app handles itself, no model involved: only those that apply now
 * ([ChatViewModel.suggestions]). [onAsk] gets the question as the chip says it. Glass pills,
 * like Cashiro's suggestion chips.
 */
@Composable
internal fun QuickActionChips(
    suggestions: List<ChatSuggestion>,
    enabled: Boolean,
    onAsk: (QuickAction, String) -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = Dimensions.Padding.content, end = Dimensions.Padding.content, top = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        suggestions.forEach { suggestion ->
            val label = if (suggestion.overdue > 0) {
                pluralStringResource(R.plurals.chat_quick_bills_overdue, suggestion.overdue, suggestion.overdue)
            } else {
                suggestion.action.text(LocalContext.current)
            }
            ChatPromptChip(text = label, enabled = enabled, onClick = { onAsk(suggestion.action, label) })
        }
    }
}

/** A glass pill the user can tap to ask a quick question. */
@Composable
private fun ChatPromptChip(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(Dimensions.CornerRadius.extraLarge),
        color = glassFill(MaterialTheme.colorScheme.surfaceContainerHigh, blurLive = false),
        contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else Dimensions.Alpha.disabled),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            modifier = Modifier
                .heightIn(min = Dimensions.Component.minTouchTarget)
                .padding(horizontal = Spacing.md, vertical = Spacing.smd)
        )
    }
}

/**
 * Confirm card for a delete or update the AI proposed (#170). Nothing happens without
 * the tap. Adds are shown by [AddReviewCard].
 */
@Composable
internal fun PendingActionCard(
    action: PendingChatAction,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val own = { t: TransactionEntity -> CurrencyFormatter.formatCurrency(t.amount, t.currency) }
    val (title, headline, detail, button) = when (action) {
        is PendingChatAction.Add -> return
        is PendingChatAction.Delete -> {
            val t = action.transaction
            listOf(
                stringResource(R.string.chat_action_delete_title),
                "${own(t)} · ${t.merchantName}",
                "${categoryLabel(t.category)} · ${t.dateTime.toLocalDate()}",
                stringResource(R.string.chat_action_delete)
            )
        }
        is PendingChatAction.Update -> {
            val t = action.transaction
            val changes = listOfNotNull(
                action.newMerchant?.let { stringResource(R.string.chat_action_change_merchant, it) },
                action.newCategory?.let { stringResource(R.string.chat_action_change_category, categoryLabel(it)) }
            ).joinToString(", ")
            listOf(
                stringResource(R.string.chat_action_update_title),
                "${own(t)} · ${t.merchantName}",
                "${categoryLabel(t.category)} · ${t.dateTime.toLocalDate()}\n$changes",
                stringResource(R.string.chat_action_update)
            )
        }
    }
    val isDelete = action is PendingChatAction.Delete
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        // Same silhouette as the assistant's bubble: the proposal is part of its reply.
        shape = chatBubbleShape(isUser = false),
        tint = if (isDelete) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
    ) {
        val fg = if (isDelete) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = fg)
            Text(text = headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = fg)
            Text(text = detail, style = MaterialTheme.typography.bodySmall, color = fg)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(onClick = onDismiss, enabled = enabled, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.chat_cancel)) }
                Button(
                    onClick = onConfirm,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    colors = if (isDelete) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
                ) { Text(button) }
            }
        }
    }
}
