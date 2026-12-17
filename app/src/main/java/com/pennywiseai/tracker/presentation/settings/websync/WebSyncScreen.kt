package com.pennywiseai.tracker.presentation.settings.websync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.sync.PhoneDataKind
import com.pennywiseai.tracker.data.sync.SyncEngine
import com.pennywiseai.tracker.data.sync.SyncPairingInput
import com.pennywiseai.tracker.data.sync.SyncSignIn
import com.pennywiseai.tracker.data.sync.TakeoverInfo
import com.pennywiseai.tracker.data.sync.WebSyncStatus
import com.pennywiseai.tracker.presentation.settings.GlassGroupedColumn
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Eye
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.presentation.settings.SettingsNavItem
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Link
import com.pennywiseai.tracker.ui.icons.iconax.Logout
import com.pennywiseai.tracker.ui.icons.iconax.Mobile
import com.pennywiseai.tracker.ui.icons.iconax.SecuritySafe
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.icons.iconax.Unlink
import com.pennywiseai.tracker.ui.icons.iconax.User
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.purple_dark
import com.pennywiseai.tracker.ui.theme.purple_light
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.utils.AppDates
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId

/** The card being filled in keeps what was typed when a message comes in above it. */
private const val FORM_KEY = "form"

@Composable
fun WebSyncScreen(
    onNavigateBack: () -> Unit,
    onOpenHistory: () -> Unit = {},
    viewModel: WebSyncViewModel = hiltViewModel(),
) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val site by viewModel.site.collectAsStateWithLifecycle()
    val takeover by viewModel.takeover.collectAsStateWithLifecycle()
    // Credential Manager shows Google's account sheet over this Activity.
    val activity = LocalContext.current
    // A confirmation passes; an error stays until the next try.
    LaunchedEffect(form.message) {
        if (form.message != null && !form.messageIsError) {
            delay(6_000)
            viewModel.clearMessage()
        }
    }
    WebSyncScreenContent(
        status = status,
        running = running,
        form = form,
        site = site,
        googleAvailable = viewModel.googleAvailable,
        defaultDeviceName = viewModel.defaultDeviceName,
        onNavigateBack = onNavigateBack,
        onCheckSite = viewModel::checkSite,
        onChangeSite = viewModel::changeSite,
        onSignIn = viewModel::signIn,
        onGoogle = { name -> viewModel.signInWithGoogle(activity, name) },
        onPair = viewModel::pair,
        onSyncNow = viewModel::syncNow,
        onUnpair = viewModel::unpair,
        onOpenHistory = onOpenHistory,
        takeover = takeover,
        onConfirmTakeover = viewModel::confirmTakeover,
        onCancelTakeover = viewModel::cancelTakeover,
        onUseThisPhone = viewModel::useThisPhone,
        onDismissReplaceNote = viewModel::dismissReplaceNote,
    )
}

