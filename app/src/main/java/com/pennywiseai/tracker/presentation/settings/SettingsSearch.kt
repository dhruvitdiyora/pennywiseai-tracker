package com.pennywiseai.tracker.presentation.settings

import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.Search
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import com.pennywiseai.tracker.navigation.Plan
import com.pennywiseai.tracker.ui.theme.red_dark
import com.pennywiseai.tracker.ui.theme.red_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.cyan_dark
import com.pennywiseai.tracker.ui.theme.cyan_light
import com.pennywiseai.tracker.ui.theme.green_dark
import com.pennywiseai.tracker.ui.theme.green_light
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.ui.theme.purple_dark
import com.pennywiseai.tracker.ui.theme.purple_light
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light
import com.pennywiseai.tracker.ui.theme.orange_dark
import com.pennywiseai.tracker.ui.theme.orange_light
import com.pennywiseai.tracker.ui.theme.pink_dark
import com.pennywiseai.tracker.ui.theme.pink_light
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import androidx.compose.material.icons.rounded.AccountBalance
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.CodeCircle
import com.pennywiseai.tracker.ui.icons.iconax.Padlock
import com.pennywiseai.tracker.ui.icons.iconax.DriverRefresh
import com.pennywiseai.tracker.ui.icons.iconax.ColorSwatch
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.AiCommentary
import com.pennywiseai.tracker.ui.icons.iconax.NotificationBing
import com.pennywiseai.tracker.ui.icons.iconax.MessageQuestion
import com.pennywiseai.tracker.ui.icons.iconax.DollarCircle
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavKey
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.navigation.Appearance
import com.pennywiseai.tracker.navigation.BackgroundAccess
import com.pennywiseai.tracker.navigation.WebSync
import com.pennywiseai.tracker.navigation.Trash
import com.pennywiseai.tracker.navigation.BottomNavItem
import com.pennywiseai.tracker.navigation.Categories
import com.pennywiseai.tracker.navigation.ExchangeRates
import com.pennywiseai.tracker.navigation.Faq
import com.pennywiseai.tracker.navigation.ImportStatement
import com.pennywiseai.tracker.navigation.LearnedCategories
import com.pennywiseai.tracker.navigation.Loans
import com.pennywiseai.tracker.navigation.SettingsAbout
import com.pennywiseai.tracker.navigation.SettingsDataPrivacy
import com.pennywiseai.tracker.navigation.SettingsProfiles
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import com.pennywiseai.tracker.navigation.RecurringTransactions
import com.pennywiseai.tracker.navigation.Reimbursements
import com.pennywiseai.tracker.navigation.Rules
import com.pennywiseai.tracker.navigation.SettingsPage
import com.pennywiseai.tracker.navigation.SettingsSection
import com.pennywiseai.tracker.navigation.SmsCheckup
import com.pennywiseai.tracker.navigation.TransactionGroups
import com.pennywiseai.tracker.navigation.UnrecognizedSms
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import java.text.Normalizer
import kotlin.math.abs
import com.pennywiseai.feature.learnedcategories.R as LearnedCategoriesR

/** A settings row's icon with its pastel pair, the same one its page carries on the Settings list. */
internal class SettingsTile(val icon: ImageVector, val container: Color, val content: Color)

/**
 * One thing Settings search can find: the row's own strings, the page it sits on
 * ([parent], null for a page itself) and where a tap goes.
 */
internal class SettingsSearchEntry(
    @StringRes val title: Int,
    @StringRes val subtitle: Int?,
    @StringRes val parent: Int?,
    val tile: SettingsTile,
    val target: NavKey,
    /** More words that find the row: synonyms, or rows on its page that only show once it is on. */
    val keywords: List<Int> = emptyList(),
)

private class SearchRow(
    @StringRes val title: Int,
    @StringRes val subtitle: Int? = null,
    val target: NavKey? = null,
    val keywords: List<Int> = emptyList(),
    /** False drops the row. Used when the page hides the control, so search never opens a page without it. */
    val visible: Boolean = true,
)

