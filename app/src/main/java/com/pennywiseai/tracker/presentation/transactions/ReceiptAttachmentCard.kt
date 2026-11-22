package com.pennywiseai.tracker.presentation.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import android.net.Uri
import com.pennywiseai.tracker.presentation.common.ReceiptPreview
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.DashedLine
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing

@Composable
internal fun ReceiptAttachmentCard(
    model: Uri,
    onView: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    canOpen: Boolean = true,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .txnGlass(MaterialTheme.shapes.large)
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = canOpen, onClick = onView),
        color = Color.Transparent,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(modifier = Modifier.padding(Dimensions.Padding.card)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    Icons.Default.Receipt,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.medium),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.receipt),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (canOpen) {
                    Text(
                        text = stringResource(R.string.receipt_tap_to_view),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_receipt),
                    )
                }
            }
            DashedLine(color = MaterialTheme.colorScheme.outlineVariant)
            // A photo, or a PDF's first page.
            ReceiptPreview(
                uri = model,
                contentDescription = stringResource(R.string.receipt),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = Dimensions.Component.receiptPreviewHeight)
                    .padding(top = Spacing.sm)
                    .clip(MaterialTheme.shapes.medium),
            )
            if (!canOpen) {
                Text(
                    text = stringResource(R.string.txn_detail_receipt_no_pdf_viewer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
        }
    }
}
