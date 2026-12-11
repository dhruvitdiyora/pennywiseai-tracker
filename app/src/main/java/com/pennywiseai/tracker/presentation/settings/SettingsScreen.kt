package com.pennywiseai.tracker.presentation.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.core.Constants
import com.pennywiseai.tracker.core.DateFormatStyle
import com.pennywiseai.tracker.core.NumberFormatStyle
import com.pennywiseai.tracker.data.backup.FolderBackupPassphrase
import com.pennywiseai.tracker.navigation.LearnedCategories
import com.pennywiseai.tracker.navigation.SettingsPage
import com.pennywiseai.tracker.presentation.profile.EditProfileSheet
import com.pennywiseai.tracker.ui.components.AvatarHelper
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.SupportDevelopmentDialog
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.icons.iconax.AiCommentary
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.CodeCircle
import com.pennywiseai.tracker.ui.icons.iconax.ColorSwatch
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.DollarCircle
import com.pennywiseai.tracker.ui.icons.iconax.DriverRefresh
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow02
import com.pennywiseai.tracker.ui.icons.iconax.Folder2
import com.pennywiseai.tracker.ui.icons.iconax.Grid2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ImportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.LampCharge
import com.pennywiseai.tracker.ui.icons.iconax.Link
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.MessageQuestion
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.NotificationBing
import com.pennywiseai.tracker.ui.icons.iconax.Padlock
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.amber_dark
import com.pennywiseai.tracker.ui.theme.amber_light
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.cyan_dark
import com.pennywiseai.tracker.ui.theme.cyan_light
import com.pennywiseai.tracker.ui.theme.green_dark
import com.pennywiseai.tracker.ui.theme.green_light
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.orange_dark
import com.pennywiseai.tracker.ui.theme.orange_light
import com.pennywiseai.tracker.ui.theme.pink_dark
import com.pennywiseai.tracker.ui.theme.pink_light
import com.pennywiseai.tracker.ui.theme.purple_dark
import com.pennywiseai.tracker.ui.theme.purple_light
import com.pennywiseai.tracker.ui.theme.red_dark
import com.pennywiseai.tracker.ui.theme.red_light
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.ui.theme.yellow_dark
import com.pennywiseai.tracker.ui.theme.yellow_light
import com.pennywiseai.tracker.ui.viewmodel.ThemeViewModel
import com.pennywiseai.tracker.utils.AppDates
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import java.text.NumberFormat
import com.pennywiseai.feature.learnedcategories.R as LearnedCategoriesR
import com.pennywiseai.tracker.navigation.SettingsSection as SettingsPageSection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeViewModel: ThemeViewModel,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    onNavigateToCategories: () -> Unit = {},
    onNavigateToManageAccounts: () -> Unit = {},
    onNavigateToFaq: () -> Unit = {},
    onNavigateToRules: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToLoans: () -> Unit = {},
    onNavigateToRecurring: () -> Unit = {},
    onNavigateToTransactionGroups: () -> Unit = {},
    onNavigateToAppearance: () -> Unit = {},
    onNavigateToProfiles: () -> Unit = {},
    onNavigateToPersonalDashboard: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onNavigateToCurrencyFormats: () -> Unit = {},
    onNavigateToBackupImport: () -> Unit = {},
    onNavigateToPrivacySecurity: () -> Unit = {},
    onNavigateToAdvanced: () -> Unit = {},
    // Opens upstream's explained settings pages (tracking, notifications, AI, ...).
    onNavigate: (androidx.navigation3.runtime.NavKey) -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val userPreferences by settingsViewModel.userPreferences.collectAsStateWithLifecycle()
    val transactionCount by settingsViewModel.transactionCount.collectAsStateWithLifecycle(initialValue = 0)
    var showSupportDialog by remember { mutableStateOf(false) }
    var showEditProfile by rememberSaveable { mutableStateOf(false) }
    // F-Droid builds show a "Support development" tip jar at the top of Settings.
    val isFdroidBuild = com.pennywiseai.tracker.BuildConfig.IS_FDROID_BUILD
    val context = LocalContext.current
    var showLanguageSheet by rememberSaveable { mutableStateOf(false) }
    // Search takes over the bar and the page; Back closes it before it leaves Settings.
    var searching by rememberSaveable { mutableStateOf(false) }
    // Saved so rotation requests focus again when the field was focused. Set when search
    // opens, cleared on the way into a result, and updated from the field's own focus.
    var focusSearch by rememberSaveable { mutableStateOf(false) }
    val searchQuery = rememberTextFieldState()
    val searchFocus = remember { FocusRequester() }
    val closeSearch = {
        searching = false
        searchQuery.clearText()
    }
    BackHandler(enabled = searching, onBack = closeSearch)

    // Scroll behaviors for collapsible TopAppBar
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    // Large left title collapsing on scroll, matching the other screens.
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            if (searching) {
                SettingsSearchBar(
                    state = searchQuery,
                    focus = focusSearch,
                    onFocusChange = { focusSearch = it },
                    focusRequester = searchFocus,
                    onClose = closeSearch,
                )
            } else {
                CustomTitleTopAppBar(
                    scrollBehaviorSmall = scrollBehaviorSmall,
                    scrollBehaviorLarge = scrollBehaviorLarge,
                    title = stringResource(R.string.settings_title),
                    hasBackButton = true,
                    navigationContent = {
                        SettingsBackButton(
                            onClick = onNavigateBack,
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    },
                    actionContent = {
                        TonalNavigationButton(
                            onClick = {
                                searching = true
                                focusSearch = true
                            },
                            contentDescription = stringResource(R.string.settings_search),
                            icon = Iconax.Search,
                            mirrorInRtl = false,
                        )
                    },
                    hazeState = hazeState,
                    revealAmountsAction = false, // shows no amounts
                )
            }
        }
    ) { paddingValues ->
        val layoutDirection = LocalLayoutDirection.current
        // Until something is typed the list stays under the field.
        if (searching && searchQuery.text.isNotBlank()) {
            SettingsSearchResults(
                query = searchQuery.text.toString(),
                contentPadding = PaddingValues(
                    start = paddingValues.calculateStartPadding(layoutDirection) + Dimensions.Padding.content,
                    top = paddingValues.calculateTopPadding() + Spacing.md,
                    end = paddingValues.calculateEndPadding(layoutDirection) + Dimensions.Padding.content,
                    bottom = paddingValues.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding,
                ),
                onNavigate = {
                    focusSearch = false
                    if (it == LanguageChoice) showLanguageSheet = true else onNavigate(it)
                },
            )
            return@Scaffold
        }
        // Cashiro-style root: the profile card, then short groups of
        // destinations separated by space alone. Every toggle and picker
        // lives one level down in a named sub-screen, so the root stays a
        // scannable index; each row gets its own hue so neighbours differ.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical()
                .verticalScroll(rememberScrollState())
                // Top bar inset only: the bottom clearance is the explicit
                // navigation-bar-aware spacer after the version footer.
                .padding(
                    start = paddingValues.calculateStartPadding(layoutDirection),
                    top = paddingValues.calculateTopPadding(),
                    end = paddingValues.calculateEndPadding(layoutDirection),
                )
                .padding(Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.sectionGap)
        ) {
            SettingsProfileHeaderCard(
                userName = userPreferences?.userName ?: stringResource(R.string.greeting_default_user_name),
                profileImageUri = userPreferences?.profileImageUri,
                profileBackgroundColor = userPreferences?.profileBackgroundColor ?: 0,
                transactionCount = transactionCount,
                onClick = onNavigateToPersonalDashboard,
                onEditClick = { showEditProfile = true }
            )

            // ── Support development ──
            if (isFdroidBuild) {
                SettingsGroup {
                    SettingsNavItem(
                        icon = Icons.Rounded.Favorite,
                        iconBgColor = yellow_light,
                        iconTint = yellow_dark,
                        title = stringResource(R.string.support_title),
                        subtitle = stringResource(R.string.support_subtitle),
                        onClick = { showSupportDialog = true },
                        position = ListItemPosition.Single,
                    )
                }
            }

            // ── Personalization ──
            SettingsSection(title = stringResource(R.string.settings_group_personal)) {
                SettingsGroup {
                    SettingsNavItem(
                        icon = Iconax.ColorSwatch,
                        iconBgColor = orange_light,
                        iconTint = orange_dark,
                        title = stringResource(R.string.settings_appearance_title),
                        subtitle = stringResource(R.string.settings_appearance_subtitle),
                        onClick = onNavigateToAppearance,
                        position = ListItemPosition.Top
                    )
                    // In-app picker on every Android version (Cashiro's sheet);
                    // 13+ also lists the same languages in System settings.
                    SettingsNavItem(
                        icon = Icons.Rounded.Language,
                        iconBgColor = blue_light,
                        iconTint = blue_dark,
                        title = stringResource(R.string.settings_language_title),
                        subtitle = currentAppLanguageLabel(),
                        onClick = { showLanguageSheet = true },
                        position = ListItemPosition.Middle
                    )
                    SettingsNavItem(
                        icon = Iconax.DollarCircle,
                        iconBgColor = cyan_light,
                        iconTint = cyan_dark,
                        title = stringResource(R.string.settings_currency_formats_title),
                        subtitle = stringResource(R.string.settings_currency_formats_subtitle),
                        onClick = onNavigateToCurrencyFormats,
                        position = ListItemPosition.Middle
                    )
                    SettingsNavItem(
                        icon = Iconax.Profile2User,
                        iconBgColor = purple_light,
                        iconTint = purple_dark,
                        title = stringResource(R.string.profile_settings_title),
                        subtitle = stringResource(R.string.profile_settings_subtitle),
                        onClick = onNavigateToProfiles,
                        position = ListItemPosition.Bottom,
                    )
                }
            }

            // ── Manage data ──
            SettingsSection(title = stringResource(R.string.settings_group_money)) {
                // Budgets, subscriptions, recurring, loans and groups live on the
                // Planning page with the budget cycle; listing them here as well
                // put the same rows on the root twice.
                SettingsManageDataGroup(
                    onNavigateToManageAccounts = onNavigateToManageAccounts,
                    onNavigateToCategories = onNavigateToCategories,
                    onNavigateToLearnedCategories = { onNavigate(LearnedCategories) },
                    onNavigateToRules = onNavigateToRules,
                    onNavigateToPlanning = { onNavigate(SettingsPage(SettingsPageSection.PLANNING)) },
                )
            }

            // ── Data, security & advanced ──
            SettingsSection(title = stringResource(R.string.settings_group_data)) {
                SettingsGroup {
                    SettingsNavItem(
                        icon = Iconax.DriverRefresh,
                        iconBgColor = blue_light,
                        iconTint = blue_dark,
                        title = stringResource(R.string.settings_backup_import_title),
                        subtitle = stringResource(R.string.settings_backup_import_subtitle),
                        onClick = onNavigateToBackupImport,
                        position = ListItemPosition.Top
                    )
                    SettingsNavItem(
                        icon = Iconax.Padlock,
                        iconBgColor = red_light,
                        iconTint = red_dark,
                        title = stringResource(R.string.settings_privacy_security_title),
                        subtitle = stringResource(R.string.settings_privacy_security_subtitle),
                        onClick = onNavigateToPrivacySecurity,
                        // No "Advanced" row after it: everything it held (notification
                        // access, tracked apps, daily summary, AI, developer mode) has
                        // its own page below, so it was a second door to the same rows.
                        position = ListItemPosition.Bottom
                    )
                }
            }

            // ── Tracking, planning, notifications & AI ── upstream's explained pages,
            // where its newer settings (background access, SMS check-up, budget alerts,
            // weekly summary, webhooks, AI access) live.
            SettingsSection(title = stringResource(R.string.settings_group_features)) {
                SettingsGroup {
                    fun open(section: SettingsPageSection) = onNavigate(SettingsPage(section))
                    SettingsNavItem(
                        icon = Iconax.Messages,
                        iconBgColor = orange_light,
                        iconTint = orange_dark,
                        title = stringResource(R.string.settings_tracking_title),
                        subtitle = stringResource(R.string.settings_tracking_summary),
                        onClick = { open(SettingsPageSection.TRACKING) },
                        position = ListItemPosition.Top
                    )
                    SettingsNavItem(
                        icon = Iconax.NotificationBing,
                        iconBgColor = indigo_light,
                        iconTint = indigo_dark,
                        title = stringResource(R.string.settings_notifications_section),
                        subtitle = stringResource(R.string.settings_notifications_summary),
                        onClick = { open(SettingsPageSection.NOTIFICATIONS) },
                        position = ListItemPosition.Middle
                    )
                    SettingsNavItem(
                        icon = Iconax.AiCommentary,
                        iconBgColor = yellow_light,
                        iconTint = yellow_dark,
                        title = stringResource(R.string.settings_ai_section),
                        subtitle = stringResource(R.string.settings_ai_summary),
                        onClick = { open(SettingsPageSection.AI) },
                        position = ListItemPosition.Middle
                    )
                    SettingsNavItem(
                        icon = Iconax.CodeCircle,
                        iconBgColor = grey_light,
                        iconTint = grey_dark,
                        title = stringResource(R.string.settings_developer_section),
                        subtitle = stringResource(R.string.settings_developer_summary),
                        onClick = { open(SettingsPageSection.DEVELOPER) },
                        position = ListItemPosition.Bottom
                    )
                }
            }

            // ── Support & Community ──
            SettingsSection(title = stringResource(R.string.settings_group_help)) {
                SettingsGroup {
                    SettingsNavItem(
                        icon = Iconax.MessageQuestion,
                        iconBgColor = pink_light,
                        iconTint = pink_dark,
                        title = stringResource(R.string.settings_help_faq_title),
                        subtitle = stringResource(R.string.settings_help_faq_subtitle),
                        onClick = onNavigateToFaq,
                        position = ListItemPosition.Top
                    )
                    SettingsNavItem(
                        icon = Iconax.DocumentText2,
                        iconBgColor = blue_light,
                        iconTint = blue_dark,
                        title = stringResource(R.string.settings_user_guide_title),
                        subtitle = stringResource(R.string.settings_user_guide_subtitle),
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Constants.Links.USER_GUIDE_URL)))
                        },
                        position = ListItemPosition.Middle,
                        trailingIcon = Iconax.ExportArrow02
                    )
                    SettingsNavItem(
                        icon = Icons.Rounded.BugReport,
                        iconBgColor = teal_light,
                        iconTint = teal_dark,
                        title = stringResource(R.string.settings_report_issue_title),
                        subtitle = stringResource(R.string.settings_report_issue_subtitle),
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sarim2000/pennywiseai-tracker/issues/new/choose"))
                            context.startActivity(intent)
                        },
                        position = ListItemPosition.Middle,
                        trailingIcon = Iconax.ExportArrow02
                    )
                    // Upstream moved these two here from Home's overflow sheet.
                    SettingsNavItem(
                        icon = ImageVector.vectorResource(R.drawable.ic_discord),
                        iconBgColor = purple_light,
                        iconTint = purple_dark,
                        title = stringResource(R.string.home_menu_discord),
                        subtitle = stringResource(R.string.settings_help_community_subtitle),
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Constants.Links.DISCORD_URL)))
                        },
                        position = ListItemPosition.Middle,
                        trailingIcon = Iconax.ExportArrow02
                    )
                    SettingsNavItem(
                        icon = Icons.Rounded.Star,
                        iconBgColor = orange_light,
                        iconTint = orange_dark,
                        title = stringResource(R.string.home_menu_rate),
                        subtitle = stringResource(R.string.settings_help_rate_subtitle),
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}")))
                            } catch (_: android.content.ActivityNotFoundException) {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))
                                )
                            }
                        },
                        position = ListItemPosition.Middle,
                        trailingIcon = Iconax.ExportArrow02
                    )
                    SettingsNavItem(
                        // An "i", not Iconsax's badge, which read as an alert.
                        icon = Icons.Rounded.Info,
                        iconBgColor = indigo_light,
                        iconTint = indigo_dark,
                        title = stringResource(R.string.about_title),
                        subtitle = stringResource(R.string.about_settings_subtitle),
                        onClick = onNavigateToAbout,
                        position = ListItemPosition.Bottom,
                    )
                }
            }

            // App Version
            Text(
                text = stringResource(R.string.settings_app_version, com.pennywiseai.tracker.BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            // Keeps the footer clear of the gesture / navigation bar at the end
            // of the scroll.
            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(Spacing.Layout.scrollBottomPadding)
            )
        }
    }

    if (showSupportDialog) {
        SupportDevelopmentDialog(onDismiss = { showSupportDialog = false })
    }

    if (showEditProfile) {
        EditProfileSheet(onDismiss = { showEditProfile = false })
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(onDismiss = { showLanguageSheet = false })
    }
}