// ponytail: a hand-kept list of the rows on each page, since the pages declare their
// rows inline. A tap opens the row's page (or its own screen); scrolling to the row
// itself waits until someone misses it. A row that only shows once a switch above it
// is on (lock timeout, display currency, back up now) is a keyword of that switch, so
// the tap never lands on a page without it. AMOLED black is a keyword of Dark, because
// Light hides that switch. Blur effects is left out below Android 12, where Appearance
// hides it. SettingsSearchTest fails when a page gains a row this list neither holds
// nor skips. Left out: rows that hang on something elsewhere (main account needs an account,
// Mascot Playground developer mode), the support row, which differs by flavor, and the Help links, which leave the app.
internal fun settingsSearchIndex(sdkInt: Int = Build.VERSION.SDK_INT): List<SettingsSearchEntry> = buildList {
    fun page(title: Int, subtitle: Int?, tile: SettingsTile, target: NavKey, vararg rows: SearchRow) {
        add(SettingsSearchEntry(title, subtitle, null, tile, target))
        rows.filter { it.visible }.forEach {
            add(SettingsSearchEntry(it.title, it.subtitle, title, tile, it.target ?: target, it.keywords))
        }
    }
    fun section(title: Int, subtitle: Int, tile: SettingsTile, section: SettingsSection, vararg rows: SearchRow) =
        page(title, subtitle, tile, SettingsPage(section), *rows)

    page(R.string.settings_manage_accounts_title, R.string.settings_manage_accounts_subtitle, SettingsTile(Icons.Rounded.AccountBalance, pink_light, pink_dark), SettingsPage(SettingsSection.ACCOUNTS))
    page(R.string.settings_smart_rules_title, R.string.settings_smart_rules_subtitle, SettingsTile(Iconax.Magicpen, orange_light, orange_dark), Rules())
    page(
        R.string.settings_categories_title, R.string.settings_categories_subtitle, SettingsTile(Iconax.Category2, purple_light, purple_dark), Categories,
        SearchRow(LearnedCategoriesR.string.learned_categories_title, LearnedCategoriesR.string.learned_categories_subtitle, LearnedCategories),
    )
    page(R.string.profile_settings_title, R.string.profile_settings_subtitle, SettingsTile(Iconax.Profile2User, purple_light, purple_dark), SettingsProfiles)

    section(
        R.string.settings_tracking_title, R.string.settings_tracking_summary, SettingsTile(Iconax.Messages, orange_light, orange_dark), SettingsSection.TRACKING,
        SearchRow(R.string.sms_checkup_title, R.string.sms_checkup_settings_subtitle, SmsCheckup),
        SearchRow(R.string.settings_sms_scan_title),
        SearchRow(R.string.settings_unrecognized_sms_title, R.string.settings_unrecognized_sms_subtitle, UnrecognizedSms),
        SearchRow(R.string.settings_atm_cash_to_wallet_title, R.string.settings_atm_cash_to_wallet_subtitle),
        SearchRow(R.string.settings_notification_access_title),
        SearchRow(R.string.settings_hide_sms_alerts_title, R.string.settings_hide_sms_alerts_subtitle),
        SearchRow(R.string.settings_tracked_apps_title),
        SearchRow(R.string.background_access_title, R.string.background_access_settings_subtitle, BackgroundAccess),
    )
    section(
        R.string.settings_planning_title, R.string.settings_planning_summary, SettingsTile(Iconax.CalendarEdit, green_light, green_dark), SettingsSection.PLANNING,
        SearchRow(R.string.settings_budget_cycle_title),
        SearchRow(
            R.string.nav_plan, R.string.settings_plan_subtitle, Plan(),
            keywords = listOf(R.string.budgets_title, R.string.subscriptions_title, R.string.goals_section_title, R.string.challenges_title),
        ),
        SearchRow(R.string.settings_recurring_title, R.string.settings_recurring_subtitle, RecurringTransactions),
        SearchRow(R.string.settings_loans_title, R.string.settings_loans_subtitle, Loans),
        SearchRow(R.string.reimburse_screen_title, R.string.settings_reimbursements_subtitle, Reimbursements),
        SearchRow(R.string.settings_transaction_groups_title, R.string.settings_transaction_groups_subtitle, TransactionGroups),
    )
    section(
        R.string.settings_currency_formats_title, R.string.settings_currency_formats_subtitle, SettingsTile(Iconax.DollarCircle, cyan_light, cyan_dark), SettingsSection.CURRENCY,
        SearchRow(R.string.settings_default_currency_title, R.string.settings_default_currency_subtitle),
        SearchRow(
            R.string.settings_unified_currency_title, R.string.settings_unified_currency_subtitle,
            keywords = listOf(R.string.settings_display_currency_title),
        ),
        SearchRow(R.string.settings_exchange_rates_title, R.string.settings_exchange_rates_subtitle, ExchangeRates),
        SearchRow(R.string.settings_card_spend_as_expense_title, R.string.settings_card_spend_as_expense_subtitle),
        // FORMATS opens the same screen here, where these two sit.
        SearchRow(R.string.settings_number_format_title, R.string.settings_number_format_subtitle, SettingsPage(SettingsSection.FORMATS)),
        SearchRow(R.string.settings_date_format_title, R.string.settings_date_format_subtitle, SettingsPage(SettingsSection.FORMATS)),
    )
    page(
        R.string.settings_appearance_title, R.string.settings_appearance_subtitle, SettingsTile(Iconax.ColorSwatch, orange_light, orange_dark), Appearance,
        SearchRow(R.string.appearance_mode_light, keywords = listOf(R.string.settings_search_keywords_light)),
        SearchRow(
            R.string.appearance_mode_dark,
            keywords = listOf(
                R.string.settings_search_keywords_dark,
                // Light hides the switch, so these words open Dark, which is what shows it.
                R.string.appearance_amoled_title,
                R.string.appearance_amoled_subtitle,
            ),
        ),
        SearchRow(R.string.appearance_cover_section),
        SearchRow(R.string.appearance_fonts_section),
        SearchRow(R.string.appearance_navigation_section),
        // Its switches are named after the tabs, so "insights" finds where to hide that tab.
        SearchRow(
            R.string.appearance_bottom_bar_section,
            R.string.appearance_bottom_bar_subtitle,
            keywords = BottomNavItem.hideable.map { it.titleRes },
        ),
        // Same gate as AppearanceScreen: Build.VERSION_CODES.S (Android 12).
        SearchRow(
            R.string.appearance_blur_title,
            R.string.appearance_blur_subtitle,
            visible = sdkInt >= Build.VERSION_CODES.S,
        ),
        SearchRow(R.string.appearance_red_spending_title, R.string.appearance_red_spending_subtitle),
    )
    // A sheet on the Settings list itself; SettingsScreen shows it for this target.
    page(R.string.settings_language_title, null, SettingsTile(Icons.Rounded.Language, blue_light, blue_dark), LanguageChoice)
    section(
        R.string.settings_notifications_section, R.string.settings_notifications_summary, SettingsTile(Iconax.NotificationBing, indigo_light, indigo_dark), SettingsSection.NOTIFICATIONS,
        SearchRow(R.string.settings_daily_summary_title, R.string.settings_daily_summary_subtitle),
        SearchRow(R.string.settings_weekly_summary_title, R.string.settings_weekly_summary_subtitle),
        SearchRow(R.string.settings_budget_alerts_title),
        SearchRow(R.string.settings_notification_types_title, R.string.settings_notification_types_subtitle),
    )
    section(
        R.string.settings_privacy_security_title, R.string.settings_privacy_security_subtitle, SettingsTile(Iconax.Padlock, red_light, red_dark), SettingsSection.SECURITY,
        SearchRow(
            R.string.settings_app_lock_title,
            keywords = listOf(
                R.string.settings_lock_timeout_title,
                R.string.settings_hide_widget_amounts_title,
                R.string.settings_search_keywords_app_lock,
            ),
        ),
        SearchRow(R.string.settings_shake_to_hide_title, R.string.settings_shake_to_hide_subtitle),
        SearchRow(R.string.settings_contacts_vpa_title, R.string.settings_contacts_vpa_subtitle),
        SearchRow(R.string.settings_upi_title, R.string.settings_upi_subtitle),
        SearchRow(R.string.data_privacy_title, R.string.data_privacy_settings_subtitle, SettingsDataPrivacy),
    )
    section(
        R.string.settings_backup_import_title, R.string.settings_backup_import_subtitle, SettingsTile(Iconax.DriverRefresh, blue_light, blue_dark), SettingsSection.DATA,
        SearchRow(R.string.settings_export_data_title, R.string.settings_export_data_subtitle),
        SearchRow(R.string.settings_export_encrypted_title, R.string.settings_export_encrypted_subtitle),
        SearchRow(R.string.settings_export_include_receipts_title, R.string.settings_export_include_receipts_subtitle),
        SearchRow(R.string.settings_export_csv_title, R.string.settings_export_csv_subtitle),
        SearchRow(R.string.settings_import_data_title, R.string.settings_import_data_subtitle),
        SearchRow(
            R.string.settings_folder_backup_title,
            keywords = listOf(
                R.string.settings_backup_now_title,
                R.string.settings_folder_backup_include_receipts_title,
                R.string.settings_folder_backup_encrypt_title,
                R.string.settings_change_backup_folder_title,
            ),
        ),
        SearchRow(R.string.settings_import_statement_title, R.string.settings_import_statement_subtitle, ImportStatement),
        SearchRow(R.string.cloud_backup_title, R.string.cloud_backup_entry_subtitle),
        SearchRow(R.string.web_sync_title, R.string.web_sync_entry_subtitle, WebSync),
        SearchRow(R.string.settings_import_csv_title, R.string.settings_import_csv_subtitle),
        SearchRow(R.string.trash_title, R.string.trash_settings_subtitle, Trash),
        SearchRow(R.string.settings_delete_all_title, R.string.settings_delete_all_subtitle),
    )
    section(
        R.string.settings_ai_section, R.string.settings_ai_summary, SettingsTile(Iconax.AiCommentary, purple_light, purple_dark), SettingsSection.AI,
        SearchRow(R.string.settings_ai_chat_title),
        SearchRow(R.string.ai_access_settings_title),
    )
    section(
        R.string.settings_developer_section, R.string.settings_developer_summary, SettingsTile(Iconax.CodeCircle, grey_light, grey_dark), SettingsSection.DEVELOPER,
        SearchRow(R.string.settings_webhooks_title),
        SearchRow(R.string.settings_developer_mode_title, R.string.settings_developer_mode_subtitle),
    )
    page(R.string.settings_help_faq_title, R.string.settings_help_faq_subtitle, SettingsTile(Iconax.MessageQuestion, teal_light, teal_dark), Faq)
    page(R.string.about_title, R.string.about_settings_subtitle, SettingsTile(Icons.Rounded.Info, indigo_light, indigo_dark), SettingsAbout)
}