/** The screen without its view model, for previews and screenshot tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebSyncScreenContent(
    status: WebSyncStatus,
    running: Boolean,
    form: WebSyncFormState,
    site: WebSyncSite?,
    googleAvailable: Boolean,
    defaultDeviceName: String,
    onNavigateBack: () -> Unit,
    onCheckSite: (url: String) -> Unit,
    onChangeSite: () -> Unit,
    onSignIn: (email: String, password: String, deviceName: String) -> Unit,
    onGoogle: (deviceName: String) -> Unit,
    onPair: (url: String, code: String, deviceName: String) -> Unit,
    onSyncNow: () -> Unit,
    onUnpair: () -> Unit,
    /** The website's change history, with Undo; shown while signed in. */
    onOpenHistory: (() -> Unit)? = null,
    /** Another phone is signed in, or this phone's data would be replaced: the sheet asks first. */
    takeover: TakeoverInfo? = null,
    onConfirmTakeover: () -> Unit = {},
    onCancelTakeover: () -> Unit = {},
    /** "Use this phone instead", with the website this phone used. */
    onUseThisPhone: (url: String) -> Unit = {},
    onDismissReplaceNote: () -> Unit = {},
) {
    var confirmUnpair by remember { mutableStateOf(false) }
    // The pairing code stays as the fallback (and the only way to sites from before sign-in).
    var useCode by rememberSaveable { mutableStateOf(false) }
    // The address "Change" was pressed on: it comes back filled in, to edit.
    var changedFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val changeSite = {
        changedFrom = site?.url
        onChangeSite()
    }
    val signedIn = status.signInMethod == SyncSignIn.PASSWORD || status.signInMethod == SyncSignIn.GOOGLE
    PennyWiseScaffold(
        revealAmountsAction = false, // shows no amounts
        title = stringResource(R.string.web_sync_title),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.web_sync_back),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.smd),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                top = padding.calculateTopPadding() + Spacing.md,
                bottom = padding.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding,
            ),
        ) {
            if (!status.paired) item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        stringResource(R.string.web_sync_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.web_sync_one_phone),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            form.message?.let { message ->
                item {
                    NoticeCard(
                        icon = if (form.messageIsError) Iconax.Danger else Iconax.Information,
                        title = stringResource(message),
                        tone = if (form.messageIsError) NoticeTone.Error else NoticeTone.Info,
                    )
                }
            }
            if (status.paired) {
                if (status.replacing) {
                    item { ReplacingCard(status, running) }
                } else if (status.replaceDone) {
                    item {
                        NoticeCard(
                            icon = Iconax.Information,
                            title = stringResource(R.string.web_sync_replaced_title),
                            body = replacedNote(status),
                            tone = NoticeTone.Info,
                            onDismiss = onDismissReplaceNote,
                            dismissContentDescription = stringResource(R.string.web_sync_replaced_dismiss),
                        )
                    }
                }
                item {
                    PairedCard(status, running, signedIn, busy = form.busy, onSyncNow = onSyncNow, onUnpair = { confirmUnpair = true })
                }
                onOpenHistory?.let { open ->
                    item {
                        SettingsNavItem(
                            icon = Iconax.History,
                            iconBgColor = blue_light,
                            iconTint = blue_dark,
                            title = stringResource(R.string.history_title),
                            subtitle = stringResource(R.string.history_entry_subtitle),
                            onClick = open,
                            position = ListItemPosition.Single,
                        )
                    }
                }
            } else {
                val movedTo = status.replacedBy
                if (status.revoked && movedTo != null) {
                    item {
                        NoticeCard(
                            icon = Iconax.Mobile,
                            title = if (movedTo.isEmpty()) {
                                stringResource(R.string.web_sync_moved_title_unnamed)
                            } else {
                                stringResource(R.string.web_sync_moved_title, movedTo)
                            },
                            body = stringResource(R.string.web_sync_moved_body),
                            tone = NoticeTone.Info,
                            actionLabel = stringResource(R.string.web_sync_use_this_phone).takeIf { site == null && !useCode },
                            onAction = status.serverUrl?.let { url -> { onUseThisPhone(url) } }?.takeIf { site == null && !useCode },
                        )
                    }
                } else if (status.revoked) {
                    item {
                        NoticeCard(
                            icon = Iconax.Danger,
                            title = stringResource(R.string.web_sync_revoked_title),
                            body = stringResource(R.string.web_sync_revoked_body),
                            tone = NoticeTone.Error,
                        )
                    }
                }
                when {
                    useCode || site?.codeOnly == true -> item(key = FORM_KEY) {
                        PairCard(
                            initialUrl = site?.url ?: status.serverUrl.orEmpty(),
                            defaultDeviceName = status.deviceName ?: defaultDeviceName,
                            busy = form.busy,
                            codeOnlySite = site?.codeOnly == true,
                            onPair = onPair,
                            onBack = {
                                useCode = false
                                if (site?.codeOnly == true) changeSite()
                            },
                        )
                    }
                    site == null -> item(key = FORM_KEY) {
                        SiteCard(
                            initialUrl = changedFrom ?: status.serverUrl.orEmpty(),
                            busy = form.busy,
                            onContinue = {
                                changedFrom = null
                                onCheckSite(it)
                            },
                            onUseCode = { useCode = true },
                        )
                    }
                    else -> item(key = FORM_KEY) {
                        SignInCard(
                            site = site,
                            googleAvailable = googleAvailable,
                            defaultDeviceName = status.deviceName ?: defaultDeviceName,
                            busy = form.busy,
                            wrongPassword = form.message == R.string.web_sync_error_wrong_password,
                            onChangeSite = changeSite,
                            onSignIn = onSignIn,
                            onGoogle = onGoogle,
                            onUseCode = { useCode = true },
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Icon(
                        Iconax.SecuritySafe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.inline),
                    )
                    Text(
                        stringResource(R.string.web_sync_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    takeover?.let { info ->
        PennyWiseBottomSheet(
            onDismissRequest = { if (!form.busy) onCancelTakeover() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            TakeoverSheetContent(info, busy = form.busy, onContinue = onConfirmTakeover, onCancel = onCancelTakeover)
        }
    }

    if (confirmUnpair) {
        PennyWiseConfirmDialog(
            title = stringResource(if (signedIn) R.string.web_sync_sign_out_title else R.string.web_sync_unpair_title),
            message = stringResource(if (signedIn) R.string.web_sync_sign_out_body else R.string.web_sync_unpair_body),
            confirmLabel = stringResource(if (signedIn) R.string.web_sync_sign_out else R.string.web_sync_unpair),
            onConfirm = { confirmUnpair = false; onUnpair() },
            dismissLabel = stringResource(android.R.string.cancel),
            onDismiss = { confirmUnpair = false },
            icon = if (signedIn) Iconax.Logout else Iconax.Unlink,
            destructive = true,
        )
    }
}

/**
 * The sheet before a sign-in moves the account here (docs/sync-protocol.md, "One phone"): which
 * phone is signed in and when it last synced, that it is signed out and keeps its copy, and what
 * happens to this phone's own data. Continue or Cancel; Cancel changes nothing anywhere.
 */
@Composable
fun TakeoverSheetContent(info: TakeoverInfo, busy: Boolean, onContinue: () -> Unit, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        BlockHeader(Iconax.Mobile, blue_light, blue_dark, stringResource(R.string.web_sync_takeover_title))
        val para: @Composable (String) -> Unit = { Text(it, style = MaterialTheme.typography.bodyMedium) }
        info.otherPhone?.let { name ->
            val synced = info.otherLastSyncedAt?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(AppDates.dateTimeFormatter())
            }
            para(
                when {
                    name.isEmpty() -> stringResource(R.string.web_sync_takeover_other_unnamed)
                    synced != null -> stringResource(R.string.web_sync_takeover_other_synced, name, synced)
                    else -> stringResource(R.string.web_sync_takeover_other, name)
                },
            )
            if (info.morePhones > 0) para(pluralStringResource(R.plurals.web_sync_takeover_more, info.morePhones, info.morePhones))
            para(stringResource(R.string.web_sync_takeover_sign_out))
        }
        // No other phone named: say why this phone takes the account's data rather than matching with it.
        if (info.otherPhone == null && info.takesAccountData) {
            para(stringResource(if (info.foreignImport) R.string.web_sync_takeover_no_phone_import else R.string.web_sync_takeover_no_phone))
        }
        if (info.takesAccountData) {
            para(pluralStringResource(R.plurals.web_sync_takeover_account, info.accountTransactions, count(info.accountTransactions)))
        } else {
            para(stringResource(R.string.web_sync_takeover_merge))
        }
        if (info.replacesPhoneData) {
            if (info.phoneTransactions > 0 || info.phoneOther.isEmpty()) {
                para(pluralStringResource(R.plurals.web_sync_takeover_replace, info.phoneTransactions, count(info.phoneTransactions)))
            } else {
                para(stringResource(R.string.web_sync_takeover_replace_other, kindsText(info.phoneOther)))
            }
        }
        Button(onClick = onContinue, enabled = !busy, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
            BusyMark(busy)
            Text(stringResource(if (busy && info.replacesPhoneData) R.string.web_sync_takeover_saving else R.string.web_sync_takeover_continue))
        }
        TextButton(onClick = onCancel, enabled = !busy, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(android.R.string.cancel))
        }
    }
}

/**
 * The note once the replace is done: where the backup went (its path breakable at slashes and
 * underscores, so a long file name wraps between its parts), that the file is unprotected, and the
 * rows that couldn't come over.
 */
@Composable
private fun replacedNote(status: WebSyncStatus): String = listOfNotNull(
    status.backupLocation?.let { stringResource(R.string.web_sync_replaced_backup, breakablePath(it)) }
        ?: stringResource(R.string.web_sync_replaced_no_backup),
    status.backupLocation?.let { stringResource(R.string.web_sync_replaced_backup_warning) },
    status.replaceSkipped.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.web_sync_replaced_skipped, it, count(it)) },
).joinToString("\n\n")

/** [path] with a zero-width space after each `/` and `_` and before the extension: places a line may break. */
internal fun breakablePath(path: String): String = buildString {
    val dot = path.lastIndexOf('.').takeIf { it > path.lastIndexOf('/') } ?: -1
    path.forEachIndexed { i, ch ->
        if (i == dot) append('\u200B')
        append(ch)
        if (ch == '/' || ch == '_') append('\u200B')
    }
}

/** A count with the reader's digit grouping: 1,240. */
internal fun count(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** The kinds of data a phone holds besides transactions, as the sheet lists them. */
@Composable
private fun kindsText(kinds: Set<PhoneDataKind>): String = kinds.sorted().map {
    stringResource(
        when (it) {
            PhoneDataKind.ACCOUNTS -> R.string.web_sync_kind_accounts
            PhoneDataKind.LOANS -> R.string.web_sync_kind_loans
            PhoneDataKind.PEOPLE -> R.string.web_sync_kind_people
            PhoneDataKind.BUDGETS -> R.string.web_sync_kind_budgets
            PhoneDataKind.GOALS -> R.string.web_sync_kind_goals
            PhoneDataKind.CATEGORIES -> R.string.web_sync_kind_categories
            PhoneDataKind.TRASH -> R.string.web_sync_kind_trash
            PhoneDataKind.OTHER -> R.string.web_sync_kind_other
        },
    )
}.joinToString(", ")

/** While this phone takes the account's data: how far the download is, or that it waits for the website. */
@Composable
private fun ReplacingCard(status: WebSyncStatus, running: Boolean) {
    GlassGroupedColumn(position = ListItemPosition.Single) {
        BlockHeader(Iconax.Sync, teal_light, teal_dark, stringResource(R.string.web_sync_replacing_title))
        Text(stringResource(R.string.web_sync_replacing_body), style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val waiting = !running && status.lastError != null
            if (!waiting) BusyMark(true)
            Text(
                when {
                    waiting -> replacingStopped(status.lastError.orEmpty())
                    status.replaceProgress != null ->
                        pluralStringResource(R.plurals.web_sync_replacing_progress, status.replaceProgress, count(status.replaceProgress))
                    else -> stringResource(R.string.web_sync_syncing)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Step 1: the website's address. The app then reads which sign-ins it offers. */
@Composable
private fun SiteCard(initialUrl: String, busy: Boolean, onContinue: (String) -> Unit, onUseCode: () -> Unit) {
    var url by rememberSaveable { mutableStateOf(initialUrl) }
    GlassGroupedColumn(position = ListItemPosition.Single) {
        BlockHeader(Iconax.Link, blue_light, blue_dark, stringResource(R.string.web_sync_site_title))
        Text(stringResource(R.string.web_sync_site_steps), style = MaterialTheme.typography.bodyMedium)
        Field(url, { url = it }, stringResource(R.string.web_sync_url_label), KeyboardType.Uri, ltr = true, imeAction = ImeAction.Go)
        Button(
            onClick = { onContinue(url) },
            enabled = !busy && url.isNotBlank(),
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BusyMark(busy)
            Text(stringResource(R.string.web_sync_continue))
        }
        TextButton(onClick = onUseCode, enabled = !busy, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.web_sync_use_code))
        }
    }
}

/** Step 2: Google (when the site and this build have it), or email and password. */
@Composable
private fun SignInCard(
    site: WebSyncSite,
    googleAvailable: Boolean,
    defaultDeviceName: String,
    busy: Boolean,
    wrongPassword: Boolean,
    onChangeSite: () -> Unit,
    onSignIn: (String, String, String) -> Unit,
    onGoogle: (String) -> Unit,
    onUseCode: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf("") }
    // Never saved across process death: a password stays in memory only while typed.
    var password by remember { mutableStateOf("") }
    LaunchedEffect(wrongPassword) { if (wrongPassword) password = "" }
    var showPassword by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(defaultDeviceName) }
    val google = site.googleClientId != null && googleAvailable
    GlassGroupedColumn(position = ListItemPosition.Single) {
        BlockHeader(Iconax.User, purple_light, purple_dark, stringResource(R.string.web_sync_sign_in_title))
        Row(verticalAlignment = Alignment.CenterVertically) {
            InfoLine(stringResource(R.string.web_sync_server), site.url, ltr = true, modifier = Modifier.weight(1f))
            TextButton(onClick = onChangeSite, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.web_sync_change_site))
            }
        }
        Text(stringResource(R.string.web_sync_sign_in_steps), style = MaterialTheme.typography.bodyMedium)
        if (google) {
            Button(
                onClick = { onGoogle(name) },
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BusyMark(busy)
                Text(stringResource(R.string.web_sync_google))
            }
        } else if (site.googleClientId != null) {
            Text(
                stringResource(R.string.web_sync_google_not_in_build),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (site.password) {
            if (google) OrDivider()
            Field(email, { email = it }, stringResource(R.string.web_sync_email_label), KeyboardType.Email, ltr = true)
            Field(
                password,
                { password = it },
                stringResource(R.string.web_sync_password_label),
                KeyboardType.Password,
                ltr = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Iconax.EyeSlash else Iconax.Eye,
                            contentDescription = stringResource(
                                if (showPassword) R.string.web_sync_hide_password else R.string.web_sync_show_password,
                            ),
                        )
                    }
                },
            )
        }
        Field(name, { name = it }, stringResource(R.string.web_sync_name_label), KeyboardType.Text, imeAction = ImeAction.Done)
        if (site.password) {
            val emailButton: @Composable () -> Unit = {
                if (!google) BusyMark(busy)
                Text(stringResource(R.string.web_sync_sign_in))
            }
            val enabled = !busy && email.isNotBlank() && password.isNotEmpty()
            val onClick = { onSignIn(email, password, name) }
            if (google) {
                FilledTonalButton(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                    emailButton()
                }
            } else {
                Button(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                    emailButton()
                }
            }
        }
        TextButton(onClick = onUseCode, enabled = !busy, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.web_sync_use_code))
        }
    }
}

