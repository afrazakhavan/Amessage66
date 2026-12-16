package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.model.FilterStrictness
import com.example.data.model.OtpExpireAction
import com.example.data.model.UnreadNotifFilterMode
import com.example.security.BiometricAuthHelper
import com.example.sms.PermissionStatusSnapshot
import com.example.sms.SimCardHelper
import com.example.sms.SimSlotInfo
import com.example.ui.components.toPersianDigits
import com.example.ui.viewmodel.AiKeyTestState

enum class SettingsCategory(
    val titleFa: String,
    val descriptionFa: String,
    val icon: ImageVector,
    val searchKeywords: String
) {
    ADS_FILTER(
        titleFa = "تبلیغات و فیلتر هوشمند",
        descriptionFa = "حذف خودکار تبلیغات، حساسیت فیلتر، لینک‌های ناشناس، قرنطینه سفید و لیست سیاه",
        icon = Icons.Filled.Shield,
        searchKeywords = "تبلیغات حذف خودکار فیلتر حساسیت لینک قرنطینه سفید لیست سیاه مخاطبین اعتماد"
    ),
    MESSAGING_SIM(
        titleFa = "پیامک‌رسان و سیم‌کارت",
        descriptionFa = "سیم‌کارت پیش‌فرض، تایید ارسال، گزارش تحویل، امضا و پاسخگوی خودکار",
        icon = Icons.Filled.SimCard,
        searchKeywords = "سیم کارت امضا تحویل تایید ارسال پاسخگو رانندگی جلسه پیامک"
    ),
    DASHBOARD_OTP_NOTIFS(
        titleFa = "اعلان‌ها، داشبورد و کد تایید",
        descriptionFa = "کادر و اعلان گردشی پیام‌های خوانده‌نشده، مزاحم نشوید VIP و حباب OTP",
        icon = Icons.Filled.NotificationsActive,
        searchKeywords = "داشبورد خوانده نشده گردشی اعلان نوتیفیکیشن مزاحم نشوید کد تایید رمز پویا حباب تبلیغات فیشینگ"
    ),
    SECURITY_PRIVACY(
        titleFa = "امنیت و حریم خصوصی",
        descriptionFa = "قفل پین، اثر انگشت / چهره و محافظت ضد اسکرین‌شات",
        icon = Icons.Filled.Lock,
        searchKeywords = "امنیت حریم خصوصی قفل رمز پین اثر انگشت بیومتریک اسکرین شات"
    ),
    AI_GEMINI(
        titleFa = "هوش مصنوعی Gemini",
        descriptionFa = "اتصال کلید شخصی Google AI Studio، انتخاب مدل و بررسی پیام‌های مرزی",
        icon = Icons.Filled.AutoAwesome,
        searchKeywords = "هوش مصنوعی gemini کلید api مدل"
    ),
    PERMISSIONS_INTRO(
        titleFa = "مجوزها و راهنمای برنامه",
        descriptionFa = "وضعیت برنامه پیش‌فرض پیامک، دسترسی‌های سیستم و اینترو انیمیشنی",
        icon = Icons.Filled.Security,
        searchKeywords = "مجوز دسترسی پیش فرض اینترو راهنما معرفی"
    )
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    permissionSnapshot: PermissionStatusSnapshot,
    availableSims: List<SimSlotInfo> = emptyList(),
    aiKeyTestState: AiKeyTestState,
    onPreferredSimSlotChange: (Int) -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    onRequestDefaultSms: () -> Unit,
    onRequestAllPermissions: () -> Unit,
    onDeliveryReportChange: (Boolean) -> Unit,
    onAutoMarkAdsReadChange: (Boolean) -> Unit,
    onNotifyImportantChange: (Boolean) -> Unit,
    onAlwaysShowOtpNotificationsChange: (Boolean) -> Unit = {},
    onConfirmBeforeSendChange: (Boolean) -> Unit,
    onPrivacyScreenShieldChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit = {},
    onBlockLinksFromUnknownChange: (Boolean) -> Unit,
    onAlwaysTrustContactsChange: (Boolean) -> Unit,
    onAdAutoDeleteConfigChange: (Boolean, Int) -> Unit,
    onDashboardUnreadTickerChange: (Boolean) -> Unit,
    onUnreadTickerIntervalChange: (Int) -> Unit = {},
    onUnreadNotifTickerChange: (Boolean) -> Unit = {},
    onUnreadNotifShowContentChange: (Boolean) -> Unit = {},
    onUnreadNotifOngoingChange: (Boolean) -> Unit = {},
    onUnreadNotifPauseInDndChange: (Boolean) -> Unit = {},
    onUnreadNotifFilterModeChange: (UnreadNotifFilterMode) -> Unit = {},
    onRunManualCleanup: () -> Unit,
    onEnableAppLock: (String) -> Unit,
    onDisableAppLock: () -> Unit,
    onBiometricLockChange: (Boolean) -> Unit = {},
    onDndEnabledChange: (Boolean) -> Unit = {},
    onDndQuietHoursChange: (Int, Int, Int, Int) -> Unit = { _, _, _, _ -> },
    onSaveSignature: (String) -> Unit,
    onTestAndSaveKey: (apiKey: String, model: String) -> Unit,
    onClearKey: () -> Unit,
    onAiAutoReviewChange: (Boolean) -> Unit,
    onStrictnessChange: (FilterStrictness) -> Unit,
    isSyncingCommunityBlocklist: Boolean = false,
    onWhiteQuarantineBulkChange: (Boolean) -> Unit = {},
    onOtpAutoExpireChange: (Int, OtpExpireAction) -> Unit = { _, _ -> },
    onRunExpiredOtpCleanupNow: () -> Unit = {},
    onAutoCopyOtpChange: (Boolean) -> Unit = {},
    onFloatingOtpOverlayChange: (Boolean) -> Unit = {},
    onSaveCommunityBlocklistUrl: (String) -> Unit = {},
    onSyncCommunityBlocklistNow: () -> Unit = {},
    onSpamBankAutoSyncChange: (Boolean) -> Unit = {},
    onAutoResponderConfigChange: (Boolean, String) -> Unit = { _, _ -> },
    onReplayOnboarding: () -> Unit = {},
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val biometricSupported = remember(context) { BiometricAuthHelper.canAuthenticate(context) }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = selectedCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var apiKeyInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var selectedModel by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
    var showKey by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var signatureInput by remember(settings.smsSignature) { mutableStateOf(settings.smsSignature) }
    var communityUrlInput by remember(settings.communityBlocklistUrl) { mutableStateOf(settings.communityBlocklistUrl) }
    var autoResponderMsgInput by remember(settings.autoResponderMessage) { mutableStateOf(settings.autoResponderMessage) }

    var showSetupPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirmInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var showDndHoursDialog by remember { mutableStateOf(false) }
    var dndStartHourEdit by remember(settings.dndStartHour) { mutableIntStateOf(settings.dndStartHour) }
    var dndStartMinEdit by remember(settings.dndStartMinute) { mutableIntStateOf(settings.dndStartMinute) }
    var dndEndHourEdit by remember(settings.dndEndHour) { mutableIntStateOf(settings.dndEndHour) }
    var dndEndMinEdit by remember(settings.dndEndMinute) { mutableIntStateOf(settings.dndEndMinute) }

    BackHandler(enabled = selectedCategory != null) {
        selectedCategoryName = null
    }

    if (showSetupPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showSetupPinDialog = false
                pinInput = ""
                pinConfirmInput = ""
                pinError = null
            },
            title = { Text(if (settings.appLockEnabled) "تغییر رمز عبور برنامه" else "تنظیم رمز عبور امنیتی") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "یک رمز ۴ تا ۸ رقمی برای محافظت از پیامک‌های خود انتخاب کنید.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            pinInput = raw.filter { it.isDigit() }.take(8)
                            pinError = null
                        },
                        label = { Text("رمز عبور جدید (۴ تا ۸ رقم)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinConfirmInput,
                        onValueChange = { raw ->
                            pinConfirmInput = raw.filter { it.isDigit() }.take(8)
                            pinError = null
                        },
                        label = { Text("تکرار رمز عبور") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            pinInput.length < 4 -> pinError = "رمز باید حداقل ۴ رقم باشد."
                            pinInput != pinConfirmInput -> pinError = "تکرار رمز مطابقت ندارد."
                            else -> {
                                onEnableAppLock(pinInput)
                                showSetupPinDialog = false
                                pinInput = ""
                                pinConfirmInput = ""
                                pinError = null
                            }
                        }
                    }
                ) { Text("ذخیره رمز") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSetupPinDialog = false
                        pinInput = ""
                        pinConfirmInput = ""
                        pinError = null
                    }
                ) { Text("انصراف") }
            }
        )
    }

    if (showDndHoursDialog) {
        AlertDialog(
            onDismissRequest = { showDndHoursDialog = false },
            icon = {
                Icon(Icons.Filled.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            title = { Text("تنظیم ساعات استراحت (VIP Only)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "در این بازه زمانی، فقط پیامک‌های مخاطبین، بانکی و کد تایید (OTP) با صدا و اعلان نمایش داده می‌شوند و بقیه پیام‌ها بی‌صدا دریافت می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DndTimeStepperRow(
                        label = "ساعت شروع",
                        hour = dndStartHourEdit,
                        minute = dndStartMinEdit,
                        onHourChange = { dndStartHourEdit = (it + 24) % 24 },
                        onMinuteChange = { dndStartMinEdit = (it + 60) % 60 }
                    )
                    DndTimeStepperRow(
                        label = "ساعت پایان",
                        hour = dndEndHourEdit,
                        minute = dndEndMinEdit,
                        onHourChange = { dndEndHourEdit = (it + 24) % 24 },
                        onMinuteChange = { dndEndMinEdit = (it + 60) % 60 }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDndQuietHoursChange(dndStartHourEdit, dndStartMinEdit, dndEndHourEdit, dndEndMinEdit)
                        showDndHoursDialog = false
                    },
                    modifier = Modifier.testTag("dnd_save_hours_button")
                ) {
                    Text("ذخیره زمان")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDndHoursDialog = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    val renderCategoryContent: @Composable (SettingsCategory) -> Unit = { category ->
        when (category) {
            SettingsCategory.ADS_FILTER -> AdsAndFilterCards(
                settings = settings,
                communityUrlInput = communityUrlInput,
                onCommunityUrlInputChange = { communityUrlInput = it },
                isSyncingCommunityBlocklist = isSyncingCommunityBlocklist,
                onAdAutoDeleteConfigChange = onAdAutoDeleteConfigChange,
                onRunManualCleanup = onRunManualCleanup,
                onAutoMarkAdsReadChange = onAutoMarkAdsReadChange,
                onStrictnessChange = onStrictnessChange,
                onWhiteQuarantineBulkChange = onWhiteQuarantineBulkChange,
                onSaveCommunityBlocklistUrl = onSaveCommunityBlocklistUrl,
                onSyncCommunityBlocklistNow = onSyncCommunityBlocklistNow,
                onSpamBankAutoSyncChange = onSpamBankAutoSyncChange,
                onBlockLinksFromUnknownChange = onBlockLinksFromUnknownChange,
                onAlwaysTrustContactsChange = onAlwaysTrustContactsChange,
                isVipActive = isVipActive,
                onOpenSubscription = onOpenSubscription
            )

            SettingsCategory.MESSAGING_SIM -> MessagingAndSimCards(
                settings = settings,
                availableSims = availableSims,
                signatureInput = signatureInput,
                onSignatureInputChange = { signatureInput = it },
                autoResponderMsgInput = autoResponderMsgInput,
                onAutoResponderMsgInputChange = { autoResponderMsgInput = it },
                onPreferredSimSlotChange = onPreferredSimSlotChange,
                onConfirmBeforeSendChange = onConfirmBeforeSendChange,
                onDeliveryReportChange = onDeliveryReportChange,
                onSaveSignature = onSaveSignature,
                onAutoResponderConfigChange = onAutoResponderConfigChange
            )

            SettingsCategory.DASHBOARD_OTP_NOTIFS -> DashboardOtpNotificationsCards(
                context = context,
                settings = settings,
                hasNotificationsPermission = permissionSnapshot.hasNotifications,
                onRequestNotificationPermission = onRequestAllPermissions,
                onDashboardUnreadTickerChange = onDashboardUnreadTickerChange,
                onUnreadTickerIntervalChange = onUnreadTickerIntervalChange,
                onUnreadNotifTickerChange = onUnreadNotifTickerChange,
                onUnreadNotifShowContentChange = onUnreadNotifShowContentChange,
                onUnreadNotifOngoingChange = onUnreadNotifOngoingChange,
                onUnreadNotifPauseInDndChange = onUnreadNotifPauseInDndChange,
                onUnreadNotifFilterModeChange = onUnreadNotifFilterModeChange,
                onNotifyImportantChange = onNotifyImportantChange,
                onAlwaysShowOtpNotificationsChange = onAlwaysShowOtpNotificationsChange,
                onDndEnabledChange = onDndEnabledChange,
                onOpenDndDialog = {
                    dndStartHourEdit = settings.dndStartHour
                    dndStartMinEdit = settings.dndStartMinute
                    dndEndHourEdit = settings.dndEndHour
                    dndEndMinEdit = settings.dndEndMinute
                    showDndHoursDialog = true
                },
                onAutoCopyOtpChange = onAutoCopyOtpChange,
                onFloatingOtpOverlayChange = onFloatingOtpOverlayChange,
                onOtpAutoExpireChange = onOtpAutoExpireChange,
                onRunExpiredOtpCleanupNow = onRunExpiredOtpCleanupNow,
                isVipActive = isVipActive,
                onOpenSubscription = onOpenSubscription
            )

            SettingsCategory.SECURITY_PRIVACY -> SecurityAndPrivacyCards(
                settings = settings,
                biometricSupported = biometricSupported,
                onShowSetupPinDialog = { showSetupPinDialog = true },
                onDisableAppLock = onDisableAppLock,
                onBiometricLockChange = onBiometricLockChange,
                onPrivacyScreenShieldChange = onPrivacyScreenShieldChange
            )

            SettingsCategory.AI_GEMINI -> GeminiAiSettingsCard(
                context = context,
                settings = settings,
                aiKeyTestState = aiKeyTestState,
                apiKeyInput = apiKeyInput,
                onApiKeyInputChange = { apiKeyInput = it },
                selectedModel = selectedModel,
                onSelectedModelChange = { selectedModel = it },
                showKey = showKey,
                onToggleShowKey = { showKey = !showKey },
                showGuide = showGuide,
                onToggleShowGuide = { showGuide = !showGuide },
                onTestAndSaveKey = onTestAndSaveKey,
                onClearKey = onClearKey,
                onAiAutoReviewChange = onAiAutoReviewChange
            )

            SettingsCategory.PERMISSIONS_INTRO -> PermissionsAndIntroCards(
                permissionSnapshot = permissionSnapshot,
                onRequestDefaultSms = onRequestDefaultSms,
                onRequestAllPermissions = onRequestAllPermissions,
                onReplayOnboarding = onReplayOnboarding
            )
        }
    }

    val categoryBadges = remember(settings, permissionSnapshot, availableSims, isVipActive) {
        val permGrantedCount = listOf(
            permissionSnapshot.isDefaultSmsApp,
            permissionSnapshot.allCoreSmsGranted,
            permissionSnapshot.hasReadContacts,
            permissionSnapshot.hasReadPhoneState,
            permissionSnapshot.hasNotifications
        ).count { it }

        mapOf(
            SettingsCategory.ADS_FILTER to if (settings.adAutoDeleteEnabled) {
                "حذف خودکار: ${UserPreferencesRepository.formatAdAutoDeleteDurationFa(settings.adAutoDeleteMinutes)}"
            } else {
                "حساسیت: ${settings.strictness.titleFa}"
            },
            SettingsCategory.MESSAGING_SIM to when (settings.preferredSimSlot) {
                SimCardHelper.SIM_SLOT_ASK_EVERY_TIME -> "پرسش در هر ارسال"
                SimCardHelper.SIM_SLOT_SYSTEM_DEFAULT -> "پیش‌فرض گوشی"
                else -> "سیم‌کارت ${toPersianDigits(settings.preferredSimSlot.toString())}"
            },
            SettingsCategory.DASHBOARD_OTP_NOTIFS to buildString {
                if (!isVipActive) {
                    append("کادر و اعلان گردشی (ویژه VIP)")
                } else {
                    append(if (settings.unreadNotifTickerEnabled) "اعلان گردشی فعال (${toPersianDigits(settings.unreadTickerIntervalSeconds.toString())}ث)" else if (settings.dashboardUnreadTickerEnabled) "کادر داشبورد فعال" else "خاموش")
                    if (settings.dndEnabled) append(" • DND فعال")
                }
            },
            SettingsCategory.SECURITY_PRIVACY to if (settings.appLockEnabled) "قفل پین فعال" else "بدون قفل ورودی",
            SettingsCategory.AI_GEMINI to if (settings.hasGeminiKey) "متصل (${settings.geminiModel})" else "آفلاین",
            SettingsCategory.PERMISSIONS_INTRO to "${toPersianDigits(permGrantedCount.toString())} از ۵ مجوز فعال"
        )
    }

    val filteredCategories = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            SettingsCategory.entries
        } else {
            SettingsCategory.entries.filter { cat ->
                cat.titleFa.contains(q, ignoreCase = true) ||
                    cat.descriptionFa.contains(q, ignoreCase = true) ||
                    cat.searchKeywords.contains(q, ignoreCase = true)
            }
        }
    }

    val keepScreenOnMatchesSearch = remember(searchQuery) {
        val q = searchQuery.trim()
        q.isEmpty() || listOf(
            "روشن ماندن صفحه نمایش",
            "بیدار ماندن صفحه",
            "خاموش نشدن صفحه",
            "نمایشگر",
            "keep screen on"
        ).any { it.contains(q, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Fixed Top Header (never scrolls)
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
                if (selectedCategory != null) {
                    IconButton(
                        onClick = { selectedCategoryName = null },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_to_categories_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت به دسته‌بندی تنظیمات")
                    }
                } else {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_drawer_button")
                    ) {
                        Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedCategory?.titleFa ?: "تنظیمات برنامه",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedCategory?.descriptionFa ?: "انتخاب دسته‌بندی تنظیمات با دسترسی سریع به همه بخش‌ها",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (selectedCategory != null) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "category_${selectedCategory.name}") {
                    renderCategoryContent(selectedCategory)
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجو در تنظیمات (مثلاً تبلیغات، سیم‌کارت، داشبورد...)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "پاک کردن جستجو")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_search_input")
                    )
                }

                if (keepScreenOnMatchesSearch) {
                    item(key = "quick_keep_screen_on") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BrightnessHigh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "روشن ماندن صفحه نمایش",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "هنگام استفاده از برنامه، صفحه نمایش به‌صورت خودکار خاموش نشود",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.keepScreenOn,
                                    onCheckedChange = onKeepScreenOnChange,
                                    modifier = Modifier.testTag("settings_keep_screen_on_switch")
                                )
                            }
                        }
                    }
                }

                items(filteredCategories, key = { it.name }) { category ->
                    SettingsCategoryHubCard(
                        category = category,
                        statusBadge = categoryBadges[category].orEmpty(),
                        onClick = { selectedCategoryName = category.name }
                    )
                }

                if (searchQuery.isNotBlank() && filteredCategories.isEmpty() && !keepScreenOnMatchesSearch) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "تنظیمی با عبارت «$searchQuery» پیدا نشد.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SettingsCategoryHubCard(
    category: SettingsCategory,
    statusBadge: String,
    onClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("settings_category_${category.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = category.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = category.titleFa,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = category.descriptionFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (statusBadge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = statusBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "ورود به ${category.titleFa}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
