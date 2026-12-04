package com.pennywiseai.tracker.presentation.settings

import androidx.compose.material.icons.rounded.Widgets
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import kotlinx.coroutines.launch
import com.pennywiseai.tracker.presentation.common.ExportTransactionsDialog
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.core.DateFormatStyle
import com.pennywiseai.tracker.core.NumberFormatStyle
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.ui.UiText
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Clock
import com.pennywiseai.tracker.ui.icons.iconax.CodeCircle
import com.pennywiseai.tracker.ui.icons.iconax.DollarCircle
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ImportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.NotificationBing
import com.pennywiseai.tracker.ui.icons.iconax.Padlock
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.icons.iconax.SecuritySafe
import com.pennywiseai.tracker.ui.icons.iconax.Share
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.blue_dark
import com.pennywiseai.tracker.ui.theme.blue_light
import com.pennywiseai.tracker.ui.theme.green_dark
import com.pennywiseai.tracker.ui.theme.green_light
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.pink_dark
import com.pennywiseai.tracker.ui.theme.pink_light
import com.pennywiseai.tracker.ui.theme.purple_dark
import com.pennywiseai.tracker.ui.theme.purple_light
import com.pennywiseai.tracker.ui.theme.red_dark
import com.pennywiseai.tracker.ui.theme.red_light
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.utils.CurrencyFormatter

/*
 * Settings sub-screens split out of the Settings root so the root reads as a
 * short list of destinations (Cashiro's layout). Each hosts the same controls,
 * dialogs and launchers that used to sit inline on the root, unchanged.
 */