/** The fallback: a code made on the website (Settings → Phones → Pair a phone). */
@Composable
private fun PairCard(
    initialUrl: String,
    defaultDeviceName: String,
    busy: Boolean,
    codeOnlySite: Boolean,
    onPair: (String, String, String) -> Unit,
    onBack: () -> Unit,
) {
    var url by rememberSaveable { mutableStateOf(initialUrl) }
    var code by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(defaultDeviceName) }
    GlassGroupedColumn(position = ListItemPosition.Single) {
        BlockHeader(Iconax.Link, blue_light, blue_dark, stringResource(R.string.web_sync_pair_title))
        if (codeOnlySite) {
            Text(
                stringResource(R.string.web_sync_code_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(stringResource(R.string.web_sync_pair_steps), style = MaterialTheme.typography.bodyMedium)
        Field(url, { url = it }, stringResource(R.string.web_sync_url_label), KeyboardType.Uri, ltr = true)
        Field(
            code,
            { typed ->
                // The site's QR text pasted here fills both fields.
                val qr = SyncPairingInput.qr(typed)
                if (qr != null) {
                    url = qr.first
                    code = qr.second
                } else {
                    code = typed
                }
            },
            stringResource(R.string.web_sync_code_label),
            KeyboardType.Ascii,
            ltr = true,
            monospace = true,
            capitalization = KeyboardCapitalization.Characters,
        )
        Field(name, { name = it }, stringResource(R.string.web_sync_name_label), KeyboardType.Text, imeAction = ImeAction.Done)
        Button(
            onClick = { onPair(url, code, name) },
            enabled = !busy && url.isNotBlank() && code.isNotBlank(),
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            BusyMark(busy)
            Text(stringResource(R.string.web_sync_pair))
        }
        TextButton(onClick = onBack, enabled = !busy, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(if (codeOnlySite) R.string.web_sync_change_site else R.string.web_sync_back_to_sign_in))
        }
    }
}

@Composable
private fun PairedCard(
    status: WebSyncStatus,
    running: Boolean,
    signedIn: Boolean,
    busy: Boolean,
    onSyncNow: () -> Unit,
    onUnpair: () -> Unit,
) {
    GlassGroupedColumn(position = ListItemPosition.Single) {
        BlockHeader(
            Iconax.Sync,
            teal_light,
            teal_dark,
            stringResource(if (signedIn) R.string.web_sync_signed_in_title else R.string.web_sync_status_title),
        )
        InfoLine(stringResource(R.string.web_sync_server), status.serverUrl.orEmpty(), ltr = true)
        status.accountEmail?.let { InfoLine(stringResource(R.string.web_sync_account), it, ltr = true) }
        InfoLine(stringResource(R.string.web_sync_device), status.deviceName.orEmpty())
        val last = when {
            running -> stringResource(R.string.web_sync_syncing)
            status.lastSyncAt == null -> stringResource(R.string.web_sync_never)
            else -> Instant.ofEpochMilli(status.lastSyncAt).atZone(ZoneId.systemDefault()).format(AppDates.dateTimeFormatter())
        }
        InfoLine(stringResource(R.string.web_sync_last_sync), last)
        InfoLine(stringResource(R.string.web_sync_pending), status.pending.toString())
        // The replacing card above already says why a replace stopped.
        status.lastError?.takeUnless { status.replacing && it in REPLACE_STOPS }?.let { error ->
            InfoLine(stringResource(R.string.web_sync_last_error), errorText(error), isError = true)
        }
        if (status.firstSyncPending && !status.replacing && !running) {
            Text(
                stringResource(R.string.web_sync_first_sync),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FilledTonalButton(onClick = onSyncNow, enabled = !running && !busy, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.web_sync_now))
            }
            TextButton(
                onClick = onUnpair,
                enabled = !busy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shapes = ButtonDefaults.shapes(),
            ) {
                Icon(if (signedIn) Iconax.Logout else Iconax.Unlink, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.inline))
                Spacer(Modifier.width(Spacing.sm))
                Text(stringResource(if (signedIn) R.string.web_sync_sign_out else R.string.web_sync_unpair))
            }
        }
    }
}

