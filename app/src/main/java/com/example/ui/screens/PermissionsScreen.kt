package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sms.PermissionStatusSnapshot
import com.example.ui.components.PermissionGuideType
import com.example.ui.components.PermissionPhonePreview
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalUiAppearance

private data class PermissionVisualGuideData(
    val title: String,
    val guideType: PermissionGuideType,
    val steps: List<String>,
    val actionLabel: String,
    val onAction: () -> Unit
)

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
fun PermissionsScreen(
    permissionSnapshot: PermissionStatusSnapshot,
    showPostDefaultSmsGuide: Boolean = false,
    onRequestDefaultSms: () -> Unit,
    onRequestAllPermissions: () -> Unit,
    onRefreshStatus: () -> Unit,
    onOpenDrawer: () -> Unit,
    onNavigateBack: () -> Unit,
    onShowFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appearance = LocalUiAppearance.current
    var resumeTick by remember { mutableIntStateOf(0) }
    var activeGuideData by remember { mutableStateOf<PermissionVisualGuideData?>(null) }

    BackHandler(onBack = onNavigateBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick += 1
                onRefreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openAppDetailsSettings() {
        val launched = runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            onShowFeedback("امکان باز کردن صفحه اطلاعات برنامه در این دستگاه وجود ندارد.")
        }
    }

    fun openNotificationSettings() {
        val launched = runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            openAppDetailsSettings()
        }
    }

    var pendingSinglePermRationaleBefore by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var pendingMultiPermRationalesBefore by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val tracked = pendingSinglePermRationaleBefore
        pendingSinglePermRationaleBefore = null
        onRefreshStatus()
        if (granted) {
            onShowFeedback("دسترسی با موفقیت فعال شد.")
        } else if (tracked != null) {
            val perm = tracked.first
            val rationaleBefore = tracked.second
            val activity = context.findHostActivity()
            val rationaleAfter = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            if (!rationaleBefore && !rationaleAfter) {
                if (perm == Manifest.permission.POST_NOTIFICATIONS) {
                    openNotificationSettings()
                    onShowFeedback("دسترسی اعلان قبلاً مسدود شده بود؛ در صفحه بازشده اعلان‌ها را فعال کنید.")
                } else {
                    openAppDetailsSettings()
                    onShowFeedback("این مجوز توسط سیستم مسدود شده بود؛ لطفاً از بخش Permissions آن را روی Allow بگذارید.")
                }
            } else {
                onShowFeedback("مجوز صادر نشد؛ برای فعال‌سازی دوباره تلاش کنید و گزینه Allow را بزنید.")
            }
        }
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val beforeMap = pendingMultiPermRationalesBefore
        pendingMultiPermRationalesBefore = emptyMap()
        onRefreshStatus()
        val denied = results.filterValues { !it }.keys
        if (denied.isEmpty()) {
            onShowFeedback("دسترسی‌ها با موفقیت فعال شدند.")
        } else {
            val activity = context.findHostActivity()
            val permanentlyBlocked = denied.any { perm ->
                (beforeMap[perm] == false) &&
                    (activity == null || !ActivityCompat.shouldShowRequestPermissionRationale(activity, perm))
            }
            if (permanentlyBlocked) {
                if (denied == setOf(Manifest.permission.POST_NOTIFICATIONS)) {
                    openNotificationSettings()
                } else {
                    openAppDetailsSettings()
                }
                onShowFeedback("مجوز مسدود شده بود؛ در تنظیمات بازشده بخش Permissions را روی Allow قرار دهید.")
            } else {
                onShowFeedback("برخی مجوزها تایید نشدند؛ برای عملکرد کامل گزینه Allow را انتخاب کنید.")
            }
        }
    }

    fun requestSingleRuntimePermission(permission: String) {
        val activity = context.findHostActivity()
        pendingSinglePermRationaleBefore = permission to (
            activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        )
        runCatching {
            singlePermissionLauncher.launch(permission)
        }.onFailure {
            pendingSinglePermRationaleBefore = null
            if (permission == Manifest.permission.POST_NOTIFICATIONS) {
                openNotificationSettings()
            } else {
                openAppDetailsSettings()
            }
        }
    }

    fun requestMultiRuntimePermissions(permissions: Array<String>) {
        val activity = context.findHostActivity()
        pendingMultiPermRationalesBefore = permissions.associateWith { perm ->
            activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
        }
        runCatching {
            multiPermissionLauncher.launch(permissions)
        }.onFailure {
            pendingMultiPermRationalesBefore = emptyMap()
            openAppDetailsSettings()
        }
    }

    val canScheduleExactAlarm = remember(context, resumeTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val am = context.getSystemService(AlarmManager::class.java)
                am?.canScheduleExactAlarms() ?: true
            }.getOrDefault(true)
        } else {
            true
        }
    }

    val totalItems = 6
    val activeCount = listOf(
        permissionSnapshot.isDefaultSmsApp,
        permissionSnapshot.allCoreSmsGranted,
        permissionSnapshot.hasReadContacts,
        permissionSnapshot.hasNotifications,
        permissionSnapshot.hasReadPhoneState && permissionSnapshot.hasReadPhoneNumbers,
        canScheduleExactAlarm
    ).count { it }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            onShowFeedback("در این نسخه اندروید، زمان‌بندی دقیق به‌صورت خودکار فعال است.")
            return
        }
        val openedPackage = runCatching {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (openedPackage) return

        val openedList = runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)
        if (openedList) {
            onShowFeedback("در لیست بازشده «AMessage» را انتخاب و مجوز زمان‌بندی دقیق را فعال کنید.")
        } else {
            openAppDetailsSettings()
        }
    }

    val hasAnyMissingRuntime = !permissionSnapshot.allCoreSmsGranted ||
        !permissionSnapshot.hasReadContacts ||
        !permissionSnapshot.hasNotifications ||
        !(permissionSnapshot.hasReadPhoneState && permissionSnapshot.hasReadPhoneNumbers)

    fun requestAllEssentialOrNext() {
        when {
            !permissionSnapshot.isDefaultSmsApp -> onRequestDefaultSms()
            hasAnyMissingRuntime -> onRequestAllPermissions()
            !canScheduleExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> openExactAlarmSettings()
            else -> onShowFeedback("تمام دسترسی‌ها و تنظیمات عملکرد بدون تاخیر فعال هستند.")
        }
    }

    val primaryActionTitle = when {
        !permissionSnapshot.isDefaultSmsApp -> "تنظیم پیش‌فرض و مجوزها"
        hasAnyMissingRuntime -> "تایید مجوزهای اصلی"
        activeCount < totalItems -> "تکمیل تنظیمات باقی‌مانده"
        else -> "همه دسترسی‌ها فعال است"
    }

    activeGuideData?.let { guide ->
        PermissionVisualGuideDialog(
            guide = guide,
            onDismiss = { activeGuideData = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("permissions_screen")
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
                        .testTag("permissions_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "دسترسی‌ها و مجوزها",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "برای راهنمای تصویری هر مورد، آیکون راهنما کنار آن را بزنید",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        resumeTick += 1
                        onRefreshStatus()
                        onShowFeedback("وضعیت دسترسی‌ها بروزرسانی شد.")
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("permissions_refresh_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "بروزرسانی وضعیت مجوزها")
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

        if (showPostDefaultSmsGuide || activeCount < totalItems) {
            item(key = "post_default_sms_guide_banner") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("permissions_post_default_sms_guide")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (showPostDefaultSmsGuide) {
                                    "گام ۲ از ۲ • تایید مجوزها برای بهترین عملکرد AMessage"
                                } else {
                                    "تایید مجوزها برای بهترین عملکرد AMessage"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = if (showPostDefaultSmsGuide) {
                                "AMessage اکنون برنامه پیش‌فرض پیامک شماست! برای اینکه دیوار آتشین ضد تبلیغات، تفکیک مخاطبین، اعلان‌ها و ارسال زمان‌بندی‌شده با بیشترین دقت کار کنند، مجوزهای زیر را تایید کنید. زیر هر مجوز توضیح داده‌ایم که در صورت عدم تایید، کدام بخش از برنامه غیرفعال می‌شود."
                            } else {
                                "برای بهترین عملکرد دیوار آتشین ضد تبلیغات و تمام امکانات پیام‌رسان، مجوزهای زیر را تایید کنید. در کادر قرمز پایین هر مورد مشخص شده که با رد شدن آن مجوز، کدام بخش از برنامه قابل استفاده نخواهد بود."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.92f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = ::requestAllEssentialOrNext,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("permissions_guide_grant_primary_button")
                            ) {
                                Text(primaryActionTitle)
                            }
                            if (showPostDefaultSmsGuide) {
                                OutlinedButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("permissions_guide_back_dashboard_button")
                                ) {
                                    Text("بازگشت به داشبورد")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Summary Banner
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (activeCount == totalItems) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (activeCount == totalItems) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (activeCount == totalItems) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "${toPersianDigits(activeCount.toString())} از ${toPersianDigits(totalItems.toString())} دسترسی فعال",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (activeCount == totalItems) {
                                            "تمام مجوزهای AMessage به‌درستی فعال هستند."
                                        } else {
                                            "برخی مجوزها برای مسدودسازی کامل یا ویژگی‌های جانبی نیاز به تایید دارند."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = ::requestAllEssentialOrNext,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("permissions_grant_all_button")
                            ) {
                                Text(primaryActionTitle)
                            }
                            OutlinedButton(
                                onClick = ::openAppDetailsSettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("permissions_open_app_info_button")
                            ) {
                                Icon(Icons.Filled.SettingsApplications, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تنظیمات برنامه")
                            }
                        }
                    }
                }
            }
        }

        // Individual Permission Items
        item {
            PermissionStatusCard(
                icon = Icons.Filled.Shield,
                title = "۱. برنامه پیش‌فرض پیامک (Default SMS App)",
                description = "برای مسدودسازی بی‌صدای تبلیغات، حذف خودکار، ارسال پیامک و مدیریت کامل صندوق، لازم است AMessage برنامه پیش‌فرض باشد.",
                impactIfDenied = "در صورت عدم تایید: مسدودسازی خودکار تبلیغات در لحظه دریافت، ارسال پیامک جدید، علامت‌گذاری خوانده‌شدن در سیستم، پاسخگوی خودکار و حذف پیام‌ها از حافظه گوشی کار نخواهد کرد.",
                granted = permissionSnapshot.isDefaultSmsApp,
                actionLabel = if (permissionSnapshot.isDefaultSmsApp) "تنظیم شده است" else "تنظیم به‌عنوان پیش‌فرض",
                onAction = onRequestDefaultSms,
                secondaryActionLabel = if (!permissionSnapshot.isDefaultSmsApp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "خطای App was denied / تنظیمات محدودشده؟"
                } else {
                    null
                },
                onSecondaryAction = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "رفع خطای App was denied (تنظیمات محدودشده)",
                        guideType = PermissionGuideType.RESTRICTED_SETTINGS,
                        steps = listOf(
                            "دکمه «باز کردن اطلاعات برنامه» پایین را بزنید.",
                            "از گوشه بالای صفحه اطلاعات برنامه روی سه‌نقطه (⋮) بزنید و گزینه «Allow restricted settings» را انتخاب کنید (در شیائومی: اسکرول به پایین > تنظیمات محدودشده).",
                            "با اثر انگشت یا رمز تایید کنید و به برنامه برگردید.",
                            "دوباره دکمه «تنظیم به‌عنوان پیش‌فرض» را بزنید تا پنجره انتخاب بدون خطا تایید شود."
                        ),
                        actionLabel = "باز کردن اطلاعات برنامه",
                        onAction = ::openAppDetailsSettings
                    )
                },
                onShowGuide = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "راهنمای تنظیم برنامه پیش‌فرض پیامک",
                        guideType = PermissionGuideType.DEFAULT_SMS,
                        steps = listOf(
                            "دکمه «تنظیم به‌عنوان پیش‌فرض» را بزنید تا پنجره انتخاب سیستم باز شود.",
                            "در لیست نمایش داده‌شده، گزینه AMessage را لمس کنید.",
                            "دکمه «تنظیم به عنوان پیش‌فرض» (Set as default) را تایید کنید.",
                            "اگر خطای «App was denied access» دیدید، از دکمه تنظیمات محدودشده وارد اطلاعات برنامه شوید و از منوی ⋮ بالا گزینه Allow restricted settings را بزنید."
                        ),
                        actionLabel = if (permissionSnapshot.isDefaultSmsApp) "بررسی مجدد" else "تنظیم به‌عنوان پیش‌فرض",
                        onAction = onRequestDefaultSms
                    )
                },
                testTag = "perm_card_default_sms"
            )
        }

        item {
            val coreSmsAction: () -> Unit = {
                if (permissionSnapshot.allCoreSmsGranted) {
                    openAppDetailsSettings()
                } else {
                    requestMultiRuntimePermissions(
                        arrayOf(
                            Manifest.permission.READ_SMS,
                            Manifest.permission.RECEIVE_SMS,
                            Manifest.permission.SEND_SMS
                        )
                    )
                }
            }
            PermissionStatusCard(
                icon = Icons.Filled.Sms,
                title = "۲. دسترسی کامل پیامک (خواندن، دریافت و ارسال)",
                description = "خواندن تاریخچه صندوق ورودی، تحلیل لحظه‌ای پیامک‌های دریافتی و امکان ارسال پاسخ یا زمان‌بندی پیامک.",
                impactIfDenied = "در صورت عدم تایید: بخش «صندوق پیام‌ها»، همگام‌سازی پیامک‌های گوشی، آمار داشبورد و گزارش‌ها، جستجوی پیشرفته، ارسال/زمان‌بندی پیام و فیلتر لحظه‌ای تبلیغات و OTP غیرفعال می‌شود.",
                granted = permissionSnapshot.allCoreSmsGranted,
                actionLabel = if (permissionSnapshot.allCoreSmsGranted) "تنظیمات مجوز پیامک" else "فعال‌سازی مجوز پیامک",
                onAction = coreSmsAction,
                onShowGuide = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "راهنمای تایید مجوزهای پیامک",
                        guideType = PermissionGuideType.CORE_SMS,
                        steps = listOf(
                            "دکمه «فعال‌سازی مجوز پیامک» را بزنید.",
                            "در پنجره سیستم، گزینه «اجازه دادن» (Allow) را انتخاب کنید.",
                            "اگر قبلاً رد شده بود، مستقیماً از صفحه تنظیمات برنامه > Permissions دسترسی SMS را روشن کنید."
                        ),
                        actionLabel = if (permissionSnapshot.allCoreSmsGranted) "تنظیمات مجوز پیامک" else "فعال‌سازی مجوز پیامک",
                        onAction = coreSmsAction
                    )
                },
                testTag = "perm_card_core_sms"
            )
        }

        item {
            val contactsAction: () -> Unit = {
                if (permissionSnapshot.hasReadContacts) {
                    openAppDetailsSettings()
                } else {
                    requestSingleRuntimePermission(Manifest.permission.READ_CONTACTS)
                }
            }
            PermissionStatusCard(
                icon = Icons.Filled.Contacts,
                title = "۳. دسترسی دفترچه مخاطبین (READ_CONTACTS)",
                description = "تشخیص دقیق مخاطبین شما، نمایش نام مخاطب روی گفتگوها، تفکیک تب «مخاطب‌ها» و محافظت از پیام‌های آشنایان.",
                impactIfDenied = "در صورت عدم تایید: تفکیک تب «مخاطب‌ها» و «غیرمخاطب»، نمایش نام ذخیره‌شده دوستان در گفتگوها، گزینه «اعتماد همیشگی به مخاطبین» و انتخاب مخاطب هنگام ارسال پیام جدید از کار می‌افتد.",
                granted = permissionSnapshot.hasReadContacts,
                actionLabel = if (permissionSnapshot.hasReadContacts) "تنظیمات مجوز مخاطبین" else "اجازه دسترسی مخاطبین",
                onAction = contactsAction,
                onShowGuide = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "راهنمای دسترسی دفترچه مخاطبین",
                        guideType = PermissionGuideType.CONTACTS,
                        steps = listOf(
                            "دکمه «اجازه دسترسی مخاطبین» را بزنید.",
                            "در پنجره بازشده گزینه «اجازه دادن» (Allow) را تایید کنید.",
                            "در صورت مسدود بودن، مستقیماً از Permissions > Contacts دسترسی را روی Allow بگذارید."
                        ),
                        actionLabel = if (permissionSnapshot.hasReadContacts) "تنظیمات مجوز مخاطبین" else "اجازه دسترسی مخاطبین",
                        onAction = contactsAction
                    )
                },
                testTag = "perm_card_contacts"
            )
        }

        item {
            val notifAction: () -> Unit = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionSnapshot.hasNotifications) {
                    requestSingleRuntimePermission(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openNotificationSettings()
                }
            }
            PermissionStatusCard(
                icon = Icons.Filled.NotificationsActive,
                title = "۴. دسترسی اعلان‌ها (POST_NOTIFICATIONS)",
                description = "نمایش فوری پیامک‌های مهم، تراکنش‌های بانکی، کدهای تایید (OTP) و هشدار کلاهبرداری در نوار اعلان.",
                impactIfDenied = "در صورت عدم تایید: هیچ اعلانی برای پیام‌های جدید بانکی و شخصی نمایش داده نمی‌شود و قابلیت «اعلان گردشی پیام‌های خوانده‌نشده شما» و پاسخ سریع از نوار اعلان غیرفعال خواهد بود.",
                granted = permissionSnapshot.hasNotifications,
                actionLabel = if (permissionSnapshot.hasNotifications) "تنظیمات اعلان‌ها" else "فعال‌سازی اعلان",
                onAction = notifAction,
                onShowGuide = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "راهنمای فعال‌سازی اعلان‌ها",
                        guideType = PermissionGuideType.NOTIFICATIONS,
                        steps = listOf(
                            "دکمه «فعال‌سازی اعلان» را بزنید و گزینه Allow را تایید کنید.",
                            "در صورت باز شدن صفحه تنظیمات اعلان برنامه، کلید Show notifications را روشن کنید.",
                            "مطمئن شوید اعلان‌های بانکی و رمز پویا فعال باشند."
                        ),
                        actionLabel = if (permissionSnapshot.hasNotifications) "تنظیمات اعلان" else "فعال‌سازی اعلان",
                        onAction = notifAction
                    )
                },
                testTag = "perm_card_notifications"
            )
        }

        item {
            val simPermsGranted = permissionSnapshot.hasReadPhoneState && permissionSnapshot.hasReadPhoneNumbers
            val simAction: () -> Unit = {
                if (simPermsGranted) {
                    openAppDetailsSettings()
                } else {
                    val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        arrayOf(
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_PHONE_NUMBERS
                        )
                    } else {
                        arrayOf(Manifest.permission.READ_PHONE_STATE)
                    }
                    requestMultiRuntimePermissions(perms)
                }
            }
            PermissionStatusCard(
                icon = Icons.Filled.SimCard,
                title = "۵. اطلاعات دو سیم‌کارت (READ_PHONE_STATE)",
                description = "شناسایی و نمایش برچسب سیم‌کارت ۱ و ۲ و نام اپراتور (همراه اول، ایرانسل، رایتل و...) روی پیامک‌ها و تبلیغات.",
                impactIfDenied = "در صورت عدم تایید: تشخیص و نمایش نام اپراتور و برچسب سیم‌کارت ۱/۲ در پیامک‌ها و انتخاب سیم‌کارت دلخواه برای ارسال و پاسخ سریع به درستی در دسترس نخواهد بود.",
                granted = simPermsGranted,
                actionLabel = if (simPermsGranted) "تنظیمات مجوز سیم‌کارت" else "اجازه دسترسی سیم‌کارت",
                onAction = simAction,
                onShowGuide = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "راهنمای دسترسی اطلاعات سیم‌کارت",
                        guideType = PermissionGuideType.SIM_PHONE,
                        steps = listOf(
                            "دکمه «اجازه دسترسی سیم‌کارت» را بزنید.",
                            "در پنجره سیستم، گزینه «اجازه دادن» (Allow) را انتخاب کنید.",
                            "این مجوز فقط برای تشخیص سیم‌کارت ۱ و ۲ هنگام ارسال و دریافت پیامک استفاده می‌شود."
                        ),
                        actionLabel = if (simPermsGranted) "تنظیمات مجوز سیم‌کارت" else "اجازه دسترسی سیم‌کارت",
                        onAction = simAction
                    )
                },
                testTag = "perm_card_phone_state"
            )
        }

        item {
            val alarmAction: () -> Unit = { openExactAlarmSettings() }
            PermissionStatusCard(
                icon = Icons.Filled.ScheduleSend,
                title = "۶. زمان‌بندی دقیق ارسال پیامک (Alarms)",
                description = "اجرای دقیق ارسال خودکار پیامک‌های زمان‌بندی‌شده در ساعت و دقیقه انتخابی شما حتی در حالت استندبای گوشی.",
                impactIfDenied = "در صورت عدم تایید: ارسال خودکار در بخش «پیامک‌های زمان‌بندی‌شده» و اجرای دقیق زمان‌بندی حذف خودکار تبلیغات در حالت خواب گوشی ممکن است با تأخیر انجام شود.",
                granted = canScheduleExactAlarm,
                actionLabel = if (canScheduleExactAlarm) "تنظیمات زمان‌بندی دقیق" else "تنظیم مجوز زمان‌بندی دقیق",
                onAction = alarmAction,
                onShowGuide = {
                    activeGuideData = PermissionVisualGuideData(
                        title = "راهنمای مجوز زمان‌بندی دقیق (Alarms)",
                        guideType = PermissionGuideType.EXACT_ALARM,
                        steps = listOf(
                            "دکمه «تنظیم مجوز زمان‌بندی دقیق» را بزنید تا مستقیماً به تنظیمات Alarms بروید.",
                            "کلید «Allow setting alarms and reminders» را برای AMessage روشن کنید.",
                            "با فعال شدن این گزینه، پیامک‌های زمان‌بندی‌شده سر وقت دقیق ارسال می‌شوند."
                        ),
                        actionLabel = if (canScheduleExactAlarm) "تنظیمات زمان‌بندی" else "فعال‌سازی مجوز",
                        onAction = alarmAction
                    )
                },
                testTag = "perm_card_exact_alarm"
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    icon: ImageVector,
    title: String,
    description: String,
    impactIfDenied: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    onShowGuide: () -> Unit,
    testTag: String,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (granted) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (granted) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onShowGuide,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTag}_guide_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = "آموزش تصویری $title",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (granted) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = if (granted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (granted) "تایید شده" else "نیاز به تایید",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (granted) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (granted) {
                    MaterialTheme.colorScheme.surfaceContainerLow
                } else {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.48f)
                },
                border = BorderStroke(
                    0.8.dp,
                    if (granted) {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = if (granted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(15.dp)
                    )
                    Text(
                        text = impactIfDenied,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (granted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            }

            if (granted) {
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Text(actionLabel)
                }
            } else {
                FilledTonalButton(
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Text(actionLabel)
                }
            }
            if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
                OutlinedButton(
                    onClick = onSecondaryAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("${testTag}_secondary_btn")
                ) {
                    Text(secondaryActionLabel)
                }
            }
        }
    }
}

@Composable
private fun PermissionVisualGuideDialog(
    guide: PermissionVisualGuideData,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 440.dp)
                .testTag("permission_visual_guide_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = guide.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                }

                PermissionPhonePreview(
                    guideType = guide.guideType,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    guide.steps.forEachIndexed { index, stepText ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = toPersianDigits((index + 1).toString()),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Text(
                                text = stepText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("بستن")
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            guide.onAction()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("permission_guide_dialog_action_btn")
                    ) {
                        Text(guide.actionLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
