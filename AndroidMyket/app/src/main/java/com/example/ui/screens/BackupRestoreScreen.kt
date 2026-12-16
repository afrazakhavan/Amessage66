package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestorePage
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.backup.BackupFileItem
import com.example.data.model.BackupSelectionOptions
import com.example.domain.classifier.IranianEntityMetadata
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance
import com.example.ui.viewmodel.DashboardStats
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun BackupRestoreScreen(
    backupFiles: List<BackupFileItem>,
    selectedPaths: Set<String>,
    stats: DashboardStats,
    rulesCount: Int,
    backupSelection: BackupSelectionOptions = BackupSelectionOptions(),
    onBackupSelectionChange: (BackupSelectionOptions) -> Unit = {},
    onCreateManagedBackup: (password: String?) -> Unit,
    onCreateAndShareBackup: (password: String?) -> Unit = {},
    onExportBackupExternal: (password: String?) -> Unit,
    onImportBackupExternal: () -> Unit,
    onRestoreFromFile: (String) -> Unit,
    onSaveCopyToExternal: (BackupFileItem) -> Unit,
    onShareBackup: (BackupFileItem) -> Unit = {},
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSingle: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onRefreshList: () -> Unit,
    onOpenDrawer: () -> Unit,
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appearance = LocalUiAppearance.current
    val ext = LocalExtendedColors.current

    var selectionModeActive by remember { mutableStateOf(false) }
    var pendingRestoreItem by remember { mutableStateOf<BackupFileItem?>(null) }
    var pendingDeleteSingleItem by remember { mutableStateOf<BackupFileItem?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    var encryptEnabled by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    var backupPasswordConfirm by remember { mutableStateOf("") }
    var showBackupPassword by remember { mutableStateOf(false) }
    val passwordError = when {
        !encryptEnabled -> null
        backupPassword.isBlank() -> "رمز عبور فایل پشتیبان را وارد کنید."
        backupPassword.length < 4 -> "رمز عبور باید حداقل ۴ کاراکتر باشد."
        backupPassword != backupPasswordConfirm -> "تکرار رمز عبور مطابقت ندارد."
        else -> null
    }
    val effectivePassword = if (encryptEnabled && passwordError == null) backupPassword else null

    val isSelectionActive = selectionModeActive || selectedPaths.isNotEmpty()
    val totalVaultSizeBytes = remember(backupFiles) { backupFiles.sumOf { it.sizeBytes } }

    pendingRestoreItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRestoreItem = null },
            title = { Text("بازیابی فایل پشتیبان") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "آیا می‌خواهید اطلاعات نسخه زیر به پیامک‌ها و قوانین فعلی اضافه/بازیابی شود؟",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = target.fileName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "تاریخ: ${toPersianDigits(IranianEntityMetadata.formatJalaliDateTimeFa(target.lastModifiedMillis))} • حجم: ${formatBackupFileSizeFa(target.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val path = target.filePath
                        pendingRestoreItem = null
                        onRestoreFromFile(path)
                    },
                    modifier = Modifier.testTag("confirm_restore_backup_button")
                ) {
                    Text("شروع بازیابی")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreItem = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    pendingDeleteSingleItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSingleItem = null },
            title = { Text("حذف فایل پشتیبان") },
            text = {
                Text(
                    text = "آیا از حذف دائمی فایل «${target.fileName}» مطمئن هستید؟ این عمل قابل بازگشت نیست."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val path = target.filePath
                        pendingDeleteSingleItem = null
                        onDeleteSingle(path)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_single_backup_button")
                ) {
                    Text("حذف فایل")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSingleItem = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("حذف دسته‌جمعی فایل‌های پشتیبان") },
            text = {
                Text(
                    text = "آیا از حذف دائمی ${toPersianDigits(selectedPaths.size.toString())} فایل پشتیبان انتخاب‌شده مطمئن هستید؟"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirm = false
                        selectionModeActive = false
                        onDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_batch_delete_backup_button")
                ) {
                    Text("حذف همه (${toPersianDigits(selectedPaths.size.toString())})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("backup_restore_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("backup_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پشتیبان‌گیری و بازیابی",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مدیریت نسخه‌های پشتیبان، بازگردانی سریع و حذف تکی یا دسته‌ای",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshList,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("backup_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_backups),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
        ) {

        if (!isVipActive) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_vip_lock_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "پشتیبان‌گیری و بازیابی ویژه اشتراک VIP است",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Text(
                            text = "با اشتراک VIP از کل پیامک‌ها و قوانین خود نسخه پشتیبان رمزنگاری‌شده (AES) بگیرید و هر زمان بازیابی کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                        )
                        Button(
                            onClick = onOpenSubscription,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("backup_upgrade_vip_button")
                        ) {
                            Text("خرید اشتراک VIP", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Hero Vault Card
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "خزانه امن نسخه‌های پشتیبان",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${toPersianDigits(backupFiles.size.toString())} فایل ذخیره شده • حجم کل ${formatBackupFileSizeFa(totalVaultSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Text(
                            text = "نسخه پشتیبان شامل تمام پیامک‌ها، یادداشت‌های محرمانه، پیام‌های سنجاق‌شده، علاقه‌مندی‌ها، قوانین شخصی، تنظیمات و پاسخ‌های سریع است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BackupStatPill("${toPersianDigits(stats.totalMessages.toString())} پیامک")
                            BackupStatPill("${toPersianDigits(rulesCount.toString())} قانون شخصی")
                            BackupStatPill("${toPersianDigits(stats.favoritesCount.toString())} علاقه‌مندی")
                            BackupStatPill("تنظیمات + پاسخ سریع")
                        }
                    }
                }
            }
        }

        // Actions Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isVipActive) 1f else 0.6f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "عملیات پشتیبان‌گیری و بازیابی",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "رمزگذاری فایل پشتیبان با رمز عبور (AES)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "در صورت فعال‌سازی، بازیابی فایل نیازمند وارد کردن این رمز خواهد بود.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = encryptEnabled,
                            onCheckedChange = {
                                encryptEnabled = it
                                if (!it) {
                                    backupPassword = ""
                                    backupPasswordConfirm = ""
                                }
                            },
                            enabled = isVipActive,
                            modifier = Modifier.testTag("backup_encrypt_switch")
                        )
                    }

                    AnimatedVisibility(visible = encryptEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = backupPassword,
                                onValueChange = { backupPassword = it },
                                enabled = isVipActive,
                                label = { Text("رمز عبور فایل پشتیبان (حداقل ۴ کاراکتر)") },
                                singleLine = true,
                                visualTransformation = if (showBackupPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showBackupPassword = !showBackupPassword }) {
                                        Icon(
                                            imageVector = if (showBackupPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "نمایش یا مخفی کردن رمز"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_encrypt_password_input")
                            )
                            OutlinedTextField(
                                value = backupPasswordConfirm,
                                onValueChange = { backupPasswordConfirm = it },
                                enabled = isVipActive,
                                label = { Text("تکرار رمز عبور") },
                                singleLine = true,
                                visualTransformation = if (showBackupPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                isError = backupPasswordConfirm.isNotEmpty() && backupPassword != backupPasswordConfirm,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_encrypt_password_confirm_input")
                            )
                            passwordError?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Text(
                        text = "انتخاب موارد برای پشتیبان‌گیری (پیامک‌ها، تنظیمات، قوانین و...)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        androidx.compose.material3.AssistChip(
                            onClick = { onBackupSelectionChange(BackupSelectionOptions()) },
                            enabled = isVipActive,
                            label = { Text("همه موارد", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("backup_preset_all")
                        )
                        androidx.compose.material3.AssistChip(
                            onClick = {
                                onBackupSelectionChange(
                                    BackupSelectionOptions(
                                        includeMessages = true,
                                        includeRules = false,
                                        includeFavorites = false,
                                        includeSimPrefs = false,
                                        includeSettings = false,
                                        includeQuickReplies = false
                                    )
                                )
                            },
                            enabled = isVipActive,
                            label = { Text("فقط پیامک‌ها", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("backup_preset_messages_only")
                        )
                        androidx.compose.material3.AssistChip(
                            onClick = {
                                onBackupSelectionChange(
                                    BackupSelectionOptions(
                                        includeMessages = false,
                                        includeRules = true,
                                        includeFavorites = true,
                                        includeSimPrefs = true,
                                        includeSettings = true,
                                        includeQuickReplies = true
                                    )
                                )
                            },
                            enabled = isVipActive,
                            label = { Text("تنظیمات و قوانین", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("backup_preset_settings_rules")
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val parts = listOf(
                            Triple("پیامک‌ها", backupSelection.includeMessages) { v: Boolean ->
                                onBackupSelectionChange(backupSelection.copy(includeMessages = v))
                            },
                            Triple("قوانین شخصی", backupSelection.includeRules) { v: Boolean ->
                                onBackupSelectionChange(backupSelection.copy(includeRules = v))
                            },
                            Triple("علاقه‌مندی‌ها", backupSelection.includeFavorites) { v: Boolean ->
                                onBackupSelectionChange(backupSelection.copy(includeFavorites = v))
                            },
                            Triple("تنظیمات سیم‌کارت", backupSelection.includeSimPrefs) { v: Boolean ->
                                onBackupSelectionChange(backupSelection.copy(includeSimPrefs = v))
                            },
                            Triple("تنظیمات برنامه", backupSelection.includeSettings) { v: Boolean ->
                                onBackupSelectionChange(backupSelection.copy(includeSettings = v))
                            },
                            Triple("پاسخ‌های سریع", backupSelection.includeQuickReplies) { v: Boolean ->
                                onBackupSelectionChange(backupSelection.copy(includeQuickReplies = v))
                            }
                        )
                        parts.forEach { (label, checked, onToggle) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clickable(enabled = isVipActive) { onToggle(!checked) }
                                    .padding(end = 6.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = isVipActive,
                                    onCheckedChange = onToggle
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Button(
                        onClick = {
                            onCreateManagedBackup(effectivePassword)
                            if (encryptEnabled && passwordError == null) {
                                backupPassword = ""
                                backupPasswordConfirm = ""
                                encryptEnabled = false
                            }
                        },
                        enabled = isVipActive && backupSelection.hasAnySelected && (!encryptEnabled || passwordError == null),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("create_managed_backup_button")
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (encryptEnabled) "تهیه پشتیبان رمزنگاری‌شده" else "تهیه نسخه پشتیبان جدید (ذخیره در لیست)",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                onCreateAndShareBackup(effectivePassword)
                                if (encryptEnabled && passwordError == null) {
                                    backupPassword = ""
                                    backupPasswordConfirm = ""
                                    encryptEnabled = false
                                }
                            },
                            enabled = isVipActive && backupSelection.hasAnySelected && (!encryptEnabled || passwordError == null),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("create_and_share_backup_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "تهیه و اشتراک‌گذاری",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (backupFiles.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onShareBackup(backupFiles.first()) },
                                enabled = isVipActive,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("share_latest_backup_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "اشتراک‌گذاری آخرین فایل",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onExportBackupExternal(effectivePassword) },
                            enabled = isVipActive && backupSelection.hasAnySelected && (!encryptEnabled || passwordError == null),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("export_external_backup_button")
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("خروجی در حافظه گوشی", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onImportBackupExternal,
                            enabled = isVipActive,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("import_external_backup_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("بازیابی از فایل حافظه", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Section Header + Selection Mode Toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "فایل‌های پشتیبان ذخیره‌شده",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (backupFiles.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = toPersianDigits(backupFiles.size.toString()),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (backupFiles.isNotEmpty()) {
                    TextButton(
                        enabled = isVipActive,
                        onClick = {
                            if (isSelectionActive) {
                                selectionModeActive = false
                                onClearSelection()
                            } else {
                                selectionModeActive = true
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("backup_toggle_selection_mode")
                    ) {
                        Icon(
                            imageVector = if (isSelectionActive) Icons.Filled.Close else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isSelectionActive) "انصراف از انتخاب" else "انتخاب چندتایی")
                    }
                }
            }
        }

        // Batch Selection Toolbar
        item {
            AnimatedVisibility(visible = isSelectionActive && backupFiles.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${toPersianDigits(selectedPaths.size.toString())} مورد انتخاب شده",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    if (selectedPaths.size == backupFiles.size) onClearSelection() else onSelectAll()
                                },
                                modifier = Modifier.testTag("backup_select_all_button")
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (selectedPaths.size == backupFiles.size) "لغو همه" else "انتخاب همه")
                            }
                            Button(
                                onClick = { showBatchDeleteConfirm = true },
                                enabled = selectedPaths.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("backup_batch_delete_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("حذف گروهی")
                            }
                        }
                    }
                }
            }
        }

        if (backupFiles.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "هنوز فایل پشتیبانی در لیست ذخیره نشده است",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "با زدن دکمه «تهیه نسخه پشتیبان جدید» در بالا، فایل JSON همراه با تاریخ و حجم در اینجا ثبت می‌شود تا هر زمان خواستید بازیابی یا حذف کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(backupFiles, key = { it.filePath }) { item ->
                val isSelected = selectedPaths.contains(item.filePath)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) ext.selectedCardBg else MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 1.4.dp else 0.8.dp,
                        color = if (isSelected) ext.selectedCardBorder else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isVipActive) 1f else 0.7f)
                        .combinedClickable(
                            enabled = isVipActive,
                            onClick = {
                                if (isSelectionActive) {
                                    onToggleSelect(item.filePath)
                                }
                            },
                            onLongClick = {
                                if (isVipActive) {
                                    selectionModeActive = true
                                    onToggleSelect(item.filePath)
                                }
                            }
                        )
                        .testTag("backup_file_card_${item.fileName}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isSelectionActive) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { onToggleSelect(item.filePath) },
                                    modifier = Modifier.testTag("backup_checkbox_${item.fileName}")
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = item.fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "تاریخ: ${toPersianDigits(IranianEntityMetadata.formatJalaliDateTimeFa(item.lastModifiedMillis))}  •  حجم: ${formatBackupFileSizeFa(item.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { pendingDeleteSingleItem = item },
                                enabled = isVipActive,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("delete_backup_${item.fileName}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_backup),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        if (item.messagesCount != null || item.rulesCount != null || item.favoritesCount != null || item.isEncrypted || item.includesSettings) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (item.isEncrypted) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "رمزنگاری AES",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                                item.messagesCount?.let { count ->
                                    BackupMetaChip("${toPersianDigits(count.toString())} پیامک")
                                }
                                item.rulesCount?.let { count ->
                                    BackupMetaChip("${toPersianDigits(count.toString())} قانون")
                                }
                                item.favoritesCount?.let { count ->
                                    BackupMetaChip("${toPersianDigits(count.toString())} علاقه‌مندی")
                                }
                                if (item.includesSettings) {
                                    BackupMetaChip("شامل تنظیمات و پاسخ سریع")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { pendingRestoreItem = item },
                                    enabled = isVipActive,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("restore_backup_${item.fileName}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestorePage,
                                        contentDescription = stringResource(R.string.cd_restore_backup),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "بازیابی",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = { onShareBackup(item) },
                                    enabled = isVipActive,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("share_backup_${item.fileName}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = stringResource(R.string.cd_share_backup),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "اشتراک‌گذاری",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { onSaveCopyToExternal(item) },
                                enabled = isVipActive,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("export_copy_backup_${item.fileName}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FileDownload,
                                    contentDescription = stringResource(R.string.cd_export_backup_copy),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ذخیره کپی در حافظه گوشی",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun BackupStatPill(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun BackupMetaChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

internal fun formatBackupFileSizeFa(sizeBytes: Long): String {
    if (sizeBytes < 1024L) {
        return "${toPersianDigits(sizeBytes.toString())} بایت"
    }
    val kb = sizeBytes / 1024.0
    if (kb < 1024.0) {
        val text = if (kb >= 10.0) kb.toInt().toString() else String.format(Locale.US, "%.1f", kb)
        return "${toPersianDigits(text)} کیلوبایت"
    }
    val mb = kb / 1024.0
    val text = String.format(Locale.US, "%.2f", mb)
    return "${toPersianDigits(text)} مگابایت"
}