@Composable
fun CurrencyFormatsSettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToExchangeRates: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val baseCurrency by settingsViewModel.baseCurrency.collectAsStateWithLifecycle(initialValue = "")
    val numberFormatStyle by settingsViewModel.numberFormatStyle.collectAsStateWithLifecycle(initialValue = NumberFormatStyle.AUTO)
    val budgetCycleStartDay by settingsViewModel.budgetCycleStartDay.collectAsStateWithLifecycle(initialValue = 1)
    val unifiedCurrencyMode by settingsViewModel.unifiedCurrencyMode.collectAsStateWithLifecycle(initialValue = false)
    val countCreditCardAsExpense by settingsViewModel.countCreditCardAsExpense.collectAsStateWithLifecycle(initialValue = false)
    val displayCurrency by settingsViewModel.displayCurrency.collectAsStateWithLifecycle(initialValue = "")
    val availableCurrencies by settingsViewModel.availableCurrencies.collectAsStateWithLifecycle()
    val accounts by settingsViewModel.accounts.collectAsStateWithLifecycle()
    val mainAccountKey by settingsViewModel.mainAccountKey.collectAsStateWithLifecycle()
    val dateFormatStyle by settingsViewModel.dateFormatStyle.collectAsStateWithLifecycle(initialValue = DateFormatStyle.AUTO)
    var showDisplayCurrencyDialog by remember { mutableStateOf(false) }
    var showNumberFormatDialog by remember { mutableStateOf(false) }
    var showDateFormatDialog by remember { mutableStateOf(false) }
    var showBudgetCycleDialog by remember { mutableStateOf(false) }
    var showCurrencyDropdown by remember { mutableStateOf(false) }
    var showMainAccountDropdown by remember { mutableStateOf(false) }

    SettingsSubScreen(
        title = stringResource(R.string.settings_currency_formats_title),
        backContentDescription = stringResource(R.string.settings_back),
        onNavigateBack = onNavigateBack,
    ) {
        SettingsSection(title = stringResource(R.string.settings_currency_section)) {
            SettingsGroup {
                SettingsSwitchRow(
                    icon = Icons.Rounded.CurrencyExchange,
                    iconBgColor = green_light,
                    iconTint = green_dark,
                    title = stringResource(R.string.settings_unified_currency_title),
                    subtitle = stringResource(R.string.settings_unified_currency_subtitle),
                    checked = unifiedCurrencyMode,
                    onCheckedChange = { settingsViewModel.setUnifiedCurrencyMode(it) },
                    position = ListItemPosition.Top
                )
                AnimatedVisibility(visible = unifiedCurrencyMode) {
                    SettingsNavItem(
                        icon = Iconax.DollarCircle,
                        iconBgColor = teal_light,
                        iconTint = teal_dark,
                        title = stringResource(R.string.settings_display_currency_title),
                        subtitle = stringResource(R.string.settings_display_currency_subtitle),
                        onClick = { showDisplayCurrencyDialog = true },
                        position = ListItemPosition.Middle,
                        trailingText = "${CurrencyFormatter.getCurrencySymbol(displayCurrency)} $displayCurrency"
                    )
                }
                SettingsNavItem(
                    icon = Iconax.Transfer,
                    iconBgColor = blue_light,
                    iconTint = blue_dark,
                    title = stringResource(R.string.settings_exchange_rates_title),
                    subtitle = stringResource(R.string.settings_exchange_rates_subtitle),
                    onClick = onNavigateToExchangeRates,
                    position = ListItemPosition.Middle
                )
                SettingsSwitchRow(
                    icon = Iconax.Card,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.settings_card_spend_as_expense_title),
                    subtitle = stringResource(R.string.settings_card_spend_as_expense_subtitle),
                    checked = countCreditCardAsExpense,
                    onCheckedChange = { settingsViewModel.setCountCreditCardAsExpense(it) },
                    position = ListItemPosition.Middle
                )
                SettingsDropdownItem(
                    icon = Icons.Rounded.Flag,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.settings_default_currency_title),
                    subtitle = stringResource(R.string.settings_default_currency_subtitle),
                    fieldLabel = stringResource(R.string.settings_currency_field_label),
                    currentValue = "${CurrencyFormatter.getCurrencySymbol(baseCurrency)} $baseCurrency",
                    expanded = showCurrencyDropdown,
                    onExpandedChange = { showCurrencyDropdown = it },
                    position = ListItemPosition.Middle
                ) {
                    availableCurrencies.forEach { currency ->
                        DropdownMenuItem(
                            text = {
                                Text("${CurrencyFormatter.getCurrencySymbol(currency)} $currency")
                            },
                            onClick = {
                                settingsViewModel.updateBaseCurrency(currency)
                                showCurrencyDropdown = false
                            },
                            leadingIcon = if (currency == baseCurrency) {
                                {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null
                        )
                    }
                }

                // Main account → sets the default currency (unless explicitly chosen above).
                if (accounts.isNotEmpty()) {
                    val mainAccount = accounts.firstOrNull {
                        "${it.bankName}_${it.accountLast4}" == mainAccountKey
                    }
                    SettingsDropdownItem(
                        icon = Iconax.Wallet3,
                        iconBgColor = purple_light,
                        iconTint = purple_dark,
                        title = stringResource(R.string.settings_main_account_title),
                        subtitle = stringResource(R.string.settings_main_account_subtitle),
                        fieldLabel = stringResource(R.string.settings_account_field_label),
                        currentValue = mainAccount?.let { acc ->
                            val name = acc.alias?.takeIf { it.isNotBlank() } ?: acc.bankName
                            AccountBalanceEntity.accountLabel(name, acc.accountLast4)
                        } ?: stringResource(R.string.settings_main_account_not_set),
                        expanded = showMainAccountDropdown,
                        onExpandedChange = { showMainAccountDropdown = it },
                        position = ListItemPosition.Middle
                    ) {
                        accounts.forEach { account ->
                            val name = account.alias?.takeIf { it.isNotBlank() } ?: account.bankName
                            val label = AccountBalanceEntity.accountLabel(name, account.accountLast4)
                            val key = "${account.bankName}_${account.accountLast4}"
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    settingsViewModel.setMainAccount(account)
                                    showMainAccountDropdown = false
                                },
                                leadingIcon = if (key == mainAccountKey) {
                                    {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }

                SettingsNavItem(
                    icon = Icons.Rounded.Numbers,
                    iconBgColor = green_light,
                    iconTint = green_dark,
                    title = stringResource(R.string.settings_number_format_title),
                    subtitle = stringResource(R.string.settings_number_format_subtitle),
                    onClick = { showNumberFormatDialog = true },
                    position = ListItemPosition.Middle,
                    trailingText = numberFormatStyleLabel(numberFormatStyle)
                )
                SettingsNavItem(
                    icon = Iconax.Calendar,
                    iconBgColor = green_light,
                    iconTint = green_dark,
                    title = stringResource(R.string.settings_date_format_title),
                    subtitle = stringResource(R.string.settings_date_format_subtitle),
                    onClick = { showDateFormatDialog = true },
                    position = ListItemPosition.Bottom,
                    trailingText = dateFormatStyleLabel(dateFormatStyle)
                )
            }
        }

        // The cycle start day changes how Home / Analytics bucket
        // transactions, so it sits with the other display knobs.
        SettingsSection(title = stringResource(R.string.settings_budget_section)) {
            SettingsGroup {
                SettingsNavItem(
                    icon = Iconax.Calendar,
                    iconBgColor = teal_light,
                    iconTint = teal_dark,
                    title = stringResource(R.string.settings_budget_cycle_title),
                    subtitle = stringResource(R.string.settings_budget_cycle_subtitle),
                    onClick = { showBudgetCycleDialog = true },
                    position = ListItemPosition.Single,
                    trailingText = ordinalSuffix(budgetCycleStartDay)
                )
            }
        }
    }

    // Display Currency Dialog
    if (showDisplayCurrencyDialog) {
        PennyWiseAlertDialog(
            onDismissRequest = { showDisplayCurrencyDialog = false },
            title = { Text(stringResource(R.string.settings_display_currency_title)) },
            text = {
                // Scrollable: the full currency list overflows the dialog's max
                // height, so without this the entries below the fold (e.g. MXN)
                // are unreachable. (#615)
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    availableCurrencies.forEach { currency ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = currency == displayCurrency,
                                    onClick = {
                                        settingsViewModel.setDisplayCurrency(currency)
                                        showDisplayCurrencyDialog = false
                                    }
                                )
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currency == displayCurrency,
                                onClick = {
                                    settingsViewModel.setDisplayCurrency(currency)
                                    showDisplayCurrencyDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text(
                                text = "${CurrencyFormatter.getCurrencySymbol(currency)} $currency",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDisplayCurrencyDialog = false }) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }

    if (showDateFormatDialog) {
        PennyWiseAlertDialog(
            onDismissRequest = { showDateFormatDialog = false },
            title = { Text(stringResource(R.string.settings_date_format_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DateFormatStyle.entries.forEach { style ->
                        val choose = {
                            settingsViewModel.updateDateFormatStyle(style)
                            showDateFormatDialog = false
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = style == dateFormatStyle, onClick = choose)
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = style == dateFormatStyle, onClick = choose)
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Column {
                                Text(
                                    text = dateFormatStyleLabel(style),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = dateFormatStyleExample(style),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDateFormatDialog = false }) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }

    // Number Format Dialog
    if (showNumberFormatDialog) {
        PennyWiseAlertDialog(
            onDismissRequest = { showNumberFormatDialog = false },
            title = { Text(stringResource(R.string.settings_number_format_title)) },
            text = {
                Column {
                    NumberFormatStyle.entries.forEach { style ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = style == numberFormatStyle,
                                    onClick = {
                                        settingsViewModel.updateNumberFormatStyle(style)
                                        showNumberFormatDialog = false
                                    }
                                )
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = style == numberFormatStyle,
                                onClick = {
                                    settingsViewModel.updateNumberFormatStyle(style)
                                    showNumberFormatDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Column {
                                Text(
                                    text = numberFormatStyleLabel(style),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = numberFormatStyleExample(style),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNumberFormatDialog = false }) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }

    // Budget Cycle Start Day Dialog
    if (showBudgetCycleDialog) {
        PennyWiseAlertDialog(
            onDismissRequest = { showBudgetCycleDialog = false },
            title = { Text(stringResource(R.string.settings_budget_cycle_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.settings_budget_cycle_dialog_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))

                    (1..31).forEach { day ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = day == budgetCycleStartDay,
                                    onClick = {
                                        settingsViewModel.updateBudgetCycleStartDay(day)
                                        showBudgetCycleDialog = false
                                    }
                                )
                                .padding(vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = day == budgetCycleStartDay,
                                onClick = {
                                    settingsViewModel.updateBudgetCycleStartDay(day)
                                    showBudgetCycleDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text(
                                text = ordinalSuffix(day),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBudgetCycleDialog = false }) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }
}

@Composable
fun PrivacySecuritySettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDataPrivacy: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    appLockViewModel: com.pennywiseai.tracker.presentation.applock.AppLockViewModel = hiltViewModel(),
    shakeToHideViewModel: com.pennywiseai.tracker.ui.ShakeToHideViewModel = hiltViewModel(),
) {
    val appLockUiState by appLockViewModel.uiState.collectAsStateWithLifecycle()
    val hideWidgetAmounts by appLockViewModel.hideWidgetAmounts.collectAsStateWithLifecycle()
    val shakeToHideEnabled by shakeToHideViewModel.enabled.collectAsStateWithLifecycle()
    val useContactsForVpa by settingsViewModel.useContactsForVpa.collectAsStateWithLifecycle(initialValue = false)
    val upiId by settingsViewModel.upiId.collectAsStateWithLifecycle(initialValue = null)
    var showUpiIdDialog by remember { mutableStateOf(false) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Launches the runtime permission request. If granted, we flip the
    // preference on; if denied, leave the switch off so the user can try
    // again without us silently turning the feature on later.
    val readContactsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) settingsViewModel.setUseContactsForVpa(true)
    }

    SettingsSubScreen(
        title = stringResource(R.string.settings_privacy_security_title),
        backContentDescription = stringResource(R.string.settings_back),
        onNavigateBack = onNavigateBack,
    ) {
        SettingsSection(title = stringResource(R.string.settings_security_section)) {
            SettingsGroup {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Vibration,
                    iconBgColor = teal_light,
                    iconTint = teal_dark,
                    title = stringResource(R.string.settings_shake_to_hide_title),
                    subtitle = stringResource(R.string.settings_shake_to_hide_subtitle),
                    checked = shakeToHideEnabled,
                    onCheckedChange = { shakeToHideViewModel.setEnabled(it) },
                    position = ListItemPosition.Top
                )
                SettingsSwitchRow(
                    icon = Iconax.Padlock,
                    iconBgColor = red_light,
                    iconTint = red_dark,
                    title = stringResource(R.string.settings_app_lock_title),
                    subtitle = if (appLockUiState.canUseBiometric) {
                        stringResource(R.string.settings_app_lock_subtitle)
                    } else {
                        appLockUiState.biometricCapability.errorMessageRes?.let { stringResource(it) }.orEmpty()
                    },
                    checked = appLockUiState.isLockEnabled,
                    onCheckedChange = { appLockViewModel.setAppLockEnabled(it) },
                    enabled = appLockUiState.canUseBiometric || appLockUiState.isLockEnabled,
                    position = if (appLockUiState.isLockEnabled) ListItemPosition.Middle else ListItemPosition.Bottom
                )
                AnimatedVisibility(visible = appLockUiState.isLockEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
                        SettingsNavItem(
                            icon = Iconax.Clock,
                            iconBgColor = pink_light,
                            iconTint = pink_dark,
                            title = stringResource(R.string.settings_lock_timeout_title),
                            subtitle = when (appLockUiState.timeoutMinutes) {
                                0 -> stringResource(R.string.settings_lock_timeout_immediately_subtitle)
                                else -> pluralStringResource(
                                    R.plurals.settings_lock_timeout_after_minutes,
                                    appLockUiState.timeoutMinutes,
                                    appLockUiState.timeoutMinutes
                                )
                            },
                            onClick = { showTimeoutDialog = true },
                            position = ListItemPosition.Middle
                        )
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Widgets,
                            iconBgColor = indigo_light,
                            iconTint = indigo_dark,
                            title = stringResource(R.string.settings_hide_widget_amounts_title),
                            subtitle = stringResource(R.string.settings_hide_widget_amounts_subtitle),
                            checked = hideWidgetAmounts,
                            onCheckedChange = { appLockViewModel.setHideWidgetAmounts(it) },
                            position = ListItemPosition.Bottom
                        )
                    }
                }
            }
        }

        SettingsSection(title = stringResource(R.string.settings_contacts_section)) {
            SettingsGroup {
                SettingsSwitchRow(
                    icon = Iconax.Profile2User,
                    iconBgColor = teal_light,
                    iconTint = teal_dark,
                    title = stringResource(R.string.settings_contacts_vpa_title),
                    subtitle = stringResource(R.string.settings_contacts_vpa_subtitle),
                    checked = useContactsForVpa,
                    onCheckedChange = { wantsOn ->
                        if (wantsOn) {
                            val alreadyGranted = androidx.core.content.ContextCompat
                                .checkSelfPermission(
                                    context,
                                    android.Manifest.permission.READ_CONTACTS
                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (alreadyGranted) {
                                settingsViewModel.setUseContactsForVpa(true)
                            } else {
                                readContactsLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                            }
                        } else {
                            settingsViewModel.setUseContactsForVpa(false)
                        }
                    },
                    position = ListItemPosition.Top
                )
                SettingsNavItem(
                    icon = Icons.Rounded.QrCode2,
                    iconBgColor = teal_light,
                    iconTint = teal_dark,
                    title = stringResource(R.string.settings_upi_title),
                    subtitle = upiId ?: stringResource(R.string.settings_upi_subtitle),
                    onClick = { showUpiIdDialog = true },
                    position = ListItemPosition.Bottom,
                    trailingText = if (upiId == null) stringResource(R.string.settings_upi_not_set) else null
                )
            }
        }

        // Not "Data & privacy" over a row of the same name (#419).
        SettingsSection(title = stringResource(R.string.settings_section_your_data)) {
            SettingsGroup {
                SettingsNavItem(
                    icon = Iconax.SecuritySafe,
                    iconBgColor = purple_light,
                    iconTint = purple_dark,
                    title = stringResource(R.string.data_privacy_title),
                    subtitle = stringResource(R.string.data_privacy_settings_subtitle),
                    onClick = onNavigateToDataPrivacy,
                    position = ListItemPosition.Single,
                )
            }
        }
    }

    if (showUpiIdDialog) {
        com.pennywiseai.tracker.presentation.split.UpiIdDialog(
            initial = upiId.orEmpty(),
            allowClear = true,
            onDismiss = { showUpiIdDialog = false },
            onSave = { id ->
                val ok = id.isBlank() || com.pennywiseai.tracker.domain.loan.UpiRequest.isValidUpiId(id)
                if (ok) {
                    settingsViewModel.setUpiId(id)
                    showUpiIdDialog = false
                }
                ok
            }
        )
    }

    // Lock Timeout Dialog
    if (showTimeoutDialog) {
        PennyWiseAlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text(stringResource(R.string.settings_lock_timeout_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = stringResource(R.string.settings_lock_timeout_dialog_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))

                    val timeoutOptions = listOf(
                        0 to stringResource(R.string.settings_lock_timeout_option_immediately),
                        1 to pluralStringResource(R.plurals.settings_lock_timeout_option_minutes, 1, 1),
                        5 to pluralStringResource(R.plurals.settings_lock_timeout_option_minutes, 5, 5),
                        15 to pluralStringResource(R.plurals.settings_lock_timeout_option_minutes, 15, 15)
                    )

                    timeoutOptions.forEach { (minutes, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    appLockViewModel.setTimeoutMinutes(minutes)
                                    showTimeoutDialog = false
                                }
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = appLockUiState.timeoutMinutes == minutes,
                                onClick = {
                                    appLockViewModel.setTimeoutMinutes(minutes)
                                    showTimeoutDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeoutDialog = false }) {
                    Text(stringResource(R.string.settings_action_done))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupImportSettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToImportStatement: () -> Unit = {},
    onNavigateToUnrecognizedSms: () -> Unit = {},
    onNavigateToCloudBackup: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val smsScanMonths by settingsViewModel.smsScanMonths.collectAsStateWithLifecycle(initialValue = 3)
    val smsScanAllTime by settingsViewModel.smsScanAllTime.collectAsStateWithLifecycle(initialValue = false)
    val smsScanUseCustomDate by settingsViewModel.smsScanUseCustomDate.collectAsStateWithLifecycle(initialValue = false)
    val smsScanCustomDate by settingsViewModel.smsScanCustomDate.collectAsStateWithLifecycle(initialValue = null)
    val importExportMessage by settingsViewModel.importExportMessage.collectAsStateWithLifecycle()
    val exportedBackupFile by settingsViewModel.exportedBackupFile.collectAsStateWithLifecycle()
    val deleteAllTransactionsCount by settingsViewModel.deleteAllTransactionsCount.collectAsStateWithLifecycle()
    val isDeletingAllTransactions by settingsViewModel.isDeletingAllTransactions.collectAsStateWithLifecycle()
    val deleteAllTransactionsResult by settingsViewModel.deleteAllTransactionsResult.collectAsStateWithLifecycle()
    val scheduledFolderBackupEnabled by settingsViewModel.scheduledFolderBackupEnabled.collectAsStateWithLifecycle(initialValue = false)
    val scheduledFolderBackupLastTimestamp by settingsViewModel.scheduledFolderBackupLastTimestamp.collectAsStateWithLifecycle(initialValue = null)
    val exportIncludeReceipts by settingsViewModel.exportIncludeReceipts.collectAsStateWithLifecycle(initialValue = true)
    val folderBackupIncludeReceipts by settingsViewModel.folderBackupIncludeReceipts.collectAsStateWithLifecycle(initialValue = false)
    val requestFolderPicker by settingsViewModel.requestFolderPicker.collectAsStateWithLifecycle()
    var showSmsScanDialog by remember { mutableStateOf(false) }
    var showSmsScanDatePicker by remember { mutableStateOf(false) }
    val exportChoicePending by settingsViewModel.exportChoicePending.collectAsStateWithLifecycle()
    val exportSkippedReceipts by settingsViewModel.exportSkippedReceipts.collectAsStateWithLifecycle()
    val exportedBackupEncrypted by settingsViewModel.exportedBackupEncrypted.collectAsStateWithLifecycle()
    val isExportingBackup by settingsViewModel.isExportingBackup.collectAsStateWithLifecycle()
    val isRestoringBackup by settingsViewModel.isRestoringBackup.collectAsStateWithLifecycle()
    val backupPassphrasePrompt by settingsViewModel.backupPassphrasePrompt.collectAsStateWithLifecycle()
    var showEncryptedExportDialog by remember { mutableStateOf(false) }
    val folderBackupEncryption by settingsViewModel.folderBackupEncryption.collectAsStateWithLifecycle()
    val savingFolderBackupPassphrase by settingsViewModel.savingFolderBackupPassphrase.collectAsStateWithLifecycle()
    var showFolderPassphraseDialog by remember { mutableStateOf(false) }
    var showFolderEncryptionOffDialog by remember { mutableStateOf(false) }

    // File picker for import
    // CSV export of every transaction, through the same dialog the Transactions list uses.
    val csvScope = rememberCoroutineScope()
    var csvExportRows by remember { mutableStateOf<List<TransactionEntity>?>(null) }
    csvExportRows?.let { ExportTransactionsDialog(transactions = it, onDismiss = { csvExportRows = null }) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            uri?.let {
                settingsViewModel.importBackup(it)
            }
        }
    )

    // File picker for CSV transaction import
    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            uri?.let {
                settingsViewModel.importCsv(it)
            }
        }
    )

    // File saver for export. Saves the export whose dialog the user picked "Save" in.
    var saveExportPath by rememberSaveable { mutableStateOf<String?>(null) }
    val exportSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { uri ->
            uri?.let {
                settingsViewModel.saveBackupToFile(it, saveExportPath)
            }
            saveExportPath = null
        }
    )

    val backupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri ->
            uri?.let { settingsViewModel.onBackupFolderSelected(it) }
        }
    )

    LaunchedEffect(requestFolderPicker) {
        if (requestFolderPicker) {
            backupFolderLauncher.launch(null)
            settingsViewModel.onFolderPickerLaunched()
        }
    }

    SettingsSubScreen(
        title = stringResource(R.string.settings_backup_import_title),
        backContentDescription = stringResource(R.string.settings_back),
        onNavigateBack = onNavigateBack,
    ) {
        SettingsBackupSections(
            scheduledFolderBackupEnabled = scheduledFolderBackupEnabled,
            scheduledFolderBackupLastTimestamp = scheduledFolderBackupLastTimestamp,
            exportIncludeReceipts = exportIncludeReceipts,
            folderBackupIncludeReceipts = folderBackupIncludeReceipts,
            smsScanAllTime = smsScanAllTime,
            smsScanUseCustomDate = smsScanUseCustomDate,
            smsScanCustomDate = smsScanCustomDate,
            smsScanMonths = smsScanMonths,
            onExportData = { settingsViewModel.exportBackup() },
            onExportEncrypted = { showEncryptedExportDialog = true },
            isExportingBackup = isExportingBackup,
            isRestoringBackup = isRestoringBackup,
            onExportIncludeReceiptsChange = { settingsViewModel.setExportIncludeReceipts(it) },
            onFolderBackupIncludeReceiptsChange = { settingsViewModel.setFolderBackupIncludeReceipts(it) },
            onScheduledFolderBackupChange = { enabled -> settingsViewModel.setScheduledFolderBackupEnabled(enabled) },
            onBackupNow = { settingsViewModel.backupToFolderNow() },
            onChangeBackupFolder = { settingsViewModel.requestChangeBackupFolder() },
            folderBackupEncryption = folderBackupEncryption,
            savingFolderBackupPassphrase = savingFolderBackupPassphrase,
            onFolderBackupEncryptionChange = { encrypt ->
                if (encrypt) showFolderPassphraseDialog = true else showFolderEncryptionOffDialog = true
            },
            onReenterFolderBackupPassphrase = { showFolderPassphraseDialog = true },
            onImportBackup = { importLauncher.launch("*/*") },
            onCloudBackup = onNavigateToCloudBackup,
            cloudBackupDriveAvailable = !com.pennywiseai.tracker.BuildConfig.IS_FDROID_BUILD,
            onImportCsv = { csvImportLauncher.launch("*/*") },
            onExportCsv = { csvScope.launch { csvExportRows = settingsViewModel.loadAllTransactionsForCsv() } },
            onNavigateToImportStatement = onNavigateToImportStatement,
            onNavigateToUnrecognizedSms = onNavigateToUnrecognizedSms,
            onSmsScanPeriod = { showSmsScanDialog = true },
            onDeleteAllTransactions = { settingsViewModel.requestDeleteAllTransactions() },
        )
    }

    // SMS Scan Period Dialog
    if (showSmsScanDialog) {
        PennyWiseAlertDialog(
            onDismissRequest = { showSmsScanDialog = false },
            title = { Text(stringResource(R.string.settings_sms_scan_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sms_scan_dialog_body),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))

                    val options = listOf(-1, -2) + listOf(1, 2, 3, 6, 12, 24)
                    options.forEach { months ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (months) {
                                        -1 -> {
                                            settingsViewModel.updateSmsScanAllTime(true)
                                            showSmsScanDialog = false
                                        }
                                        -2 -> {
                                            showSmsScanDialog = false
                                            showSmsScanDatePicker = true
                                        }
                                        else -> {
                                            settingsViewModel.updateSmsScanMonths(months)
                                            settingsViewModel.updateSmsScanAllTime(false)
                                            showSmsScanDialog = false
                                        }
                                    }
                                }
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isSelected = when (months) {
                                -1 -> smsScanAllTime
                                -2 -> smsScanUseCustomDate && !smsScanAllTime
                                else -> smsScanMonths == months && !smsScanAllTime && !smsScanUseCustomDate
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    when (months) {
                                        -1 -> {
                                            settingsViewModel.updateSmsScanAllTime(true)
                                            showSmsScanDialog = false
                                        }
                                        -2 -> {
                                            showSmsScanDialog = false
                                            showSmsScanDatePicker = true
                                        }
                                        else -> {
                                            settingsViewModel.updateSmsScanMonths(months)
                                            settingsViewModel.updateSmsScanAllTime(false)
                                            showSmsScanDialog = false
                                        }
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.md))
                            Text(
                                text = when (months) {
                                    -1 -> stringResource(R.string.settings_sms_scan_all_time)
                                    -2 -> {
                                        val formattedDate = smsScanCustomDate?.let { formatSmsScanCustomDate(it) }
                                        if (formattedDate != null) {
                                            stringResource(R.string.settings_sms_scan_option_custom_with_date, formattedDate)
                                        } else {
                                            stringResource(R.string.settings_sms_scan_option_custom)
                                        }
                                    }
                                    24 -> pluralStringResource(R.plurals.settings_sms_scan_option_years, 2, 2)
                                    else -> pluralStringResource(R.plurals.settings_sms_scan_option_months, months, months)
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSmsScanDialog = false }) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }

    if (showSmsScanDatePicker) {
        val todayMillis = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val initialSelectedDateMillis = smsScanCustomDate
            ?: java.time.LocalDate.now()
                .minusMonths(3)
                .atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialSelectedDateMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= todayMillis
                }
            }
        )

        // Cancelling/dismissing the picker returns to the scan-period dialog rather than
        // silently dropping the user back to Settings (they came here to change the period).
        fun reopenScanDialog() {
            showSmsScanDatePicker = false
            showSmsScanDialog = true
        }

        DatePickerDialog(
            onDismissRequest = { reopenScanDialog() },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            settingsViewModel.updateSmsScanCustomDate(millis)
                        }
                        showSmsScanDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.settings_action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { reopenScanDialog() }) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Delete-all-transactions confirmation. Irreversible and unbatched, so it
    // asks for the word DELETE rather than a single tap, names the exact number
    // of rows, and points at Export Data first.
    deleteAllTransactionsCount?.let { count ->
        var confirmationText by rememberSaveable(count) { mutableStateOf("") }
        // The confirmation word is deliberately not translated.
        val confirmWord = "DELETE"
        val confirmed = confirmationText.trim().equals(confirmWord, ignoreCase = false)

        PennyWiseAlertDialog(
            onDismissRequest = {
                if (!isDeletingAllTransactions) settingsViewModel.cancelDeleteAllTransactions()
            },
            icon = {
                Icon(
                    Iconax.Trash,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.settings_delete_all_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text(
                        pluralStringResource(R.plurals.settings_delete_all_dialog_body, count, count)
                    )
                    Text(
                        stringResource(R.string.settings_delete_all_dialog_kept),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextField(
                        shape = MaterialTheme.shapes.large,
                        colors = tonalTextFieldColors(MaterialTheme.colorScheme.surfaceContainerHigh),
                        value = confirmationText,
                        onValueChange = { confirmationText = it },
                        singleLine = true,
                        enabled = !isDeletingAllTransactions,
                        label = { Text(stringResource(R.string.settings_delete_all_dialog_type_to_confirm, confirmWord)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { settingsViewModel.deleteAllTransactions(count) },
                    enabled = confirmed && !isDeletingAllTransactions,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(if (isDeletingAllTransactions) stringResource(R.string.settings_delete_all_dialog_deleting) else stringResource(R.string.settings_delete_all_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { settingsViewModel.cancelDeleteAllTransactions() },
                    enabled = !isDeletingAllTransactions
                ) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }

    deleteAllTransactionsResult?.let { sentences ->
        PennyWiseAlertDialog(
            onDismissRequest = { settingsViewModel.clearDeleteAllTransactionsResult() },
            title = { Text(stringResource(R.string.settings_delete_all_result_title)) },
            text = { Text(sentences.map { it.asString() }.joinToString(" ")) },
            confirmButton = {
                TextButton(onClick = { settingsViewModel.clearDeleteAllTransactionsResult() }) {
                    Text(stringResource(R.string.settings_action_ok))
                }
            }
        )
    }

    // A restore's progress stays up until it's done (decrypting can take a while), whatever
    // other status shows meanwhile. OK only hides it; the restore's result still shows.
    var restoreProgressHidden by remember(isRestoringBackup) { mutableStateOf(false) }
    if (isRestoringBackup && !restoreProgressHidden) {
        PennyWiseAlertDialog(
            onDismissRequest = { restoreProgressHidden = true },
            title = { Text(stringResource(R.string.settings_backup_status_title)) },
            text = { Text(stringResource(R.string.settings_importing_backup)) },
            confirmButton = {
                TextButton(onClick = { restoreProgressHidden = true }) {
                    Text(stringResource(R.string.settings_action_ok))
                }
            }
        )
    }

    // Show import/export message
    importExportMessage?.let { message ->
        LaunchedEffect(message) {
            kotlinx.coroutines.delay(5000)
            settingsViewModel.clearImportExportMessage()
        }

        PennyWiseAlertDialog(
            onDismissRequest = { settingsViewModel.clearImportExportMessage() },
            title = { Text(stringResource(R.string.settings_backup_status_title)) },
            text = { Text(message.asString()) },
            confirmButton = {
                TextButton(onClick = { settingsViewModel.clearImportExportMessage() }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.settings_action_ok))
                }
            }
        )
    }

    // Export options dialog: stays pending until Save, Share or Cancel, whatever status shows meanwhile.
    if (exportChoicePending && exportedBackupFile != null) {
        val timestamp = java.time.LocalDateTime.now().format(
            java.time.format.DateTimeFormatter.ofPattern("yyyy_MM_dd_HHmmss")
        )
        val fileName = "PennyWise_Backup_$timestamp.pennywisebackup"

        PennyWiseAlertDialog(
            onDismissRequest = {
                settingsViewModel.dismissExportChoice()
            },
            title = {
                Text(
                    if (exportedBackupEncrypted) {
                        stringResource(R.string.settings_save_backup_title_encrypted)
                    } else {
                        stringResource(R.string.settings_save_backup_title)
                    }
                )
            },
            text = {
                Column {
                    Text(
                        if (exportSkippedReceipts > 0) {
                            pluralStringResource(
                                R.plurals.settings_backup_created_skipped_receipts,
                                exportSkippedReceipts,
                                exportSkippedReceipts
                            )
                        } else {
                            stringResource(R.string.settings_save_backup_created)
                        }
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    Text(stringResource(R.string.settings_save_backup_choose), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            saveExportPath = exportedBackupFile?.path
                            exportSaveLauncher.launch(fileName)
                            settingsViewModel.dismissExportChoice()
                        },
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Icon(Iconax.ImportArrow01, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.settings_save_backup_to_files))
                    }

                    TextButton(
                        onClick = {
                            settingsViewModel.shareBackup(exportedBackupFile?.path)
                            settingsViewModel.dismissExportChoice()
                        },
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Icon(Iconax.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.settings_save_backup_share))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        settingsViewModel.dismissExportChoice()
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        )
    }

    if (showEncryptedExportDialog) {
        NewPassphraseDialog(
            heading = stringResource(R.string.settings_backup_passphrase_export_title),
            body = stringResource(R.string.settings_backup_passphrase_export_body),
            action = stringResource(R.string.settings_backup_passphrase_export_action),
            onConfirm = { passphrase ->
                showEncryptedExportDialog = false
                settingsViewModel.exportBackup(passphrase)
            },
            onDismiss = { showEncryptedExportDialog = false }
        )
    }

    if (showFolderPassphraseDialog) {
        NewPassphraseDialog(
            heading = stringResource(R.string.settings_folder_backup_passphrase_title),
            body = stringResource(R.string.settings_folder_backup_passphrase_body),
            action = stringResource(R.string.settings_folder_backup_passphrase_action),
            onConfirm = { passphrase ->
                showFolderPassphraseDialog = false
                settingsViewModel.setFolderBackupPassphrase(passphrase)
            },
            onDismiss = { showFolderPassphraseDialog = false }
        )
    }

    // The next backup replaces the encrypted file, maybe in a synced folder: ask first.
    if (showFolderEncryptionOffDialog) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.settings_folder_backup_encryption_off_title),
            message = stringResource(R.string.settings_folder_backup_encryption_off_body),
            confirmLabel = stringResource(R.string.settings_folder_backup_encryption_off_action),
            onConfirm = {
                showFolderEncryptionOffDialog = false
                settingsViewModel.turnOffFolderBackupEncryption()
            },
            dismissLabel = stringResource(R.string.settings_action_cancel),
            onDismiss = { showFolderEncryptionOffDialog = false },
            icon = Iconax.Padlock
        )
    }

    backupPassphrasePrompt?.let { prompt ->
        // A fresh dialog per attempt: a second wrong passphrase shows its error again.
        key(prompt.attempt) {
            BackupPassphraseDialog(
                wrongPassphrase = prompt.wrongPassphrase,
                onRestore = { passphrase -> settingsViewModel.importBackup(prompt.uri, passphrase) },
                onDismiss = { settingsViewModel.cancelBackupPassphrase() }
            )
        }
    }
}

@Composable
fun AdvancedSettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToWebhooks: () -> Unit = {},
    onNavigateToAiAccess: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    permissionViewModel: com.pennywiseai.tracker.presentation.permission.PermissionViewModel = hiltViewModel(),
) {
    val downloadState by settingsViewModel.downloadState.collectAsStateWithLifecycle()
    val downloadProgress by settingsViewModel.downloadProgress.collectAsStateWithLifecycle()
    val downloadedMB by settingsViewModel.downloadedMB.collectAsStateWithLifecycle()
    val totalMB by settingsViewModel.totalMB.collectAsStateWithLifecycle()
    val isDeveloperModeEnabled by settingsViewModel.isDeveloperModeEnabled.collectAsStateWithLifecycle(initialValue = false)
    val permissionUiState by permissionViewModel.uiState.collectAsStateWithLifecycle()
    val hasNotificationAccess = permissionUiState.hasNotificationAccess
    val notificationAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        permissionViewModel.refreshNotificationAccess()
    }
    val context = LocalContext.current
    val dailySummaryEnabled by settingsViewModel.dailySummaryEnabled.collectAsStateWithLifecycle(initialValue = false)
    var showTrackedAppsDialog by remember { mutableStateOf(false) }
    val trackedAppsViewModel: TrackedAppsViewModel = hiltViewModel()
    val trackedApps by trackedAppsViewModel.tracked.collectAsStateWithLifecycle()
    // The recap is a notification: on Android 13+ turning it on asks for the
    // permission first, and a refusal leaves it off with a word on why.
    val dailySummaryPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            settingsViewModel.setDailySummaryEnabled(true)
        } else {
            Toast.makeText(context, R.string.settings_daily_summary_needs_permission, Toast.LENGTH_LONG).show()
        }
    }

    SettingsSubScreen(
        title = stringResource(R.string.settings_advanced_title),
        backContentDescription = stringResource(R.string.settings_back),
        onNavigateBack = onNavigateBack,
    ) {
        SettingsSection(title = stringResource(R.string.settings_notifications_section)) {
            SettingsGroup {
                SettingsNavItem(
                    icon = Iconax.NotificationBing,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.settings_notification_access_title),
                    subtitle = if (hasNotificationAccess) stringResource(R.string.settings_notification_access_enabled) else stringResource(R.string.settings_notification_access_disabled),
                    onClick = {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        notificationAccessLauncher.launch(intent)
                    },
                    position = ListItemPosition.Top,
                    trailingText = if (hasNotificationAccess) stringResource(R.string.settings_notification_access_on) else stringResource(R.string.settings_notification_access_off)
                )
                SettingsNavItem(
                    icon = Icons.Rounded.Apps,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.settings_tracked_apps_title),
                    subtitle = if (trackedApps.isEmpty()) stringResource(R.string.settings_tracked_apps_subtitle_none)
                    else pluralStringResource(R.plurals.settings_tracked_apps_subtitle_count, trackedApps.size, trackedApps.size),
                    onClick = { showTrackedAppsDialog = true },
                    position = ListItemPosition.Middle
                )
                if (showTrackedAppsDialog) {
                    TrackedAppsDialog(
                        viewModel = trackedAppsViewModel,
                        hasNotificationAccess = hasNotificationAccess,
                        onEnableAccess = {
                            notificationAccessLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        onDismiss = { showTrackedAppsDialog = false }
                    )
                }
                SettingsSwitchRow(
                    icon = Iconax.Clock,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.settings_daily_summary_title),
                    subtitle = stringResource(R.string.settings_daily_summary_subtitle),
                    checked = dailySummaryEnabled,
                    onCheckedChange = { enabled ->
                        val needsPermission = enabled &&
                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                context,
                                android.Manifest.permission.POST_NOTIFICATIONS
                            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (needsPermission) {
                            dailySummaryPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            settingsViewModel.setDailySummaryEnabled(enabled)
                        }
                    },
                    position = ListItemPosition.Bottom
                )
            }
        }

        SettingsSection(title = stringResource(R.string.settings_ai_section)) {
            SettingsGroup {
                AiChatSettingsItem(
                    downloadState = downloadState,
                    downloadProgress = downloadProgress,
                    downloadedMB = downloadedMB,
                    totalMB = totalMB,
                    onDownload = { settingsViewModel.startModelDownload() },
                    onCancel = { settingsViewModel.cancelDownload() },
                    onDelete = { settingsViewModel.deleteModel() }
                )
            }
            SettingsGroup {
                SettingsNavItem(
                    icon = Iconax.Magicpen,
                    iconBgColor = indigo_light,
                    iconTint = indigo_dark,
                    title = stringResource(R.string.ai_access_settings_title),
                    subtitle = stringResource(R.string.ai_access_settings_subtitle),
                    onClick = onNavigateToAiAccess,
                    position = ListItemPosition.Single
                )
            }
        }

        SettingsSection(title = stringResource(R.string.settings_developer_section)) {
            SettingsGroup {
                SettingsNavItem(
                    icon = Iconax.Sync,
                    iconBgColor = teal_light,
                    iconTint = teal_dark,
                    title = stringResource(R.string.webhooks_title),
                    subtitle = stringResource(R.string.webhooks_settings_subtitle),
                    onClick = onNavigateToWebhooks,
                    position = ListItemPosition.Top
                )
                SettingsSwitchRow(
                    icon = Iconax.CodeCircle,
                    iconBgColor = grey_light,
                    iconTint = grey_dark,
                    title = stringResource(R.string.settings_developer_mode_title),
                    subtitle = stringResource(R.string.settings_developer_mode_subtitle),
                    checked = isDeveloperModeEnabled,
                    onCheckedChange = { settingsViewModel.toggleDeveloperMode(it) },
                    position = ListItemPosition.Bottom
                )
            }
        }
    }
}
