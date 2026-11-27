package com.pennywiseai.tracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Messages

/**
 * Top-of-Home card while SMS can't be read: nothing gets tracked without it, so it sits
 * above the fold rather than at the bottom of the list. A [NoticeCard] in the warning tone.
 */
@Composable
fun SmsAccessCard(
    access: SmsAccess,
    modifier: Modifier = Modifier,
    onRequest: () -> Unit = access.request,
) {
    NoticeCard(
        icon = Iconax.Messages,
        title = stringResource(R.string.sms_access_card_title),
        body = stringResource(
            if (access.blocked) R.string.sms_access_blocked_hint else R.string.sms_access_card_body
        ),
        tone = NoticeTone.Warning,
        actionLabel = stringResource(
            if (access.blocked) R.string.sms_access_open_settings else R.string.sms_access_allow
        ),
        onAction = onRequest,
        modifier = modifier,
    )
}
