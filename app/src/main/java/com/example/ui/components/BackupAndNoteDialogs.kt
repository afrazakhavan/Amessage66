package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestorePage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.data.backup.BackupFileItem
import com.example.data.local.SmsEntity
import com.example.data.model.NoteTagColor
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.viewmodel.BackupRestoreUiState
import com.example.ui.viewmodel.BulkOperationUiState

@Composable
fun noteTagAccentColor(tag: NoteTagColor): Color {
    val ext = LocalExtendedColors.current
    return when (tag) {
        NoteTagColor.IMPORTANT -> MaterialTheme.colorScheme.error
        NoteTagColor.WORK -> MaterialTheme.colorScheme.primary
        NoteTagColor.FOLLOW_UP -> ext.noteAccent
        NoteTagColor.FINANCIAL -> ext.onBankChip
        NoteTagColor.PERSONAL -> MaterialTheme.colorScheme.tertiary
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageNoteDialog(
    sms: SmsEntity,
    onDismiss: () -> Unit,
    onSaveNote: (String?, NoteTagColor?) -> Unit
) {
    val ext = LocalExtendedColors.current
    var noteInput by remember(sms.id) { mutableStateOf(sms.noteText.orEmpty()) }
    var selectedTag by remember(sms.id) { mutableStateOf(sms.noteTagEnum) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ext.noteBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.StickyNote2,
                    contentDescription = null,
                    tint = selectedTag?.let { noteTagAccentColor(it) } ?: ext.noteAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = if (sms.hasNote) "ویرایش یادداشت پیامک" else "افزودن یادداشت شخصی",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            SetDialogImeResize()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = sms.body.take(110) + if (sms.body.length > 110) "..." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { if (it.length <= 400) noteInput = it },
                    label = { Text("یادداشت شما برای این پیامک") },
                    placeholder = { Text("مثلاً: قسط آبان ماه پرداخت شد...") },
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Text("${toPersianDigits(noteInput.length.toString())} / ۴۰۰")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("message_note_input")
                )

                Text(
                    text = "برچسب رنگی یادداشت (اختیاری)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    NoteTagColor.entries.forEach { tag ->
                        val isSelected = selectedTag == tag
                        val accent = noteTagAccentColor(tag)
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTag = if (isSelected) null else tag },
                            label = { Text(tag.titleFa) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.16f),
                                selectedLabelColor = accent
                            ),
                            modifier = Modifier.testTag("note_tag_chip_${tag.key}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveNote(noteInput, selectedTag) },
                modifier = Modifier.testTag("save_note_button")
            ) {
                Text("ثبت یادداشت")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (sms.hasNote) {
                    TextButton(
                        onClick = { onSaveNote(null, null) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("حذف یادداشت")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("انصراف")
                }
            }
        }
    )
}

@Composable
fun BackupRestoreProgressDialog(
    state: BackupRestoreUiState,
    onDismiss: () -> Unit,
    onSubmitPassword: (String) -> Unit = {},
    onShareBackup: ((BackupFileItem) -> Unit)? = null
) {
    if (state is BackupRestoreUiState.Idle) return

    var passwordInput by remember(state) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            if (state is BackupRestoreUiState.Finished || state is BackupRestoreUiState.NeedsPassword) {
                onDismiss()
            }
        },
        title = null,
        text = {
            SetDialogImeResize()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (state) {
                    is BackupRestoreUiState.Running -> {
                        val animProgress by animateFloatAsState(
                            targetValue = state.progress.fraction,
                            animationSpec = tween(260),
                            label = "backupProgress"
                        )
                        Box(
                            modifier = Modifier.size(96.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { animProgress.coerceAtLeast(0.04f) },
                                modifier = Modifier.size(96.dp),
                                strokeWidth = 8.dp,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                strokeCap = StrokeCap.Round
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = if (state.isExport) Icons.Filled.Backup else Icons.Filled.RestorePage,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "${toPersianDigits(state.progress.percent.toString())}٪",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (state.isExport) "در حال تهیه نسخه پشتیبان" else "در حال بازیابی نسخه پشتیبان",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.progress.stageFa,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { animProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        if (state.progress.total > 1) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${toPersianDigits(state.progress.processed.toString())} از ${toPersianDigits(state.progress.total.toString())} مورد",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    is BackupRestoreUiState.NeedsPassword -> {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "فایل پشتیبان رمزنگاری شده است",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "برای رمزگشایی و بازیابی اطلاعات، رمز عبور تعیین‌شده هنگام پشتیبان‌گیری را وارد کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text("رمز عبور پشتیبان") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "نمایش یا مخفی کردن رمز"
                                    )
                                }
                            },
                            isError = state.errorMessageFa != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_password_prompt_input")
                        )
                        state.errorMessageFa?.let { errMsg ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    is BackupRestoreUiState.Finished -> {
                        val badgeColor = if (state.isSuccess) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                        val iconTint = if (state.isSuccess) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }

                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(badgeColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isSuccess) Icons.Filled.CloudDone else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = state.titleFa,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.isSuccess) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = state.detailFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    BackupRestoreUiState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is BackupRestoreUiState.Finished -> {
                    val shareTarget = state.shareableBackupItem
                    if (state.isExport && state.isSuccess && shareTarget != null && onShareBackup != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onShareBackup(shareTarget)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("backup_dialog_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("اشتراک‌گذاری فایل پشتیبان", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                            ) {
                                Text("متوجه شدم")
                            }
                        }
                    } else {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("متوجه شدم")
                        }
                    }
                }
                is BackupRestoreUiState.NeedsPassword -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("انصراف")
                        }
                        Button(
                            onClick = { onSubmitPassword(passwordInput) },
                            enabled = passwordInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("backup_password_submit_button")
                        ) {
                            Text("تأیید و بازیابی")
                        }
                    }
                }
                else -> {
                    OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("لطفاً منتظر بمانید...")
                    }
                }
            }
        }
    )
}

@Composable
fun BulkOperationProgressDialog(
    state: BulkOperationUiState
) {
    if (state !is BulkOperationUiState.Running) return

    val animProgress by animateFloatAsState(
        targetValue = state.fraction,
        animationSpec = tween(220),
        label = "bulkOpProgress"
    )

    AlertDialog(
        onDismissRequest = { /* Non-dismissible while bulk DB batch is running */ },
        title = null,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .testTag("bulk_operation_progress_dialog"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(88.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { animProgress.coerceAtLeast(0.04f) },
                        modifier = Modifier.size(88.dp),
                        strokeWidth = 7.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${toPersianDigits(state.percent.toString())}٪",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = state.titleFa,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { animProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${toPersianDigits(state.processed.toString())} از ${toPersianDigits(state.total.toString())} مورد",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("در حال پردازش دسته‌ای...")
            }
        }
    )
}