/** Root-level destinations for the user's own data (Cashiro keeps these on the root). */
@Composable
internal fun SettingsManageDataGroup(
    onNavigateToManageAccounts: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToLearnedCategories: () -> Unit,
    onNavigateToRules: () -> Unit,
    onNavigateToPlanning: () -> Unit,
) {
    SettingsGroup {
        SettingsNavItem(
            icon = Icons.Rounded.AccountBalance,
            iconBgColor = pink_light,
            iconTint = pink_dark,
            title = stringResource(R.string.settings_manage_accounts_title),
            subtitle = stringResource(R.string.settings_manage_accounts_subtitle),
            onClick = onNavigateToManageAccounts,
            position = ListItemPosition.Top,
        )
        SettingsNavItem(
            icon = Iconax.Category2,
            iconBgColor = purple_light,
            iconTint = purple_dark,
            title = stringResource(R.string.settings_categories_title),
            subtitle = stringResource(R.string.settings_categories_subtitle),
            onClick = onNavigateToCategories,
            position = ListItemPosition.Middle,
        )
        // What the app learned from your recategorising; found by search before, now listed too.
        SettingsNavItem(
            icon = Iconax.LampCharge,
            iconBgColor = orange_light,
            iconTint = orange_dark,
            title = stringResource(LearnedCategoriesR.string.learned_categories_title),
            subtitle = stringResource(LearnedCategoriesR.string.learned_categories_subtitle),
            onClick = onNavigateToLearnedCategories,
            position = ListItemPosition.Middle,
        )
        SettingsNavItem(
            icon = Iconax.Magicpen,
            iconBgColor = orange_light,
            iconTint = orange_dark,
            title = stringResource(R.string.settings_smart_rules_title),
            subtitle = stringResource(R.string.settings_smart_rules_subtitle),
            onClick = onNavigateToRules,
            position = ListItemPosition.Middle,
        )
        SettingsNavItem(
            icon = Iconax.CalendarEdit,
            iconBgColor = green_light,
            iconTint = green_dark,
            title = stringResource(R.string.settings_planning_title),
            subtitle = stringResource(R.string.settings_planning_summary),
            onClick = onNavigateToPlanning,
            position = ListItemPosition.Bottom,
        )
    }
}