/** The app language sheet, which is not a page of its own. */
internal data object LanguageChoice : NavKey

private val marks = Regex("\\p{Mn}+")
private val punctuation = Regex("\\p{P}+")
private val whitespace = Regex("\\s+")

/**
 * Text as search compares it: lower case, without punctuation ("check-up" finds
 * "checkup"), accents or Arabic vowel marks
 * (NFD also splits the hamza off أ/إ/آ), with ى/ة folded to ي/ه and no tatweel.
 * ponytail: drops every combining mark, which loosens matching a little in scripts
 * that write vowels as marks (Devanagari, Thai); per-script folding if that bites.
 */
internal fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(marks, "")
        .replace(punctuation, "")
        .replace(whitespace, " ")
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace("ـ", "")
        .lowercase()
        .trim()

internal fun searchWords(query: String): List<String> = normalizeForSearch(query).split(' ').filter { it.isNotEmpty() }

/**
 * The items holding every word of [query] somewhere in their [fields] (title first,
 * then the rest by weight), best first: the exact title, a title starting with the
 * query, then by how well each word matched. A word starting a word beats one inside
 * a word ("curr" puts Currency above Recurring), and an earlier field beats a later
 * one. List order breaks ties. Only when nothing matches as typed, words may match
 * a whole word with a typo or two ([typoBudget]), so "bakup" finds Backup but
 * "date" doesn't also list "Data". [fields] come [normalizeForSearch]ed, once per
 * item, not on every keystroke.
 */
