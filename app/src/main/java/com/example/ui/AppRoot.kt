package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Settings
import androidx.fragment.app.FragmentActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.core.content.FileProvider
import com.example.OpenThreadTarget
import com.example.R
import com.example.billing.AppNotificationDto
import com.example.data.backup.BackupFileItem
import com.example.data.export.ChatExportAction
import com.example.data.export.ChatExportFormat
import com.example.data.export.ChatExportManager
import com.example.data.local.SmsEntity
import com.example.data.local.UserSettings
import com.example.data.model.InboxFilterTab
import com.example.data.model.SenderPrivacyMode
import com.example.data.model.SmsCategory
import com.example.security.BiometricAuthHelper
import com.example.sms.DefaultSmsHelper
import java.io.File
import com.example.sms.OtpFloatingPillManager
import com.example.ui.components.AppLockScreen
import com.example.ui.components.BackupRestoreProgressDialog
import com.example.ui.components.BulkOperationProgressDialog
import com.example.ui.components.MessageNoteDialog
import com.example.ui.components.RestrictedDefaultSmsGuideDialog
import com.example.ui.components.RestoreCategoryPickerDialog
import com.example.ui.components.ScheduledSmsScreen
import com.example.ui.components.ServerNotificationsBottomSheet
import com.example.ui.components.SmsDetailBottomSheet
import com.example.ui.components.toPersianDigits
import com.example.ui.screens.AboutAndPrivacyScreen
import com.example.ui.screens.AboutPrivacySection
import com.example.ui.screens.AccountAuthSheet
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AppIntroScreen
import com.example.ui.screens.ArchiveScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.BlockedAdsScreen
import com.example.ui.screens.ComposeSmsSheet
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeveloperSupportInfo
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PersonalRulesScreen
import com.example.ui.screens.QuickRepliesScreen
import com.example.ui.screens.RemoteNoticeDialog
import com.example.ui.screens.GiftRedeemDialog
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionScreen
import com.example.ui.screens.ThemesScreen
import com.example.ui.screens.TrashScreen
import com.example.sms.ExternalSmsComposeRequest
import com.example.ui.theme.SeparePayamakTheme
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object AppRoutes {
    const val DASHBOARD = "dashboard"
    const val INBOX = "inbox"
    const val BLOCKED = "blocked"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val ACCOUNT = "account"
    const val SUBSCRIPTION = "subscription"
    const val THEMES = "themes"
    const val PERMISSIONS = "permissions"
    const val ARCHIVE = "archive"
    const val TRASH = "trash"
    const val QUICK_REPLIES = "quick_replies"
    const val SCHEDULED_SMS = "scheduled_sms"
    const val BACKUP_RESTORE = "backup_restore"
    const val PERSONAL_RULES = "personal_rules"
    const val ABOUT = "about"
    const val PRIVACY_POLICY = "privacy_policy"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppRoot(
    externalComposeRequest: ExternalSmsComposeRequest? = null,
    onConsumeExternalComposeRequest: () -> Unit = {},
    externalOpenCompose: Boolean = false,
    onConsumeExternalOpenCompose: () -> Unit = {},
    externalOpenThread: OpenThreadTarget? = null,
    onConsumeExternalOpenThread: () -> Unit = {},
    externalOpenSubscription: Boolean = false,
    onConsumeExternalOpenSubscription: () -> Unit = {},
    externalNotifActionUrl: String? = null,
    onConsumeExternalNotifActionUrl: () -> Unit = {},
    onPrivacyShieldChanged: (Boolean) -> Unit = {},
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasLoadedSettings by viewModel.hasLoadedSettings.collectAsStateWithLifecycle()
    val isUnlockedThisSession by viewModel.isUnlockedThisSession.collectAsStateWithLifecycle()

    val isLocked = settings.appLockEnabled && !isUnlockedThisSession

    val lifecycleOwner = LocalLifecycleOwner.current
    var skipInitialResume by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipInitialResume) {
                    skipInitialResume = false
                } else {
                    viewModel.onAppForegrounded()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(settings.privacyScreenShield, isLocked) {
        onPrivacyShieldChanged(settings.privacyScreenShield || isLocked)
        com.example.sms.UnreadTickerService.isSessionUnlocked = !isLocked
    }

    LaunchedEffect(settings.keepScreenOn) {
        onKeepScreenOnChanged(settings.keepScreenOn)
    }

    SeparePayamakTheme(
        themeMode = settings.themeMode,
        selectedFontKey = settings.selectedFontKey,
        themeSkin = settings.themeSkin,
        fontScale = settings.fontScale,
        cornerStyle = settings.cornerStyle,
        uiDensity = settings.uiDensity,
        cardVisualStyle = settings.cardVisualStyle,
        amoledDarkEnabled = settings.amoledDarkEnabled,
        chatBubbleStyle = settings.chatBubbleStyle
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            when {
                !hasLoadedSettings -> {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {}
                }

                isLocked -> {
                    val biometricAvailable = remember(context) { BiometricAuthHelper.canAuthenticate(context) }
                    AppLockScreen(
                        onVerifyPin = viewModel::unlockAppWithPin,
                        expectedPinLength = settings.pinLength,
                        biometricEnabled = settings.biometricLockEnabled,
                        biometricAvailable = biometricAvailable,
                        onBiometricUnlockClick = {
                            val activity = context as? FragmentActivity
                            if (activity != null) {
                                BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    onSuccess = { viewModel.unlockAppWithBiometric() },
                                    onError = { msg -> viewModel.notifyMessage(msg) }
                                )
                            } else {
                                viewModel.notifyMessage("بازگشایی بیومتریک در این حالت در دسترس نیست؛ رمز پین را وارد کنید.")
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    AppUnlockedContent(
                        settings = settings,
                        hasLoadedSettings = hasLoadedSettings,
                        isLocked = isLocked,
                        externalComposeRequest = externalComposeRequest,
                        onConsumeExternalComposeRequest = onConsumeExternalComposeRequest,
                        externalOpenCompose = externalOpenCompose,
                        onConsumeExternalOpenCompose = onConsumeExternalOpenCompose,
                        externalOpenThread = externalOpenThread,
                        onConsumeExternalOpenThread = onConsumeExternalOpenThread,
                        externalOpenSubscription = externalOpenSubscription,
                        onConsumeExternalOpenSubscription = onConsumeExternalOpenSubscription,
                        externalNotifActionUrl = externalNotifActionUrl,
                        onConsumeExternalNotifActionUrl = onConsumeExternalNotifActionUrl,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppUnlockedContent(
    settings: UserSettings,
    hasLoadedSettings: Boolean,
    isLocked: Boolean,
    externalComposeRequest: ExternalSmsComposeRequest?,
    onConsumeExternalComposeRequest: () -> Unit,
    externalOpenCompose: Boolean,
    onConsumeExternalOpenCompose: () -> Unit,
    externalOpenThread: OpenThreadTarget?,
    onConsumeExternalOpenThread: () -> Unit,
    externalOpenSubscription: Boolean,
    onConsumeExternalOpenSubscription: () -> Unit,
    externalNotifActionUrl: String?,
    onConsumeExternalNotifActionUrl: () -> Unit,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val permissionSnapshot by viewModel.permissionSnapshot.collectAsStateWithLifecycle()
    val activeThreadSender by viewModel.activeThreadSender.collectAsStateWithLifecycle()
    val isVipActive by remember(viewModel) {
        viewModel.accountState
            .map { it.isVipActive }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val activityResultRegistry = LocalActivityResultRegistryOwner.current?.activityResultRegistry

    var showComposeSheet by remember { mutableStateOf(false) }
    var showAccountAuthSheet by remember { mutableStateOf(false) }
    var showDrawerNotificationsSheet by remember { mutableStateOf(false) }
    var showGiftRedeemDialog by remember { mutableStateOf(false) }
    var giftRedeemCode by remember { mutableStateOf("") }
    var composePrefillRecipient by remember { mutableStateOf("") }
    var composePrefillBody by remember { mutableStateOf("") }
    var activeThreadAddress by remember { mutableStateOf("") }
    var noteEditingSms by remember { mutableStateOf<SmsEntity?>(null) }
    var moveOrReportTargetSms by remember { mutableStateOf<SmsEntity?>(null) }
    var pendingCopyBackupPath by remember { mutableStateOf<String?>(null) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var pendingPdfSaveTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showRestrictedDefaultSmsGuide by remember { mutableStateOf(false) }
    var openedAppInfoFromRestrictedGuide by remember { mutableStateOf(false) }

    LaunchedEffect(permissionSnapshot.isDefaultSmsApp) {
        if (permissionSnapshot.isDefaultSmsApp && showRestrictedDefaultSmsGuide) {
            showRestrictedDefaultSmsGuide = false
            openedAppInfoFromRestrictedGuide = false
        }
    }

    LaunchedEffect(externalComposeRequest) {
        val request = externalComposeRequest
        if (request != null) {
            onConsumeExternalComposeRequest()
            viewModel.handleExternalSmsCompose(
                recipient = request.recipient,
                body = request.body,
                onOpenNewCompose = { recipient, body ->
                    composePrefillRecipient = recipient
                    composePrefillBody = body
                    showComposeSheet = true
                },
                onOpenedExistingThread = { _, rawAddress ->
                    showComposeSheet = false
                    activeThreadAddress = rawAddress
                }
            )
        }
    }

    LaunchedEffect(externalOpenCompose) {
        if (externalOpenCompose) {
            composePrefillRecipient = ""
            composePrefillBody = ""
            showComposeSheet = true
            onConsumeExternalOpenCompose()
        }
    }

    LaunchedEffect(externalOpenThread) {
        val target = externalOpenThread
        if (target != null) {
            activeThreadAddress = target.rawAddress
            viewModel.openThread(target.normalizedSender, target.rawAddress, target.targetMessageId)
            onConsumeExternalOpenThread()
        }
    }

    // External subscription/notification intent handling and Snackbar collectors are registered below navigation helpers.

    val runtimePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.setPermissionPromptInFlight(false)
        viewModel.refreshPermissionsAndSync(
            showToast = true,
            forceSync = true,
            includeCloudBank = true
        )
    }

    var launchedDefaultSmsSettingsFallback by remember { mutableStateOf(false) }

    val defaultSmsRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val wasFallback = launchedDefaultSmsSettingsFallback
        launchedDefaultSmsSettingsFallback = false
        val isNowDefault = DefaultSmsHelper.isDefaultSmsApp(context)
        val missing = DefaultSmsHelper.missingRuntimePermissions(context)
        if (!wasFallback && isNowDefault && missing.isNotEmpty()) {
            viewModel.refreshPermissionSnapshotOnly()
            scope.launch {
                kotlinx.coroutines.delay(150L)
                viewModel.setPermissionPromptInFlight(true)
                val launchedRuntime = runCatching {
                    runtimePermissionsLauncher.launch(missing)
                    true
                }.getOrDefault(false)
                if (!launchedRuntime) {
                    viewModel.setPermissionPromptInFlight(false)
                    viewModel.refreshPermissionsAndSync(
                        showToast = true,
                        forceSync = true,
                        includeCloudBank = true
                    )
                }
            }
        } else if (isNowDefault) {
            viewModel.setPermissionPromptInFlight(false)
            viewModel.refreshPermissionsAndSync(
                showToast = true,
                forceSync = true,
                includeCloudBank = true
            )
        } else {
            viewModel.setPermissionPromptInFlight(false)
            viewModel.refreshPermissionsAndSync(
                showToast = false,
                forceSync = false,
                includeCloudBank = false
            )
            if (DefaultSmsHelper.shouldOfferRestrictedSettingsHelp(
                    isDefaultSmsApp = isNowDefault,
                    wasSettingsFallback = wasFallback
                )
            ) {
                openedAppInfoFromRestrictedGuide = false
                showRestrictedDefaultSmsGuide = true
            } else {
                viewModel.notifyMessage("برای فعال‌سازی، در پنجره سیستم گزینه «AMessage» را انتخاب کرده و «تنظیم به عنوان پیش‌فرض» را تایید کنید.")
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val pwd = pendingExportPassword
        pendingExportPassword = null
        if (uri != null) {
            viewModel.startBackupExport(uri, pwd)
        }
    }

    val copyBackupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val path = pendingCopyBackupPath
        pendingCopyBackupPath = null
        if (uri != null && !path.isNullOrBlank()) {
            viewModel.copyBackupFileToUri(path, uri)
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.startBackupImport(uri)
        }
    }

    val rulePackExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportRulePackToUri(uri)
        }
    }

    val rulePackImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importRulePackFromUri(uri)
        }
    }

    fun launchBackupExport(password: String? = null) {
        if (!isVipActive) {
            viewModel.notifyVipRequired("پشتیبان‌گیری و بازیابی")
            return
        }
        pendingExportPassword = password
        val stamp = System.currentTimeMillis() / 1000L
        runCatching {
            backupExportLauncher.launch("separe_payamak_backup_$stamp.json")
        }.onFailure {
            pendingExportPassword = null
            viewModel.notifyMessage("امکان باز کردن انتخابگر فایل در این دستگاه وجود ندارد.")
        }
    }

    fun launchBackupImport() {
        if (!isVipActive) {
            viewModel.notifyVipRequired("پشتیبان‌گیری و بازیابی")
            return
        }
        runCatching {
            backupImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }.onFailure {
            viewModel.notifyMessage("امکان باز کردن انتخابگر فایل در این دستگاه وجود ندارد.")
        }
    }

    fun shareChatExportFile(file: File, title: String, mime: String) {
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "خروجی گفتگو $title")
                putExtra(Intent.EXTRA_TITLE, file.name)
                clipData = ClipData.newUri(context.contentResolver, file.name, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "اشتراک‌گذاری خروجی گفتگو").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        }.onFailure {
            viewModel.notifyMessage("امکان اشتراک‌گذاری فایل خروجی در این دستگاه وجود ندارد.")
        }
    }

    val chatPdfSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val pending = pendingPdfSaveTarget
        pendingPdfSaveTarget = null
        if (uri != null && pending != null) {
            viewModel.exportConversationPdfToUri(
                normalizedSender = pending.first,
                displayTitle = pending.second,
                rawAddress = pending.third,
                targetUri = uri
            )
        }
    }

    fun findHostActivity(ctx: Context): Activity? {
        var cur: Context? = ctx
        while (cur is ContextWrapper) {
            if (cur is Activity) return cur
            cur = cur.baseContext
        }
        return cur as? Activity
    }

    fun exportThreadAsFile(
        format: ChatExportFormat,
        sender: String,
        title: String,
        rawAddress: String
    ) {
        if (sender.isBlank()) {
            viewModel.notifyMessage("گفتگویی برای خروجی گرفتن باز نشده است.")
            return
        }
        viewModel.exportConversation(
            normalizedSender = sender,
            displayTitle = title,
            rawAddress = rawAddress,
            format = format
        ) { file ->
            if (file == null) {
                viewModel.notifyMessage("ساخت فایل خروجی ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            } else {
                val mime = if (format == ChatExportFormat.PDF) "application/pdf" else "text/plain"
                shareChatExportFile(file, title, mime)
            }
        }
    }

    fun handleChatExportAction(
        action: ChatExportAction,
        sender: String,
        title: String,
        rawAddress: String
    ) {
        if (sender.isBlank()) {
            viewModel.notifyMessage("گفتگویی برای خروجی گرفتن باز نشده است.")
            return
        }
        when (action) {
            ChatExportAction.PRINT -> {
                val hostActivity = findHostActivity(context)
                if (hostActivity == null) {
                    viewModel.notifyMessage("امکان باز کردن پنجره چاپ در این صفحه وجود ندارد.")
                    return
                }
                viewModel.prepareConversationForPrint(sender) { msgs, appearance ->
                    if (msgs.isEmpty()) {
                        viewModel.notifyMessage("پیامی برای چاپ در این گفتگو وجود ندارد.")
                    } else {
                        ChatExportManager.printThread(
                            activity = hostActivity,
                            displayTitle = title,
                            rawAddress = rawAddress,
                            messages = msgs,
                            appearance = appearance
                        ) { started, err ->
                            if (!started && !err.isNullOrBlank()) {
                                viewModel.notifyMessage(err)
                            }
                        }
                    }
                }
            }
            ChatExportAction.SAVE_PDF -> {
                pendingPdfSaveTarget = Triple(sender, title, rawAddress)
                runCatching {
                    chatPdfSaveLauncher.launch(ChatExportManager.suggestedFileName(title, "pdf"))
                }.onFailure {
                    pendingPdfSaveTarget = null
                    viewModel.notifyMessage("امکان باز کردن انتخابگر فایل در این دستگاه وجود ندارد.")
                }
            }
            ChatExportAction.SHARE_PDF -> {
                exportThreadAsFile(ChatExportFormat.PDF, sender, title, rawAddress)
            }
            ChatExportAction.SHARE_TEXT -> {
                exportThreadAsFile(ChatExportFormat.TEXT, sender, title, rawAddress)
            }
        }
    }

    fun shareBackupFile(item: BackupFileItem) {
        if (!isVipActive) {
            viewModel.notifyVipRequired("پشتیبان‌گیری و بازیابی")
            return
        }
        val file = viewModel.getShareableBackupFile(item.filePath)
        if (file == null || !file.exists() || !file.canRead()) {
            viewModel.notifyMessage("فایل پشتیبان برای اشتراک‌گذاری یافت نشد.")
            return
        }
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, item.fileName)
                putExtra(Intent.EXTRA_TITLE, item.fileName)
                clipData = ClipData.newUri(context.contentResolver, item.fileName, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "اشتراک‌گذاری فایل پشتیبان").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        }.onFailure {
            viewModel.notifyMessage("امکان اشتراک‌گذاری فایل پشتیبان در این دستگاه وجود ندارد.")
        }
    }

    fun launchRulePackExport() {
        val stamp = System.currentTimeMillis() / 1000L
        runCatching {
            rulePackExportLauncher.launch("separe_rule_pack_$stamp.json")
        }.onFailure {
            viewModel.notifyMessage("امکان باز کردن انتخابگر فایل در این دستگاه وجود ندارد.")
        }
    }

    fun launchRulePackImport() {
        runCatching {
            rulePackImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }.onFailure {
            viewModel.notifyMessage("امکان باز کردن انتخابگر فایل در این دستگاه وجود ندارد.")
        }
    }

    fun requestDefaultSmsApp() {
        if (DefaultSmsHelper.isDefaultSmsApp(context)) {
            val missing = DefaultSmsHelper.missingRuntimePermissions(context)
            if (missing.isNotEmpty()) {
                viewModel.refreshPermissionSnapshotOnly()
                viewModel.notifyMessage("سپر پیامک از قبل پیش‌فرض است؛ در حال درخواست مجوزهای باقی‌مانده…")
                viewModel.setPermissionPromptInFlight(true)
                runCatching { runtimePermissionsLauncher.launch(missing) }
                    .onFailure {
                        viewModel.setPermissionPromptInFlight(false)
                        viewModel.refreshPermissionsAndSync(
                            showToast = true,
                            forceSync = true,
                            includeCloudBank = true
                        )
                    }
            } else {
                viewModel.refreshPermissionsAndSync(
                    showToast = true,
                    forceSync = true,
                    includeCloudBank = true
                )
            }
            return
        }

        val candidates = DefaultSmsHelper.createDefaultSmsIntentCandidates(context)
        var launched = false
        for (candidate in candidates) {
            if (candidate.requireResolveCheck) {
                val canResolve = runCatching {
                    candidate.intent.resolveActivity(context.packageManager) != null
                }.getOrDefault(false)
                if (!canResolve) continue
            }
            val ok = runCatching {
                launchedDefaultSmsSettingsFallback = candidate.isSettingsFallback
                viewModel.setPermissionPromptInFlight(true)
                defaultSmsRoleLauncher.launch(candidate.intent)
                true
            }.getOrElse {
                launchedDefaultSmsSettingsFallback = false
                viewModel.setPermissionPromptInFlight(false)
                if (candidate.isSettingsFallback) {
                    runCatching {
                        val fallbackIntent = Intent(candidate.intent).apply {
                            if (context !is android.app.Activity) {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        }
                        context.startActivity(fallbackIntent)
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
            }
            if (ok) {
                launched = true
                if (candidate.isSettingsFallback) {
                    viewModel.notifyMessage("در صفحه بازشده، «AMessage» را انتخاب و به عنوان برنامه پیامک پیش‌فرض تایید کنید.")
                }
                break
            } else {
                launchedDefaultSmsSettingsFallback = false
            }
        }

        if (!launched) {
            val missing = DefaultSmsHelper.missingRuntimePermissions(context)
            if (missing.isNotEmpty()) {
                viewModel.setPermissionPromptInFlight(true)
                val permLaunched = runCatching {
                    runtimePermissionsLauncher.launch(missing)
                    true
                }.getOrDefault(false)
                if (permLaunched) {
                    viewModel.notifyMessage("تغییر مستقیم برنامه پیش‌فرض روی این دستگاه پشتیبانی نشد؛ مجوزهای پیامک درخواست شدند.")
                    return
                }
                viewModel.setPermissionPromptInFlight(false)
            }
            viewModel.notifyMessage("این دستگاه از تغییر برنامه پیش‌فرض پیامک پشتیبانی نمی‌کند.")
        }
    }

    fun requestAllRuntimePermissions() {
        val missing = DefaultSmsHelper.missingRuntimePermissions(context)
        if (missing.isEmpty()) {
            viewModel.refreshPermissionsAndSync(
                showToast = true,
                forceSync = true,
                includeCloudBank = true
            )
            return
        }
        viewModel.setPermissionPromptInFlight(true)
        val ok = runCatching {
            runtimePermissionsLauncher.launch(missing)
            true
        }.getOrDefault(false)
        if (!ok) {
            viewModel.setPermissionPromptInFlight(false)
            viewModel.notifyMessage("امکان نمایش پنجره مجوزها در این دستگاه فراهم نشد.")
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route
    val latestRoute by rememberUpdatedState(currentRoute)

    fun showFeedbackMessage(message: String) {
        if (latestRoute == AppRoutes.SUBSCRIPTION) return
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun copyOtpToClipboard(code: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("OTP Code", code))
        showFeedbackMessage("کد تایید \u2066$code\u2069 کپی شد.")
    }

    fun copyTextToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SMS Body", text))
        showFeedbackMessage("متن پیامک کپی شد.")
    }

    val destinations = remember {
        listOf(
            NavDestinationItem(
                route = AppRoutes.DASHBOARD,
                labelRes = R.string.nav_dashboard,
                selectedIcon = Icons.Filled.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard,
                testTag = "nav_dashboard"
            ),
            NavDestinationItem(
                route = AppRoutes.INBOX,
                labelRes = R.string.nav_inbox,
                selectedIcon = Icons.Filled.MarkEmailRead,
                unselectedIcon = Icons.Outlined.MarkEmailRead,
                testTag = "nav_inbox"
            ),
            NavDestinationItem(
                route = AppRoutes.BLOCKED,
                labelRes = R.string.nav_blocked,
                selectedIcon = Icons.Filled.Report,
                unselectedIcon = Icons.Outlined.Report,
                testTag = "nav_blocked"
            ),
            NavDestinationItem(
                route = AppRoutes.REPORTS,
                labelRes = R.string.nav_reports,
                selectedIcon = Icons.Filled.Assessment,
                unselectedIcon = Icons.Outlined.Assessment,
                testTag = "nav_reports"
            ),
            NavDestinationItem(
                route = AppRoutes.SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    val topLevelTabRoutes = remember {
        setOf(
            AppRoutes.DASHBOARD,
            AppRoutes.INBOX,
            AppRoutes.BLOCKED,
            AppRoutes.REPORTS,
            AppRoutes.SETTINGS
        )
    }

    fun navigateToTab(route: String, keepThread: Boolean = false) {
        if (!keepThread) {
            viewModel.closeThread()
        }
        if (route != AppRoutes.BLOCKED) {
            viewModel.closeBlockedSender()
        }
        val currentNavRoute = navController.currentBackStackEntry?.destination?.route
        if (currentNavRoute != null && currentNavRoute !in topLevelTabRoutes) {
            navController.popBackStack(
                route = AppRoutes.DASHBOARD,
                inclusive = false,
                saveState = false
            )
            runCatching { navController.clearBackStack(currentNavRoute) }
        }
        if (route !in topLevelTabRoutes) {
            val fromRoute = navController.currentBackStackEntry?.destination?.route
            val saveCurrentTab = fromRoute in topLevelTabRoutes && fromRoute != AppRoutes.DASHBOARD
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = saveCurrentTab
                }
                launchSingleTop = true
                restoreState = false
            }
            return
        }
        if (route == AppRoutes.DASHBOARD) {
            val activeRoute = navController.currentBackStackEntry?.destination?.route
            if (activeRoute == AppRoutes.DASHBOARD) {
                return
            }
            val saveCurrentTab = activeRoute in topLevelTabRoutes && activeRoute != AppRoutes.DASHBOARD
            val popped = navController.popBackStack(
                route = AppRoutes.DASHBOARD,
                inclusive = false,
                saveState = saveCurrentTab
            )
            if (!popped) {
                navController.navigate(AppRoutes.DASHBOARD) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
            return
        }
        val fromRoute = navController.currentBackStackEntry?.destination?.route
        val saveCurrentTab = fromRoute in topLevelTabRoutes && fromRoute != AppRoutes.DASHBOARD
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = saveCurrentTab
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateDrawerSecondary(route: String) {
        viewModel.closeThread()
        viewModel.closeBlockedSender()
        val currentNavRoute = navController.currentBackStackEntry?.destination?.route
        if (currentNavRoute == route) return
        val saveCurrentTab = currentNavRoute in topLevelTabRoutes && currentNavRoute != AppRoutes.DASHBOARD
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = saveCurrentTab
            }
            launchSingleTop = true
            restoreState = false
        }
    }

    var prefillSubscriptionPromoCode by remember { mutableStateOf("") }

    fun handleRemoteActionUrl(rawUrl: String) {
        when (val target = RemoteActionLinkResolver.resolve(rawUrl)) {
            RemoteActionTarget.None -> Unit
            RemoteActionTarget.OpenNotificationsSheet -> {
                showDrawerNotificationsSheet = true
                viewModel.markServerNotificationsRead()
                viewModel.refreshBackendBootstrap()
            }
            is RemoteActionTarget.OpenGiftRedeem -> {
                giftRedeemCode = target.code.orEmpty()
                // پیام‌های قدیمی کد هدیه/اشتراک پاک شوند تا دیالوگ با هشدار بی‌ربط باز نشود
                viewModel.clearPromoMessages()
                showGiftRedeemDialog = true
            }
            is RemoteActionTarget.OpenTab -> navigateToTab(target.route)
            is RemoteActionTarget.OpenSecondary -> {
                if (!target.promoCode.isNullOrBlank()) {
                    prefillSubscriptionPromoCode = target.promoCode
                }
                navigateDrawerSecondary(target.route)
            }
            is RemoteActionTarget.ExternalUrl -> {
                val targetUri = Uri.parse(target.url)
                val opened = runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, targetUri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    true
                }.getOrDefault(false)
                if (!opened) {
                    showFeedbackMessage("امکان باز کردن لینک در این دستگاه وجود ندارد.")
                }
            }
        }
    }

    LaunchedEffect(externalOpenSubscription, externalNotifActionUrl) {
        if (externalOpenSubscription) {
            val actionUrl = externalNotifActionUrl?.trim().orEmpty()
            viewModel.markServerNotificationsRead()
            if (actionUrl.isNotBlank()) {
                handleRemoteActionUrl(actionUrl)
            } else {
                showDrawerNotificationsSheet = true
            }
            onConsumeExternalOpenSubscription()
            if (actionUrl.isNotBlank()) {
                onConsumeExternalNotifActionUrl()
            }
        }
    }

    val openDrawerCallback = remember(scope, drawerState) {
        {
            scope.launch { drawerState.open() }
            Unit
        }
    }

    fun closeDrawerAnd(action: () -> Unit) {
        scope.launch {
            drawerState.close()
            action()
        }
    }

    if (drawerState.isOpen) {
        BackHandler {
            scope.launch { drawerState.close() }
        }
    }

    LaunchedEffect(Unit) {
        launch {
            viewModel.snackbarEvents.collect { msg ->
                if (latestRoute != AppRoutes.SUBSCRIPTION) {
                    snackbarHostState.showSnackbar(msg)
                }
            }
        }
        launch {
            viewModel.vipSnackbarEvents.collect { msg ->
                if (latestRoute != AppRoutes.SUBSCRIPTION) {
                    val result = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = "خرید VIP",
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        navigateDrawerSecondary(AppRoutes.SUBSCRIPTION)
                    }
                }
            }
        }
        launch {
            viewModel.shareBackupEvents.collect { backupItem ->
                shareBackupFile(backupItem)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val useListDetail = maxWidth >= 840.dp

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !isLocked,
                    drawerContent = {
                        AppNavigationDrawerHost(
                            viewModel = viewModel,
                            currentRoute = currentRoute,
                            permissionSnapshot = permissionSnapshot,
                            quickReplyCount = settings.quickReplyItems.size,
                            onOpenNotifications = {
                                closeDrawerAnd {
                                    showDrawerNotificationsSheet = true
                                    viewModel.markServerNotificationsRead()
                                    viewModel.refreshBackendBootstrap()
                                }
                            },
                            onNavigateTab = { route ->
                                closeDrawerAnd { navigateToTab(route) }
                            },
                            onNavigateSecondary = { route ->
                                closeDrawerAnd { navigateDrawerSecondary(route) }
                            },
                            onOpenFavorites = {
                                closeDrawerAnd {
                                    viewModel.selectInboxTab(InboxFilterTab.FAVORITES)
                                    navigateToTab(AppRoutes.INBOX)
                                }
                            },
                            onOpenBackupRestore = {
                                closeDrawerAnd {
                                    viewModel.refreshManagedBackups()
                                    navigateDrawerSecondary(AppRoutes.BACKUP_RESTORE)
                                }
                            },
                            onSendSupportEmail = {
                                closeDrawerAnd {
                                    DeveloperSupportInfo.launchSupportEmail(
                                        context = context,
                                        onFeedback = ::showFeedbackMessage
                                    )
                                }
                            }
                        )
                    }
                ) {
                    val hideBarsForFullScreenChat = activeThreadSender != null && !useListDetail

                    // CRITICAL KEYBOARD FIX:
                    // On compact/medium screens when activeThreadSender != null, pass zero insets to outer Scaffold
                    // so ConversationScreen handles statusBars + ime/navigationBars directly without double-padding collapse.
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        // نکته: safeDrawing شامل ارتفاع کیبورد هم هست و چون پایین‌تر دوباره imePadding
                        // اعمال می‌شود، باید IME از این‌جا حذف شود تا دو بار کسر نشود (باگ صفحه سفید).
                        contentWindowInsets = if (hideBarsForFullScreenChat) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = if (hideBarsForFullScreenChat) {
                                    Modifier.navigationBarsPadding().imePadding()
                                } else {
                                    Modifier
                                }
                            )
                        },
                        bottomBar = {
                            if (!useNavRail && !hideBarsForFullScreenChat) {
                                AppBottomNavigationBar(
                                    destinations = destinations,
                                    currentDestination = currentDestination,
                                    isVipActive = isVipActive,
                                    viewModel = viewModel,
                                    onNavigateTab = ::navigateToTab
                                )
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .then(
                                    if (hideBarsForFullScreenChat) Modifier else Modifier.imePadding()
                                )
                        ) {
                            if (useNavRail && !hideBarsForFullScreenChat) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ) {
                                    destinations.forEach { dest ->
                                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                        val labelText = stringResource(dest.labelRes)
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateToTab(dest.route) },
                                            modifier = Modifier.testTag(dest.testTag),
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = labelText
                                                )
                                            },
                                            label = { Text(labelText, maxLines = 1) }
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                val activeSender = activeThreadSender
                                if (activeSender != null && !useListDetail) {
                                    ScopedConversationPane(
                                        sender = activeSender,
                                        fallbackAddress = activeThreadAddress.ifBlank { activeSender },
                                        viewModel = viewModel,
                                        hasSendPermission = permissionSnapshot.hasSendSms,
                                        settings = settings,
                                        showBackButton = true,
                                        isVipActive = isVipActive,
                                        onOpenQuickRepliesManager = { navigateToTab(AppRoutes.QUICK_REPLIES) },
                                        onRequestPermissions = ::requestAllRuntimePermissions,
                                        onCopyText = ::copyTextToClipboard,
                                        onCopyOtp = ::copyOtpToClipboard,
                                        onCopyFeedback = ::showFeedbackMessage,
                                        onForwardMessage = { body ->
                                            composePrefillRecipient = ""
                                            composePrefillBody = body
                                            showComposeSheet = true
                                        },
                                        onExportAction = { action, title, rawAddr ->
                                            handleChatExportAction(action, activeSender, title, rawAddr)
                                        },
                                        onEditMessageNote = { sms -> noteEditingSms = sms },
                                        onMoveOrReportMessage = { sms -> moveOrReportTargetSms = sms },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = 780.dp)
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        DashboardAnnouncementHost(
                                            viewModel = viewModel,
                                            visibleAllowed = !isLocked &&
                                                activeThreadSender == null &&
                                                currentRoute == AppRoutes.DASHBOARD,
                                            useListDetail = useListDetail,
                                            onCopyPromo = { code ->
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Promo Code", code))
                                                showFeedbackMessage("کد هدیه \u2066$code\u2069 کپی شد.")
                                            },
                                            onAction = ::handleRemoteActionUrl
                                        )
                                        NavHost(
                                            navController = navController,
                                            startDestination = AppRoutes.DASHBOARD,
                                            enterTransition = { fadeIn(animationSpec = tween(130)) },
                                            exitTransition = { fadeOut(animationSpec = tween(100)) },
                                            popEnterTransition = { fadeIn(animationSpec = tween(130)) },
                                            popExitTransition = { fadeOut(animationSpec = tween(100)) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .widthIn(max = if (useListDetail) 1280.dp else 780.dp)
                                        ) {
                                        composable(AppRoutes.DASHBOARD) {
                                            val stats by viewModel.stats.collectAsStateWithLifecycle()
                                            val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
                                            val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
                                            val cloudSpamBankSyncState by viewModel.cloudSpamBankSyncState.collectAsStateWithLifecycle()
                                            val pendingScheduledCount by remember(viewModel) {
                                                viewModel.pendingScheduledSms
                                                    .map { it.size }
                                                    .distinctUntilChanged()
                                            }.collectAsStateWithLifecycle(initialValue = 0)
                                            val unreadInboxMessages by viewModel.unreadInboxMessages.collectAsStateWithLifecycle()

                                            DashboardScreen(
                                                stats = stats,
                                                settings = settings,
                                                permissionSnapshot = permissionSnapshot,
                                                isSyncing = isSyncing,
                                                syncProgress = syncProgress,
                                                cloudSpamBankSyncState = cloudSpamBankSyncState,
                                                onToggleThemeQuick = viewModel::toggleLightDarkQuick,
                                                onSyncClick = { viewModel.syncDeviceInbox(silent = false) },
                                                onSyncCloudSpamBank = { viewModel.syncVipCloudBlocklistNow() },
                                                onSyncBoth = { viewModel.syncDeviceAndCloudNow() },
                                                onRequestDefaultSms = { requestDefaultSmsApp() },
                                                onRequestAllPermissions = { requestAllRuntimePermissions() },
                                                onOpenDrawer = openDrawerCallback,
                                                onOpenCompose = {
                                                    composePrefillRecipient = ""
                                                    composePrefillBody = ""
                                                    showComposeSheet = true
                                                },
                                                 onOpenReports = { navigateToTab(AppRoutes.REPORTS) },
                                                 onOpenInboxCategory = { tab ->
                                                     viewModel.selectInboxTab(tab)
                                                     navigateToTab(AppRoutes.INBOX)
                                                 },
                                                 onOpenBlockedAds = { navigateToTab(AppRoutes.BLOCKED) },
                                                 onOpenTrash = { navigateToTab(AppRoutes.TRASH) },
                                                 onOpenArchive = { navigateToTab(AppRoutes.ARCHIVE) },
                                                 onSaveDashboardCustomization = viewModel::saveDashboardCustomization,
                                                 onResetDashboardCustomization = viewModel::resetDashboardCustomization,
                                                 pendingScheduledCount = pendingScheduledCount,
                                                 onOpenScheduledSms = { navigateDrawerSecondary(AppRoutes.SCHEDULED_SMS) },
                                                 onDismissDefaultBanner = viewModel::dismissDefaultActiveBanner,
                                                 unreadInboxMessages = unreadInboxMessages,
                                                 onOpenUnreadMessage = { sms ->
                                                     activeThreadAddress = sms.sender
                                                     viewModel.openThread(sms.normalizedSender, sms.sender, sms.id)
                                                 },
                                                 onMarkUnreadMessageRead = viewModel::markMessageAsRead,
                                                 onOpenPermissionsScreen = { navigateToTab(AppRoutes.PERMISSIONS) },
                                                 isVipActive = isVipActive,
                                                 onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) }
                                             )
                                         }

                                        composable(AppRoutes.SCHEDULED_SMS) {
                                            val allScheduledSms by viewModel.allScheduledSms.collectAsStateWithLifecycle()
                                            ScheduledSmsScreen(
                                                items = allScheduledSms,
                                                onSendNow = viewModel::sendScheduledSmsNow,
                                                onCancel = viewModel::cancelScheduledSms,
                                                onDelete = viewModel::deleteScheduledSms,
                                                onOpenDrawer = openDrawerCallback
                                            )
                                        }

                                        composable(AppRoutes.INBOX) {
                                            val stats by viewModel.stats.collectAsStateWithLifecycle()
                                            val favoriteSenderKeys by viewModel.favoriteSenderKeys.collectAsStateWithLifecycle()
                                            val threads by viewModel.inboxThreads.collectAsStateWithLifecycle()
                                            val categoryMessages by viewModel.categoryMessages.collectAsStateWithLifecycle()
                                            val hasMoreInbox by viewModel.hasMoreInbox.collectAsStateWithLifecycle()
                                            val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
                                            val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
                                            val inboxSearch by viewModel.inboxSearchQuery.collectAsStateWithLifecycle()
                                            val selectedInboxTab by viewModel.selectedInboxTab.collectAsStateWithLifecycle()
                                            val inboxSortOrder by viewModel.inboxSortOrder.collectAsStateWithLifecycle()
                                            val selectedThreadKeys by viewModel.selectedThreadKeys.collectAsStateWithLifecycle()
                                            val selectedCategoryMsgIds by viewModel.selectedCategoryMsgIds.collectAsStateWithLifecycle()
                                            val inboxDateFilter by viewModel.inboxDateFilter.collectAsStateWithLifecycle()
                                            val inboxOnlyUnread by viewModel.inboxOnlyUnread.collectAsStateWithLifecycle()
                                            val inboxOnlyWithNotes by viewModel.inboxOnlyWithNotes.collectAsStateWithLifecycle()
                                            val urgentHighlightMessages by viewModel.urgentHighlightMessages.collectAsStateWithLifecycle()

                                            val (inboxScrollIndex, inboxScrollOffset) = viewModel.getInboxScrollPosition(selectedInboxTab)
                                            if (useListDetail) {
                                                // Tablet List-Detail canonical layout
                                                Row(modifier = Modifier.fillMaxSize()) {
                                                    InboxScreen(
                                                        threads = threads,
                                                        categoryMessages = categoryMessages,
                                                        hasMore = hasMoreInbox,
                                                        stats = stats,
                                                        hasSmsPermission = permissionSnapshot.hasReadSms,
                                                        isSyncing = isSyncing,
                                                        syncProgress = syncProgress,
                                                        searchQuery = inboxSearch,
                                                        selectedTab = selectedInboxTab,
                                                        sortOrder = inboxSortOrder,
                                                        favoriteSenderKeys = favoriteSenderKeys,
                                                        selectedThreadKeys = selectedThreadKeys,
                                                        selectedCategoryMsgIds = selectedCategoryMsgIds,
                                                        onSearchChange = viewModel::updateInboxSearch,
                                                        onSelectTab = viewModel::selectInboxTab,
                                                        onSortOrderChange = viewModel::setInboxSortOrder,
                                                        onLoadMore = viewModel::loadMoreInbox,
                                                        onLoadAllForJumpToBottom = viewModel::loadAllForJumpToBottom,
                                                        onRequestPermissions = ::requestAllRuntimePermissions,
                                                        onSyncClick = { viewModel.syncDeviceInbox(silent = false) },
                                                        onOpenThread = { normSender, rawAddr ->
                                                            activeThreadAddress = rawAddr
                                                            viewModel.openThread(normSender, rawAddr)
                                                        },
                                                        onInspectMessage = viewModel::openDetail,
                                                        onTogglePinThread = viewModel::togglePinThread,
                                                        onTogglePinCategoryMessage = viewModel::togglePinCategoryMessage,
                                                        onToggleFavorite = viewModel::toggleFavoriteSender,
                                                        onToggleSelectThread = viewModel::toggleThreadSelection,
                                                        onSelectAllThreads = viewModel::selectAllVisibleThreads,
                                                        onClearThreadSelection = viewModel::clearThreadSelection,
                                                        onDeleteSelectedThreads = viewModel::deleteSelectedThreads,
                                                        onMarkSelectedThreadsRead = viewModel::markSelectedThreadsAsRead,
                                                        onMoveSelectedThreadsToAds = { report -> viewModel.moveSelectedThreadsToAds(report) },
                                                        onToggleSelectCategoryMsg = viewModel::toggleCategoryMsgSelection,
                                                        onSelectAllCategoryMsgs = viewModel::selectAllVisibleCategoryMsgs,
                                                        onClearCategoryMsgSelection = viewModel::clearCategoryMsgSelection,
                                                        onDeleteSelectedCategoryMsgs = viewModel::deleteSelectedCategoryMsgs,
                                                        onMarkSelectedCategoryMsgsRead = viewModel::markSelectedCategoryMsgsRead,
                                                        onMoveSelectedCategoryMsgsToAds = viewModel::moveSelectedCategoryMsgsToAds,
                                                        onDeleteSingleMessage = { sms -> viewModel.deleteMessage(sms.id) },
                                                        onMarkAllRead = viewModel::markAllCleanAsRead,
                                                        onDeleteAllClean = viewModel::clearAllCleanMessages,
                                                        onOpenDrawer = openDrawerCallback,
                                                        onEditMessageNote = { sms -> noteEditingSms = sms },
                                                        onOpenCompose = {
                                                            composePrefillRecipient = ""
                                                            composePrefillBody = ""
                                                            showComposeSheet = true
                                                        },
                                                        onCopyOtp = ::copyOtpToClipboard,
                                                        onCopyFeedback = ::showFeedbackMessage,
                                                        initialScrollIndex = inboxScrollIndex,
                                                        initialScrollOffset = inboxScrollOffset,
                                                        onSaveScrollPosition = viewModel::saveInboxScrollPosition,
                                                        onMoveThreadToTarget = viewModel::moveSenderThreadToTarget,
                                                        dateFilter = inboxDateFilter,
                                                        onlyUnread = inboxOnlyUnread,
                                                        onlyWithNotes = inboxOnlyWithNotes,
                                                        onDateFilterChange = viewModel::setInboxDateFilter,
                                                        onToggleOnlyUnread = viewModel::toggleInboxOnlyUnread,
                                                        onToggleOnlyWithNotes = viewModel::toggleInboxOnlyWithNotes,
                                                        onClearAdvancedFilters = viewModel::clearInboxAdvancedFilters,
                                                        onDeleteSingleThread = viewModel::deleteSingleThread,
                                                        urgentMessages = urgentHighlightMessages,
                                                        isVipActive = isVipActive,
                                                        onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) },
                                                        modifier = Modifier
                                                            .weight(0.46f)
                                                            .fillMaxHeight()
                                                    )

                                                    VerticalDivider()

                                                    Box(
                                                        modifier = Modifier
                                                            .weight(0.54f)
                                                            .fillMaxHeight()
                                                    ) {
                                                        val detailSender = activeThreadSender
                                                        if (detailSender != null) {
                                                            ScopedConversationPane(
                                                                sender = detailSender,
                                                                fallbackAddress = activeThreadAddress.ifBlank { detailSender },
                                                                viewModel = viewModel,
                                                                hasSendPermission = permissionSnapshot.hasSendSms,
                                                                settings = settings,
                                                                showBackButton = false,
                                                                isVipActive = isVipActive,
                                                                onOpenQuickRepliesManager = { navigateToTab(AppRoutes.QUICK_REPLIES) },
                                                                onRequestPermissions = ::requestAllRuntimePermissions,
                                                                onCopyText = ::copyTextToClipboard,
                                                                onCopyOtp = ::copyOtpToClipboard,
                                                                onCopyFeedback = ::showFeedbackMessage,
                                                                onForwardMessage = { body ->
                                                                    composePrefillRecipient = ""
                                                                    composePrefillBody = body
                                                                    showComposeSheet = true
                                                                },
                                                                onExportAction = { action, title, rawAddr ->
                                                                    handleChatExportAction(action, detailSender, title, rawAddr)
                                                                },
                                                                onEditMessageNote = { sms -> noteEditingSms = sms },
                                                                onMoveOrReportMessage = { sms -> moveOrReportTargetSms = sms }
                                                            )
                                                        } else {
                                                            Column(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .padding(32.dp),
                                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                                verticalArrangement = Arrangement.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                                                    modifier = Modifier.size(64.dp)
                                                                )
                                                                Spacer(modifier = Modifier.height(12.dp))
                                                                Text(
                                                                    text = "یک گفتگو را انتخاب کنید",
                                                                    style = MaterialTheme.typography.titleLarge,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                                Spacer(modifier = Modifier.height(6.dp))
                                                                Text(
                                                                    text = "متن کامل پیام‌ها، یادداشت‌های شخصی و پیام‌های سنجاق‌شده در این بخش نمایش داده می‌شوند.",
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    textAlign = TextAlign.Center
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                InboxScreen(
                                                    threads = threads,
                                                    categoryMessages = categoryMessages,
                                                    hasMore = hasMoreInbox,
                                                    stats = stats,
                                                    hasSmsPermission = permissionSnapshot.hasReadSms,
                                                    isSyncing = isSyncing,
                                                    syncProgress = syncProgress,
                                                    searchQuery = inboxSearch,
                                                    selectedTab = selectedInboxTab,
                                                    sortOrder = inboxSortOrder,
                                                    favoriteSenderKeys = favoriteSenderKeys,
                                                    selectedThreadKeys = selectedThreadKeys,
                                                    selectedCategoryMsgIds = selectedCategoryMsgIds,
                                                    onSearchChange = viewModel::updateInboxSearch,
                                                    onSelectTab = viewModel::selectInboxTab,
                                                    onSortOrderChange = viewModel::setInboxSortOrder,
                                                    onLoadMore = viewModel::loadMoreInbox,
                                                    onLoadAllForJumpToBottom = viewModel::loadAllForJumpToBottom,
                                                    onRequestPermissions = ::requestAllRuntimePermissions,
                                                    onSyncClick = { viewModel.syncDeviceInbox(silent = false) },
                                                    onOpenThread = { normSender, rawAddr ->
                                                        activeThreadAddress = rawAddr
                                                        viewModel.openThread(normSender, rawAddr)
                                                    },
                                                    onInspectMessage = viewModel::openDetail,
                                                    onTogglePinThread = viewModel::togglePinThread,
                                                    onTogglePinCategoryMessage = viewModel::togglePinCategoryMessage,
                                                    onToggleFavorite = viewModel::toggleFavoriteSender,
                                                    onToggleSelectThread = viewModel::toggleThreadSelection,
                                                    onSelectAllThreads = viewModel::selectAllVisibleThreads,
                                                    onClearThreadSelection = viewModel::clearThreadSelection,
                                                    onDeleteSelectedThreads = viewModel::deleteSelectedThreads,
                                                    onMarkSelectedThreadsRead = viewModel::markSelectedThreadsAsRead,
                                                    onMoveSelectedThreadsToAds = { report -> viewModel.moveSelectedThreadsToAds(report) },
                                                    onToggleSelectCategoryMsg = viewModel::toggleCategoryMsgSelection,
                                                    onSelectAllCategoryMsgs = viewModel::selectAllVisibleCategoryMsgs,
                                                    onClearCategoryMsgSelection = viewModel::clearCategoryMsgSelection,
                                                    onDeleteSelectedCategoryMsgs = viewModel::deleteSelectedCategoryMsgs,
                                                    onMarkSelectedCategoryMsgsRead = viewModel::markSelectedCategoryMsgsRead,
                                                    onMoveSelectedCategoryMsgsToAds = viewModel::moveSelectedCategoryMsgsToAds,
                                                    onDeleteSingleMessage = { sms -> viewModel.deleteMessage(sms.id) },
                                                    onMarkAllRead = viewModel::markAllCleanAsRead,
                                                    onDeleteAllClean = viewModel::clearAllCleanMessages,
                                                    onOpenDrawer = openDrawerCallback,
                                                    onEditMessageNote = { sms -> noteEditingSms = sms },
                                                    onOpenCompose = {
                                                        composePrefillRecipient = ""
                                                        composePrefillBody = ""
                                                        showComposeSheet = true
                                                    },
                                                    onCopyOtp = ::copyOtpToClipboard,
                                                    onCopyFeedback = ::showFeedbackMessage,
                                                    initialScrollIndex = inboxScrollIndex,
                                                    initialScrollOffset = inboxScrollOffset,
                                                    onSaveScrollPosition = viewModel::saveInboxScrollPosition,
                                                    onMoveThreadToTarget = viewModel::moveSenderThreadToTarget,
                                                    dateFilter = inboxDateFilter,
                                                    onlyUnread = inboxOnlyUnread,
                                                    onlyWithNotes = inboxOnlyWithNotes,
                                                    onDateFilterChange = viewModel::setInboxDateFilter,
                                                    onToggleOnlyUnread = viewModel::toggleInboxOnlyUnread,
                                                    onToggleOnlyWithNotes = viewModel::toggleInboxOnlyWithNotes,
                                                    onClearAdvancedFilters = viewModel::clearInboxAdvancedFilters,
                                                    onDeleteSingleThread = viewModel::deleteSingleThread,
                                                    urgentMessages = urgentHighlightMessages,
                                                    isVipActive = isVipActive,
                                                    onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) }
                                                )
                                            }
                                        }

                                        composable(AppRoutes.BLOCKED) {
                                            val stats by viewModel.stats.collectAsStateWithLifecycle()
                                            val blockedThreads by viewModel.blockedThreads.collectAsStateWithLifecycle()
                                            val hasMoreBlocked by viewModel.hasMoreBlocked.collectAsStateWithLifecycle()
                                            val blockedSearch by viewModel.blockedSearchQuery.collectAsStateWithLifecycle()
                                            val selectedBlockedSenders by viewModel.selectedBlockedThreadSenders.collectAsStateWithLifecycle()
                                            val selectedBlockedIds by viewModel.selectedBlockedIds.collectAsStateWithLifecycle()
                                            val activeBlockedSender by viewModel.activeBlockedSender.collectAsStateWithLifecycle()
                                            val activeBlockedMessages by remember(activeBlockedSender, blockedSearch) {
                                                val senderKey = activeBlockedSender
                                                if (senderKey != null) {
                                                    viewModel.observeBlockedThreadMessages(senderKey, blockedSearch)
                                                } else {
                                                    kotlinx.coroutines.flow.flowOf(emptyList())
                                                }
                                            }.collectAsStateWithLifecycle(initialValue = emptyList())

                                            BlockedAdsScreen(
                                                blockedThreads = blockedThreads,
                                                activeBlockedSender = activeBlockedSender,
                                                activeBlockedMessages = activeBlockedMessages,
                                                hasMore = hasMoreBlocked,
                                                stats = stats,
                                                searchQuery = blockedSearch,
                                                selectedBlockedSenders = selectedBlockedSenders,
                                                selectedBlockedIds = selectedBlockedIds,
                                                onSearchChange = viewModel::updateBlockedSearch,
                                                onLoadMore = viewModel::loadMoreBlocked,
                                                onLoadAllForJumpToBottom = viewModel::loadAllBlockedForJumpToBottom,
                                                onOpenBlockedSender = viewModel::openBlockedSender,
                                                onCloseBlockedSender = viewModel::closeBlockedSender,
                                                onMessageClick = viewModel::openDetail,
                                                onToggleSelectSender = viewModel::toggleBlockedSenderSelection,
                                                onSelectAllSenders = viewModel::selectAllVisibleBlockedSenders,
                                                onClearSenderSelection = viewModel::clearBlockedSenderSelection,
                                                onDeleteSelectedSenders = viewModel::deleteSelectedBlockedSenders,
                                                onDeleteSingleSender = { thread ->
                                                    viewModel.deleteBlockedSenderThread(thread.normalizedSender)
                                                },
                                                onRestoreSenderToCategory = { thread, category, addRule ->
                                                    viewModel.restoreBlockedSenderToCategory(
                                                        normalizedSender = thread.normalizedSender,
                                                        rawSender = thread.senderAddress,
                                                        targetCategory = category,
                                                        addWhitelistRule = addRule
                                                    )
                                                },
                                                onToggleSelectMessage = viewModel::toggleBlockedSelection,
                                                onSelectAllMessages = viewModel::selectAllVisibleBlocked,
                                                onClearMessageSelection = viewModel::clearBlockedSelection,
                                                onDeleteSelectedMessages = viewModel::deleteSelectedBlockedAds,
                                                onDeleteSingleMessage = { sms -> viewModel.deleteMessage(sms.id) },
                                                onRestoreMessageToCategory = { sms, category, addRule ->
                                                    viewModel.overrideClassification(
                                                        sms = sms,
                                                        markAsAd = false,
                                                        addSenderRule = addRule,
                                                        targetCategory = category
                                                    )
                                                },
                                                onOpenDrawer = openDrawerCallback,
                                                onClearAll = viewModel::clearAllBlockedAds,
                                                settings = settings,
                                                onAdAutoDeleteConfigChange = viewModel::setAdAutoDeleteConfig,
                                                onRunManualCleanup = viewModel::runManualAdCleanupNow,
                                                isVipActive = isVipActive,
                                                onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) }
                                            )
                                        }

                                        composable(AppRoutes.ARCHIVE) {
                                            val archivedThreadsCount by remember(viewModel) {
                                                viewModel.stats
                                                    .map { it.archivedThreadsCount }
                                                    .distinctUntilChanged()
                                            }.collectAsStateWithLifecycle(initialValue = 0)
                                            val archivedThreads by viewModel.archivedThreads.collectAsStateWithLifecycle()
                                            val hasMoreArchived by viewModel.hasMoreArchived.collectAsStateWithLifecycle()
                                            val archiveSearch by viewModel.archiveSearchQuery.collectAsStateWithLifecycle()

                                            ArchiveScreen(
                                                archivedThreads = archivedThreads,
                                                totalArchivedCount = archivedThreadsCount,
                                                hasMore = hasMoreArchived,
                                                searchQuery = archiveSearch,
                                                onSearchChange = viewModel::updateArchiveSearch,
                                                onLoadMore = viewModel::loadMoreArchived,
                                                onOpenThread = { thread ->
                                                    activeThreadAddress = thread.senderAddress
                                                    viewModel.openThread(thread.normalizedSender, thread.senderAddress)
                                                },
                                                onUnarchiveThread = viewModel::unarchiveThread,
                                                onOpenDrawer = openDrawerCallback
                                            )
                                        }

                                        composable(AppRoutes.TRASH) {
                                            val trashCounts by remember(viewModel) {
                                                viewModel.stats
                                                    .map { it.trashCount to it.trashThreadsCount }
                                                    .distinctUntilChanged()
                                            }.collectAsStateWithLifecycle(initialValue = 0 to 0)
                                            val trashThreads by viewModel.trashThreads.collectAsStateWithLifecycle()
                                            val hasMoreTrash by viewModel.hasMoreTrash.collectAsStateWithLifecycle()
                                            val trashSearch by viewModel.trashSearchQuery.collectAsStateWithLifecycle()
                                            val selectedTrashSenders by viewModel.selectedTrashThreadSenders.collectAsStateWithLifecycle()
                                            val selectedTrashIds by viewModel.selectedTrashIds.collectAsStateWithLifecycle()
                                            val activeTrashSender by viewModel.activeTrashSender.collectAsStateWithLifecycle()
                                            val activeTrashMessages by remember(activeTrashSender, trashSearch) {
                                                val senderKey = activeTrashSender
                                                if (senderKey != null) {
                                                    viewModel.observeTrashThreadMessages(senderKey, trashSearch)
                                                } else {
                                                    kotlinx.coroutines.flow.flowOf(emptyList())
                                                }
                                            }.collectAsStateWithLifecycle(initialValue = emptyList())

                                            TrashScreen(
                                                trashThreads = trashThreads,
                                                activeTrashSender = activeTrashSender,
                                                activeTrashMessages = activeTrashMessages,
                                                totalTrashCount = trashCounts.first,
                                                totalTrashThreadsCount = trashCounts.second,
                                                hasMore = hasMoreTrash,
                                                searchQuery = trashSearch,
                                                selectedTrashSenders = selectedTrashSenders,
                                                selectedTrashIds = selectedTrashIds,
                                                onSearchChange = viewModel::updateTrashSearch,
                                                onLoadMore = viewModel::loadMoreTrash,
                                                onOpenTrashSender = viewModel::openTrashSender,
                                                onCloseTrashSender = viewModel::closeTrashSender,
                                                onToggleSelectSender = viewModel::toggleTrashSenderSelection,
                                                onSelectAllSenders = viewModel::selectAllVisibleTrashSenders,
                                                onClearSenderSelection = viewModel::clearTrashSenderSelection,
                                                onRestoreSelectedSenders = viewModel::restoreSelectedTrashSenders,
                                                onRestoreSingleSender = { thread ->
                                                    viewModel.restoreTrashSenderThread(thread.normalizedSender)
                                                },
                                                onPermanentDeleteSelectedSenders = viewModel::permanentlyDeleteSelectedTrashSenders,
                                                onPermanentDeleteSingleSender = { thread ->
                                                    viewModel.permanentlyDeleteTrashSenderThread(thread.normalizedSender)
                                                },
                                                onToggleSelectMessage = viewModel::toggleTrashSelection,
                                                onSelectAllMessages = viewModel::selectAllVisibleTrash,
                                                onClearMessageSelection = viewModel::clearTrashSelection,
                                                onRestoreSingleMessage = { sms -> viewModel.restoreFromTrash(listOf(sms.id)) },
                                                onRestoreSelectedMessages = { viewModel.restoreFromTrash(selectedTrashIds.toList()) },
                                                onPermanentDeleteSingleMessage = { sms -> viewModel.permanentlyDeleteTrashIds(listOf(sms.id)) },
                                                onPermanentDeleteSelectedMessages = { viewModel.permanentlyDeleteTrashIds(selectedTrashIds.toList()) },
                                                onRestoreAll = viewModel::restoreAllTrash,
                                                onEmptyTrash = viewModel::emptyTrash,
                                                onOpenDrawer = openDrawerCallback
                                            )
                                        }

                                        composable(AppRoutes.REPORTS) {
                                            val stats by viewModel.stats.collectAsStateWithLifecycle()
                                            val reportsAnalytics by viewModel.reportsAnalytics.collectAsStateWithLifecycle()
                                            val allSpamReports by viewModel.recentSpamReports.collectAsStateWithLifecycle()
                                            val isSyncingReports by viewModel.isSyncingSpamReports.collectAsStateWithLifecycle()
                                            val awaitingReports = remember(allSpamReports) {
                                                allSpamReports.filter {
                                                    it.syncStatus.equals("AWAITING_CONFIRM", ignoreCase = true)
                                                }
                                            }

                                            ReportsScreen(
                                                stats = stats,
                                                analytics = reportsAnalytics,
                                                settings = settings,
                                                awaitingReports = awaitingReports,
                                                isSyncingReports = isSyncingReports,
                                                onConfirmSpamReport = viewModel::confirmSpamReport,
                                                onDeleteSpamReport = viewModel::removeSpamReport,
                                                onOpenDrawer = openDrawerCallback,
                                                onOpenInboxCategory = { tab ->
                                                    viewModel.selectInboxTab(tab)
                                                    navigateToTab(AppRoutes.INBOX)
                                                },
                                                onOpenBlockedAds = { navigateToTab(AppRoutes.BLOCKED) },
                                                onOpenPersonalRules = { navigateToTab(AppRoutes.PERSONAL_RULES) },
                                                onRefreshAnalytics = viewModel::refreshReportsAnalytics
                                            )
                                        }

                                        composable(AppRoutes.ACCOUNT) {
                                            val accountState by viewModel.accountState.collectAsStateWithLifecycle()
                                            AccountScreen(
                                                state = accountState,
                                                onOpenDrawer = openDrawerCallback,
                                                onNavigateBack = { navController.popBackStack() },
                                                onSignInWithPhone = viewModel::signInWithPhone,
                                                onSaveProfile = viewModel::saveAccountProfile,
                                                onLogout = viewModel::logoutAccount,
                                                onRevokeDevice = viewModel::revokeConnectedDevice,
                                                onRefresh = viewModel::refreshBackendBootstrap
                                            )
                                        }

                                        composable(AppRoutes.SUBSCRIPTION) {
                                            val accountState by viewModel.accountState.collectAsStateWithLifecycle()
                                            SubscriptionScreen(
                                                state = accountState,
                                                onOpenDrawer = openDrawerCallback,
                                                onNavigateBack = { navController.popBackStack() },
                                                onSubscribePlan = { plan ->
                                                    val reg = activityResultRegistry
                                                    if (reg != null) {
                                                        viewModel.subscribeWithBazaar(
                                                            registry = reg,
                                                            plan = plan
                                                        )
                                                    }
                                                },
                                                onRestorePurchases = viewModel::restoreBazaarPurchases,
                                                onRetryPendingVerification = viewModel::retryPendingBazaarVerification,
                                                onRedeemPromo = viewModel::redeemPromoCode,
                                                onClearPromoMessages = viewModel::clearPromoMessages,
                                                onSyncVipBlocklist = { viewModel.syncVipCloudBlocklistNow() },
                                                onRefreshBootstrap = viewModel::refreshSubscriptionScreenData,
                                                onSignInWithPhone = viewModel::signInWithPhone,
                                                onOpenAccount = {
                                                    navigateDrawerSecondary(AppRoutes.ACCOUNT)
                                                },
                                                onOpenActionUrl = ::handleRemoteActionUrl,
                                                onShowFeedback = {},
                                                initialPromoCode = prefillSubscriptionPromoCode,
                                                onConsumeInitialPromoCode = { prefillSubscriptionPromoCode = "" }
                                            )
                                        }

                                        composable(AppRoutes.THEMES) {
                                            ThemesScreen(
                                                settings = settings,
                                                onThemeSkinChange = viewModel::setThemeSkin,
                                                onThemeModeChange = viewModel::setThemeMode,
                                                onSelectedFontKeyChange = viewModel::setSelectedFontKey,
                                                onFontScaleChange = viewModel::setFontScale,
                                                onCornerStyleChange = viewModel::setCornerStyle,
                                                onUiDensityChange = viewModel::setUiDensity,
                                                onCardVisualStyleChange = viewModel::setCardVisualStyle,
                                                onAmoledDarkChange = viewModel::setAmoledDarkEnabled,
                                                onChatBubbleStyleChange = viewModel::setChatBubbleStyle,
                                                onApplyPreset = viewModel::applyAppearancePreset,
                                                onResetDefaults = viewModel::resetAppearanceDefaults,
                                                onOpenDrawer = openDrawerCallback,
                                                isVipActive = isVipActive,
                                                onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) }
                                            )
                                        }

                                        composable(AppRoutes.PERMISSIONS) {
                                            PermissionsScreen(
                                                permissionSnapshot = permissionSnapshot,
                                                onRequestDefaultSms = { requestDefaultSmsApp() },
                                                onRequestAllPermissions = { requestAllRuntimePermissions() },
                                                onRefreshStatus = { viewModel.refreshPermissionsAndSync(showToast = false) },
                                                onOpenDrawer = openDrawerCallback,
                                                onNavigateBack = { navController.popBackStack() },
                                                onShowFeedback = ::showFeedbackMessage
                                            )
                                        }

                                        composable(AppRoutes.QUICK_REPLIES) {
                                            QuickRepliesScreen(
                                                quickReplies = settings.quickReplyItems,
                                                onAddQuickReply = viewModel::addQuickReply,
                                                onUpdateQuickReply = viewModel::updateQuickReply,
                                                onDeleteQuickReply = viewModel::deleteQuickReply,
                                                onDeleteQuickRepliesBatch = viewModel::deleteQuickRepliesBatch,
                                                onMoveQuickReply = viewModel::moveQuickReply,
                                                onResetDefaults = viewModel::resetQuickRepliesToDefaults,
                                                onOpenDrawer = openDrawerCallback
                                            )
                                        }

                                        composable(AppRoutes.BACKUP_RESTORE) {
                                            val stats by viewModel.stats.collectAsStateWithLifecycle()
                                            val managedBackups by viewModel.managedBackups.collectAsStateWithLifecycle()
                                            val selectedBackupPaths by viewModel.selectedBackupPaths.collectAsStateWithLifecycle()
                                            val rulesCount by remember(viewModel) {
                                                viewModel.rules
                                                    .map { it.size }
                                                    .distinctUntilChanged()
                                            }.collectAsStateWithLifecycle(initialValue = 0)
                                            val backupSelection by viewModel.backupSelection.collectAsStateWithLifecycle()

                                            BackupRestoreScreen(
                                                backupFiles = managedBackups,
                                                selectedPaths = selectedBackupPaths,
                                                stats = stats,
                                                rulesCount = rulesCount,
                                                backupSelection = backupSelection,
                                                onBackupSelectionChange = viewModel::updateBackupSelection,
                                                onCreateManagedBackup = { pwd -> viewModel.createManagedBackup(pwd) },
                                                onCreateAndShareBackup = { pwd -> viewModel.createManagedBackupAndShare(pwd) },
                                                onExportBackupExternal = { pwd -> launchBackupExport(pwd) },
                                                onImportBackupExternal = ::launchBackupImport,
                                                onRestoreFromFile = { path -> viewModel.restoreFromBackupFile(path) },
                                                onSaveCopyToExternal = { item ->
                                                    if (!isVipActive) {
                                                        viewModel.notifyVipRequired("پشتیبان‌گیری و بازیابی")
                                                    } else {
                                                        pendingCopyBackupPath = item.filePath
                                                        copyBackupExportLauncher.launch(item.fileName)
                                                    }
                                                },
                                                onShareBackup = ::shareBackupFile,
                                                onToggleSelect = viewModel::toggleBackupSelection,
                                                onSelectAll = viewModel::selectAllBackups,
                                                onClearSelection = viewModel::clearBackupSelection,
                                                onDeleteSingle = viewModel::deleteBackupFile,
                                                onDeleteSelected = viewModel::deleteSelectedBackupFiles,
                                                onRefreshList = viewModel::refreshManagedBackups,
                                                onOpenDrawer = openDrawerCallback,
                                                isVipActive = isVipActive,
                                                onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) }
                                            )
                                        }

                                        composable(AppRoutes.PERSONAL_RULES) {
                                            val deviceContacts by viewModel.deviceContacts.collectAsStateWithLifecycle()
                                            val rules by viewModel.rules.collectAsStateWithLifecycle()
                                            val ruleConflicts by viewModel.ruleConflicts.collectAsStateWithLifecycle()

                                            PersonalRulesScreen(
                                                rules = rules,
                                                settings = settings,
                                                contacts = deviceContacts,
                                                hasContactsPermission = permissionSnapshot.hasReadContacts,
                                                ruleConflicts = ruleConflicts,
                                                onOpenDrawer = openDrawerCallback,
                                                onAddRule = viewModel::addCustomRule,
                                                onAddCompoundRule = viewModel::addCompoundRule,
                                                onUpdateCompoundRule = viewModel::updateCompoundRule,
                                                onAddSimultaneousRules = viewModel::addSimultaneousRules,
                                                onUpdateRule = viewModel::updateCustomRule,
                                                onDeleteRule = viewModel::deleteRule,
                                                onToggleRuleEnabled = viewModel::toggleRuleEnabled,
                                                onDeleteRulesBatch = viewModel::deleteRulesBatch,
                                                onReapplyRules = viewModel::reapplyAllRulesNow,
                                                onRestoreDefaultAntiSpamRules = viewModel::restoreDefaultAntiSpamRules,
                                                onResetOnDeviceLearning = viewModel::resetOnDeviceLearning,
                                                onExportRulePack = ::launchRulePackExport,
                                                onImportRulePack = ::launchRulePackImport,
                                                onAlwaysTrustContactsChange = viewModel::setAlwaysTrustContacts,
                                                onBlockLinksFromUnknownChange = viewModel::setBlockLinksFromUnknown,
                                                onStrictnessChange = viewModel::setStrictness,
                                                onRequestPermissions = { requestAllRuntimePermissions() }
                                            )
                                        }

                                        composable(AppRoutes.SETTINGS) {
                                            val availableSims by viewModel.availableSims.collectAsStateWithLifecycle()
                                            val aiKeyTestState by viewModel.aiKeyTestState.collectAsStateWithLifecycle()
                                            val isSyncingCommunityBlocklist by viewModel.isSyncingCommunityBlocklist.collectAsStateWithLifecycle()

                                            SettingsScreen(
                                                settings = settings,
                                                permissionSnapshot = permissionSnapshot,
                                                availableSims = availableSims,
                                                aiKeyTestState = aiKeyTestState,
                                                onPreferredSimSlotChange = viewModel::setPreferredSimSlot,
                                                onOpenDrawer = openDrawerCallback,
                                                onRequestDefaultSms = { requestDefaultSmsApp() },
                                                onRequestAllPermissions = { requestAllRuntimePermissions() },
                                                onDeliveryReportChange = viewModel::setDeliveryReportEnabled,
                                                onAutoMarkAdsReadChange = viewModel::setAutoMarkAdsRead,
                                                onNotifyImportantChange = viewModel::setNotifyImportantSms,
                                                onAlwaysShowOtpNotificationsChange = viewModel::setAlwaysShowOtpNotifications,
                                                onConfirmBeforeSendChange = viewModel::setConfirmBeforeSend,
                                                onPrivacyScreenShieldChange = viewModel::setPrivacyScreenShield,
                                                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                                                onBlockLinksFromUnknownChange = viewModel::setBlockLinksFromUnknown,
                                                onAlwaysTrustContactsChange = viewModel::setAlwaysTrustContacts,
                                                onAdAutoDeleteConfigChange = viewModel::setAdAutoDeleteConfig,
                                                onDashboardUnreadTickerChange = viewModel::setDashboardUnreadTickerEnabled,
                                                onUnreadTickerIntervalChange = viewModel::setUnreadTickerIntervalSeconds,
                                                onUnreadNotifTickerChange = viewModel::setUnreadNotifTickerEnabled,
                                                onUnreadNotifShowContentChange = viewModel::setUnreadNotifShowContent,
                                                onUnreadNotifOngoingChange = viewModel::setUnreadNotifOngoing,
                                                onUnreadNotifPauseInDndChange = viewModel::setUnreadNotifPauseInDnd,
                                                onUnreadNotifFilterModeChange = viewModel::setUnreadNotifFilterMode,
                                                onRunManualCleanup = viewModel::runManualAdCleanupNow,
                                                onEnableAppLock = viewModel::enableAppLockWithPin,
                                                onDisableAppLock = viewModel::disableAppLock,
                                                onBiometricLockChange = viewModel::setBiometricLockEnabled,
                                                onDndEnabledChange = viewModel::setDndEnabled,
                                                onDndQuietHoursChange = viewModel::setDndQuietHours,
                                                onSaveSignature = viewModel::setSmsSignature,
                                                onTestAndSaveKey = viewModel::testAndSaveGeminiKey,
                                                onClearKey = viewModel::clearGeminiKey,
                                                onAiAutoReviewChange = viewModel::setAiAutoReview,
                                                onStrictnessChange = viewModel::setStrictness,
                                                isSyncingCommunityBlocklist = isSyncingCommunityBlocklist,
                                                onWhiteQuarantineBulkChange = viewModel::setWhiteQuarantineBulkEnabled,
                                                onOtpAutoExpireChange = viewModel::setOtpAutoExpireConfig,
                                                onRunExpiredOtpCleanupNow = viewModel::runExpiredOtpCleanupNow,
                                                onAutoCopyOtpChange = viewModel::setAutoCopyOtpOnReceive,
                                                onFloatingOtpOverlayChange = viewModel::setFloatingOtpOverlayEnabled,
                                                onSaveCommunityBlocklistUrl = viewModel::setCommunityBlocklistUrl,
                                                onSyncCommunityBlocklistNow = viewModel::syncCommunityBlocklistNow,
                                                onSpamBankAutoSyncChange = viewModel::setSpamBankAutoSyncEnabled,
                                                onAutoResponderConfigChange = viewModel::setAutoResponderConfig,
                                                onReplayOnboarding = viewModel::replayOnboardingTour,
                                                isVipActive = isVipActive,
                                                onOpenSubscription = { navigateDrawerSecondary(AppRoutes.SUBSCRIPTION) }
                                            )
                                        }

                                        composable(AppRoutes.ABOUT) {
                                            AboutAndPrivacyScreen(
                                                initialSection = AboutPrivacySection.ABOUT,
                                                onOpenDrawer = openDrawerCallback,
                                                onNavigateBack = { navController.popBackStack() },
                                                onShowFeedback = ::showFeedbackMessage
                                            )
                                        }

                                        composable(AppRoutes.PRIVACY_POLICY) {
                                            AboutAndPrivacyScreen(
                                                initialSection = AboutPrivacySection.PRIVACY,
                                                onOpenDrawer = openDrawerCallback,
                                                onNavigateBack = { navController.popBackStack() },
                                                onShowFeedback = ::showFeedbackMessage
                                            )
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showComposeSheet) {
                    ComposeSmsSheetHost(
                        initialRecipient = composePrefillRecipient,
                        initialBody = composePrefillBody,
                        hasContactsPermission = permissionSnapshot.hasReadContacts,
                        hasSendPermission = permissionSnapshot.hasSendSms,
                        settings = settings,
                        viewModel = viewModel,
                        onOpenQuickRepliesManager = { navigateToTab(AppRoutes.QUICK_REPLIES) },
                        onDismiss = { showComposeSheet = false },
                        onRequestPermissions = { requestAllRuntimePermissions() },
                        onOpenedThread = { normSender, dest ->
                            showComposeSheet = false
                            activeThreadAddress = dest
                            viewModel.openThread(normSender, dest)
                        },
                        onGroupSentOrScheduled = { showComposeSheet = false }
                    )
                }

                SelectedSmsDetailHost(
                    viewModel = viewModel,
                    settings = settings,
                    isVipActive = isVipActive,
                    onCopyOtp = ::copyOtpToClipboard,
                    onCopyText = ::copyTextToClipboard,
                    onCopyFeedback = ::showFeedbackMessage,
                    onEditNote = { sms -> noteEditingSms = sms },
                    onNavigateToSettings = { navigateToTab(AppRoutes.SETTINGS) }
                )

                noteEditingSms?.let { targetSms ->
                    MessageNoteDialog(
                        sms = targetSms,
                        onDismiss = { noteEditingSms = null },
                        onSaveNote = { text, tagColor ->
                            viewModel.saveMessageNote(targetSms, text, tagColor)
                            noteEditingSms = null
                        }
                    )
                }

                moveOrReportTargetSms?.let { targetSms ->
                    RestoreCategoryPickerDialog(
                        senderTitle = targetSms.displayTitle,
                        currentCategory = targetSms.category,
                        allowAdSpamOption = true,
                        initialWhitelist = false,
                        onConfirm = { chosenCat, addRule, reportAsSpam ->
                            viewModel.overrideClassification(
                                sms = targetSms,
                                markAsAd = chosenCat == SmsCategory.AD_SPAM,
                                addSenderRule = addRule,
                                targetCategory = chosenCat,
                                reportAsSpam = reportAsSpam
                            )
                            moveOrReportTargetSms = null
                        },
                        onDismiss = { moveOrReportTargetSms = null }
                    )
                }

                ScopedProgressDialogsHost(
                    viewModel = viewModel,
                    onShareBackup = ::shareBackupFile
                )

                // #4 In-App Floating OTP Pill Banner
                InAppOtpPillHost(
                    viewModel = viewModel,
                    visibleAllowed = !isLocked && currentRoute != AppRoutes.SUBSCRIPTION && settings.floatingOtpOverlayEnabled,
                    onFeedback = ::showFeedbackMessage,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )

                // Animated Full-Screen Intro shown on first launch or when replayed from Settings
                AnimatedVisibility(
                    visible = !isLocked && hasLoadedSettings && !settings.onboardingCompleted,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    AppIntroScreen(
                        onFinishIntro = { viewModel.completeOnboardingTour() },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                RemoteAccountOverlaysHost(
                    viewModel = viewModel,
                    isLocked = isLocked,
                    currentRoute = currentRoute,
                    hasLoadedSettings = hasLoadedSettings,
                    onboardingCompleted = settings.onboardingCompleted,
                    showAccountAuthSheet = showAccountAuthSheet,
                    onDismissAccountAuthSheet = { showAccountAuthSheet = false },
                    showDrawerNotificationsSheet = showDrawerNotificationsSheet,
                    onDismissDrawerNotificationsSheet = { showDrawerNotificationsSheet = false },
                    showGiftRedeemDialog = showGiftRedeemDialog,
                    giftRedeemCode = giftRedeemCode,
                    onDismissGiftRedeemDialog = { showGiftRedeemDialog = false },
                    onShowFeedback = ::showFeedbackMessage,
                    onHandleRemoteActionUrl = ::handleRemoteActionUrl
                )

                if (!isLocked && showRestrictedDefaultSmsGuide) {
                    RestrictedDefaultSmsGuideDialog(
                        openedAppInfo = openedAppInfoFromRestrictedGuide,
                        onOpenAppInfo = {
                            openedAppInfoFromRestrictedGuide = true
                            val opened = runCatching {
                                context.startActivity(DefaultSmsHelper.createAppDetailsSettingsIntent(context))
                                true
                            }.getOrDefault(false)
                            if (!opened) {
                                viewModel.notifyMessage("امکان باز کردن صفحه اطلاعات برنامه در این دستگاه وجود ندارد.")
                            }
                        },
                        onRetryDefaultSms = {
                            showRestrictedDefaultSmsGuide = false
                            requestDefaultSmsApp()
                        },
                        onDismiss = {
                            showRestrictedDefaultSmsGuide = false
                            openedAppInfoFromRestrictedGuide = false
                        }
                    )
                }
            }
    }

@Composable
private fun AppNavigationDrawerHost(
    viewModel: MainViewModel,
    currentRoute: String?,
    permissionSnapshot: com.example.sms.PermissionStatusSnapshot,
    quickReplyCount: Int,
    onOpenNotifications: () -> Unit,
    onNavigateTab: (String) -> Unit,
    onNavigateSecondary: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onSendSupportEmail: () -> Unit
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    AppNavigationDrawerContent(
        viewModel = viewModel,
        currentRoute = currentRoute,
        stats = stats,
        accountState = accountState,
        permissionSnapshot = permissionSnapshot,
        quickReplyCount = quickReplyCount,
        onOpenNotifications = onOpenNotifications,
        onNavigateTab = onNavigateTab,
        onNavigateSecondary = onNavigateSecondary,
        onOpenFavorites = onOpenFavorites,
        onOpenBackupRestore = onOpenBackupRestore,
        onSendSupportEmail = onSendSupportEmail
    )
}

@Composable
private fun DashboardAnnouncementHost(
    viewModel: MainViewModel,
    visibleAllowed: Boolean,
    useListDetail: Boolean,
    onCopyPromo: (String) -> Unit,
    onAction: (String) -> Unit
) {
    val activeInAppNotif by remember(viewModel) {
        viewModel.accountState
            .map { state ->
                state.serverNotifications.firstOrNull { !it.isRead && it.showDashboard }
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)

    AnimatedVisibility(visible = visibleAllowed && activeInAppNotif != null) {
        val notif = activeInAppNotif
        if (notif != null) {
            InAppAnnouncementBanner(
                notification = notif,
                onCopyPromo = onCopyPromo,
                onAction = { url ->
                    viewModel.markServerNotificationRead(notif.id)
                    onAction(
                        RemoteActionLinkResolver.withPromoCode(url, notif.promoCode).orEmpty()
                    )
                },
                onDismiss = {
                    viewModel.markServerNotificationRead(notif.id)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (useListDetail) 1280.dp else 780.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun ComposeSmsSheetHost(
    initialRecipient: String,
    initialBody: String,
    hasContactsPermission: Boolean,
    hasSendPermission: Boolean,
    settings: UserSettings,
    viewModel: MainViewModel,
    onOpenQuickRepliesManager: () -> Unit,
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenedThread: (normSender: String, dest: String) -> Unit,
    onGroupSentOrScheduled: () -> Unit
) {
    val deviceContacts by viewModel.deviceContacts.collectAsStateWithLifecycle()
    val availableSims by viewModel.availableSims.collectAsStateWithLifecycle()
    val isSendingSms by viewModel.isSendingSms.collectAsStateWithLifecycle()

    ComposeSmsSheet(
        initialRecipient = initialRecipient,
        initialBody = initialBody,
        contacts = deviceContacts,
        hasContactsPermission = hasContactsPermission,
        hasSendPermission = hasSendPermission,
        confirmBeforeSend = settings.confirmBeforeSend,
        availableSims = availableSims,
        preferredSimSlot = settings.preferredSimSlot,
        isSending = isSendingSms,
        quickReplyItems = settings.quickReplyItems,
        onOpenQuickRepliesManager = onOpenQuickRepliesManager,
        onDismiss = onDismiss,
        onRequestPermissions = onRequestPermissions,
        onSendSms = { dest, body, simSlotOverride ->
            viewModel.sendSms(dest, body, simSlotOverride = simSlotOverride) { normSender ->
                onOpenedThread(normSender, dest)
            }
        },
        onSendGroupSms = { recipients, groupName, body, simSlotOverride ->
            viewModel.sendGroupSms(recipients, groupName, body, simSlotOverride = simSlotOverride) {
                onGroupSentOrScheduled()
            }
        },
        onScheduleSms = { dest, body, simSlotOverride, scheduledAtMillis ->
            viewModel.scheduleSms(
                destination = dest,
                body = body,
                scheduledAtMillis = scheduledAtMillis,
                simSlotOverride = simSlotOverride
            ) { normSender ->
                onOpenedThread(normSender, dest)
            }
        },
        onScheduleGroupSms = { recipients, groupName, body, simSlotOverride, scheduledAtMillis ->
            viewModel.scheduleGroupSms(
                recipients = recipients,
                groupName = groupName,
                body = body,
                scheduledAtMillis = scheduledAtMillis,
                simSlotOverride = simSlotOverride
            ) {
                onGroupSentOrScheduled()
            }
        }
    )
}

@Composable
private fun SelectedSmsDetailHost(
    viewModel: MainViewModel,
    settings: UserSettings,
    isVipActive: Boolean,
    onCopyOtp: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onEditNote: (SmsEntity) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val selectedDetailSms by viewModel.selectedDetailSms.collectAsStateWithLifecycle()
    val sms = selectedDetailSms ?: return
    val favoriteSenderKeys by viewModel.favoriteSenderKeys.collectAsStateWithLifecycle()
    val isSingleAiLoading by viewModel.isSingleAiLoading.collectAsStateWithLifecycle()

    SmsDetailBottomSheet(
        sms = sms,
        isFavorite = sms.normalizedSender in favoriteSenderKeys,
        hasGeminiKey = settings.hasGeminiKey,
        isAiLoading = isSingleAiLoading,
        onDismiss = viewModel::closeDetail,
        onCopyOtp = onCopyOtp,
        onCopyText = onCopyText,
        onCopyFeedback = onCopyFeedback,
        onToggleFavorite = {
            viewModel.toggleFavoriteSender(sms.normalizedSender, sms.sender, sms.displayTitle)
        },
        onTogglePin = {
            viewModel.togglePinCategoryMessage(sms)
        },
        onEditNote = { onEditNote(sms) },
        onAnalyzeWithAi = {
            if (settings.hasGeminiKey) {
                viewModel.reviewSelectedSmsWithAi()
            } else {
                viewModel.closeDetail()
                onNavigateToSettings()
            }
        },
        onOverride = { markAsAd, addRule, targetCategory, reportAsSpam ->
            viewModel.overrideClassification(
                sms = sms,
                markAsAd = markAsAd,
                addSenderRule = addRule,
                targetCategory = targetCategory,
                reportAsSpam = reportAsSpam
            )
        },
        onDelete = { viewModel.deleteMessage(sms.id) },
        isVipActive = isVipActive,
        onMarkSuspicious = { addRule, reportToServer ->
            viewModel.markMessageAsSuspiciousAndReport(
                sms = sms,
                addSenderRule = addRule,
                reportToServer = reportToServer
            )
        }
    )
}

@Composable
private fun RemoteAccountOverlaysHost(
    viewModel: MainViewModel,
    isLocked: Boolean,
    currentRoute: String?,
    hasLoadedSettings: Boolean,
    onboardingCompleted: Boolean,
    showAccountAuthSheet: Boolean,
    onDismissAccountAuthSheet: () -> Unit,
    showDrawerNotificationsSheet: Boolean,
    onDismissDrawerNotificationsSheet: () -> Unit,
    showGiftRedeemDialog: Boolean,
    giftRedeemCode: String,
    onDismissGiftRedeemDialog: () -> Unit,
    onShowFeedback: (String) -> Unit,
    onHandleRemoteActionUrl: (String) -> Unit
) {
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()

    LaunchedEffect(accountState.isLoggedIn, showAccountAuthSheet) {
        if (accountState.isLoggedIn && showAccountAuthSheet) {
            onDismissAccountAuthSheet()
        }
    }

    if (showAccountAuthSheet) {
        AccountAuthSheet(
            state = accountState,
            onSignInWithPhone = viewModel::signInWithPhone,
            onDismiss = onDismissAccountAuthSheet
        )
    }

    if (showDrawerNotificationsSheet && currentRoute != AppRoutes.SUBSCRIPTION) {
        val inAppNotifications = remember(accountState.serverNotifications) {
            accountState.serverNotifications.filter { it.showInApp }
        }
        ServerNotificationsBottomSheet(
            notifications = inAppNotifications,
            onRefresh = viewModel::refreshBackendBootstrap,
            onActionClick = onHandleRemoteActionUrl,
            onDismiss = onDismissDrawerNotificationsSheet
        )
    }

    val remoteDialog = accountState.activeRemoteDialog
    if (!isLocked && currentRoute != AppRoutes.SUBSCRIPTION && hasLoadedSettings && onboardingCompleted && remoteDialog != null) {
        RemoteNoticeDialog(
            dialog = remoteDialog,
            onDismiss = { viewModel.dismissRemoteDialog(remoteDialog) },
            onShowFeedback = onShowFeedback,
            onNavigateAppLink = onHandleRemoteActionUrl
        )
    }

    if (showGiftRedeemDialog) {
        GiftRedeemDialog(
            prefillCode = giftRedeemCode,
            isBusy = accountState.isSubscriptionBusy,
            errorMessage = accountState.promoErrorMessage,
            successMessage = accountState.promoStatusMessage,
            onRedeem = { code -> viewModel.redeemPromoCode(code) },
            onDismiss = onDismissGiftRedeemDialog
        )
    }

    val blockedMessage = accountState.accountBlockedMessage
    if (!isLocked && !blockedMessage.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAccountBlockedMessage,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "دسترسی حساب مسدود شد",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = blockedMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::dismissAccountBlockedMessage,
                    modifier = Modifier.testTag("account_blocked_dialog_confirm")
                ) {
                    Text("متوجه شدم")
                }
            }
        )
    }
}

@Composable
private fun AppNavigationDrawerContent(
    viewModel: MainViewModel,
    currentRoute: String?,
    stats: com.example.ui.viewmodel.DashboardStats,
    accountState: com.example.billing.AccountSessionUiState,
    permissionSnapshot: com.example.sms.PermissionStatusSnapshot,
    quickReplyCount: Int,
    onOpenNotifications: () -> Unit,
    onNavigateTab: (String) -> Unit,
    onNavigateSecondary: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onSendSupportEmail: () -> Unit
) {
    val selectedInboxTab by viewModel.selectedInboxTab.collectAsStateWithLifecycle()
    val pendingScheduledCount by remember(viewModel) {
        viewModel.pendingScheduledSms
            .map { it.size }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0)
    val managedBackupsCount by remember(viewModel) {
        viewModel.managedBackups
            .map { it.size }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0)
    val rulesCount by remember(viewModel) {
        viewModel.rules
            .map { it.size }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0)

    ModalDrawerSheet(
        modifier = Modifier
            .widthIn(max = 310.dp)
            .testTag("main_navigation_drawer"),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Surface(
                            onClick = onOpenNotifications,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (accountState.unreadNotificationCount > 0) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                }
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("drawer_header_notifications_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (accountState.unreadNotificationCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ) {
                                                Text(
                                                    text = toPersianDigits(
                                                        accountState.unreadNotificationCount.coerceAtMost(99).toString()
                                                    )
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (accountState.unreadNotificationCount > 0) {
                                            Icons.Filled.NotificationsActive
                                        } else {
                                            Icons.Filled.Notifications
                                        },
                                        contentDescription = "اعلانات و پیام‌های مدیریت",
                                        tint = if (accountState.unreadNotificationCount > 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "اعلان‌ها",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "سپر پیامک",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "${toPersianDigits(stats.totalMessages.toString())} پیامک • ${toPersianDigits(stats.blockedAdsCount.toString())} تبلیغ مسدود",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (accountState.isVipActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        onClick = { onNavigateSecondary(AppRoutes.SUBSCRIPTION) },
                        modifier = Modifier.testTag("drawer_header_vip_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = null,
                                tint = if (accountState.isVipActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (accountState.isVipActive) "اشتراک VIP فعال" else "نسخه رایگان • ارتقا به VIP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (accountState.isVipActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            NavigationDrawerItem(
                label = { Text("حساب کاربری") },
                selected = currentRoute == AppRoutes.ACCOUNT,
                icon = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                badge = {
                    if (accountState.isLoggedIn) {
                        Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                text = "متصل",
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.ACCOUNT) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_account_item")
            )
            NavigationDrawerItem(
                label = { Text("اشتراک ویژه (VIP)") },
                selected = currentRoute == AppRoutes.SUBSCRIPTION,
                icon = { Icon(Icons.Filled.WorkspacePremium, contentDescription = null) },
                badge = {
                    if (accountState.isVipActive) {
                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                            Text("VIP")
                        }
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.SUBSCRIPTION) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_subscription_item")
            )
            NavigationDrawerItem(
                label = { Text("پوسته‌ها و ظاهر برنامه") },
                selected = currentRoute == AppRoutes.THEMES,
                icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                onClick = { onNavigateSecondary(AppRoutes.THEMES) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_themes_item")
            )
            val missingPermissionsCount = permissionSnapshot.missingPermissionsCount
            val hasMissingPermissions = missingPermissionsCount > 0
            NavigationDrawerItem(
                label = {
                    Text(
                        text = "دسترسی‌ها و مجوزها",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                selected = currentRoute == AppRoutes.PERMISSIONS,
                icon = {
                    Icon(
                        imageVector = if (hasMissingPermissions) {
                            Icons.Filled.WarningAmber
                        } else {
                            Icons.Filled.VerifiedUser
                        },
                        contentDescription = if (hasMissingPermissions) {
                            "اخطار: برخی مجوزها تایید نشده‌اند"
                        } else {
                            null
                        },
                        tint = if (hasMissingPermissions) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                badge = {
                    if (hasMissingPermissions) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.testTag("drawer_permissions_warning_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "اخطار (${toPersianDigits(missingPermissionsCount.toString())})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                colors = if (hasMissingPermissions) {
                    NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                    )
                } else {
                    NavigationDrawerItemDefaults.colors()
                },
                onClick = { onNavigateSecondary(AppRoutes.PERMISSIONS) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_permissions_item")
            )
            if (hasMissingPermissions) {
                Surface(
                    onClick = { onNavigateSecondary(AppRoutes.PERMISSIONS) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.38f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("drawer_permissions_warning_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${toPersianDigits(missingPermissionsCount.toString())} مجوز تایید نشده است؛ برای فعال‌سازی کامل ضربه بزنید.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp, horizontal = 16.dp))

            NavigationDrawerItem(
                label = { Text("علاقه‌مندی‌ها و نشان‌شده") },
                selected = currentRoute == AppRoutes.INBOX && selectedInboxTab == InboxFilterTab.FAVORITES,
                icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                badge = {
                    if (stats.favoritesCount > 0) {
                        Text(toPersianDigits(stats.favoritesCount.toString()))
                    }
                },
                onClick = onOpenFavorites,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_favorites_item")
            )
            NavigationDrawerItem(
                label = { Text("بایگانی گفتگوها") },
                selected = currentRoute == AppRoutes.ARCHIVE,
                icon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                badge = {
                    if (stats.archivedThreadsCount > 0) {
                        Badge { Text(toPersianDigits(stats.archivedThreadsCount.toString())) }
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.ARCHIVE) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_archive_item")
            )
            NavigationDrawerItem(
                label = { Text("سطل زباله و بازیابی") },
                selected = currentRoute == AppRoutes.TRASH,
                icon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                badge = {
                    if (stats.trashCount > 0) {
                        Badge { Text(toPersianDigits(stats.trashCount.toString())) }
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.TRASH) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_trash_item")
            )
            NavigationDrawerItem(
                label = { Text("پیامک‌های زمان‌بندی‌شده") },
                selected = currentRoute == AppRoutes.SCHEDULED_SMS,
                icon = { Icon(Icons.Filled.ScheduleSend, contentDescription = null) },
                badge = {
                    if (pendingScheduledCount > 0) {
                        Badge { Text(toPersianDigits(pendingScheduledCount.toString())) }
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.SCHEDULED_SMS) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_scheduled_sms_item")
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp, horizontal = 16.dp))

            NavigationDrawerItem(
                label = { Text("پشتیبان‌گیری و بازیابی") },
                selected = currentRoute == AppRoutes.BACKUP_RESTORE,
                icon = { Icon(Icons.Filled.Backup, contentDescription = null) },
                badge = {
                    if (managedBackupsCount > 0) {
                        Text(toPersianDigits(managedBackupsCount.toString()))
                    }
                },
                onClick = onOpenBackupRestore,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_backup_restore_item")
            )
            NavigationDrawerItem(
                label = { Text("قوانین شخصی (لیست سیاه و سفید و کلمات)") },
                selected = currentRoute == AppRoutes.PERSONAL_RULES,
                icon = { Icon(Icons.Filled.Shield, contentDescription = null) },
                badge = {
                    if (rulesCount > 0) {
                        Text(toPersianDigits(rulesCount.toString()))
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.PERSONAL_RULES) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_personal_rules_item")
            )
            NavigationDrawerItem(
                label = { Text("پاسخ‌های سریع گفتگو") },
                selected = currentRoute == AppRoutes.QUICK_REPLIES,
                icon = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null) },
                badge = {
                    if (quickReplyCount > 0) {
                        Text(toPersianDigits(quickReplyCount.toString()))
                    }
                },
                onClick = { onNavigateSecondary(AppRoutes.QUICK_REPLIES) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_quick_replies_item")
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp, horizontal = 16.dp))

            NavigationDrawerItem(
                label = { Text("درباره ما") },
                selected = currentRoute == AppRoutes.ABOUT,
                icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                onClick = { onNavigateSecondary(AppRoutes.ABOUT) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_about_item")
            )
            NavigationDrawerItem(
                label = { Text("حریم خصوصی") },
                selected = currentRoute == AppRoutes.PRIVACY_POLICY,
                icon = { Icon(Icons.Filled.Security, contentDescription = null) },
                onClick = { onNavigateSecondary(AppRoutes.PRIVACY_POLICY) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_privacy_item")
            )
            NavigationDrawerItem(
                label = { Text("ارسال ایمیل به پشتیبانی") },
                selected = false,
                icon = { Icon(Icons.Filled.Email, contentDescription = null) },
                onClick = onSendSupportEmail,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_support_email_item")
            )
        }
    }
}

@Composable
private fun ScopedConversationPane(
    sender: String,
    fallbackAddress: String,
    viewModel: MainViewModel,
    hasSendPermission: Boolean,
    settings: UserSettings,
    showBackButton: Boolean,
    isVipActive: Boolean,
    onOpenQuickRepliesManager: () -> Unit,
    onRequestPermissions: () -> Unit,
    onCopyText: (String) -> Unit,
    onCopyOtp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onForwardMessage: (String) -> Unit,
    onExportAction: (ChatExportAction, String, String) -> Unit,
    onEditMessageNote: (SmsEntity) -> Unit,
    onMoveOrReportMessage: (SmsEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val contacts by viewModel.deviceContacts.collectAsStateWithLifecycle()
    val isSending by viewModel.isSendingSms.collectAsStateWithLifecycle()
    val availableSims by viewModel.availableSims.collectAsStateWithLifecycle()
    val isFavorite by remember(viewModel, sender) {
        viewModel.favoriteSenderKeys
            .map { sender in it }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val threadMessages by remember(sender) {
        viewModel.observeThreadMessages(sender)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val threadScheduledSms by remember(sender) {
        viewModel.observePendingScheduledForSender(sender)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val draftText by remember(sender) {
        viewModel.draftReplies
            .map { it[sender].orEmpty() }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = "")
    val senderSimSlot by remember(sender) {
        viewModel.senderSimPrefs
            .map { it[sender] }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val targetScrollMessageId by viewModel.targetScrollMessageId.collectAsStateWithLifecycle()
    val unreadAnchorMessageId by viewModel.unreadAnchorMessageId.collectAsStateWithLifecycle()
    val unreadAnchorResolved by viewModel.unreadAnchorResolved.collectAsStateWithLifecycle()

    val hasUnreadIncoming by remember(threadMessages) {
        derivedStateOf {
            threadMessages.asReversed().any { !it.isRead && !it.isOutgoing }
        }
    }
    LaunchedEffect(sender, hasUnreadIncoming) {
        if (hasUnreadIncoming) {
            viewModel.markActiveThreadAsRead(sender, fallbackAddress)
        }
    }

    ConversationScreen(
        messages = threadMessages,
        fallbackAddress = fallbackAddress,
        contacts = contacts,
        draftText = draftText,
        isSending = isSending,
        hasSendPermission = hasSendPermission,
        isFavorite = isFavorite,
        confirmBeforeSend = settings.confirmBeforeSend,
        availableSims = availableSims,
        defaultSimSlot = settings.preferredSimSlot,
        senderSimSlot = senderSimSlot,
        targetMessageId = targetScrollMessageId,
        unreadAnchorMessageId = unreadAnchorMessageId,
        unreadAnchorResolved = unreadAnchorResolved,
        showBackButton = showBackButton,
        isVipActive = isVipActive,
        pendingScheduledSms = threadScheduledSms,
        quickReplies = settings.quickReplyItems,
        onOpenQuickRepliesManager = onOpenQuickRepliesManager,
        onConsumeTargetMessage = viewModel::consumeTargetScrollMessage,
        onSelectSenderSim = { slot -> viewModel.setSenderSimSlot(sender, slot) },
        onDraftChange = { text -> viewModel.updateDraftReply(sender, text) },
        onBack = viewModel::closeThread,
        onRequestPermissions = onRequestPermissions,
        onSendReply = { dest, body, simSlotOverride ->
            viewModel.sendSms(
                destination = dest,
                body = body,
                simSlotOverride = simSlotOverride,
                showSentToast = false
            )
        },
        onScheduleReply = { dest, body, simSlotOverride, scheduledAtMillis ->
            viewModel.scheduleSms(
                destination = dest,
                body = body,
                scheduledAtMillis = scheduledAtMillis,
                simSlotOverride = simSlotOverride
            )
        },
        onCancelScheduledSms = viewModel::cancelScheduledSms,
        onSendScheduledSmsNow = viewModel::sendScheduledSmsNow,
        onCopyText = onCopyText,
        onCopyOtp = onCopyOtp,
        onCopyFeedback = onCopyFeedback,
        onForwardMessage = onForwardMessage,
        onExportAction = onExportAction,
        onInspectMessage = viewModel::openDetail,
        onEditMessageNote = onEditMessageNote,
        onToggleChatPinMessage = viewModel::toggleChatPinMessage,
        onMoveOrReportMessage = onMoveOrReportMessage,
        onDeleteSingleMessage = { sms -> viewModel.deleteMessage(sms.id) },
        onToggleFavorite = { title, rawAddr ->
            viewModel.toggleFavoriteSender(sender, rawAddr, title)
        },
        onTogglePinThread = { currentlyPinned ->
            viewModel.togglePinActiveThread(sender, currentlyPinned)
        },
        onBlockThreadSender = { sample ->
            viewModel.blockActiveThreadFromConversation(sample)
        },
        onDeleteThread = {
            viewModel.deleteThreadMessages(threadMessages.map { it.id })
        },
        senderPrivacyMode = settings.senderNotificationPrivacy[sender] ?: SenderPrivacyMode.DEFAULT,
        onArchiveThread = {
            viewModel.archiveThread(sender)
        },
        onSenderPrivacyModeChange = { mode ->
            viewModel.setSenderNotificationPrivacy(sender, mode)
        },
        modifier = modifier
    )
}

@Composable
private fun ScopedProgressDialogsHost(
    viewModel: MainViewModel,
    onShareBackup: (BackupFileItem) -> Unit
) {
    val backupRestoreState by viewModel.backupRestoreState.collectAsStateWithLifecycle()
    val bulkOperationState by viewModel.bulkOperationState.collectAsStateWithLifecycle()

    BackupRestoreProgressDialog(
        state = backupRestoreState,
        onDismiss = viewModel::dismissBackupDialog,
        onSubmitPassword = viewModel::submitBackupPassword,
        onShareBackup = onShareBackup
    )

    BulkOperationProgressDialog(
        state = bulkOperationState
    )
}

@Composable
private fun InAppOtpPillHost(
    viewModel: MainViewModel,
    visibleAllowed: Boolean,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val otpPill by viewModel.activeInAppOtpPill.collectAsStateWithLifecycle()

    AnimatedVisibility(
        visible = visibleAllowed && otpPill != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
    ) {
        if (otpPill != null) {
            val pill = otpPill!!
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .testTag("in_app_floating_otp_pill")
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pill.autoCopied) {
                                "کد از ${pill.senderLabel} کپی شد"
                            } else {
                                "کد تایید از ${pill.senderLabel}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pill.otpCode,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    }
                    Button(
                        onClick = {
                            OtpFloatingPillManager.copyOtpToClipboard(context, pill.otpCode)
                            onFeedback("کد تایید \u2066${pill.otpCode}\u2069 کپی شد.")
                            viewModel.dismissInAppOtpPill()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("in_app_otp_pill_copy_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("کپی")
                    }
                    IconButton(
                        onClick = viewModel::dismissInAppOtpPill,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("in_app_otp_pill_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "بستن بنر کد تایید",
                            tint = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppAnnouncementBanner(
    notification: AppNotificationDto,
    onCopyPromo: (String) -> Unit,
    onAction: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when (notification.bannerStyle) {
        "highlight" -> when (notification.notifType) {
            "warning" -> MaterialTheme.colorScheme.errorContainer
            "offer" -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        }
        "minimal" -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when (notification.bannerStyle) {
        "highlight" -> when (notification.notifType) {
            "warning" -> MaterialTheme.colorScheme.onErrorContainer
            "offer" -> MaterialTheme.colorScheme.onTertiaryContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        }
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when (notification.bannerStyle) {
        "highlight" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        "minimal" -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(if (notification.bannerStyle == "minimal") 14.dp else 18.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = if (notification.bannerStyle == "minimal") 0.dp else 3.dp,
        modifier = modifier.testTag("in_app_announcement_banner_${notification.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (notification.bannerStyle == "minimal") 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (notification.bannerStyle == "minimal") 30.dp else 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = notification.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.86f),
                        maxLines = if (notification.bannerStyle == "minimal") 2 else 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (notification.dismissible) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("in_app_announcement_dismiss_${notification.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "بستن اعلان",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val promo = notification.promoCode?.trim().orEmpty()
            val actionUrl = notification.actionUrl?.trim().orEmpty()
            if (promo.isNotEmpty() || actionUrl.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (promo.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onCopyPromo(promo) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("in_app_announcement_promo_${notification.id}")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = promo, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (actionUrl.isNotEmpty()) {
                        Button(
                            onClick = { onAction(actionUrl) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("in_app_announcement_action_${notification.id}")
                        ) {
                            Text(
                                text = notification.actionText?.takeIf { it.isNotBlank() } ?: "مشاهده",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppBottomNavigationBar(
    destinations: List<NavDestinationItem>,
    currentDestination: NavDestination?,
    isVipActive: Boolean,
    viewModel: MainViewModel,
    onNavigateTab: (String) -> Unit
) {
    if (WindowInsets.isImeVisible) return
    val badgeCounts by remember(viewModel, isVipActive) {
        viewModel.stats
            .map { stats ->
                val inboxCount = if (isVipActive) stats.unreadCleanCount else stats.unreadWithAdsCount
                inboxCount to stats.blockedAdsCount
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0 to 0)

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        destinations.forEach { dest ->
            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
            val labelText = stringResource(dest.labelRes)
            val badgeCount = when (dest.route) {
                AppRoutes.INBOX -> badgeCounts.first
                AppRoutes.BLOCKED -> badgeCounts.second
                else -> 0
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigateTab(dest.route) },
                modifier = Modifier.testTag(dest.testTag),
                icon = {
                    if (badgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(toPersianDigits(badgeCount.toString()))
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = labelText
                            )
                        }
                    } else {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = labelText
                        )
                    }
                },
                label = {
                    Text(
                        text = labelText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}