/** The Backup & import sub-screen's sections: backup/restore, then imports & SMS. */
@Composable
internal fun SettingsBackupSections(
    scheduledFolderBackupEnabled: Boolean,
    scheduledFolderBackupLastTimestamp: Long?,
    exportIncludeReceipts: Boolean = true,
    folderBackupIncludeReceipts: Boolean = false,
    smsScanAllTime: Boolean,
    smsScanUseCustomDate: Boolean,
    smsScanCustomDate: Long?,
    smsScanMonths: Int,
    onExportData: () -> Unit,
    // Null hides the encrypted backup row.
    onExportEncrypted: (() -> Unit)? = null,
    isExportingBackup: Boolean = false,
    isRestoringBackup: Boolean = false,
    onExportIncludeReceiptsChange: (Boolean) -> Unit = {},
    onFolderBackupIncludeReceiptsChange: (Boolean) -> Unit = {},
    onScheduledFolderBackupChange: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onChangeBackupFolder: () -> Unit,
    // Folder backup encryption; a null handler hides its rows (screenshot tests).
    folderBackupEncryption: FolderBackupPassphrase.Status? = null,
    savingFolderBackupPassphrase: Boolean = false,
    onFolderBackupEncryptionChange: ((Boolean) -> Unit)? = null,
    onReenterFolderBackupPassphrase: () -> Unit = {},
    onImportBackup: () -> Unit,
    onImportCsv: () -> Unit,
    onExportCsv: () -> Unit = {},
    // Null hides the row (screenshot tests and callers without cloud backup).
    onCloudBackup: (() -> Unit)? = null,
    // Null hides the row (screenshot tests).
    onWebSync: (() -> Unit)? = null,
    cloudBackupDriveAvailable: Boolean = true,
    onNavigateToImportStatement: () -> Unit,
    onNavigateToUnrecognizedSms: () -> Unit,
    onSmsScanPeriod: () -> Unit,
    onDeleteAllTransactions: () -> Unit = {},
) {
    SettingsSection(title = stringResource(R.string.settings_data_backup_section)) {
        SettingsGroup {
            SettingsNavItem(
                icon = Iconax.ExportArrow01,
                iconBgColor = blue_light,
                iconTint = blue_dark,
                title = stringResource(R.string.settings_export_data_title),
                subtitle = if (isExportingBackup) {
                    stringResource(R.string.settings_export_running_subtitle)
                } else {
                    stringResource(R.string.settings_export_data_subtitle)
                },
                onClick = onExportData,
                position = ListItemPosition.Top,
                // One export at a time, plain or encrypted: a second would replace the file the first offers.
                enabled = !isExportingBackup,
            )
            if (onExportEncrypted != null) {
                SettingsNavItem(
                    icon = Iconax.Padlock,
                    iconBgColor = red_light,
                    iconTint = red_dark,
                    title = stringResource(R.string.settings_export_encrypted_title),
                    subtitle = if (isExportingBackup) {
                        stringResource(R.string.settings_export_running_subtitle)
                    } else {
                        stringResource(R.string.settings_export_encrypted_subtitle)
                    },
                    onClick = onExportEncrypted,
                    position = ListItemPosition.Middle,
                    enabled = !isExportingBackup,
                )
            }
            SettingsSwitchRow(
                icon = Iconax.Receipt1,
                iconBgColor = blue_light,
                iconTint = blue_dark,
                title = stringResource(R.string.settings_export_include_receipts_title),
                subtitle = stringResource(R.string.settings_export_include_receipts_subtitle),
                checked = exportIncludeReceipts,
                onCheckedChange = onExportIncludeReceiptsChange,
                position = ListItemPosition.Middle,
            )
            SettingsSwitchRow(
                icon = Iconax.DriverRefresh,
                iconBgColor = purple_light,
                iconTint = purple_dark,
                title = stringResource(R.string.settings_folder_backup_title),
                subtitle = if (scheduledFolderBackupEnabled) {
                    stringResource(R.string.settings_folder_backup_subtitle_enabled)
                } else {
                    stringResource(R.string.settings_folder_backup_subtitle_disabled)
                },
                checked = scheduledFolderBackupEnabled,
                onCheckedChange = onScheduledFolderBackupChange,
                position = ListItemPosition.Middle,
                // A passphrase being saved comes first, so the first backup isn't written plain.
                enabled = !savingFolderBackupPassphrase,
                disabledIsProblem = false,
            )
            if (scheduledFolderBackupEnabled) {
                SettingsNavItem(
                    icon = Iconax.ImportArrow01,
                    iconBgColor = green_light,
                    iconTint = green_dark,
                    title = stringResource(R.string.settings_backup_now_title),
                    subtitle = scheduledFolderBackupLastTimestamp?.let { timestamp ->
                        val formatted = java.time.Instant.ofEpochMilli(timestamp)
                            .atZone(java.time.ZoneId.systemDefault())
                            .format(AppDates.dateTimeFormatter())
                        stringResource(R.string.settings_backup_now_last_backup, formatted)
                    } ?: stringResource(R.string.settings_backup_now_subtitle),
                    onClick = onBackupNow,
                    position = ListItemPosition.Middle,
                    enabled = !savingFolderBackupPassphrase,
                )
                SettingsSwitchRow(
                    icon = Iconax.Receipt1,
                    iconBgColor = purple_light,
                    iconTint = purple_dark,
                    title = stringResource(R.string.settings_folder_backup_include_receipts_title),
                    subtitle = stringResource(R.string.settings_folder_backup_include_receipts_subtitle),
                    checked = folderBackupIncludeReceipts,
                    onCheckedChange = onFolderBackupIncludeReceiptsChange,
                    position = ListItemPosition.Middle,
                )
            }
            // Encryption can be chosen before backups are turned on, so the first one isn't written plain.
            if (onFolderBackupEncryptionChange != null) {
                SettingsSwitchRow(
                    icon = Iconax.Padlock,
                    iconBgColor = red_light,
                    iconTint = red_dark,
                    title = stringResource(R.string.settings_folder_backup_encrypt_title),
                    subtitle = stringResource(
                        when {
                            savingFolderBackupPassphrase -> R.string.settings_folder_backup_encryption_saving
                            folderBackupEncryption == FolderBackupPassphrase.Status.ON -> R.string.settings_folder_backup_encrypt_subtitle_on
                            folderBackupEncryption == FolderBackupPassphrase.Status.LOCKED -> R.string.settings_folder_backup_encrypt_subtitle_locked
                            else -> R.string.settings_folder_backup_encrypt_subtitle_off
                        }
                    ),
                    checked = folderBackupEncryption.let { it != null && it != FolderBackupPassphrase.Status.OFF },
                    onCheckedChange = onFolderBackupEncryptionChange,
                    position = ListItemPosition.Middle,
                    // Not before the stored setting is read (the switch would show a guess), nor mid-save.
                    enabled = folderBackupEncryption != null && !savingFolderBackupPassphrase,
                    disabledIsProblem = false,
                )
                // Backups stop rather than go out plain: say so until the passphrase is entered again.
                if (folderBackupEncryption == FolderBackupPassphrase.Status.LOCKED) {
                    SettingsNavItem(
                        icon = Iconax.Danger,
                        iconBgColor = red_light,
                        iconTint = red_dark,
                        title = stringResource(R.string.settings_folder_backup_passphrase_locked_title),
                        subtitle = stringResource(R.string.settings_folder_backup_passphrase_locked_subtitle),
                        onClick = onReenterFolderBackupPassphrase,
                        position = ListItemPosition.Middle,
                        problem = true,
                        enabled = !savingFolderBackupPassphrase,
                    )
                }
            }
            if (scheduledFolderBackupEnabled) {
                SettingsNavItem(
                    icon = Iconax.Folder2,
                    iconBgColor = amber_light,
                    iconTint = amber_dark,
                    title = stringResource(R.string.settings_change_backup_folder_title),
                    subtitle = stringResource(R.string.settings_change_backup_folder_subtitle),
                    onClick = onChangeBackupFolder,
                    position = ListItemPosition.Middle,
                    enabled = !savingFolderBackupPassphrase,
                )
            }
            SettingsNavItem(
                icon = Iconax.ImportArrow01,
                iconBgColor = cyan_light,
                iconTint = cyan_dark,
                title = stringResource(R.string.settings_import_data_title),
                subtitle = if (isRestoringBackup) {
                    stringResource(R.string.settings_import_running_subtitle)
                } else {
                    stringResource(R.string.settings_import_data_subtitle)
                },
                onClick = onImportBackup,
                // One restore at a time: an older one finishing late would replace a newer pick's prompt.
                enabled = !isRestoringBackup,
                position = if (onCloudBackup != null || onWebSync != null) ListItemPosition.Middle else ListItemPosition.Bottom,
            )
            // In the same group as export / import: as a group of its own it sat
            // under an extra gap, as if it were a different section.
            if (onCloudBackup != null) {
                SettingsNavItem(
                    icon = Iconax.Sync,
                    iconBgColor = teal_light,
                    iconTint = teal_dark,
                    title = stringResource(R.string.cloud_backup_title),
                    subtitle = stringResource(
                        if (cloudBackupDriveAvailable) R.string.cloud_backup_entry_subtitle
                        else R.string.cloud_backup_entry_subtitle_webdav_only
                    ),
                    onClick = onCloudBackup,
                    position = if (onWebSync != null) ListItemPosition.Middle else ListItemPosition.Bottom,
                )
            }
            if (onWebSync != null) {
                SettingsNavItem(
                    icon = Iconax.Link,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.web_sync_title),
                    subtitle = stringResource(R.string.web_sync_entry_subtitle),
                    onClick = onWebSync,
                    position = ListItemPosition.Bottom,
                )
            }
        }
    }

    SettingsSection(title = stringResource(R.string.settings_data_imports_section)) {
        SettingsGroup {
            SettingsNavItem(
                icon = Iconax.Grid2, // a table, apart from Import Data's arrow
                iconBgColor = cyan_light,
                iconTint = cyan_dark,
                title = stringResource(R.string.settings_import_csv_title),
                subtitle = stringResource(R.string.settings_import_csv_subtitle),
                onClick = onImportCsv,
                position = ListItemPosition.Top,
            )
            SettingsNavItem(
                icon = Iconax.ExportArrow01,
                iconBgColor = green_light,
                iconTint = green_dark,
                title = stringResource(R.string.settings_export_csv_title),
                subtitle = stringResource(R.string.settings_export_csv_subtitle),
                onClick = onExportCsv,
                position = ListItemPosition.Middle,
            )
            SettingsNavItem(
                icon = Iconax.DocumentText2,
                iconBgColor = indigo_light,
                iconTint = indigo_dark,
                title = stringResource(R.string.settings_import_statement_title),
                subtitle = stringResource(R.string.settings_import_statement_subtitle),
                onClick = onNavigateToImportStatement,
                position = ListItemPosition.Middle,
            )
            SettingsNavItem(
                icon = Iconax.Messages,
                iconBgColor = orange_light,
                iconTint = orange_dark,
                title = stringResource(R.string.settings_unrecognized_sms_title),
                subtitle = stringResource(R.string.settings_unrecognized_sms_subtitle),
                onClick = onNavigateToUnrecognizedSms,
                position = ListItemPosition.Middle,
            )
            SettingsNavItem(
                icon = Iconax.Calendar,
                iconBgColor = teal_light,
                iconTint = teal_dark,
                title = stringResource(R.string.settings_sms_scan_title),
                subtitle = when {
                    smsScanAllTime -> stringResource(R.string.settings_sms_scan_subtitle_all_time)
                    smsScanUseCustomDate -> {
                        val formattedDate = smsScanCustomDate?.let { formatSmsScanCustomDate(it) }
                        if (formattedDate != null) {
                            stringResource(R.string.settings_sms_scan_subtitle_from_date, formattedDate)
                        } else {
                            stringResource(R.string.settings_sms_scan_subtitle_custom)
                        }
                    }
                    else -> pluralStringResource(R.plurals.settings_sms_scan_subtitle_months, smsScanMonths, smsScanMonths)
                },
                onClick = onSmsScanPeriod,
                // No trailing badge: the subtitle already says the period (#431).
                position = ListItemPosition.Middle,
            )
            SettingsNavItem(
                icon = Iconax.Trash,
                iconBgColor = red_light,
                iconTint = red_dark,
                title = stringResource(R.string.settings_delete_all_title),
                subtitle = stringResource(R.string.settings_delete_all_subtitle),
                onClick = onDeleteAllTransactions,
                position = ListItemPosition.Bottom,
            )
        }
    }
}

