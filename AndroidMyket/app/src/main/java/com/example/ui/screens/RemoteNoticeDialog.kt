package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.billing.RemoteDialogDto
import com.example.ui.RemoteActionLinkResolver

@Composable
fun RemoteNoticeDialog(
    dialog: RemoteDialogDto,
    onDismiss: () -> Unit,
    onShowFeedback: (String) -> Unit,
    onNavigateAppLink: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var promoCopied by remember(dialog.id) { mutableStateOf(false) }
    val isMandatory = dialog.isMandatory
    val isUpdate = dialog.dialogType == "update"
    val isWarning = dialog.dialogType == "warning" || isMandatory

    val accentColor = when {
        isWarning -> MaterialTheme.colorScheme.error
        isUpdate -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }
    val containerTint = when {
        isWarning -> MaterialTheme.colorScheme.errorContainer
        isUpdate -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val icon = when {
        isUpdate -> Icons.Filled.SystemUpdate
        isWarning -> Icons.Filled.WarningAmber
        else -> Icons.Filled.Campaign
    }

    AlertDialog(
        onDismissRequest = {
            if (!isMandatory && dialog.dismissible) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory && dialog.dismissible,
            dismissOnClickOutside = !isMandatory && dialog.dismissible
        ),
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(containerTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(30.dp)
                )
            }
        },
        title = {
            Text(
                text = dialog.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = dialog.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val promo = dialog.promoCode?.trim()?.takeIf { it.isNotBlank() }
                if (promo != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accentColor.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "کد هدیه / تخفیف",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "\u2066$promo\u2069",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accentColor
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Promo Code", promo))
                                    promoCopied = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("remote_dialog_copy_promo_button")
                            ) {
                                Icon(
                                    imageVector = if (promoCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (promoCopied) "کپی شد" else "کپی کد",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                if (isMandatory) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "برای ادامه استفاده از برنامه، انجام این اقدام الزامی است.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isMandatory && dialog.dismissible) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("remote_dialog_dismiss_button")
                    ) {
                        Text("بعداً / بستن")
                    }
                }
                val ctaLabel = dialog.ctaText?.takeIf { it.isNotBlank() }
                    ?: if (isUpdate) "بروزرسانی برنامه" else "متوجه شدم"
                Button(
                    onClick = {
                        val url = RemoteActionLinkResolver
                            .withPromoCode(dialog.ctaUrl, dialog.promoCode)
                            .orEmpty()
                        val safeWebUrl = com.example.security.SecurityLockHelper.sanitizeExternalUrl(url)
                        when {
                            url.startsWith("app://", ignoreCase = true) -> {
                                onNavigateAppLink(url)
                                if (!isMandatory) onDismiss()
                            }
                            safeWebUrl != null ||
                                url.startsWith("bazaar://", ignoreCase = true) ||
                                url.startsWith("myket://", ignoreCase = true) -> {
                                val target = Uri.parse(safeWebUrl ?: url)
                                val opened = runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, target).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                    true
                                }.getOrDefault(false)
                                if (!opened) {
                                    onShowFeedback("امکان باز کردن لینک در این دستگاه وجود ندارد.")
                                } else if (!isMandatory) {
                                    onDismiss()
                                }
                            }
                            !isMandatory -> onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("remote_dialog_cta_button")
                ) {
                    Text(ctaLabel)
                }
            }
        }
    )
}