internal fun <T> List<T>.matchingSearch(query: String, fields: (T) -> List<String>): List<T> {
    val words = searchWords(query)
    if (words.isEmpty()) return emptyList()
    val items = map { it to fields(it) }
    return items.ranked(words, typos = false).ifEmpty { items.ranked(words, typos = true) }
}

private fun <T> List<Pair<T, List<String>>>.ranked(words: List<String>, typos: Boolean): List<T> {
    val needle = words.joinToString(" ")
    return mapNotNull { (item, texts) ->
        val cost = words.sumOf { word -> wordCost(word, texts, typos) ?: return@mapNotNull null }
        val title = texts.first()
        item to when {
            title == needle -> -2
            title.startsWith(needle) -> -1
            else -> cost
        }
    }.sortedBy { it.second }.map { it.first }
}

/** How well [word] matches its best field in [texts]; null when it is in none. */
private fun wordCost(word: String, texts: List<String>, typos: Boolean): Int? {
    val exact = texts.indices.mapNotNull { i ->
        when {
            texts[i].startsWith(word) || " $word" in texts[i] -> i
            word in texts[i] -> texts.size + i
            else -> null
        }
    }.minOrNull()
    if (exact != null || !typos) return exact
    return texts.indexOfFirst { typoMatches(word, it) }.takeIf { it >= 0 }?.let { 2 * texts.size + it }
}