private val REPLACE_STOPS = setOf(SyncEngine.BACKUP_FAILED, SyncEngine.PHONE_BUSY, SyncEngine.NEEDS_UPDATE)

/** Why a replace hasn't finished: a new backup failed, rows kept changing, the app is too old, or the website can't be reached. */
@Composable
private fun replacingStopped(code: String): String = when (code) {
    SyncEngine.BACKUP_FAILED -> stringResource(R.string.web_sync_replacing_backup_failed)
    SyncEngine.PHONE_BUSY -> stringResource(R.string.web_sync_replacing_busy)
    SyncEngine.NEEDS_UPDATE -> stringResource(R.string.web_sync_replacing_needs_update)
    else -> stringResource(R.string.web_sync_replacing_waiting)
}

@Composable
private fun errorText(code: String): String = when {
    code in REPLACE_STOPS -> replacingStopped(code)
    code == "network" -> stringResource(R.string.web_sync_error_network)
    code.startsWith("rejected") -> stringResource(R.string.web_sync_error_rejected)
    else -> stringResource(R.string.web_sync_error_other, code)
}

@Composable
private fun BusyMark(busy: Boolean) {
    if (busy) {
        LoadingIndicator(modifier = Modifier.size(Dimensions.Icon.inline))
        Spacer(Modifier.width(Spacing.sm))
    }
}

@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(stringResource(R.string.web_sync_or), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun InfoLine(label: String, value: String, modifier: Modifier = Modifier, ltr: Boolean = false, isError: Boolean = false) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge.let { if (ltr) it.copy(textDirection = TextDirection.Ltr) else it },
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType,
    ltr: Boolean = false,
    monospace: Boolean = false,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.let { style ->
            var s = style
            if (ltr) s = s.copy(textDirection = TextDirection.Ltr)
            if (monospace) s = s.copy(fontFamily = FontFamily.Monospace)
            s
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalization, imeAction = imeAction, autoCorrectEnabled = false),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        shape = MaterialTheme.shapes.large,
        colors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The icon tile and title that open a block (as on the AI access screen). */
@Composable
private fun BlockHeader(icon: ImageVector, tile: Color, glyph: Color, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconTile(icon = icon, containerColor = tile, contentColor = glyph)
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}
