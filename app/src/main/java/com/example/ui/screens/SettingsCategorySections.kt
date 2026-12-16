package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.model.FilterStrictness
import com.example.data.model.OtpExpireAction
import com.example.data.model.UnreadNotifFilterMode
import com.example.security.SecurityLockHelper
import com.example.sms.PermissionStatusSnapshot
import com.example.sms.SimCardHelper
import com.example.sms.SimSlotInfo
import com.example.ui.components.formatFullDateTimeFa
import com.example.ui.components.toPersianDigits
import com.example.ui.viewmodel.AiKeyTestState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdAutoDeleteSettingsContent(
    enabled: Boolean,
    selectedMinutes: Int,
    onConfigChange: (enabled: Boolean, minutes: Int) -> Unit,
    onRunManualCleanup: () -> Unit,
    onSaved: () -> Unit = {},
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var draftEnabled by remember(enabled) { mutableStateOf(enabled) }
    var draftMinutes by remember(selectedMinutes) { mutableIntStateOf(selectedMinutes) }
    val hasUnsavedChanges = draftEnabled != enabled || draftMinutes != selectedMinutes

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isVipActive) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ad_auto_delete_vip_lock")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "حذف خودکار تبلیغات ویژه نسخه VIP است",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = "برای فعال‌سازی زمان‌بندی حذف خودکار یا پاکسازی فوری تبلیغات، اشتراک VIP را تهیه کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                    )
                    Button(
                        onClick = onOpenSubscription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("ad_auto_delete_upgrade_button")
                    ) {
                        Text("خرید اشتراک VIP", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        SettingSwitchRow(
            title = "حذف خودکار پیامک‌های تبلیغاتی",
            subtitle = when {
                !isVipActive -> "قفل در نسخه رایگان — فعال‌سازی تنها با اشتراک VIP"
                hasUnsavedChanges && draftEnabled ->
                    "پیش‌نویس — پس از زدن «ذخیره»، تبلیغات قدیمی‌تر از ${UserPreferencesRepository.formatAdAutoDeleteDurationFa(draftMinutes)} حذف می‌شوند"
                hasUnsavedChanges && !draftEnabled ->
                    "پیش‌نویس — برای غیرفعال‌سازی، دکمه «ذخیره تغییرات» را بزنید"
                enabled ->
                    "فعال — تبلیغات قدیمی‌تر از ${UserPreferencesRepository.formatAdAutoDeleteDurationFa(selectedMinutes)} به‌طور خودکار حذف می‌شوند"
                else ->
                    "غیرفعال — تبلیغات تا زمان حذف دستی در قرنطینه می‌مانند"
            },
            checked = draftEnabled,
            enabled = isVipActive,
            onCheckedChange = { wantEnabled ->
                draftEnabled = wantEnabled
            },
            switchTestTag = "ad_auto_delete_switch"
        )

        AnimatedVisibility(visible = draftEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "بازه نگهداری تبلیغات پیش از حذف خودکار:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UserPreferencesRepository.AD_AUTO_DELETE_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = draftMinutes == option.minutes,
                            enabled = isVipActive,
                            onClick = { draftMinutes = option.minutes },
                            label = { Text(option.labelFa) },
                            modifier = Modifier.testTag("ad_auto_delete_duration_${option.minutes}")
                        )
                    }
                }
            }
        }

        if (isVipActive && hasUnsavedChanges) {
            Text(
                text = "تغییرات ذخیره نشده‌اند؛ تا زمانی که دکمه «ذخیره» را نزنید حذف خودکار شروع نمی‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Button(
            onClick = {
                onConfigChange(draftEnabled, draftMinutes)
                onSaved()
            },
            enabled = isVipActive && hasUnsavedChanges,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("ad_auto_delete_save_button")
        ) {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (draftEnabled) "ذخیره و فعال‌سازی حذف خودکار" else "ذخیره تغییرات",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        OutlinedButton(
            onClick = onRunManualCleanup,
            enabled = isVipActive,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("ad_auto_delete_run_now_button")
        ) {
            Icon(Icons.Filled.AutoDelete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (draftEnabled) {
                    "پاکسازی فوری (قدیمی‌تر از ${UserPreferencesRepository.formatAdAutoDeleteDurationFa(draftMinutes)})"
                } else {
                    "پاکسازی فوری تبلیغات قدیمی"
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AdsAndFilterCards(
    settings: UserSettings,
    communityUrlInput: String,
    onCommunityUrlInputChange: (String) -> Unit,
    isSyncingCommunityBlocklist: Boolean,
    onAdAutoDeleteConfigChange: (Boolean, Int) -> Unit,
    onRunManualCleanup: () -> Unit,
    onAutoMarkAdsReadChange: (Boolean) -> Unit,
    onStrictnessChange: (FilterStrictness) -> Unit,
    onWhiteQuarantineBulkChange: (Boolean) -> Unit,
    onSaveCommunityBlocklistUrl: (String) -> Unit,
    onSyncCommunityBlocklistNow: () -> Unit,
    onSpamBankAutoSyncChange: (Boolean) -> Unit = {},
    onBlockLinksFromUnknownChange: (Boolean) -> Unit,
    onAlwaysTrustContactsChange: (Boolean) -> Unit,
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {}
) {
    var showSpamBankSyncWarningDialog by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 0. Daily Cloud Spam Bank Auto-Sync (24h)
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "بروزرسانی خودکار بانک اسپم و کلاهبرداری",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                SettingSwitchRow(
                    title = "همگام‌سازی روزانه از سرور (هر ۲۴ ساعت)",
                    subtitle = "دریافت خودکار جدیدترین شماره‌های مزاحم و تبلیغاتی، کلیدواژه‌های فیشینگ و الگوهای کلاهبرداری از بانک مرکزی سپر پیامک",
                    checked = settings.spamBankAutoSyncEnabled,
                    onCheckedChange = { enabled ->
                        if (!enabled) {
                            showSpamBankSyncWarningDialog = true
                        } else {
                            onSpamBankAutoSyncChange(true)
                        }
                    },
                    switchTestTag = "spam_bank_auto_sync_toggle"
                )
                Text(
                    text = "این قابلیت به‌صورت پیش‌فرض فعال است و وضعیت آن در برنامه ذخیره می‌شود. سینک دستی و ابری ویژه VIP مستقل از این تنظیم همچنان در دسترس است.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showSpamBankSyncWarningDialog) {
            AlertDialog(
                onDismissRequest = { showSpamBankSyncWarningDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("غیرفعال کردن بروزرسانی بانک اسپم؟", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "در صورت خاموش کردن، دیتابیس شماره‌های مشکوک، تبلیغات و کلاهبرداری از سرور بروزرسانی نمی‌شود و برنامه در نهایت نمی‌تواند تبلیغات و پیام‌های خطرناک جدید را تشخیص دهد. بانک قواعد بومی فقط تا زمانی که بروز باشد مؤثر است.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSpamBankSyncWarningDialog = false
                        onSpamBankAutoSyncChange(false)
                    }) {
                        Text("خاموش کن", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSpamBankSyncWarningDialog = false }) {
                        Text("انصراف")
                    }
                }
            )
        }

        // 1. Automatic Ad Deletion
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoDelete, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "حذف خودکار تبلیغات شناسایی‌شده",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                AdAutoDeleteSettingsContent(
                    enabled = settings.adAutoDeleteEnabled,
                    selectedMinutes = settings.adAutoDeleteMinutes,
                    isVipActive = isVipActive,
                    onOpenSubscription = onOpenSubscription,
                    onConfigChange = onAdAutoDeleteConfigChange,
                    onRunManualCleanup = onRunManualCleanup
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                SettingSwitchRow(
                    title = "خوانده‌شدن خودکار تبلیغات در قرنطینه",
                    subtitle = if (isVipActive) {
                        "پیامک‌های تبلیغاتی بدون ایجاد عدد خوانده‌نشده مسدود شوند"
                    } else {
                        "ویژه VIP — در نسخه رایگان تبلیغات با اعلان دریافت می‌شوند"
                    },
                    checked = settings.autoMarkAdsRead,
                    enabled = isVipActive,
                    onCheckedChange = onAutoMarkAdsReadChange
                )
            }
        }

        // 2. Offline Strictness & Link/Contacts Trust
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "حساسیت فیلتر بومی و محافظت لینک",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FilterStrictness.entries.forEach { level ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onStrictnessChange(level) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.strictness == level,
                            onClick = { onStrictnessChange(level) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(level.titleFa, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(level.descriptionFa, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingSwitchRow(
                    title = "سپر ضد فیشینگ لینک‌های ناشناس",
                    subtitle = "پیامک‌های لینک‌دار از شماره‌های غیرمخاطب به‌طور سخت‌گیرانه قرنطینه شوند",
                    checked = settings.blockLinksFromUnknown,
                    onCheckedChange = onBlockLinksFromUnknownChange
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                SettingSwitchRow(
                    title = "اعتماد همیشگی به مخاطبین ذخیره‌شده",
                    subtitle = "پیامک‌های مخاطبین دفترچه تلفن هرگز به تبلیغات منتقل نشوند",
                    checked = settings.alwaysTrustContacts,
                    onCheckedChange = onAlwaysTrustContactsChange
                )
            }
        }

        // 3. White-Quarantine & Community Blocklist
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "قرنطینه سفید و همگام‌سازی لیست عمومی",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                SettingSwitchRow(
                    title = "حالت «قرنطینه سفید» سرشماره‌های انبوه",
                    subtitle = "تمام سرشماره‌های انبوه (۱۰۰۰، ۲۰۰۰، ۳۰۰۰، ۴۰۰۰، ۵۰۰۰، ۹۰۰۰) به‌جز موارد لیست سفید، بانکی و کد تایید معتبر به‌طور پیش‌فرض قرنطینه شوند",
                    checked = settings.whiteQuarantineBulkEnabled,
                    onCheckedChange = onWhiteQuarantineBulkChange
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "همگام‌سازی لیست سیاه عمومی (HTTPS)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "دریافت فهرست به‌روز سرشماره‌ها، کلمات و پیش‌شماره‌های اسپم از منبع معتبر JSON/Text با پروتکل امن HTTPS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val (communityUrlBringIntoView, onCommunityUrlFocus) = rememberBringIntoViewOnFocusGroup()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(communityUrlBringIntoView),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = communityUrlInput,
                        onValueChange = onCommunityUrlInputChange,
                        label = { Text("آدرس لیست عمومی (https://...)") },
                        placeholder = { Text("https://example.ir/blocklist.json") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onCommunityUrlFocus(it.isFocused) }
                            .testTag("settings_community_url_input")
                    )
                if (settings.communityBlocklistLastSync > 0L) {
                    Text(
                        text = "آخرین همگام‌سازی: ${formatFullDateTimeFa(settings.communityBlocklistLastSync)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onSaveCommunityBlocklistUrl(communityUrlInput) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("settings_save_community_url_button")
                    ) {
                        Text("ذخیره آدرس", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = onSyncCommunityBlocklistNow,
                        enabled = !isSyncingCommunityBlocklist && settings.hasCommunityBlocklistUrl,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("settings_sync_community_button")
                    ) {
                        if (isSyncingCommunityBlocklist) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("همگام‌سازی اکنون", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun MessagingAndSimCards(
    settings: UserSettings,
    availableSims: List<SimSlotInfo>,
    signatureInput: String,
    onSignatureInputChange: (String) -> Unit,
    autoResponderMsgInput: String,
    onAutoResponderMsgInputChange: (String) -> Unit,
    onPreferredSimSlotChange: (Int) -> Unit,
    onConfirmBeforeSendChange: (Boolean) -> Unit,
    onDeliveryReportChange: (Boolean) -> Unit,
    onSaveSignature: (String) -> Unit,
    onAutoResponderConfigChange: (Boolean, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Dual-SIM Default Selection
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.SimCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "سیم‌کارت پیش‌فرض ارسال پیامک",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "مشخص کنید پیامک‌های خروجی با کدام سیم‌کارت ارسال شوند یا «هر بار پرسیده شود» را انتخاب کنید تا هنگام ارسال از شما سؤال شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                val sim1Label = availableSims.firstOrNull { it.slotNumber == 1 }?.displayLabelFa ?: "سیم‌کارت ۱"
                val sim2Label = availableSims.firstOrNull { it.slotNumber == 2 }?.displayLabelFa ?: "سیم‌کارت ۲"
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = settings.preferredSimSlot == SimCardHelper.SIM_SLOT_ASK_EVERY_TIME,
                        onClick = { onPreferredSimSlotChange(SimCardHelper.SIM_SLOT_ASK_EVERY_TIME) },
                        label = { Text("هر بار پرسیده شود") },
                        modifier = Modifier.testTag("settings_sim_ask")
                    )
                    FilterChip(
                        selected = settings.preferredSimSlot == SimCardHelper.SIM_SLOT_SYSTEM_DEFAULT,
                        onClick = { onPreferredSimSlotChange(SimCardHelper.SIM_SLOT_SYSTEM_DEFAULT) },
                        label = { Text("پیش‌فرض گوشی") },
                        modifier = Modifier.testTag("settings_sim_0")
                    )
                    FilterChip(
                        selected = settings.preferredSimSlot == 1,
                        onClick = { onPreferredSimSlotChange(1) },
                        label = { Text(sim1Label) },
                        modifier = Modifier.testTag("settings_sim_1")
                    )
                    FilterChip(
                        selected = settings.preferredSimSlot == 2,
                        onClick = { onPreferredSimSlotChange(2) },
                        label = { Text(sim2Label) },
                        modifier = Modifier.testTag("settings_sim_2")
                    )
                }
            }
        }

        // Send options & signature
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "کنترل ارسال و امضای پیامک",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                SettingSwitchRow(
                    title = "تأیید قبل از ارسال پیامک",
                    subtitle = "نمایش پیش‌نمایش گیرنده و متن پیش از ارسال نهایی برای جلوگیری از ارسال اشتباهی",
                    checked = settings.confirmBeforeSend,
                    onCheckedChange = onConfirmBeforeSendChange
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                SettingSwitchRow(
                    title = "گزارش تحویل پیامک ارسالی (Delivery Report)",
                    subtitle = "بررسی وضعیت تحویل پیامک‌های ارسالی به مخاطب",
                    checked = settings.deliveryReportEnabled,
                    onCheckedChange = onDeliveryReportChange
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                val (signatureBringIntoView, onSignatureFocus) = rememberBringIntoViewOnFocusGroup()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(signatureBringIntoView),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = signatureInput,
                        onValueChange = onSignatureInputChange,
                        label = { Text("امضای انتهای پیامک ارسالی (اختیاری)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { onSignatureFocus(it.isFocused) }
                    )
                    Button(
                        onClick = { onSaveSignature(signatureInput) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("ذخیره")
                    }
                }
            }
        }

        // Driving / Meeting Auto-Responder
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "پاسخگوی خودکار حالت رانندگی / جلسه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "در صورت فعال بودن، به پیامک‌های دریافتی از مخاطبین ذخیره‌شده پاسخ خودکار ارسال می‌شود (برای هر مخاطب حداکثر یک‌بار در ۲۴ ساعت).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SettingSwitchRow(
                    title = "فعال‌سازی پاسخ خودکار به مخاطبین",
                    subtitle = if (settings.autoResponderEnabled) "فعال — هنگام دریافت پیامک از مخاطب پاسخ ارسال می‌شود"
                    else "غیرفعال",
                    checked = settings.autoResponderEnabled,
                    onCheckedChange = { enabled ->
                        onAutoResponderConfigChange(enabled, autoResponderMsgInput)
                    }
                )
                val (autoResponderBringIntoView, onAutoResponderFocus) = rememberBringIntoViewOnFocusGroup()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(autoResponderBringIntoView),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = autoResponderMsgInput,
                        onValueChange = onAutoResponderMsgInputChange,
                        label = { Text("متن پیامک پاسخ خودکار") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onAutoResponderFocus(it.isFocused) }
                            .testTag("settings_auto_responder_message_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            onAutoResponderConfigChange(settings.autoResponderEnabled, autoResponderMsgInput)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_save_auto_responder_button")
                    ) {
                        Text("ذخیره تنظیمات پاسخ خودکار")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardOtpNotificationsCards(
    context: Context,
    settings: UserSettings,
    hasNotificationsPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onDashboardUnreadTickerChange: (Boolean) -> Unit,
    onUnreadTickerIntervalChange: (Int) -> Unit,
    onUnreadNotifTickerChange: (Boolean) -> Unit,
    onUnreadNotifShowContentChange: (Boolean) -> Unit,
    onUnreadNotifOngoingChange: (Boolean) -> Unit,
    onUnreadNotifPauseInDndChange: (Boolean) -> Unit,
    onUnreadNotifFilterModeChange: (UnreadNotifFilterMode) -> Unit,
    onNotifyImportantChange: (Boolean) -> Unit,
    onAlwaysShowOtpNotificationsChange: (Boolean) -> Unit,
    onDndEnabledChange: (Boolean) -> Unit,
    onOpenDndDialog: () -> Unit,
    onAutoCopyOtpChange: (Boolean) -> Unit,
    onFloatingOtpOverlayChange: (Boolean) -> Unit,
    onOtpAutoExpireChange: (Int, OtpExpireAction) -> Unit,
    onRunExpiredOtpCleanupNow: () -> Unit,
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {}
) {
    val otpExpireOptions = remember {
        listOf(
            0 to "خاموش",
            24 to "۲۴ ساعت",
            168 to "۷ روز"
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Dashboard Live Unread Ticker + Shared Rotation Interval (VIP only)
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.DashboardCustomize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "کادر گردشی پیام‌های خوانده‌نشده داشبورد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!isVipActive) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable(onClick = onOpenSubscription)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                Text("VIP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            }
                        }
                    }
                }
                SettingSwitchRow(
                    title = "نمایش خودکار پیام‌های خوانده‌نشده در داشبورد",
                    subtitle = if (isVipActive) {
                        "زیر بخش گزارش زنده، پیام‌های خوانده‌نشده به‌صورت تصادفی و بدون تکرار هر ${toPersianDigits(settings.unreadTickerIntervalSeconds.toString())} ثانیه نمایش داده می‌شوند تا آن‌ها را بخوانید"
                    } else {
                        "این قابلیت ویژه اشتراک VIP است و در نسخه رایگان غیرفعال است."
                    },
                    checked = isVipActive && settings.dashboardUnreadTickerEnabled,
                    onCheckedChange = { want ->
                        if (isVipActive) onDashboardUnreadTickerChange(want) else onOpenSubscription()
                    },
                    switchTestTag = "settings_dashboard_unread_ticker_switch"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    text = "بازه تغییر خودکار پیام‌های خوانده‌نشده (داشبورد و اعلان)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UserPreferencesRepository.UNREAD_TICKER_INTERVAL_OPTIONS.forEach { sec ->
                        val label = if (sec == UserPreferencesRepository.DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS) {
                            "${toPersianDigits(sec.toString())} ثانیه (پیش‌فرض)"
                        } else {
                            "${toPersianDigits(sec.toString())} ثانیه"
                        }
                        FilterChip(
                            selected = isVipActive && settings.unreadTickerIntervalSeconds == sec,
                            onClick = {
                                if (isVipActive) onUnreadTickerIntervalChange(sec) else onOpenSubscription()
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("settings_unread_ticker_interval_$sec")
                        )
                    }
                }
                if (!isVipActive) {
                    OutlinedButton(
                        onClick = onOpenSubscription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_dashboard_ticker_vip_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فعال‌سازی با خرید اشتراک VIP")
                    }
                }
            }
        }

        // Unread Messages Notification Ticker ("پیام‌های خوانده‌نشده شما") (VIP only)
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "اعلان گردشی «پیام‌های خوانده‌نشده شما»",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!isVipActive) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable(onClick = onOpenSubscription)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                Text("VIP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            }
                        }
                    }
                }
                SettingSwitchRow(
                    title = "نمایش گردشی خوانده‌نشده‌ها در نوتیفیکیشن",
                    subtitle = if (isVipActive) {
                        "پیام‌های خوانده‌نشده شما هر ${toPersianDigits(settings.unreadTickerIntervalSeconds.toString())} ثانیه با عنوان «پیام‌های خوانده‌نشده شما» در نوار اعلان عوض می‌شوند"
                    } else {
                        "اعلان گردشی خوانده‌نشده‌ها فقط در اشتراک VIP فعال است."
                    },
                    checked = isVipActive && settings.unreadNotifTickerEnabled,
                    onCheckedChange = { want ->
                        if (isVipActive) onUnreadNotifTickerChange(want) else onOpenSubscription()
                    },
                    switchTestTag = "settings_unread_notif_ticker_switch"
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "برای اینکه با اعلان پیام جدید اشتباه گرفته نشود، این اعلان کاملاً بی‌صدا و روی کانال مجزا با عنوان «پیام‌های خوانده‌نشده شما» و برچسب «مرور خودکار» نمایش داده می‌شود.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                if (!isVipActive) {
                    OutlinedButton(
                        onClick = onOpenSubscription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_unread_notif_ticker_vip_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("خرید اشتراک VIP برای اعلان گردشی")
                    }
                }

                if (isVipActive && settings.unreadNotifTickerEnabled && !hasNotificationsPermission) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "برای نمایش اعلان گردشی پیام‌های خوانده‌نشده، مجوز ارسال اعلان‌های اندروید لازم است.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_unread_notif_grant_perm_button")
                            ) {
                                Text("اعطای مجوز اعلان‌ها")
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isVipActive && settings.unreadNotifTickerEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Text(
                            text = "کدام پیام‌ها در اعلان گردشی نمایش داده شوند؟",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UnreadNotifFilterMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.unreadNotifFilterMode == mode,
                                    onClick = { onUnreadNotifFilterModeChange(mode) },
                                    label = { Text(mode.titleFa) },
                                    modifier = Modifier.testTag("settings_unread_notif_filter_${mode.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = settings.unreadNotifFilterMode.subtitleFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        SettingSwitchRow(
                            title = "نمایش متن پیام در اعلان",
                            subtitle = "در صورت خاموش بودن، فقط نام فرستنده و دسته‌بندی برای حفظ حریم خصوصی نمایش داده می‌شود",
                            checked = settings.unreadNotifShowContent,
                            onCheckedChange = onUnreadNotifShowContentChange,
                            switchTestTag = "settings_unread_notif_content_switch"
                        )
                        SettingSwitchRow(
                            title = "ثابت ماندن اعلان در نوار وضعیت",
                            subtitle = "اعلان تا زمان خوانده شدن پیام‌ها یا زدن دکمه «توقف مرور» روی نوار اعلان باقی می‌ماند",
                            checked = settings.unreadNotifOngoing,
                            onCheckedChange = onUnreadNotifOngoingChange,
                            switchTestTag = "settings_unread_notif_ongoing_switch"
                        )
                        SettingSwitchRow(
                            title = "توقف خودکار در ساعات مزاحم نشوید",
                            subtitle = "در بازه استراحت DND اعلان گردشی خوانده‌نشده‌ها پنهان می‌شود",
                            checked = settings.unreadNotifPauseInDnd,
                            onCheckedChange = onUnreadNotifPauseInDndChange,
                            switchTestTag = "settings_unread_notif_dnd_switch"
                        )
                    }
                }
            }
        }

        // Notifications & DND
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "اعلان‌ها و حالت «مزاحم نشوید»",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!isVipActive) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "DND: VIP",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
                SettingSwitchRow(
                    title = "اعلان فقط برای پیام‌های مهم و شخصی",
                    subtitle = "در نسخه VIP تبلیغات کاملاً بی‌صدا هستند و فقط پیام‌های واقعی اعلان دارند.",
                    checked = settings.notifyImportantSms,
                    onCheckedChange = onNotifyImportantChange
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                SettingSwitchRow(
                    title = "نمایش اجباری اعلان کد تایید (حتی در تبلیغات)",
                    subtitle = "پیامک‌های دارای کد تایید واقعی — حتی اگر در بخش تبلیغات دسته‌بندی شوند یا در ساعات «مزاحم نشوید» باشند — اعلان و حباب کپی کد نشان می‌دهند (به‌جز موارد مشکوک و فیشینگ).",
                    checked = settings.alwaysShowOtpNotifications,
                    onCheckedChange = onAlwaysShowOtpNotificationsChange,
                    switchTestTag = "settings_always_show_otp_notifications_switch"
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                SettingSwitchRow(
                    title = "فعال‌سازی مزاحم نشوید هوشمند",
                    subtitle = when {
                        !isVipActive -> "قفل در نسخه رایگان — فقط مخاطبین، بانک‌ها و رمز پویا در ساعات استراحت زنگ بخورند (ویژه VIP)"
                        settings.dndEnabled -> "بازه استراحت: از ${formatClockTimeFa(settings.dndStartHour, settings.dndStartMinute)} تا ${formatClockTimeFa(settings.dndEndHour, settings.dndEndMinute)}"
                        else -> "در ساعات استراحت فقط مخاطبین، بانک‌ها و کدهای تایید با صدا اعلان می‌شوند"
                    },
                    checked = isVipActive && settings.dndEnabled,
                    enabled = isVipActive,
                    onCheckedChange = onDndEnabledChange
                )
                OutlinedButton(
                    onClick = {
                        if (isVipActive) onOpenDndDialog() else onOpenSubscription()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("settings_edit_dnd_hours_button")
                ) {
                    Icon(
                        imageVector = if (isVipActive) Icons.Filled.Schedule else Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isVipActive) {
                            "تنظیم ساعت شروع و پایان (${formatClockTimeFa(settings.dndStartHour, settings.dndStartMinute)} تا ${formatClockTimeFa(settings.dndEndHour, settings.dndEndMinute)})"
                        } else {
                            "فعال‌سازی مزاحم نشوید با اشتراک VIP"
                        }
                    )
                }
            }
        }

        // Smart OTP
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "هوشمندی کد تایید (OTP) و پاکسازی خودکار",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                SettingSwitchRow(
                    title = "کپی خودکار کد تایید هنگام دریافت",
                    subtitle = "به محض دریافت پیامک کد ورود یا رمز پویا، کد به‌صورت خودکار در حافظه کپی شود",
                    checked = settings.autoCopyOtpOnReceive,
                    onCheckedChange = onAutoCopyOtpChange
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                SettingSwitchRow(
                    title = "نمایش حباب شناور کد تایید (Floating OTP Pill)",
                    subtitle = "نمایش بنر سریع کپی کد در بالای صفحه هنگام باز بودن برنامه",
                    checked = settings.floatingOtpOverlayEnabled,
                    onCheckedChange = onFloatingOtpOverlayChange
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "پاکسازی خودکار کدهای تایید منقضی‌شده",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "پیامک‌های قدیمی کد تایید پس از گذشت زمان انتخابی (به‌جز موارد سنجاق‌شده یا یادداشت‌دار) آرشیو یا به زباله‌دان منتقل می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    otpExpireOptions.forEach { (hours, label) ->
                        FilterChip(
                            selected = settings.otpAutoExpireHours == hours,
                            onClick = { onOtpAutoExpireChange(hours, settings.otpExpireAction) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("settings_otp_expire_hours_$hours")
                        )
                    }
                }
                if (settings.otpAutoExpireHours > 0) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OtpExpireAction.entries.forEach { action ->
                            FilterChip(
                                selected = settings.otpExpireAction == action,
                                onClick = { onOtpAutoExpireChange(settings.otpAutoExpireHours, action) },
                                label = { Text(action.titleFa) },
                                modifier = Modifier.testTag("settings_otp_expire_action_${action.name}")
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onRunExpiredOtpCleanupNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("settings_run_otp_cleanup_button")
                ) {
                    Icon(Icons.Filled.AutoDelete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("پاکسازی فوری کدهای تایید منقضی")
                }
            }
        }
    }
}