/**
 * Whether a result should show its own [subtitle] rather than its page: some query
 * word matched there and not in the [title]. All text normalized. A word in none of
 * the result's [fields] as typed matched with a typo, so it counts its typo matches;
 * any other word counts only as typed, so "spent" in a subtitle isn't hidden by a
 * title that says "spend".
 */
internal fun showsOwnSubtitle(words: List<String>, title: String, subtitle: String, fields: List<String>) = words.any { word ->
    fun String.has(word: String) = if (fields.any { word in it }) word in this else word in this || typoMatches(word, this)
    !title.has(word) && subtitle.has(word)
}

private fun typoMatches(word: String, text: String): Boolean {
    val budget = typoBudget(word)
    // Lengths further apart than the budget can't be within it, so they skip the matrix
    // (a pasted wall of text stays cheap).
    return budget > 0 && text.split(' ').any { abs(it.length - word.length) <= budget && typoDistance(word, it) <= budget }
}

/**
 * Typos a query word may have, by its letters not counting the Arabic article: none
 * under 5, as short words would match too much ("food" would find "fold", "الاسم"
 * every "الا…"), 1 up to 7, 2 from 8.
 */
private fun typoBudget(word: String): Int {
    val letters = if (word.startsWith("ال")) word.length - 2 else word.length
    return when {
        letters < 5 -> 0
        letters <= 7 -> 1
        else -> 2
    }
}

/**
 * Fewest edits (insert, delete, replace, swap two neighbours) turning [word] into the
 * whole [token]. Not a start of it: there the slack picks a different, longer word
 * ("cloud" finds "Claude", "reset" finds "Restore"), and a wrong row is worse than none.
 */
private fun typoDistance(word: String, token: String): Int {
    val d = Array(word.length + 1) { i -> IntArray(token.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
    for (i in 1..word.length) {
        for (j in 1..token.length) {
            val replace = if (word[i - 1] == token[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + replace)
            if (i > 1 && j > 1 && word[i - 1] == token[j - 2] && word[i - 2] == token[j - 1]) {
                d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
            }
        }
    }
    return d[word.length][token.length]
}

/**
 * The hub's search field, in place of the bar's title. [focus] requests focus when the
 * field is created (just opened, or recreated by rotation while it was focused), so
 * coming back from a result doesn't pop the keyboard over the list. [onFocusChange]
 * reports later focus, including a tap on the field after that. [focusRequester] is the
 * caller's, so Clear can focus the field again.
 */
@Composable
internal fun SettingsSearchField(
    state: TextFieldState,
    focus: Boolean,
    onFocusChange: (Boolean) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    // Attaching reports unfocused before the open or rotation request lands.
    // Ignore that, or it clears the saved focus and the next rotation leaves the keyboard down.
    var gainedFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (focus) focusRequester.requestFocus() }
    // The placeholder goes once there is text, so TalkBack gets the label from here.
    val label = stringResource(R.string.settings_search)
    BasicTextField(
        state = state,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            // hasFocus, not isFocused: the field's inner editor is the focused child.
            .onFocusChanged { focusState ->
                if (focusState.hasFocus) gainedFocus = true
                if (gainedFocus) onFocusChange(focusState.hasFocus)
            }
            .semantics { contentDescription = label },
        decorator = { innerTextField ->
            Box {
                if (state.text.isEmpty()) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                innerTextField()
            }
        },
    )
}

/** The top bar while searching: back, then the field in the app's rounded search pill. */
@Composable
internal fun SettingsSearchBar(
    state: TextFieldState,
    focus: Boolean,
    onFocusChange: (Boolean) -> Unit,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsBackButton(onClick = onClose, contentDescription = stringResource(R.string.settings_back))
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Dimensions.Component.minTouchTarget)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(start = Spacing.md, end = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Iconax.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.inline),
            )
            SettingsSearchField(state, focus, onFocusChange, focusRequester, Modifier.weight(1f))
            if (state.text.isNotEmpty()) {
                IconButton(onClick = {
                    state.clearText()
                    // After Back from a result or a config change the field isn't focused.
                    focusRequester.requestFocus()
                }) {
                    Icon(
                        Iconax.CloseCircle,
                        contentDescription = stringResource(R.string.txn_list_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                    )
                }
            }
        }
    }
}

