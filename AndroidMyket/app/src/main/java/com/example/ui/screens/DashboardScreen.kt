package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.billing.CloudSpamBankSyncUiState
import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.model.InboxFilterTab
import com.example.data.model.ThemeMode
import com.example.domain.classifier.IranianEntityMetadata
import com.example.sms.PermissionStatusSnapshot
import com.example.ui.components.AnimatedSyncProgressCard
import com.example.ui.components.ShieldDonutChart
import com.example.ui.components.UnreadTickerCycleSelector
import com.example.ui.components.formatRelativeTimeFa
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance
import com.example.ui.viewmodel.DashboardStats
import kotlinx.coroutines.isActive

private data class DashboardTileData(
    val title: String,
    val count: Int,
    val unreadCount: Int,
    val subtitle: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val testTag: String? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    stats: DashboardStats,
    settings: UserSettings,
    permissionSnapshot: PermissionStatusSnapshot,
    isSyncing: Boolean,
    syncProgress: Pair<Int, Int>?,
    cloudSpamBankSyncState: CloudSpamBankSyncUiState = CloudSpamBankSyncUiState(),
    onToggleThemeQuick: (currentlyDark: Boolean) -> Unit,
    onSyncClick: () -> Unit,
    onSyncCloudSpamBank: () -> Unit = {},
    onSyncBoth: () -> Unit = {},
    onRequestDefaultSms: () -> Unit,
    onRequestAllPermissions: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenCompose: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenInboxCategory: (InboxFilterTab) -> Unit,
    onOpenBlockedAds: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenArchive: () -> Unit = {},
    onSaveDashboardCustomization: (List<String>, Set<String>) -> Unit = { _, _ -> },
    onResetDashboardCustomization: () -> Unit = {},
    pendingScheduledCount: Int = 0,
    onOpenScheduledSms: () -> Unit = {},
    onDismissDefaultBanner: () -> Unit = {},
    unreadInboxMessages: List<SmsEntity> = emptyList(),
    onOpenUnreadMessage: (SmsEntity) -> Unit = {},
    onMarkUnreadMessageRead: (SmsEntity) -> Unit = {},
    onOpenAdvancedSearch: () -> Unit = {},
    onOpenPermissionsScreen: () -> Unit = {},
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val isDarkActive = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    var showActiveShieldDialog by remember { mutableStateOf(false) }
    var showCustomizeTilesDialog by remember { mutableStateOf(false) }
    var showSyncChoiceDialog by remember { mutableStateOf(false) }
    var isDefaultBannerVisible by remember(permissionSnapshot.isFullyConfigured, settings.defaultActiveBannerDismissed) {
        mutableStateOf(!settings.defaultActiveBannerDismissed)
    }

    LaunchedEffect(permissionSnapshot.isFullyConfigured, settings.defaultActiveBannerDismissed) {
        if (permissionSnapshot.isFullyConfigured && !settings.defaultActiveBannerDismissed) {
            isDefaultBannerVisible = true
            delay(4000L)
            isDefaultBannerVisible = false
            delay(320L)
            onDismissDefaultBanner()
        }
    }

    if (showActiveShieldDialog) {
        AlertDialog(
            onDismissRequest = { showActiveShieldDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("جایگزین برنامه اصلی پیامک فعال است") },
            text = {
                Text(
                    text = if (permissionSnapshot.isFullyConfigured) {
                        "AMessage (دیوار آتشین ضد تبلیغات) اکنون به عنوان برنامه پیش‌فرض پیامک گوشی فعال است. تبلیغات بی‌صدا قرنطینه می‌شوند و پیام‌های مهم با اعلان و پاسخ سریع نمایش می‌یابند."
                    } else {
                        "AMessage به عنوان برنامه پیش‌فرض پیامک تنظیم شده است؛ برای عملکرد کامل، باقی مجوزهای سیستم را تایید کنید."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showActiveShieldDialog = false }) {
                    Text("متوجه شدم")
                }
            }
        )
    }

    if (cloudSpamBankSyncState.isRunning) {
        val animatedProgress by animateFloatAsState(
            targetValue = cloudSpamBankSyncState.progress.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            label = "cloud_spam_sync_progress"
        )
        val syncIconTransition = rememberInfiniteTransition(label = "cloud_spam_sync_icon")
        val syncIconScale by syncIconTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cloud_spam_sync_icon_scale"
        )
        val progressPercent = (animatedProgress * 100f).toInt().coerceIn(0, 100)
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            )
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 14.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .widthIn(max = 440.dp)
                    .testTag("cloud_spam_sync_progress_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.CloudSync,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .graphicsLayer {
                                            scaleX = syncIconScale
                                            scaleY = syncIconScale
                                        }
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "به‌روزرسانی بانک اسپم، تبلیغات و کلاهبرداری",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "در حال دریافت و اعمال تازه‌ترین داده‌ها…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = animatedProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "پیشرفت به‌روزرسانی",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${toPersianDigits(progressPercent.toString())}٪",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    AnimatedContent(
                        targetState = cloudSpamBankSyncState.stageFa,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "cloud_spam_sync_stage"
                    ) { stage ->
                        Text(
                            text = stage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            minLines = 2,
                            modifier = Modifier.testTag("cloud_spam_sync_stage")
                        )
                    }
                }
            }
        }
    }

    if (showSyncChoiceDialog) {
        Dialog(
            onDismissRequest = { showSyncChoiceDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 420.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                    )
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudSync,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "همگام‌سازی و به‌روزرسانی",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "دریافت بانک روزانه یا همگام‌سازی پیامک‌های گوشی را انتخاب کنید",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            onClick = {
                                showSyncChoiceDialog = false
                                onSyncCloudSpamBank()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("sync_choice_cloud_spam_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Shield,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "به‌روزرسانی بانک اسپم، تبلیغات و کلاهبرداری",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "دریافت و اعمال داده‌های تازهٔ اسپم، تبلیغات و کلاهبرداری؛ همگام‌سازی خودکار هر ۲۴ ساعت",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
                            onClick = {
                                showSyncChoiceDialog = false
                                onSyncClick()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("sync_choice_device_sms_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.MarkEmailUnread,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "بروزرسانی دیتای پیامک‌های گوشی",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "اسکن و دسته‌بندی هوشمند پیامک‌های جدید دستگاه",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
                            onClick = {
                                showSyncChoiceDialog = false
                                onSyncBoth()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("sync_choice_both_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "بروزرسانی کامل (هر دو بخش)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "به‌روزرسانی هم‌زمان بانک اسپم، تبلیغات و کلاهبرداری و پیامک‌های گوشی",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { showSyncChoiceDialog = false },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sync_choice_cancel_button")
                        ) {
                            Text("بستن", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeTilesDialog) {
        val tileCatalogLabels = remember {
            mapOf(
                UserPreferencesRepository.TILE_BANK to "بانکی و تراکنش",
                UserPreferencesRepository.TILE_OTP to "کد تایید و پویا",
                UserPreferencesRepository.TILE_BILLS to "قبوض و پرداخت",
                UserPreferencesRepository.TILE_SERVICE to "خدماتی و دولتی",
                UserPreferencesRepository.TILE_CONTACTS to "مخاطب‌ها",
                UserPreferencesRepository.TILE_NON_CONTACTS to "غیرمخاطب",
                UserPreferencesRepository.TILE_SUSPICIOUS to "موارد مشکوک",
                UserPreferencesRepository.TILE_URGENT to "پیام‌های فوری",
                UserPreferencesRepository.TILE_ARCHIVE to "بایگانی گفتگوها",
                UserPreferencesRepository.TILE_BLOCKED to "تبلیغات مسدود"
            )
        }
        var draftOrder by remember(showCustomizeTilesDialog, settings.dashboardTileOrder) {
            val base = settings.dashboardTileOrder.filter { it in UserPreferencesRepository.DEFAULT_DASHBOARD_TILES }
            val missing = UserPreferencesRepository.DEFAULT_DASHBOARD_TILES.filter { it !in base }
            mutableStateOf(base + missing)
        }
        var draftHidden by remember(showCustomizeTilesDialog, settings.dashboardHiddenTiles) {
            mutableStateOf(settings.dashboardHiddenTiles)
        }

        AlertDialog(
            onDismissRequest = { showCustomizeTilesDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("شخصی‌سازی کاشی‌های داشبورد") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ترتیب و نمایش دسته‌بندی‌ها و میانبرهای داشبورد را بر اساس اولویت خود تنظیم کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    draftOrder.forEachIndexed { idx, key ->
                        val isVisible = key !in draftHidden
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val mutable = draftOrder.toMutableList()
                                            val item = mutable.removeAt(idx)
                                            mutable.add(idx - 1, item)
                                            draftOrder = mutable
                                        }
                                    },
                                    enabled = idx > 0,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("tile_move_up_$key")
                                ) {
                                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "انتقال به بالا")
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < draftOrder.lastIndex) {
                                            val mutable = draftOrder.toMutableList()
                                            val item = mutable.removeAt(idx)
                                            mutable.add(idx + 1, item)
                                            draftOrder = mutable
                                        }
                                    },
                                    enabled = idx < draftOrder.lastIndex,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("tile_move_down_$key")
                                ) {
                                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "انتقال به پایین")
                                }
                                Text(
                                    text = tileCatalogLabels[key] ?: key,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = isVisible,
                                    onCheckedChange = { checked ->
                                        draftHidden = if (checked) draftHidden - key else draftHidden + key
                                    },
                                    modifier = Modifier.testTag("tile_visibility_switch_$key")
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveDashboardCustomization(draftOrder, draftHidden)
                        showCustomizeTilesDialog = false
                    },
                    modifier = Modifier.testTag("dashboard_customize_save_button")
                ) {
                    Text("ذخیره چیدمان")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            onResetDashboardCustomization()
                            showCustomizeTilesDialog = false
                        },
                        modifier = Modifier.testTag("dashboard_customize_reset_button")
                    ) {
                        Text("بازنشانی")
                    }
                    TextButton(onClick = { showCustomizeTilesDialog = false }) {
                        Text("انصراف")
                    }
                }
            }
        )
    }

    val colorScheme = MaterialTheme.colorScheme

    val primaryOverviewTiles = remember(stats, colorScheme, onOpenBlockedAds, onOpenInboxCategory) {
        listOf(
            DashboardTileData(
                title = "تبلیغات مسدود شده",
                count = stats.blockedAdsCount,
                unreadCount = 0,
                subtitle = "${toPersianDigits(stats.blockPercentage.toString())}٪ قرنطینه بی‌صدا",
                icon = Icons.Filled.Report,
                containerColor = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer,
                testTag = "dashboard_blocked_ads_tile",
                onClick = onOpenBlockedAds
            ),
            DashboardTileData(
                title = "همه گفتگوهای پاک",
                count = stats.totalThreadsCount,
                unreadCount = stats.unreadCleanCount,
                subtitle = "کل صندوق ${toPersianDigits(stats.cleanCount.toString())} پیام",
                icon = Icons.Filled.MarkEmailRead,
                containerColor = colorScheme.surfaceContainerLowest,
                contentColor = colorScheme.onSurface,
                onClick = { onOpenInboxCategory(InboxFilterTab.ALL) }
            )
        )
    }

    val smartInboxTiles = remember(
        stats,
        ext,
        colorScheme,
        settings.dashboardTileOrder,
        settings.dashboardHiddenTiles,
        onOpenInboxCategory,
        onOpenArchive,
        onOpenBlockedAds
    ) {
        val tileMap = mapOf(
            UserPreferencesRepository.TILE_BANK to DashboardTileData(
                title = "بانکی و تراکنش",
                count = stats.bankThreadsCount,
                unreadCount = stats.unreadBankCount,
                subtitle = "${toPersianDigits(stats.bankCount.toString())} پیامک • بانک‌های رسمی",
                icon = Icons.Filled.AccountBalance,
                containerColor = ext.bankChipBg,
                contentColor = ext.onBankChip,
                testTag = "dashboard_tile_bank",
                onClick = { onOpenInboxCategory(InboxFilterTab.BANK_IMPORTANT) }
            ),
            UserPreferencesRepository.TILE_OTP to DashboardTileData(
                title = "کد تایید و پویا",
                count = stats.otpThreadsCount,
                unreadCount = stats.unreadOtpCount,
                subtitle = "${toPersianDigits(stats.otpCount.toString())} پیامک • رمز یکبارمصرف",
                icon = Icons.Filled.Key,
                containerColor = colorScheme.tertiaryContainer,
                contentColor = colorScheme.onTertiaryContainer,
                testTag = "dashboard_tile_otp",
                onClick = { onOpenInboxCategory(InboxFilterTab.OTP_SECURITY) }
            ),
            UserPreferencesRepository.TILE_BILLS to DashboardTileData(
                title = "قبوض و پرداخت",
                count = stats.billsThreadsCount,
                unreadCount = stats.unreadBillsCount,
                subtitle = "${toPersianDigits(stats.billsCount.toString())} پیامک • برق، آب، گاز",
                icon = Icons.Filled.ReceiptLong,
                containerColor = ext.billChipBg,
                contentColor = ext.onBillChip,
                testTag = "dashboard_tile_bills",
                onClick = { onOpenInboxCategory(InboxFilterTab.BILLS) }
            ),
            UserPreferencesRepository.TILE_SERVICE to DashboardTileData(
                title = "خدماتی و دولتی",
                count = stats.serviceThreadsCount,
                unreadCount = stats.unreadServiceCount,
                subtitle = "${toPersianDigits(stats.serviceCount.toString())} پیامک • ثنا، پست، سرویس",
                icon = Icons.Filled.NotificationsActive,
                containerColor = ext.serviceChipBg,
                contentColor = ext.onServiceChip,
                testTag = "dashboard_tile_service",
                onClick = { onOpenInboxCategory(InboxFilterTab.SERVICE_BILL) }
            ),
            UserPreferencesRepository.TILE_CONTACTS to DashboardTileData(
                title = "مخاطب‌ها",
                count = stats.contactThreadsCount,
                unreadCount = stats.unreadContactsCount,
                subtitle = "${toPersianDigits(stats.contactsCount.toString())} پیامک ذخیره‌شده",
                icon = Icons.Filled.Contacts,
                containerColor = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
                testTag = "dashboard_tile_contacts",
                onClick = { onOpenInboxCategory(InboxFilterTab.CONTACTS) }
            ),
            UserPreferencesRepository.TILE_NON_CONTACTS to DashboardTileData(
                title = "غیرمخاطب",
                count = stats.nonContactThreadsCount,
                unreadCount = stats.unreadNonContactsCount,
                subtitle = "${toPersianDigits(stats.nonContactsCount.toString())} پیامک ناشناس",
                icon = Icons.Filled.PersonOff,
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                testTag = "dashboard_tile_non_contacts",
                onClick = { onOpenInboxCategory(InboxFilterTab.NON_CONTACTS) }
            ),
            UserPreferencesRepository.TILE_SUSPICIOUS to DashboardTileData(
                title = "موارد مشکوک",
                count = stats.suspiciousThreadsCount,
                unreadCount = stats.unreadScamCount,
                subtitle = "${toPersianDigits(stats.scamWarningCount.toString())} هشدار کلاهبرداری",
                icon = Icons.Filled.GppBad,
                containerColor = ext.scamBg,
                contentColor = ext.onScam,
                testTag = "dashboard_tile_suspicious",
                onClick = { onOpenInboxCategory(InboxFilterTab.SUSPICIOUS) }
            ),
            UserPreferencesRepository.TILE_URGENT to DashboardTileData(
                title = "پیام‌های فوری",
                count = stats.urgentCount,
                unreadCount = 0,
                subtitle = "نیاز به اقدام سریع و اولویت بالا",
                icon = Icons.Filled.PriorityHigh,
                containerColor = ext.noteBg,
                contentColor = ext.onNote,
                testTag = "dashboard_tile_urgent",
                onClick = { onOpenInboxCategory(InboxFilterTab.ALL) }
            ),
            UserPreferencesRepository.TILE_ARCHIVE to DashboardTileData(
                title = "بایگانی گفتگوها",
                count = stats.archivedThreadsCount,
                unreadCount = 0,
                subtitle = "گفتگوهای آرشیوشده بدون حذف",
                icon = Icons.Filled.Archive,
                containerColor = colorScheme.surfaceContainerHigh,
                contentColor = colorScheme.onSurface,
                testTag = "dashboard_tile_archive",
                onClick = onOpenArchive
            ),
            UserPreferencesRepository.TILE_BLOCKED to DashboardTileData(
                title = "تبلیغات مسدود",
                count = stats.blockedAdsCount,
                unreadCount = 0,
                subtitle = "${toPersianDigits(stats.blockPercentage.toString())}٪ پیامک‌های قرنطینه",
                icon = Icons.Filled.Report,
                containerColor = colorScheme.errorContainer.copy(alpha = 0.85f),
                contentColor = colorScheme.onErrorContainer,
                testTag = "dashboard_tile_blocked",
                onClick = onOpenBlockedAds
            )
        )
        val mergedOrder = settings.dashboardTileOrder.filter { it in tileMap } +
            UserPreferencesRepository.DEFAULT_DASHBOARD_TILES.filter { it !in settings.dashboardTileOrder && it in tileMap }
        mergedOrder
            .filter { it !in settings.dashboardHiddenTiles }
            .mapNotNull { tileMap[it] }
    }

    val utilityTiles = remember(stats, ext, colorScheme, onOpenInboxCategory, onOpenArchive, onOpenTrash) {
        listOf(
            DashboardTileData(
                title = "علاقه‌مندی‌ها",
                count = stats.favoritesCount,
                unreadCount = stats.unreadFavoritesCount,
                subtitle = "شماره‌های نشان‌شده",
                icon = Icons.Filled.Star,
                containerColor = ext.noteBg,
                contentColor = ext.onNote,
                onClick = { onOpenInboxCategory(InboxFilterTab.FAVORITES) }
            ),
            DashboardTileData(
                title = "بایگانی گفتگوها",
                count = stats.archivedThreadsCount,
                unreadCount = 0,
                subtitle = "آرشیو جدا از زباله‌دان",
                icon = Icons.Filled.Archive,
                containerColor = colorScheme.surfaceContainerLowest,
                contentColor = colorScheme.onSurface,
                testTag = "dashboard_utility_archive_tile",
                onClick = onOpenArchive
            ),
            DashboardTileData(
                title = "سطل زباله",
                count = stats.trashCount,
                unreadCount = 0,
                subtitle = "پیام‌های قابل بازیابی",
                icon = Icons.Filled.DeleteSweep,
                containerColor = colorScheme.surfaceContainerHigh,
                contentColor = colorScheme.onSurface,
                onClick = onOpenTrash
            )
        )
    }

    val appearance = LocalUiAppearance.current
    Column(modifier = modifier.fillMaxSize()) {
        // 1. Fixed Top App Header (remains visible while content scrolls)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isNarrowHeader = maxWidth < 350.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isNarrowHeader) 6.dp else 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "منوی برنامه"
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AMessage",
                                style = if (isNarrowHeader) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (permissionSnapshot.isDefaultSmsApp) {
                                    "دیوار آتشین ضد تبلیغات • محافظت فعال"
                                } else {
                                    "دیوار آتشین ضد تبلیغات و پیام‌رسان امن"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isNarrowHeader) 4.dp else 6.dp)
                    ) {
                        if (permissionSnapshot.isDefaultSmsApp || permissionSnapshot.isFullyConfigured) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 3.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                IconButton(
                                    onClick = { showActiveShieldDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("dashboard_active_shield_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = "جایگزین برنامه اصلی پیامک فعال است",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            IconButton(
                                onClick = { onToggleThemeQuick(isDarkActive) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isDarkActive) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = stringResource(R.string.cd_toggle_theme),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            IconButton(
                                onClick = { showSyncChoiceDialog = true },
                                enabled = !isSyncing && !cloudSpamBankSyncState.isRunning,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_sync_button")
                            ) {
                                if (isSyncing || cloudSpamBankSyncState.isRunning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.cd_sync_sms),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
        ) {
        // Scam / Phishing Alert Banner on Dashboard
        if (stats.scamWarningCount > 0) {
            item(key = "dashboard_scam_alert_banner") {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = ext.scamBg),
                    border = BorderStroke(1.2.dp, ext.scamBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenInboxCategory(InboxFilterTab.SUSPICIOUS) }
                        .testTag("dashboard_scam_alert_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.onScam.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.GppBad, contentDescription = null, tint = ext.onScam)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "هشدار امنیتی: ${toPersianDigits(stats.scamWarningCount.toString())} پیامک مشکوک و احتمالی کلاهبرداری!",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.onScam
                            )
                            Text(
                                text = "حاوی لینک جعلی، فیشینگ بانکی یا ابلاغیه مشکوک — برای بررسی ضربه بزنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.onScam.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }
        }

        if (!isVipActive && stats.blockedAdsCount > 0) {
            item(key = "dashboard_vip_pitch_card") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    onClick = onOpenSubscription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_vip_pitch_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${toPersianDigits(stats.blockedAdsCount.toString())} پیامک تبلیغاتی شناسایی شد",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "با اشتراک VIP همه تبلیغات بی‌صدا، از صندوق جدا و خودکار پاک می‌شوند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "خرید VIP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Non-blocking Animated Sync Progress Strip
        item(key = "dashboard_sync_progress") {
            AnimatedVisibility(visible = isSyncing) {
                AnimatedSyncProgressCard(syncProgress = syncProgress)
            }
        }

        if (pendingScheduledCount > 0) {
            item(key = "dashboard_scheduled_sms_banner") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenScheduledSms)
                        .testTag("dashboard_scheduled_sms_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScheduleSend,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${toPersianDigits(pendingScheduledCount.toString())} پیامک در صف ارسال زمان‌دار",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "برای مشاهده، ارسال فوری یا لغو پیامک‌های آینده ضربه بزنید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Default SMS Handler & Permissions Setup Banner (auto-hides ~4s after activation)
        if (!permissionSnapshot.isFullyConfigured || !settings.defaultActiveBannerDismissed) {
            item(key = "default_sms_status_banner") {
                if (permissionSnapshot.isFullyConfigured) {
                    AnimatedVisibility(visible = isDefaultBannerVisible) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("default_sms_active_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "جایگزین برنامه اصلی پیامک فعال است",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "تبلیغات بی‌صدا قرنطینه می‌شوند و پیام‌های مهم با اعلان و پاسخ سریع نمایش می‌یابند.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column {
                            Image(
                                painter = painterResource(id = R.drawable.img_shield_hero),
                                contentDescription = stringResource(R.string.cd_shield_hero),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(126.dp)
                            )
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "تنظیم به عنوان برنامه اصلی پیامک گوشی",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                if (!permissionSnapshot.isDefaultSmsApp) {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("dashboard_default_sms_first_guide")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "گام ۱ از ۲ • ابتدا این مرحله را انجام دهید",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = "ابتدا روی دکمه چشمک‌زن «تنظیم اولیه» در پایین بزنید؛ سپس در پنجره سیستم، برنامه AMessage را انتخاب کرده و «تنظیم به عنوان پیش‌فرض» را تایید کنید.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.94f)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                } else {
                                    Text(
                                        text = "برای جایگزینی کامل پیامک گوشی، مسدودسازی بی‌صدای تبلیغات و اعلان پیام‌های واقعی:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                PermissionStepRow(
                                    label = "۱. تنظیم به عنوان برنامه پیش‌فرض پیامک (SMS)",
                                    granted = permissionSnapshot.isDefaultSmsApp
                                )
                                PermissionStepRow(
                                    label = "۲. مجوز خواندن، دریافت و ارسال پیامک",
                                    granted = permissionSnapshot.allCoreSmsGranted
                                )
                                PermissionStepRow(
                                    label = "۳. مجوز مخاطبین (تفکیک مخاطب و غیرمخاطب)",
                                    granted = permissionSnapshot.hasReadContacts
                                )
                                PermissionStepRow(
                                    label = "۴. مجوز اعلان پیام‌های مهم (تبلیغات بی‌صدا)",
                                    granted = permissionSnapshot.hasNotifications
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!permissionSnapshot.isDefaultSmsApp) {
                                        val blinkTransition = rememberInfiniteTransition(label = "default_sms_blink")
                                        val blinkFraction by blinkTransition.animateFloat(
                                            initialValue = 0f,
                                            targetValue = 1f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(
                                                    durationMillis = 850,
                                                    easing = FastOutSlowInEasing
                                                ),
                                                repeatMode = RepeatMode.Reverse
                                            ),
                                            label = "default_sms_blink_fraction"
                                        )
                                        val primaryContentColor = MaterialTheme.colorScheme.onPrimary
                                        Button(
                                            onClick = onRequestDefaultSms,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = primaryContentColor
                                            ),
                                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                            border = BorderStroke(
                                                width = 1.5.dp,
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1.25f)
                                                .minimumInteractiveComponentSize()
                                                .graphicsLayer {
                                                    val s = 1f + 0.03f * blinkFraction
                                                    scaleX = s
                                                    scaleY = s
                                                    alpha = 0.86f + 0.14f * blinkFraction
                                                }
                                                .testTag("set_default_sms_button")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .graphicsLayer {
                                                        alpha = 0.4f + 0.6f * blinkFraction
                                                    }
                                                    .background(primaryContentColor)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Filled.NotificationsActive,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "تنظیم اولیه",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = onRequestAllPermissions,
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(0.9f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("grant_all_permissions_button")
                                        ) {
                                            Text(
                                                text = "اعطای مجوزها",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = onOpenPermissionsScreen,
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("grant_all_permissions_button")
                                        ) {
                                            Text(
                                                text = "بررسی و تایید مجوزها",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Executive Overview Card with Custom Canvas Ring Chart
        item(key = "dashboard_overview_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "گزارش زنده صندوق پیامک",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = "${toPersianDigits(stats.blockPercentage.toString())}٪ تبلیغات مسدود",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val availableWidth = maxWidth
                        val stackOverview = availableWidth < 285.dp
                        val chartSize = if (availableWidth < 330.dp) 108.dp else 130.dp
                        if (stackOverview) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ShieldDonutChart(
                                    totalCount = stats.totalMessages,
                                    cleanCount = stats.cleanCount,
                                    blockedCount = stats.blockedAdsCount,
                                    chartSize = chartSize
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.primary,
                                        label = "پیام‌های پاک",
                                        value = toPersianDigits(stats.cleanCount.toString())
                                    )
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.error,
                                        label = "تبلیغات قرنطینه",
                                        value = toPersianDigits(stats.blockedAdsCount.toString())
                                    )
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.tertiary,
                                        label = "خوانده‌نشده مهم",
                                        value = toPersianDigits(stats.unreadCleanCount.toString())
                                    )
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.secondary,
                                        label = "پیامک‌های ارسالی",
                                        value = toPersianDigits(stats.outgoingCount.toString())
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ShieldDonutChart(
                                    totalCount = stats.totalMessages,
                                    cleanCount = stats.cleanCount,
                                    blockedCount = stats.blockedAdsCount,
                                    chartSize = chartSize
                                )

                                Spacer(modifier = Modifier.width(if (availableWidth < 330.dp) 12.dp else 16.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.primary,
                                        label = "پیام‌های پاک",
                                        value = toPersianDigits(stats.cleanCount.toString())
                                    )
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.error,
                                        label = "تبلیغات قرنطینه",
                                        value = toPersianDigits(stats.blockedAdsCount.toString())
                                    )
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.tertiary,
                                        label = "خوانده‌نشده مهم",
                                        value = toPersianDigits(stats.unreadCleanCount.toString())
                                    )
                                    OverviewMetricRow(
                                        dotColor = MaterialTheme.colorScheme.secondary,
                                        label = "پیامک‌های ارسالی",
                                        value = toPersianDigits(stats.outgoingCount.toString())
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenCompose,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_compose_sms_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("پیامک جدید", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onOpenReports,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_open_reports_button")
                        ) {
                            Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("گزارش‌ها و آمار", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // 3.5 Rotating Unread Inbox Messages Box (VIP only, customizable non-repeating random cycle)
        if (isVipActive && settings.dashboardUnreadTickerEnabled && unreadInboxMessages.isNotEmpty()) {
            item(key = "dashboard_unread_ticker_card") {
                DashboardUnreadTickerCard(
                    unreadMessages = unreadInboxMessages,
                    intervalSeconds = settings.unreadTickerIntervalSeconds,
                    onOpenMessage = onOpenUnreadMessage,
                    onMarkRead = onMarkUnreadMessageRead
                )
            }
        }

        // 4. Organized Highlight Pair & Equal-Height Categorized Grids
        item(key = "dashboard_primary_tiles") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DashboardSectionHeader(
                    title = "نمای کلی و قرنطینه",
                    badgeText = "${toPersianDigits(stats.totalMessages.toString())} پیامک کل"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    primaryOverviewTiles.forEach { tile ->
                        CategoryDashboardTile(
                            title = tile.title,
                            count = tile.count,
                            unreadCount = tile.unreadCount,
                            subtitle = tile.subtitle,
                            icon = tile.icon,
                            containerColor = tile.containerColor,
                            contentColor = tile.contentColor,
                            onClick = tile.onClick,
                            modifier = Modifier
                                .weight(1f)
                                .let { base ->
                                    val tag = tile.testTag
                                    if (tag != null) base.testTag(tag) else base
                                }
                        )
                    }
                }
            }
        }

        item(key = "dashboard_smart_tiles") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DashboardSectionHeader(
                    title = "دسته‌بندی هوشمند صندوق",
                    badgeText = "${toPersianDigits(stats.unreadCleanCount.toString())} خوانده‌نشده",
                    actionLabel = "شخصی‌سازی",
                    actionTestTag = "dashboard_customize_tiles_button",
                    onActionClick = { showCustomizeTilesDialog = true }
                )
                if (smartInboxTiles.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "همه کاشی‌های دسته‌بندی پنهان شده‌اند.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { showCustomizeTilesDialog = true }) {
                                Text("نمایش و چیدمان کاشی‌ها")
                            }
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val columns = when {
                            maxWidth >= 820.dp -> 3
                            maxWidth >= 560.dp -> 3
                            else -> 2
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            smartInboxTiles.chunked(columns).forEach { rowTiles ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowTiles.forEach { tile ->
                                        CategoryDashboardTile(
                                            title = tile.title,
                                            count = tile.count,
                                            unreadCount = tile.unreadCount,
                                            subtitle = tile.subtitle,
                                            icon = tile.icon,
                                            containerColor = tile.containerColor,
                                            contentColor = tile.contentColor,
                                            onClick = tile.onClick,
                                            modifier = Modifier
                                                .weight(1f)
                                                .let { base ->
                                                    val tag = tile.testTag
                                                    if (tag != null) base.testTag(tag) else base
                                                }
                                        )
                                    }
                                    repeat(columns - rowTiles.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "dashboard_utility_tiles") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DashboardSectionHeader(title = "امنیت و ابزارهای صندوق")
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 560.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            utilityTiles.forEach { tile ->
                                CategoryDashboardTile(
                                    title = tile.title,
                                    count = tile.count,
                                    unreadCount = tile.unreadCount,
                                    subtitle = tile.subtitle,
                                    icon = tile.icon,
                                    containerColor = tile.containerColor,
                                    contentColor = tile.contentColor,
                                    onClick = tile.onClick,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        val topPair = utilityTiles.take(2)
                        val bottomFull = utilityTiles.last()
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                topPair.forEach { tile ->
                                    CategoryDashboardTile(
                                        title = tile.title,
                                        count = tile.count,
                                        unreadCount = tile.unreadCount,
                                        subtitle = tile.subtitle,
                                        icon = tile.icon,
                                        containerColor = tile.containerColor,
                                        contentColor = tile.contentColor,
                                        onClick = tile.onClick,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            CompactUtilityBannerTile(
                                tile = bottomFull,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        item(key = "dashboard_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

private val dashboardWhitespaceRegex = Regex("\\s+")

private fun formatUnreadSnippetPreview(body: String, maxChars: Int = 72): String {
    val normalized = body.replace('\n', ' ').replace(dashboardWhitespaceRegex, " ").trim()
    return if (normalized.length <= maxChars) normalized else normalized.take(maxChars).trimEnd() + "…"
}

@Composable
private fun DashboardUnreadTickerCard(
    unreadMessages: List<SmsEntity>,
    intervalSeconds: Int = UserPreferencesRepository.DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS,
    onOpenMessage: (SmsEntity) -> Unit,
    onMarkRead: (SmsEntity) -> Unit
) {
    val safeIntervalSec = intervalSeconds.coerceIn(2, 60)
    var shownIdsInCycle by remember { mutableStateOf<Set<String>>(emptySet()) }
    var currentMessage by remember { mutableStateOf<SmsEntity?>(null) }

    LaunchedEffect(unreadMessages, safeIntervalSec) {
        if (unreadMessages.isEmpty()) {
            currentMessage = null
            shownIdsInCycle = emptySet()
            return@LaunchedEffect
        }
        val activeIds = unreadMessages.mapTo(HashSet()) { it.id }
        var localShown: Set<String> = shownIdsInCycle.filterTo(HashSet()) { it in activeIds }
        val existingCurrent = currentMessage?.let { prev -> unreadMessages.firstOrNull { it.id == prev.id } }
        var current = if (existingCurrent != null) {
            existingCurrent
        } else {
            val picked = UnreadTickerCycleSelector.pickNext(
                unreadMessages = unreadMessages,
                shownIdsInCycle = localShown,
                currentId = null
            )
            localShown = picked.nextShownIds
            picked.selected
        }
        currentMessage = current
        shownIdsInCycle = localShown

        while (isActive) {
            delay(safeIntervalSec * 1000L)
            val next = UnreadTickerCycleSelector.pickNext(
                unreadMessages = unreadMessages,
                shownIdsInCycle = localShown,
                currentId = current?.id
            )
            localShown = next.nextShownIds
            current = next.selected
            shownIdsInCycle = localShown
            currentMessage = current
        }
    }

    val displayed = currentMessage ?: return

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_unread_ticker_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MarkEmailUnread,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "پیام‌های خوانده‌نشده (${toPersianDigits(unreadMessages.size.toString())})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "${toPersianDigits(shownIdsInCycle.size.coerceAtLeast(1).toString())}/${toPersianDigits(unreadMessages.size.toString())} • ${toPersianDigits(safeIntervalSec.toString())}ث",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = displayed,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "dashboard_unread_ticker_anim"
            ) { sms ->
                val previewText = remember(sms.id, sms.body) { formatUnreadSnippetPreview(sms.body) }
                val formattedSender = remember(sms.id, sms.displayTitle) {
                    IranianEntityMetadata.formatSenderForRtl(sms.displayTitle)
                }
                val relativeTime = remember(sms.id, sms.timestamp) {
                    formatRelativeTimeFa(sms.timestamp)
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clickable { onOpenMessage(sms) }
                        .testTag("dashboard_unread_ticker_item")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formattedSender,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = sms.category.titleFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = relativeTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onMarkRead(sms) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_unread_mark_read_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MarkEmailRead,
                                    contentDescription = "علامت‌گذاری به عنوان خوانده‌شده",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("خوانده شد", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStepRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.MarkEmailUnread,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OverviewMetricRow(dotColor: Color, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CategoryDashboardTile(
    title: String,
    count: Int,
    unreadCount: Int,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .heightIn(min = 136.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(0.8.dp, contentColor.copy(alpha = 0.16f)),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(contentColor.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = toPersianDigits(count.toString()),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    if (unreadCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = "${toPersianDigits(unreadCount.toString())} جدید",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.82f),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardSectionHeader(
    title: String,
    badgeText: String? = null,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                TextButton(
                    onClick = onActionClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .let { base ->
                            if (actionTestTag != null) base.testTag(actionTestTag) else base
                        }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactUtilityBannerTile(
    tile: DashboardTileData,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = tile.onClick),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(0.8.dp, tile.contentColor.copy(alpha = 0.16f)),
        colors = CardDefaults.cardColors(containerColor = tile.containerColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tile.contentColor.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tile.icon,
                        contentDescription = null,
                        tint = tile.contentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tile.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tile.contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tile.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = tile.contentColor.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = toPersianDigits(tile.count.toString()),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tile.contentColor
            )
        }
    }
}
