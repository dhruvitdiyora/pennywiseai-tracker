package com.pennywiseai.tracker.presentation.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.core.Constants
import com.pennywiseai.tracker.navigation.AiAccess
import com.pennywiseai.tracker.navigation.MascotPlayground
import com.pennywiseai.tracker.navigation.Webhooks
import com.pennywiseai.tracker.ui.animations.pwCollapse
import com.pennywiseai.tracker.ui.animations.pwExpand
import com.pennywiseai.tracker.ui.components.cards.GroupedColumn
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.CodeCircle
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Magicpen
import com.pennywiseai.tracker.ui.icons.iconax.Sync
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light
import com.pennywiseai.tracker.ui.theme.indigo_dark
import com.pennywiseai.tracker.ui.theme.indigo_light
import com.pennywiseai.tracker.ui.theme.teal_dark
import com.pennywiseai.tracker.ui.theme.teal_light
import com.pennywiseai.tracker.ui.theme.yellow_dark
import com.pennywiseai.tracker.ui.theme.yellow_light

// ── AI Features ──

@Composable
internal fun AiPage(
    onNavigate: (NavKey) -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val downloadState by settingsViewModel.downloadState.collectAsStateWithLifecycle()
    val downloadProgress by settingsViewModel.downloadProgress.collectAsStateWithLifecycle()
    val downloadedMB by settingsViewModel.downloadedMB.collectAsStateWithLifecycle()
    val totalMB by settingsViewModel.totalMB.collectAsStateWithLifecycle()

    LaunchedEffect(settingsViewModel) { settingsViewModel.watchModelStatus() }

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
            onClick = { onNavigate(AiAccess) },
            position = ListItemPosition.Single
        )
    }
}

// ── Developer ──

@Composable
internal fun DeveloperPage(
    onNavigate: (NavKey) -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val isDeveloperModeEnabled by settingsViewModel.isDeveloperModeEnabled.collectAsStateWithLifecycle(initialValue = false)

    SettingsGroup {
        SettingsNavItem(
            icon = Iconax.Sync,
            iconBgColor = teal_light,
            iconTint = teal_dark,
            title = stringResource(R.string.settings_webhooks_title),
            subtitle = stringResource(R.string.settings_webhooks_subtitle),
            onClick = { onNavigate(Webhooks) },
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
            position = if (isDeveloperModeEnabled) ListItemPosition.Middle else ListItemPosition.Bottom
        )
        if (isDeveloperModeEnabled) {
            SettingsNavItem(
                icon = Icons.Rounded.EmojiEmotions,
                iconBgColor = indigo_light,
                iconTint = indigo_dark,
                title = stringResource(R.string.mascot_playground_title),
                subtitle = stringResource(R.string.mascot_playground_subtitle),
                onClick = { onNavigate(MascotPlayground) },
                position = ListItemPosition.Bottom
            )
        }
    }
}