/**
 * What search compares for this entry, best field first: title, subtitle, keywords,
 * page name, each [normalizeForSearch]ed. [string] resolves a string resource.
 */
internal fun SettingsSearchEntry.searchFields(string: (Int) -> String): List<String> = listOf(
    string(title),
    subtitle?.let(string).orEmpty(),
    keywords.joinToString(" ") { string(it) },
    parent?.let(string).orEmpty(),
).map(::normalizeForSearch)

private class ResolvedEntry(
    val entry: SettingsSearchEntry,
    val title: String,
    val subtitle: String?,
    val parent: String?,
    /** [searchFields], resolved and normalized once with the index. */
    val fields: List<String>,
)

/**
 * What matches [query], each row naming the page it lives on, or its own subtitle
 * when that is where a word matched. Counts are announced to TalkBack as they change.
 */
@Composable
internal fun SettingsSearchResults(query: String, contentPadding: PaddingValues, onNavigate: (NavKey) -> Unit) {
    val resources = LocalResources.current
    val resolved = remember(resources) {
        settingsSearchIndex().map { entry ->
            ResolvedEntry(
                entry,
                title = resources.getString(entry.title),
                subtitle = entry.subtitle?.let(resources::getString),
                parent = entry.parent?.let(resources::getString),
                fields = entry.searchFields(resources::getString),
            )
        }
    }
    val results = remember(resolved, query) { resolved.matchingSearch(query) { it.fields } }
    val words = remember(query) { searchWords(query) }
    // Not keyed by query: a new state per keystroke has no earlier positions, so
    // animateItem() never runs. A new query scrolls to the top instead, so its count (the
    // first item, a live region) is composed and announced. Only a new one: Back from a
    // result restores the same query and keeps the place.
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    var scrolledFor by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != scrolledFor) {
            scrolledFor = query
            listState.scrollToItem(0)
        }
    }

    if (results.isEmpty()) {
        Text(
            text = stringResource(R.string.settings_search_empty, query.trim()),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(Dimensions.Padding.content)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
        state = listState,
    ) {
        item(key = "count") {
            Text(
                text = pluralStringResource(R.plurals.settings_search_results, results.size, results.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = Spacing.md)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        itemsIndexed(results, key = { _, it -> "${it.entry.title}/${it.entry.target}" }) { index, result ->
            val matchedSubtitle = result.subtitle != null &&
                showsOwnSubtitle(words, result.fields[0], result.fields[1], result.fields)
            SettingsNavItem(
                icon = result.entry.tile.icon,
                iconBgColor = result.entry.tile.container,
                iconTint = result.entry.tile.content,
                title = result.title,
                subtitle = if (matchedSubtitle) result.subtitle else result.parent ?: result.subtitle.orEmpty(),
                onClick = { onNavigate(result.entry.target) },
                position = ListItemPosition.from(index, results.size),
                // Rows slide into place as the query narrows instead of jumping.
                modifier = Modifier.animateItem(),
            )
        }
    }
}