// ── Reusable Settings Components ──
//
// Row chrome — tonal surface, grouped-corner shape, padding, minimum height,
// the tinted icon circle, title/subtitle typography — lives in the shared
// `GroupedList` / `GroupedRow` / `IconTile` / `RowLabels` primitives, so a
// settings row and a grouped row on any other screen are literally the same
// object. These wrappers only add the settings-specific trailing affordance.

@Composable
private fun SettingsProfileHeaderCard(
    userName: String,
    profileImageUri: String?,
    profileBackgroundColor: Int,
    transactionCount: Int,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profileBgColor = if (profileBackgroundColor != 0) {
        Color(profileBackgroundColor)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(shape = MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onClick)
            .padding(Spacing.md),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(Dimensions.Component.minTouchTarget)
                    .clip(CircleShape)
                    .background(profileBgColor),
                contentAlignment = Alignment.Center
            ) {
                val avatarResId = profileImageUri?.let { AvatarHelper.resolveAvatarDrawable(it) }
                if (avatarResId != null) {
                    Image(
                        painter = painterResource(id = avatarResId),
                        contentDescription = userName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else if (profileImageUri != null) {
                    AsyncImage(
                        model = profileImageUri,
                        contentDescription = userName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    val initials = remember(userName) {
                        val parts = userName.trim().split("\\s+".toRegex())
                        if (parts.size >= 2) {
                            "${parts.first().first()}${parts.last().first()}".uppercase()
                        } else {
                            userName.trim().take(2).uppercase()
                        }
                    }
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Text Content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = userName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    // Grouped digits ("4,881"), as everywhere else a count is shown.
                    text = pluralStringResource(
                        R.plurals.settings_profile_header_subtitle,
                        transactionCount,
                        NumberFormat.getIntegerInstance().format(transactionCount)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Edit: opens the profile sheet; the rest of the card still opens the dashboard.
            IconButton(onClick = onEditClick) {
                Icon(
                    Iconax.Edit2,
                    contentDescription = stringResource(R.string.edit_profile_title),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(Dimensions.Icon.inline)
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroup(
    content: @Composable ColumnScope.() -> Unit
) {
    GroupedList(content = content)
}

@Composable
internal fun SettingsNavItem(
    icon: ImageVector,
    iconBgColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    position: ListItemPosition,
    trailingText: String? = null,
    trailingIcon: ImageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // Something has stopped working and needs the user (paired with a warning icon and copy).
    problem: Boolean = false,
) {
    GlassGroupedRow(position = position, modifier = modifier, onClick = onClick, enabled = enabled) {
        IconTile(
            icon = icon,
            containerColor = if (problem) MaterialTheme.colorScheme.errorContainer else iconBgColor,
            contentColor = if (problem) MaterialTheme.colorScheme.onErrorContainer else iconTint
        )
        RowLabels(title = title, subtitle = subtitle)
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        // The chevron is a hint, not a control — at 20dp it stops competing
        // with the leading icon for attention the way a 24dp one did.
        Icon(
            trailingIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimensions.Icon.inline)
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    iconBgColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    position: ListItemPosition,
    enabled: Boolean = true,
    // False when the row is only busy (loading, saving): its subtitle stays neutral, not red.
    disabledIsProblem: Boolean = true
) {
    GlassGroupedRow(
        position = position,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) }
    ) {
        IconTile(icon = icon, containerColor = iconBgColor, contentColor = iconTint)
        RowLabels(
            title = title,
            subtitle = subtitle,
            subtitleColor = if (enabled || !disabledIsProblem) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.error
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = pennyWiseSwitchColors(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsDropdownItem(
    icon: ImageVector,
    iconBgColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    fieldLabel: String,
    currentValue: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    position: ListItemPosition,
    dropdownContent: @Composable ColumnScope.() -> Unit
) {
    GlassGroupedColumn(position = position) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(icon = icon, containerColor = iconBgColor, contentColor = iconTint)
            RowLabels(title = title, subtitle = subtitle)
        }
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange
        ) {
            TextField(
                value = currentValue,
                onValueChange = {},
                readOnly = true,
                label = { Text(fieldLabel) },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                shape = MaterialTheme.shapes.large,
                colors = TextFieldDefaults.colors(
                    // A field nested inside an already-tonal row needs a step
                    // of contrast against it, otherwise the input boundary
                    // disappears.
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                shape = MaterialTheme.shapes.large,
                content = dropdownContent
            )
        }
    }
}

@Composable
internal fun AiChatSettingsItem(
    downloadState: DownloadState,
    downloadProgress: Int,
    downloadedMB: Long,
    totalMB: Long,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    GlassGroupedColumn(
        position = ListItemPosition.Single,
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(
                icon = Iconax.Magicpen,
                containerColor = yellow_light,
                contentColor = yellow_dark
            )
            RowLabels(
                title = stringResource(R.string.settings_ai_chat_title),
                subtitle = when (downloadState) {
                    DownloadState.NOT_DOWNLOADED -> stringResource(R.string.settings_ai_status_not_downloaded, Constants.ModelDownload.MODEL_SIZE_MB)
                    DownloadState.DOWNLOADING -> stringResource(R.string.settings_ai_status_downloading)
                    DownloadState.COMPLETED -> stringResource(R.string.settings_ai_status_completed)
                    DownloadState.FAILED -> stringResource(R.string.settings_ai_status_failed)
                    DownloadState.ERROR_INSUFFICIENT_SPACE -> stringResource(R.string.settings_ai_status_insufficient_space)
                }
            )

            when (downloadState) {
                DownloadState.NOT_DOWNLOADED -> {
                    Button(
                        onClick = onDownload,
                        // A 32-bit phone can't run the model (#1759); the note below says why.
                        enabled = com.pennywiseai.tracker.ui.components.canRunAiModel(),
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Icon(Iconax.ImportArrow01, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.settings_ai_download))
                    }
                }
                DownloadState.DOWNLOADING -> {
                    Text(
                        text = "$downloadProgress%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                DownloadState.COMPLETED -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.settings_ai_downloaded),
                            tint = MaterialTheme.colorScheme.success,
                            modifier = Modifier.size(Dimensions.Icon.medium)
                        )
                        TextButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Text(stringResource(R.string.settings_ai_delete))
                        }
                    }
                }
                DownloadState.FAILED -> {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.settings_ai_retry))
                    }
                }
                DownloadState.ERROR_INSUFFICIENT_SPACE -> {
                    Icon(
                        Iconax.Danger,
                        contentDescription = stringResource(R.string.settings_ai_error),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(Dimensions.Icon.medium)
                    )
                }
            }
        }

        if (downloadState == DownloadState.NOT_DOWNLOADED || downloadState == DownloadState.COMPLETED) {
            com.pennywiseai.tracker.ui.components.ModelUnsupportedNote()
        }

        // Progress details during download
        AnimatedVisibility(
            visible = downloadState == DownloadState.DOWNLOADING,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                LinearWavyProgressIndicator(
                    progress = { downloadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.settings_ai_download_progress, downloadedMB, totalMB),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    shapes = ButtonDefaults.shapes()
                ) {
                    Icon(Iconax.CloseCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.settings_ai_cancel_download))
                }
            }
        }

        // Info about AI features
        if (downloadState == DownloadState.NOT_DOWNLOADED ||
            downloadState == DownloadState.ERROR_INSUFFICIENT_SPACE
        ) {
            Text(
                text = stringResource(R.string.settings_ai_info),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Each option is named by what it looks like today; only Auto needs a word.
@Composable
internal fun dateFormatStyleLabel(style: DateFormatStyle): String =
    if (style == DateFormatStyle.AUTO) stringResource(R.string.settings_number_format_auto)
    else AppDates.dateFormatter(style = style).format(java.time.LocalDate.now())

@Composable
internal fun dateFormatStyleExample(style: DateFormatStyle): String {
    val today = java.time.LocalDate.now()
    val short = AppDates.dayMonthFormatter(style = style).format(today)
    return if (style == DateFormatStyle.AUTO) "${AppDates.dateFormatter(style = style).format(today)} · $short" else short
}

@Composable
internal fun numberFormatStyleLabel(style: NumberFormatStyle): String = stringResource(
    when (style) {
        NumberFormatStyle.AUTO -> R.string.settings_number_format_auto
        NumberFormatStyle.INDIAN -> R.string.settings_number_format_indian
        NumberFormatStyle.INTERNATIONAL -> R.string.settings_number_format_international
    }
)

@Composable
internal fun numberFormatStyleExample(style: NumberFormatStyle): String = stringResource(
    when (style) {
        NumberFormatStyle.AUTO -> R.string.settings_number_format_auto_example
        NumberFormatStyle.INDIAN -> R.string.settings_number_format_indian_example
        NumberFormatStyle.INTERNATIONAL -> R.string.settings_number_format_international_example
    }
)

/**
 * English ordinal suffix for the budget cycle start day — "1st", "2nd", "3rd",
 * "4th"… "11th", "12th", "13th" follow the standard rule that the last two
 * digits decide the suffix (the 11/12/13 teens are always "th").
 */
internal fun ordinalSuffix(day: Int): String {
    val safe = day.coerceIn(1, 31)
    // English-only suffixes; other languages get the bare day number.
    if (java.util.Locale.getDefault().language != "en") return "$safe"
    val suffix = when {
        safe in 11..13 -> "th"
        safe % 10 == 1 -> "st"
        safe % 10 == 2 -> "nd"
        safe % 10 == 3 -> "rd"
        else -> "th"
    }
    return "$safe$suffix"
}

internal fun formatSmsScanCustomDate(dateMillis: Long): String {
    return java.time.Instant.ofEpochMilli(dateMillis)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .format(AppDates.dateFormatter())
}

// ── Upstream page frame and choice sheet (used by its explained settings pages) ──

/**
 * The frame shared by the hub and its pages; [intro] says what a page is for.
 * It is [SettingsSubScreen] (large title that collapses, tonal back button,
 * content under the blurred bar) with the pages' tighter group spacing.
 */
@Composable
internal fun SettingsPageScaffold(
    title: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    SettingsSubScreen(
        title = title,
        backContentDescription = stringResource(R.string.settings_back),
        onNavigateBack = onNavigateBack,
        modifier = modifier,
        verticalSpacing = Spacing.sm,
    ) {
        if (intro != null) {
            Row(
                modifier = Modifier.padding(bottom = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Icon(
                    Iconax.Information,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimensions.Icon.inline)
                )
                Text(
                    text = intro,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        content()
    }
}

internal class SettingsChoice(
    val label: String,
    val selected: Boolean,
    val description: String? = null,
    val onSelect: () -> Unit
)

/**
 * Pick one of [choices]: picking applies it and closes the sheet.
 * A choice that opens another surface should do so from [onDismiss], once the sheet is gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsChoiceSheet(
    title: String,
    choices: List<SettingsChoice>,
    onDismiss: () -> Unit,
    body: String? = null
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    // Long lists (31 days, every currency) open on the current choice.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (choices.indexOfFirst { it.selected } - 2).coerceAtLeast(0)
    )

    PennyWiseBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content)
                .padding(top = Spacing.xs, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.content,
                end = Dimensions.Padding.content,
                bottom = Spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
        ) {
            itemsIndexed(choices) { index, choice ->
                GlassGroupedRow(
                    position = ListItemPosition.from(index, choices.size),
                    onClick = {
                        choice.onSelect()
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    },
                    modifier = Modifier.semantics {
                        role = Role.RadioButton
                        selected = choice.selected
                    }
                ) {
                    RowLabels(title = choice.label, subtitle = choice.description)
                    RadioButton(selected = choice.selected, onClick = null)
                }
            }
        }
    }
}