@Composable
internal fun SecurityAndPrivacyCards(
    settings: UserSettings,
    biometricSupported: Boolean,
    onShowSetupPinDialog: () -> Unit,
    onDisableAppLock: () -> Unit,
    onBiometricLockChange: (Boolean) -> Unit,
    onPrivacyScreenShieldChange: (Boolean) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "امنیت و حریم خصوصی",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "قفل امنیتی ورود با رمز عبور (PIN)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (settings.appLockEnabled) "فعال — برای ورود رمز عبور درخواست می‌شود"
                        else "غیرفعال — محافظت رمزنگاری‌شده با SHA-256",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.appLockEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) onShowSetupPinDialog() else onDisableAppLock()
                    },
                    modifier = Modifier.testTag("settings_app_lock_switch")
                )
            }

            if (settings.appLockEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onShowSetupPinDialog,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("تغییر رمز عبور برنامه")
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ورود با اثر انگشت / تشخیص چهره",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = if (biometricSupported) "بازگشایی سریع قفل برنامه با حسگر بیومتریک در کنار رمز پین"
                            else "حسگر بیومتریک روی این دستگاه تعریف یا فعال نشده است",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.biometricLockEnabled && biometricSupported,
                        enabled = biometricSupported,
                        onCheckedChange = onBiometricLockChange,
                        modifier = Modifier.testTag("settings_biometric_lock_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "محرمانگی اعلان روی صفحه قفل فعال است: هنگام قفل بودن برنامه، متن پیامک و کد تایید (OTP) در اعلان‌های صفحه قفل پنهان می‌شوند.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingSwitchRow(
                title = "محافظت صفحه و ضد اسکرین‌شات (FLAG_SECURE)",
                subtitle = "جلوگیری از عکس‌برداری و ضبط صفحه یا سوءاستفاده برنامه‌های مخرب",
                checked = settings.privacyScreenShield,
                onCheckedChange = onPrivacyScreenShieldChange
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun GeminiAiSettingsCard(
    context: Context,
    settings: UserSettings,
    aiKeyTestState: AiKeyTestState,
    apiKeyInput: String,
    onApiKeyInputChange: (String) -> Unit,
    selectedModel: String,
    onSelectedModelChange: (String) -> Unit,
    showKey: Boolean,
    onToggleShowKey: () -> Unit,
    showGuide: Boolean,
    onToggleShowGuide: () -> Unit,
    onTestAndSaveKey: (String, String) -> Unit,
    onClearKey: () -> Unit,
    onAiAutoReviewChange: (Boolean) -> Unit
) {
    val modelChoices = remember {
        listOf(
            "gemini-2.5-flash" to "gemini-2.5-flash (پیشنهادی • رایگان)",
            "gemini-2.5-flash-lite" to "gemini-2.5-flash-lite (سریع‌ترین)"
        )
    }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "اتصال اکانت رایگان Gemini (اختیاری)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (settings.hasGeminiKey) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = if (settings.hasGeminiKey) "متصل" else "آفلاین",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.hasGeminiKey) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "هر کاربر کلید رایگان Google AI Studio خودش را متصل می‌کند تا هیچ هزینه‌ای برای شما ایجاد نشود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleShowGuide() }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "راهنمای دریافت کلید رایگان",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (showGuide) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = showGuide) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "۱. وارد Google AI Studio شوید.\n۲. روی Create API Key بزنید (پلن Free Tier رایگان است).\n۳. کلید را در کادر زیر وارد و تست کنید.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val safeUrl = SecurityLockHelper.sanitizeExternalUrl("https://aistudio.google.com/apikey")
                                if (safeUrl != null) {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("باز کردن Google AI Studio")
                        }
                    }
                }
            }

            val (apiKeyBringIntoView, onApiKeyFocus) = rememberBringIntoViewOnFocusGroup()
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = onApiKeyInputChange,
                label = { Text("کلید شخصی Gemini API Key") },
                placeholder = { Text("AIzaSy...") },
                leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onToggleShowKey) {
                        Icon(
                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(R.string.cd_toggle_key_visibility)
                        )
                    }
                },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(apiKeyBringIntoView)
                    .onFocusChanged { onApiKeyFocus(it.isFocused) }
                    .testTag("gemini_api_key_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                modelChoices.forEach { (modelId, label) ->
                    FilterChip(
                        selected = selectedModel == modelId,
                        onClick = { onSelectedModelChange(modelId) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (aiKeyTestState) {
                is AiKeyTestState.Success -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(aiKeyTestState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                is AiKeyTestState.Error -> {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = aiKeyTestState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                else -> Unit
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onTestAndSaveKey(apiKeyInput, selectedModel) },
                    enabled = aiKeyTestState !is AiKeyTestState.Testing,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_gemini_key_button")
                ) {
                    if (aiKeyTestState is AiKeyTestState.Testing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("در حال تست...")
                    } else {
                        Text("تست و ذخیره کلید")
                    }
                }
                if (settings.hasGeminiKey) {
                    TextButton(
                        onClick = {
                            onApiKeyInputChange("")
                            onClearKey()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("حذف کلید", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (settings.hasGeminiKey) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                SettingSwitchRow(
                    title = "بررسی خودکار پیام‌های مشکوک با Gemini",
                    subtitle = "فقط پیام‌های مرزی جهت صرفه‌جویی در سهمیه ارسال می‌شوند.",
                    checked = settings.aiAutoReviewEnabled,
                    onCheckedChange = onAiAutoReviewChange
                )
            }
        }
    }
}

@Composable
internal fun PermissionsAndIntroCards(
    permissionSnapshot: PermissionStatusSnapshot,
    onRequestDefaultSms: () -> Unit,
    onRequestAllPermissions: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "برنامه پیش‌فرض پیامک و مجوزها",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                PermissionSummaryLine("برنامه پیش‌فرض پیامک گوشی", permissionSnapshot.isDefaultSmsApp)
                PermissionSummaryLine("خواندن، دریافت و ارسال SMS", permissionSnapshot.allCoreSmsGranted)
                PermissionSummaryLine("دسترسی به مخاطبین (Contacts)", permissionSnapshot.hasReadContacts)
                PermissionSummaryLine("تشخیص وضعیت دو سیم‌کارت", permissionSnapshot.hasReadPhoneState)
                PermissionSummaryLine("دسترسی اعلان پیام‌های مهم", permissionSnapshot.hasNotifications)

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!permissionSnapshot.isDefaultSmsApp) {
                        Button(
                            onClick = onRequestDefaultSms,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("settings_set_default_sms_button")
                        ) {
                            Text("تنظیم پیش‌فرض", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(
                        onClick = onRequestAllPermissions,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("بروزرسانی مجوزها", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "معرفی و اینترو انیمیشنی برنامه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "مرور انیمیشنی بخش‌های اصلی سپر پیامک شامل ضدتبلیغ هوشمند، صندوق، قوانین پیش‌شماره، حباب OTP و حریم خصوصی.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onReplayOnboarding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("settings_replay_onboarding_button")
                ) {
                    Text("مشاهده مجدد اینترو برنامه")
                }
            }
        }
    }
}

@Composable
internal fun PermissionSummaryLine(title: String, granted: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = title, style = MaterialTheme.typography.bodySmall)
        Text(
            text = if (granted) "فعال ✓" else "نیاز به تأیید",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    switchTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberBringIntoViewOnFocusGroup(): Pair<BringIntoViewRequester, (Boolean) -> Unit> {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var isFocused by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)

    LaunchedEffect(isFocused, imeBottom) {
        if (isFocused) {
            requester.bringIntoView()
            delay(if (imeBottom > 0) 120L else 260L)
            requester.bringIntoView()
        }
    }

    return requester to { focused ->
        isFocused = focused
        if (focused) {
            scope.launch {
                delay(260L)
                requester.bringIntoView()
            }
        }
    }
}

internal fun formatClockTimeFa(hour: Int, minute: Int): String {
    val h = hour.coerceIn(0, 23).toString().padStart(2, '0')
    val m = minute.coerceIn(0, 59).toString().padStart(2, '0')
    return toPersianDigits("$h:$m")
}

@Composable
internal fun DndTimeStepperRow(
    label: String,
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = formatClockTimeFa(hour, minute),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onHourChange(hour - 1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "کاهش ساعت")
                    }
                    Text(
                        text = "${toPersianDigits(hour.toString().padStart(2, '0'))} س",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center
                    )
                    IconButton(
                        onClick = { onHourChange(hour + 1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "افزایش ساعت")
                    }
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onMinuteChange(minute - 15) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "کاهش دقیقه")
                    }
                    Text(
                        text = "${toPersianDigits(minute.toString().padStart(2, '0'))} د",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center
                    )
                    IconButton(
                        onClick = { onMinuteChange(minute + 15) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "افزایش دقیقه")
                    }
                }
            }
        }
    }
}
