package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.export.ChatExportAction
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.QuickReplyCategory
import com.example.data.model.QuickReplyItem
import com.example.data.model.SenderPrivacyMode
import com.example.domain.classifier.IranianEntityMetadata
import com.example.security.SecurityLockHelper
import com.example.sms.ContactsResolver
import com.example.sms.DeviceContact
import com.example.sms.SimCardHelper
import com.example.sms.SimSlotInfo
import com.example.ui.components.AskSimSlotDialog
import com.example.ui.components.MmsAttachmentPreviewCard
import com.example.ui.components.RichSmsMessageContent
import com.example.ui.components.ScheduleSmsDialog
import com.example.ui.components.SimCarrierBadgePill
import com.example.ui.components.UrgentBadgePill
import com.example.ui.components.formatDayHeaderFa
import com.example.ui.components.formatFullDateTimeFa
import com.example.ui.components.formatSimCarrierPillLabel
import com.example.ui.components.noteTagAccentColor
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun computeSmsCounterLabel(text: String): String {
    if (text.isEmpty()) return "۰ / ۱۶۰ (۱ پیامک)"
    val isUnicode = text.any { it.code > 127 }
    val pageLimit = if (isUnicode) 70 else 160
    val multiPageLimit = if (isUnicode) 67 else 153
    val len = text.length
    val pages = if (len <= pageLimit) 1 else ((len - 1) / multiPageLimit) + 1
    val currentCap = if (pages == 1) pageLimit else pages * multiPageLimit
    return "${toPersianDigits(len.toString())} / ${toPersianDigits(currentCap.toString())} (${toPersianDigits(pages.toString())} پیامک)"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ConversationScreen(
    messages: List<SmsEntity>,
    fallbackAddress: String,
    contacts: List<DeviceContact> = emptyList(),
    draftText: String,
    isSending: Boolean,
    hasSendPermission: Boolean,
    isFavorite: Boolean,
    confirmBeforeSend: Boolean,
    availableSims: List<SimSlotInfo> = emptyList(),
    defaultSimSlot: Int = 0,
    senderSimSlot: Int? = null,
    targetMessageId: String? = null,
    unreadAnchorMessageId: String? = null,
    unreadAnchorResolved: Boolean = true,
    showBackButton: Boolean = true,
    isVipActive: Boolean = false,
    pendingScheduledSms: List<ScheduledSmsEntity> = emptyList(),
    quickReplies: List<QuickReplyItem> = UserPreferencesRepository.DEFAULT_QUICK_REPLY_ITEMS,
    onOpenQuickRepliesManager: () -> Unit = {},
    onConsumeTargetMessage: () -> Unit = {},
    onSelectSenderSim: (Int) -> Unit = {},
    onDraftChange: (String) -> Unit,
    onBack: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSendReply: (destination: String, body: String, simSlotOverride: Int?) -> Unit,
    onScheduleReply: (destination: String, body: String, simSlotOverride: Int?, scheduledAtMillis: Long) -> Unit = { _, _, _, _ -> },
    onCancelScheduledSms: (Long) -> Unit = {},
    onSendScheduledSmsNow: (Long) -> Unit = {},
    onCopyText: (String) -> Unit,
    onCopyOtp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onForwardMessage: (String) -> Unit,
    onExportAction: (action: ChatExportAction, displayTitle: String, rawAddress: String) -> Unit = { _, _, _ -> },
    onInspectMessage: (SmsEntity) -> Unit,
    onEditMessageNote: (SmsEntity) -> Unit = {},
    onToggleChatPinMessage: (SmsEntity) -> Unit = {},
    onMoveOrReportMessage: (SmsEntity) -> Unit = {},
    onDeleteSingleMessage: (SmsEntity) -> Unit,
    onToggleFavorite: (displayTitle: String, rawAddress: String) -> Unit,
    onTogglePinThread: (currentlyPinned: Boolean) -> Unit,
    onBlockThreadSender: (SmsEntity) -> Unit,
    onDeleteThread: () -> Unit,
    senderPrivacyMode: SenderPrivacyMode = SenderPrivacyMode.DEFAULT,
    onArchiveThread: () -> Unit = {},
    onUnarchiveThread: () -> Unit = {},
    onSenderPrivacyModeChange: (SenderPrivacyMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    val ext = LocalExtendedColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var showTopOverflowMenu by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pinnedBannerCycleIndex by remember { mutableIntStateOf(0) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }

    val latest = messages.lastOrNull()
    val rawAddress = latest?.sender ?: fallbackAddress
    val matchedContact = remember(rawAddress, contacts) {
        ContactsResolver.findMatchingContact(contacts, rawAddress)
    }
    val validDbContactName = latest?.contactName?.takeIf {
        ContactsResolver.hasRealContactName(it, rawAddress)
    }
    val title = matchedContact?.takeIf { it.hasRealName }?.name?.trim()
        ?: validDbContactName
        ?: rawAddress
    val safeTitle = remember(title) { IranianEntityMetadata.formatSenderForRtl(title) }
    val isThreadPinned = remember(messages) { messages.asReversed().any { it.isPinned } }
    val isThreadArchived = remember(messages) { messages.isNotEmpty() && messages.all { it.isArchived } }
    val canDialOrReply = remember(rawAddress) { rawAddress.any { it.isDigit() } }
    val effectiveSimSlot = senderSimSlot ?: defaultSimSlot
    val effectiveSimLabel = remember(availableSims, effectiveSimSlot) {
        SimCardHelper.carrierOrSlotLabel(availableSims, effectiveSimSlot)
    }

    val chatPinnedMessages = remember(messages) {
        messages.filter { it.isChatPinned }
    }

    val currentMsgSize by rememberUpdatedState(messages.size)
    val showScrollToLatest by remember {
        derivedStateOf {
            currentMsgSize > 4 && listState.canScrollForward
        }
    }

    var hasPerformedInitialScroll by remember(fallbackAddress) { mutableStateOf(false) }
    var lastScrolledSize by remember(fallbackAddress) { mutableIntStateOf(0) }

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(2500)
            highlightedMessageId = null
        }
    }

    LaunchedEffect(fallbackAddress, targetMessageId, unreadAnchorMessageId, unreadAnchorResolved, messages.size) {
        if (messages.isEmpty()) return@LaunchedEffect

        val targetId = targetMessageId
        if (targetId != null) {
            val targetIdx = messages.indexOfFirst { it.id == targetId }
            if (targetIdx >= 0) {
                listState.scrollToItem(targetIdx)
                highlightedMessageId = targetId
                hasPerformedInitialScroll = true
                lastScrolledSize = messages.size
                onConsumeTargetMessage()
                return@LaunchedEffect
            }
        }

        if (!hasPerformedInitialScroll) {
            if (!unreadAnchorResolved) return@LaunchedEffect
            val anchorIdx = unreadAnchorMessageId?.let { anchorId ->
                messages.indexOfFirst { it.id == anchorId }.takeIf { it >= 0 }
            } ?: messages.indexOfFirst { !it.isRead && !it.isOutgoing }.takeIf { it >= 0 }
            val initialIdx = anchorIdx ?: messages.lastIndex
            listState.scrollToItem(initialIdx)
            hasPerformedInitialScroll = true
            lastScrolledSize = messages.size
            return@LaunchedEffect
        }

        val wasAppended = messages.size > lastScrolledSize
        if (messages.size != lastScrolledSize) {
            lastScrolledSize = messages.size
            if (wasAppended && targetMessageId == null && highlightedMessageId == null) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.NotificationsOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("حریم خصوصی اعلان برای $safeTitle", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SenderPrivacyMode.entries.forEach { mode ->
                        val isSelected = senderPrivacyMode == mode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSenderPrivacyModeChange(mode)
                                    showPrivacyDialog = false
                                }
                                .testTag("sender_privacy_option_${mode.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        onSenderPrivacyModeChange(mode)
                                        showPrivacyDialog = false
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = mode.titleFa,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = mode.subtitleFa,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("بستن")
                }
            }
        )
    }

    if (showExportDialog) {
        data class ExportOptionUi(
            val action: ChatExportAction,
            val title: String,
            val subtitle: String,
            val icon: androidx.compose.ui.graphics.vector.ImageVector,
            val highlighted: Boolean = false
        )
        val exportOptions = listOf(
            ExportOptionUi(
                action = ChatExportAction.PRINT,
                title = "چاپ / پرینت گفتگو",
                subtitle = "پیش‌نمایش صفحات و چاپ مستقیم با ظاهر دقیق چت",
                icon = Icons.Filled.Print,
                highlighted = true
            ),
            ExportOptionUi(
                action = ChatExportAction.SAVE_PDF,
                title = "ذخیره فایل PDF در گوشی",
                subtitle = "سند شبیه‌سازی‌شده چت با تاریخ شمسی و فونت فارسی",
                icon = Icons.Filled.Download
            ),
            ExportOptionUi(
                action = ChatExportAction.SHARE_PDF,
                title = "اشتراک‌گذاری فایل PDF",
                subtitle = "ارسال مستقیم PDF شبیه‌سازی‌شده در پیام‌رسان‌ها",
                icon = Icons.Filled.Share
            ),
            ExportOptionUi(
                action = ChatExportAction.SHARE_TEXT,
                title = "خروجی متنی ساده (TXT)",
                subtitle = "متن کامل پیام‌ها برای کپی یا استفاده در دیگر برنامه‌ها",
                icon = Icons.Filled.Description
            )
        )
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("خروجی و چاپ گفتگو", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "کل گفتگوی «$safeTitle» (${toPersianDigits(messages.size.toString())} پیام) با شبیه‌سازی دقیق حباب‌ها و تاریخ شمسی آماده می‌شود:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    exportOptions.forEach { option ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (option.highlighted) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (option.highlighted) 1.dp else 0.7.dp,
                                color = if (option.highlighted) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showExportDialog = false
                                    onExportAction(option.action, title, rawAddress)
                                }
                                .testTag("conversation_export_${option.action.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (option.highlighted) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = option.icon,
                                            contentDescription = null,
                                            tint = if (option.highlighted) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    // Properly unite IME + NavigationBars insets without outer Scaffold double-consumption
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    ) {
        TopAppBar(
            windowInsets = TopAppBarDefaults.windowInsets,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
            navigationIcon = {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("conversation_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title.trim().take(1).ifBlank { "؟" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = safeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (title != rawAddress) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = rawAddress,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            actions = {
                if (canDialOrReply) {
                    IconButton(
                        onClick = {
                            val safeDial = SecurityLockHelper.sanitizeSmsRecipient(rawAddress)
                            if (safeDial.isNotBlank()) {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$safeDial")))
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "تماس صوتی با فرستنده",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showTopOverflowMenu = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("conversation_more_menu")
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "گزینه‌های گفتگو")
                    }
                    DropdownMenu(
                        expanded = showTopOverflowMenu,
                        onDismissRequest = { showTopOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isFavorite) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = null,
                                    tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showTopOverflowMenu = false
                                onToggleFavorite(title, rawAddress)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isThreadPinned) "برداشتن سنجاق گفتگو" else "سنجاق گفتگو در لیست") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isThreadPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = null,
                                    tint = if (isThreadPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showTopOverflowMenu = false
                                onTogglePinThread(isThreadPinned)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("حریم خصوصی اعلان این فرستنده") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsOff,
                                    contentDescription = null,
                                    tint = if (senderPrivacyMode == SenderPrivacyMode.HIDE_CONTENT) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            },
                            onClick = {
                                showTopOverflowMenu = false
                                showPrivacyDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isThreadArchived) "خارج کردن از بایگانی" else "بایگانی گفتگو") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isThreadArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                    contentDescription = null,
                                    tint = if (isThreadArchived) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                            },
                            onClick = {
                                showTopOverflowMenu = false
                                if (isThreadArchived) onUnarchiveThread() else onArchiveThread()
                            },
                            modifier = Modifier.testTag(
                                if (isThreadArchived) "conversation_unarchive_menu_item" else "conversation_archive_menu_item"
                            )
                        )
                        latest?.let { sample ->
                            DropdownMenuItem(
                                text = { Text("مسدودسازی و گزارش تبلیغ") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                onClick = {
                                    showTopOverflowMenu = false
                                    onBlockThreadSender(sample)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("خروجی و چاپ گفتگو (PDF)") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Print,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                showTopOverflowMenu = false
                                showExportDialog = true
                            },
                            modifier = Modifier.testTag("conversation_export_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("انتقال کل گفتگو به سطل زباله", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                showTopOverflowMenu = false
                                onDeleteThread()
                            }
                        )
                    }
                }
            }
        )

        AnimatedVisibility(visible = isThreadArchived) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("conversation_archived_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "این گفتگو در بایگانی قرار دارد",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onUnarchiveThread,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("conversation_unarchive_banner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Unarchive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("خروج از بایگانی", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Sticky In-Chat Pinned Messages Bar (supports up to 10 pinned messages per conversation)
        AnimatedVisibility(visible = chatPinnedMessages.isNotEmpty()) {
            val safeIdx = pinnedBannerCycleIndex.coerceIn(0, (chatPinnedMessages.size - 1).coerceAtLeast(0))
            val activePinned = chatPinnedMessages.getOrNull(safeIdx)
            if (activePinned != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val targetPos = messages.indexOfFirst { it.id == activePinned.id }
                            if (targetPos >= 0) {
                                scope.launch {
                                    listState.animateScrollToItem(targetPos)
                                }
                            }
                            if (chatPinnedMessages.size > 1) {
                                pinnedBannerCycleIndex = (safeIdx + 1) % chatPinnedMessages.size
                            }
                        }
                        .testTag("chat_pinned_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val pinCapLabel = if (isVipActive) "۱۰" else "۱"
                            Text(
                                text = "پیام سنجاق‌شده (${toPersianDigits((safeIdx + 1).toString())} از ${toPersianDigits(chatPinnedMessages.size.toString())} • سقف $pinCapLabel)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = activePinned.body.replace('\n', ' '),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onToggleChatPinMessage(activePinned) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "برداشتن سنجاق این پیام",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            ConversationImeAutoScrollEffect(
                listState = listState,
                fallbackAddress = fallbackAddress,
                messageCount = messages.size,
                hasPerformedInitialScroll = hasPerformedInitialScroll,
                hasTargetOrHighlight = targetMessageId != null || highlightedMessageId != null
            )
            val maxBubbleWidth = (maxWidth * 0.84f).coerceIn(220.dp, 540.dp)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = messages,
                    key = { _, sms -> sms.id },
                    contentType = { _, sms -> if (sms.isOutgoing) "out_msg" else "in_msg" }
                ) { idx, sms ->
                    val prevTs = if (idx > 0) messages[idx - 1].timestamp else Long.MIN_VALUE
                    val showDayHeader = idx == 0 || !com.example.ui.components.isSameLocalDay(sms.timestamp, prevTs)
                    val dayHeader = remember(sms.timestamp, showDayHeader) {
                        if (showDayHeader) formatDayHeaderFa(sms.timestamp) else ""
                    }
                    val isUnreadAnchor = unreadAnchorMessageId != null && sms.id == unreadAnchorMessageId
                    val isHighlighted = sms.id == highlightedMessageId

                    ConversationMessageItem(
                        sms = sms,
                        dayHeader = dayHeader,
                        showDayHeader = showDayHeader,
                        showUnreadDivider = isUnreadAnchor,
                        isHighlighted = isHighlighted,
                        maxBubbleWidth = maxBubbleWidth,
                        onCopyText = onCopyText,
                        onCopyOtp = onCopyOtp,
                        onCopyFeedback = onCopyFeedback,
                        onForwardMessage = onForwardMessage,
                        onInspectMessage = onInspectMessage,
                        onEditMessageNote = onEditMessageNote,
                        onToggleChatPinMessage = onToggleChatPinMessage,
                        onMoveOrReportMessage = onMoveOrReportMessage,
                        onDeleteSingleMessage = onDeleteSingleMessage
                    )
                }
            }

            if (showScrollToLatest) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (messages.isNotEmpty()) {
                                listState.animateScrollToItem(messages.lastIndex)
                            }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "رفتن به آخرین پیام")
                }
            }
        }

        ConversationComposerSection(
            fallbackAddress = fallbackAddress,
            rawAddress = rawAddress,
            safeTitle = safeTitle,
            draftText = draftText,
            isSending = isSending,
            hasSendPermission = hasSendPermission,
            canDialOrReply = canDialOrReply,
            confirmBeforeSend = confirmBeforeSend,
            availableSims = availableSims,
            effectiveSimSlot = effectiveSimSlot,
            effectiveSimLabel = effectiveSimLabel,
            pendingScheduledSms = pendingScheduledSms,
            quickReplies = quickReplies,
            onOpenQuickRepliesManager = onOpenQuickRepliesManager,
            onSelectSenderSim = onSelectSenderSim,
            onDraftChange = onDraftChange,
            onRequestPermissions = onRequestPermissions,
            onSendReply = onSendReply,
            onScheduleReply = onScheduleReply,
            onCancelScheduledSms = onCancelScheduledSms,
            onSendScheduledSmsNow = onSendScheduledSmsNow
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationMessageItem(
    sms: SmsEntity,
    dayHeader: String,
    showDayHeader: Boolean,
    showUnreadDivider: Boolean,
    isHighlighted: Boolean,
    maxBubbleWidth: Dp,
    onCopyText: (String) -> Unit,
    onCopyOtp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onForwardMessage: (String) -> Unit,
    onInspectMessage: (SmsEntity) -> Unit,
    onEditMessageNote: (SmsEntity) -> Unit,
    onToggleChatPinMessage: (SmsEntity) -> Unit,
    onMoveOrReportMessage: (SmsEntity) -> Unit,
    onDeleteSingleMessage: (SmsEntity) -> Unit
) {
    val ext = LocalExtendedColors.current
    val formattedTime = remember(sms.id, sms.timestamp, sms.deliveryStatus) {
        buildString {
            append(formatFullDateTimeFa(sms.timestamp))
            if (sms.isOutgoing && sms.deliveryStatus.isNotBlank()) {
                append(" • ${sms.deliveryStatus}")
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDayHeader) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = dayHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (showUnreadDivider) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("conversation_unread_divider"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "پیام‌های خوانده‌نشده",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                )
            }
        }

        val isOut = sms.isOutgoing
        val bubbleStyle = LocalUiAppearance.current.chatBubbleStyle
        var showBubbleMenu by remember(sms.id) { mutableStateOf(false) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isOut) Arrangement.End else Arrangement.Start
        ) {
            Box {
                val isMinimalOutline = bubbleStyle == ChatBubbleStyle.MINIMAL_OUTLINE
                val bubbleShape = when (bubbleStyle) {
                    ChatBubbleStyle.MODERN -> RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (isOut) 20.dp else 4.dp,
                        bottomEnd = if (isOut) 4.dp else 20.dp
                    )
                    ChatBubbleStyle.SOFT_PILL -> RoundedCornerShape(24.dp)
                    ChatBubbleStyle.CLASSIC_FLAT -> RoundedCornerShape(10.dp)
                    ChatBubbleStyle.MINIMAL_OUTLINE -> RoundedCornerShape(16.dp)
                }
                val bubbleColor = when {
                    isOut && isMinimalOutline -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                    isOut -> MaterialTheme.colorScheme.primary
                    isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    !sms.isRead -> ext.unreadCardBg
                    isMinimalOutline -> Color.Transparent
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                }
                val bubbleBorder = when {
                    isHighlighted -> BorderStroke(2.2.dp, MaterialTheme.colorScheme.primary)
                    sms.hasNote -> BorderStroke(1.3.dp, ext.noteBorder)
                    sms.isSuspicious && !isOut -> BorderStroke(1.3.dp, ext.scamBorder)
                    sms.isChatPinned && !isOut -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                    isOut && isMinimalOutline -> BorderStroke(1.3.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                    isOut -> null
                    !sms.isRead -> BorderStroke(1.dp, ext.unreadCardBorder)
                    isMinimalOutline -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
                    else -> BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
                val outPrimaryContentColor = if (isMinimalOutline) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimary
                }
                val outSecondaryContentColor = if (isMinimalOutline) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                }

                Surface(
                    shape = bubbleShape,
                    color = bubbleColor,
                    border = bubbleBorder,
                    tonalElevation = if (isOut || isMinimalOutline) 0.dp else 1.dp,
                    modifier = Modifier
                        .widthIn(max = maxBubbleWidth)
                        .combinedClickable(
                            onClick = { showBubbleMenu = true },
                            onLongClick = { showBubbleMenu = true }
                        )
                ) {
                    Column(modifier = Modifier.padding(13.dp)) {
                        val bubbleSimLabel = remember(sms.simSlot, sms.carrierNameFa) {
                            formatSimCarrierPillLabel(sms.simSlot, sms.carrierNameFa)
                        }
                        if (!isOut && (sms.isUrgent || sms.bankNameFa != null || sms.billTypeFa != null || sms.isChatPinned || bubbleSimLabel != null)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 6.dp)
                            ) {
                                if (sms.isUrgent) {
                                    UrgentBadgePill()
                                }
                                sms.bankNameFa?.let { bank ->
                                    Surface(shape = RoundedCornerShape(6.dp), color = ext.bankChipBg) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = ext.onBankChip, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(bank, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ext.onBankChip)
                                        }
                                    }
                                }
                                sms.billTypeFa?.let { bill ->
                                    Surface(shape = RoundedCornerShape(6.dp), color = ext.billChipBg) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = ext.onBillChip, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(bill, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ext.onBillChip)
                                        }
                                    }
                                }
                                if (bubbleSimLabel != null) {
                                    SimCarrierBadgePill(label = bubbleSimLabel)
                                }
                                if (sms.isChatPinned) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = "سنجاق‌شده در گفتگو",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        } else if (isOut && bubbleSimLabel != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 5.dp)
                            ) {
                                SimCarrierBadgePill(label = bubbleSimLabel)
                            }
                        }

                        if (sms.isSuspicious && !sms.scamWarningFa.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ext.scamBg,
                                border = BorderStroke(0.6.dp, ext.scamBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.onScam, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = sms.scamWarningFa,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.onScam
                                    )
                                }
                            }
                        }

                        MmsAttachmentPreviewCard(
                            sms = sms,
                            isOutgoing = isOut,
                            onCopyFeedback = onCopyFeedback
                        )

                        RichSmsMessageContent(
                            text = sms.body,
                            textColor = if (isOut) outPrimaryContentColor else MaterialTheme.colorScheme.onSurface,
                            isOutgoing = isOut,
                            onCopyFeedback = onCopyFeedback,
                            enableTextSelection = false,
                            isContact = sms.isContact
                        )

                        if (!isOut && sms.extractedOtp != null) {
                            val displayOtp = remember(sms.body, sms.extractedOtp) {
                                SecurityLockHelper.resolveOtpInOriginalScript(sms.body, sms.extractedOtp)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            AssistChip(
                                onClick = { onCopyOtp(displayOtp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_otp),
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = { Text("کد \u2066$displayOtp\u2069") }
                            )
                        }

                        if (!sms.noteText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val noteTag = sms.noteTagEnum
                            val tagAccent = noteTag?.let { noteTagAccentColor(it) } ?: ext.noteAccent
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (noteTag != null) tagAccent.copy(alpha = 0.14f) else ext.noteBg,
                                border = BorderStroke(0.8.dp, if (noteTag != null) tagAccent.copy(alpha = 0.6f) else ext.noteBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditMessageNote(sms) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.StickyNote2,
                                        contentDescription = "یادداشت پیامک",
                                        tint = tagAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    if (noteTag != null) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = tagAccent.copy(alpha = 0.22f)
                                        ) {
                                            Text(
                                                text = noteTag.titleFa,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tagAccent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(5.dp))
                                    }
                                    Text(
                                        text = "یادداشت: ${sms.noteText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (noteTag != null) MaterialTheme.colorScheme.onSurface else ext.onNote
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (sms.isChatPinned && isOut) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = "سنجاق‌شده",
                                        tint = outPrimaryContentColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                if (sms.hasNote) {
                                    Icon(
                                        imageVector = Icons.Filled.StickyNote2,
                                        contentDescription = "دارای یادداشت",
                                        tint = if (isOut) outPrimaryContentColor else ext.noteAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = formattedTime,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOut) {
                                        outSecondaryContentColor
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            IconButton(
                                onClick = { showBubbleMenu = true },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "گزینه‌های پیامک",
                                    tint = if (isOut) {
                                        outSecondaryContentColor
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                DropdownMenu(
                    expanded = showBubbleMenu,
                    onDismissRequest = { showBubbleMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (sms.hasNote) "ویرایش یا حذف یادداشت" else "افزودن یادداشت شخصی") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.StickyNote2,
                                contentDescription = null,
                                tint = ext.noteAccent
                            )
                        },
                        onClick = {
                            showBubbleMenu = false
                            onEditMessageNote(sms)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (sms.isChatPinned) "برداشتن سنجاق از گفتگو" else "سنجاق در بالای گفتگو") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (sms.isChatPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        onClick = {
                            showBubbleMenu = false
                            onToggleChatPinMessage(sms)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("کپی کل متن پیامک") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = {
                            showBubbleMenu = false
                            onCopyText(sms.body)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("ارسال به دیگری (Forward)") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null) },
                        onClick = {
                            showBubbleMenu = false
                            onForwardMessage(sms.body)
                        }
                    )
                    if (!isOut) {
                        DropdownMenuItem(
                            text = { Text("جزئیات تشخیص و هوش مصنوعی") },
                            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                            onClick = {
                                showBubbleMenu = false
                                onInspectMessage(sms)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("تغییر دسته‌بندی / گزارش تبلیغ") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Report,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showBubbleMenu = false
                                onMoveOrReportMessage(sms)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("انتقال به سطل زباله", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showBubbleMenu = false
                            onDeleteSingleMessage(sms)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationComposerSection(
    fallbackAddress: String,
    rawAddress: String,
    safeTitle: String,
    draftText: String,
    isSending: Boolean,
    hasSendPermission: Boolean,
    canDialOrReply: Boolean,
    confirmBeforeSend: Boolean,
    availableSims: List<SimSlotInfo>,
    effectiveSimSlot: Int,
    effectiveSimLabel: String,
    pendingScheduledSms: List<ScheduledSmsEntity>,
    quickReplies: List<QuickReplyItem>,
    onOpenQuickRepliesManager: () -> Unit,
    onSelectSenderSim: (Int) -> Unit,
    onDraftChange: (String) -> Unit,
    onRequestPermissions: () -> Unit,
    onSendReply: (destination: String, body: String, simSlotOverride: Int?) -> Unit,
    onScheduleReply: (destination: String, body: String, simSlotOverride: Int?, scheduledAtMillis: Long) -> Unit,
    onCancelScheduledSms: (Long) -> Unit,
    onSendScheduledSmsNow: (Long) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var localDraft by remember(fallbackAddress) { mutableStateOf(draftText) }
    var prevParentDraft by remember(fallbackAddress) { mutableStateOf(draftText) }
    val currentLocalDraft by rememberUpdatedState(localDraft)
    val currentOnDraftChange by rememberUpdatedState(onDraftChange)

    LaunchedEffect(draftText) {
        if (draftText != prevParentDraft) {
            val wasClearedExternally = draftText.isEmpty() && prevParentDraft.isNotEmpty()
            prevParentDraft = draftText
            if (wasClearedExternally) {
                localDraft = ""
            }
        }
    }

    LaunchedEffect(localDraft) {
        if (localDraft != prevParentDraft) {
            delay(180)
            if (localDraft != prevParentDraft) {
                prevParentDraft = localDraft
                currentOnDraftChange(localDraft)
            }
        }
    }

    DisposableEffect(fallbackAddress) {
        onDispose {
            if (currentLocalDraft != prevParentDraft) {
                currentOnDraftChange(currentLocalDraft)
            }
        }
    }

    fun flushDraftNow() {
        if (localDraft != prevParentDraft) {
            prevParentDraft = localDraft
            currentOnDraftChange(localDraft)
        }
    }

    var showConfirmSendDialog by remember { mutableStateOf(false) }
    var showAskSimDialog by remember { mutableStateOf(false) }
    var askSimForSchedule by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var pendingConfirmedSimSlot by remember { mutableStateOf<Int?>(null) }
    var pendingScheduleSimSlot by remember { mutableStateOf<Int?>(null) }
    var showSimPickerMenu by remember { mutableStateOf(false) }
    var showQuickRepliesSheet by remember { mutableStateOf(false) }

    fun appendQuickReplyLines(lines: List<String>) {
        val cleanLines = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanLines.isEmpty()) return
        val combined = cleanLines.joinToString("\n")
        val next = if (localDraft.isBlank()) combined else "${localDraft.trimEnd()}\n$combined"
        localDraft = next
        prevParentDraft = next
        currentOnDraftChange(next)
    }

    fun triggerScheduleFlow() {
        if (!hasSendPermission) {
            onRequestPermissions()
        } else if (localDraft.isNotBlank() && !isSending) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (effectiveSimSlot == SimCardHelper.SIM_SLOT_ASK_EVERY_TIME) {
                askSimForSchedule = true
                showAskSimDialog = true
            } else {
                pendingScheduleSimSlot = effectiveSimSlot
                showScheduleDialog = true
            }
        }
    }

    if (showAskSimDialog) {
        AskSimSlotDialog(
            availableSims = availableSims,
            onSelectSlot = { chosenSlot ->
                showAskSimDialog = false
                if (askSimForSchedule) {
                    askSimForSchedule = false
                    pendingScheduleSimSlot = chosenSlot
                    showScheduleDialog = true
                } else if (confirmBeforeSend) {
                    pendingConfirmedSimSlot = chosenSlot
                    showConfirmSendDialog = true
                } else {
                    flushDraftNow()
                    onSendReply(rawAddress, localDraft, chosenSlot)
                }
            },
            onDismiss = {
                showAskSimDialog = false
                askSimForSchedule = false
            }
        )
    }

    if (showScheduleDialog) {
        val slotToSchedule = pendingScheduleSimSlot ?: effectiveSimSlot
        val simLabel = SimCardHelper.carrierOrSlotLabel(availableSims, slotToSchedule)
        ScheduleSmsDialog(
            recipientSummary = safeTitle,
            messagePreview = localDraft,
            simLabel = simLabel,
            onConfirmSchedule = { scheduledAtMillis ->
                showScheduleDialog = false
                pendingScheduleSimSlot = null
                flushDraftNow()
                onScheduleReply(rawAddress, localDraft, slotToSchedule, scheduledAtMillis)
            },
            onDismiss = {
                showScheduleDialog = false
                pendingScheduleSimSlot = null
            }
        )
    }

    if (showConfirmSendDialog) {
        val slotToSend = pendingConfirmedSimSlot ?: effectiveSimSlot
        val simLabel = SimCardHelper.carrierOrSlotLabel(availableSims, slotToSend)
        AlertDialog(
            onDismissRequest = {
                showConfirmSendDialog = false
                pendingConfirmedSimSlot = null
            },
            title = { Text("تأیید ارسال پیامک") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "گیرنده: $safeTitle (${IranianEntityMetadata.formatSenderForRtl(rawAddress)}) • $simLabel",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = localDraft,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmSendDialog = false
                        val finalSlot = pendingConfirmedSimSlot ?: effectiveSimSlot
                        pendingConfirmedSimSlot = null
                        flushDraftNow()
                        onSendReply(rawAddress, localDraft, finalSlot)
                    }
                ) {
                    Text("ارسال شود")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConfirmSendDialog = false
                        pendingConfirmedSimSlot = null
                    }
                ) {
                    Text("بازبینی")
                }
            }
        )
    }

    if (showQuickRepliesSheet) {
        QuickRepliesPickerSheet(
            quickReplies = quickReplies,
            onDismiss = { showQuickRepliesSheet = false },
            onInsertLines = { lines ->
                appendQuickReplyLines(lines)
                showQuickRepliesSheet = false
            },
            onOpenManager = {
                showQuickRepliesSheet = false
                onOpenQuickRepliesManager()
            }
        )
    }

    // Sleek Bottom SMS Composer Bar (Always visible above keyboard) + Scheduled Strip + Dual-SIM selector
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            AnimatedVisibility(visible = pendingScheduledSms.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    pendingScheduledSms.take(2).forEach { scheduled ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("conversation_scheduled_strip_${scheduled.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ScheduleSend,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ارسال زمان‌دار: ${IranianEntityMetadata.formatJalaliDateTimeFa(scheduled.scheduledAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = scheduled.body.replace('\n', ' '),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { onSendScheduledSmsNow(scheduled.id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("ارسال الان", style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(
                                    onClick = { onCancelScheduledSms(scheduled.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "لغو ارسال زمان‌بندی‌شده",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!hasSendPermission) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clickable(onClick = onRequestPermissions)
                ) {
                    Text(
                        text = "برای ارسال پاسخ، اینجا بزنید تا مجوز ارسال پیامک فعال شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (canDialOrReply) {
                val previewReplies = remember(quickReplies) { quickReplies.take(3) }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    if (quickReplies.isNotEmpty()) {
                        item(key = "quick_replies_more_btn") {
                            AssistChip(
                                onClick = { showQuickRepliesSheet = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                        contentDescription = stringResource(R.string.cd_quick_replies_more),
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (quickReplies.size > 3) {
                                            "بیشتر (${toPersianDigits(quickReplies.size.toString())})"
                                        } else {
                                            "بیشتر"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier.testTag("conversation_quick_replies_more_button")
                            )
                        }
                        items(previewReplies, key = { it.id }) { quick ->
                            SuggestionChip(
                                onClick = { appendQuickReplyLines(listOf(quick.text)) },
                                label = {
                                    Text(
                                        text = quick.text,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    } else {
                        item(key = "quick_replies_manage_btn") {
                            AssistChip(
                                onClick = onOpenQuickRepliesManager,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "افزودن پاسخ سریع",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = localDraft,
                    onValueChange = { localDraft = it },
                    placeholder = { Text("پاسخ پیامکی بنویسید...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("conversation_reply_input")
                )

                if (localDraft.isNotBlank() && !isSending) {
                    IconButton(
                        onClick = { triggerScheduleFlow() },
                        modifier = Modifier
                            .size(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("conversation_schedule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = stringResource(R.string.cd_schedule_sms),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                val canSendOrSchedule = (localDraft.isNotBlank() && !isSending) || !hasSendPermission
                Surface(
                    shape = CircleShape,
                    color = if (localDraft.isNotBlank() && !isSending) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(50.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .combinedClickable(
                            enabled = canSendOrSchedule,
                            onClick = {
                                if (!hasSendPermission) {
                                    onRequestPermissions()
                                } else if (localDraft.isNotBlank() && !isSending) {
                                    if (effectiveSimSlot == SimCardHelper.SIM_SLOT_ASK_EVERY_TIME) {
                                        askSimForSchedule = false
                                        showAskSimDialog = true
                                    } else if (confirmBeforeSend) {
                                        pendingConfirmedSimSlot = effectiveSimSlot
                                        showConfirmSendDialog = true
                                    } else {
                                        flushDraftNow()
                                        onSendReply(rawAddress, localDraft, effectiveSimSlot)
                                    }
                                }
                            },
                            onLongClick = { triggerScheduleFlow() }
                        )
                        .testTag("conversation_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_sms),
                                tint = if (localDraft.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val counterLabel = remember(localDraft) { computeSmsCounterLabel(localDraft) }
                Text(
                    text = if (localDraft.isNotBlank()) {
                        "$counterLabel • لمس طولانی ارسال = زمان‌دار"
                    } else {
                        counterLabel
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )

                Box {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .widthIn(max = 180.dp)
                            .clickable { showSimPickerMenu = true }
                            .testTag("conversation_sim_picker")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SimCard,
                                contentDescription = "انتخاب سیم‌کارت ارسال",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "ارسال با: $effectiveSimLabel",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSimPickerMenu,
                        onDismissRequest = { showSimPickerMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("هر بار پرسیده شود") },
                            leadingIcon = { Icon(Icons.Filled.SimCard, contentDescription = null) },
                            onClick = {
                                showSimPickerMenu = false
                                onSelectSenderSim(SimCardHelper.SIM_SLOT_ASK_EVERY_TIME)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("پیش‌فرض گوشی") },
                            leadingIcon = { Icon(Icons.Filled.SimCard, contentDescription = null) },
                            onClick = {
                                showSimPickerMenu = false
                                onSelectSenderSim(SimCardHelper.SIM_SLOT_SYSTEM_DEFAULT)
                            }
                        )
                        val simsToShow = if (availableSims.isNotEmpty()) availableSims else listOf(
                            SimSlotInfo(1, null, "سیم‌کارت ۱", ""),
                            SimSlotInfo(2, null, "سیم‌کارت ۲", "")
                        )
                        simsToShow.forEach { sim ->
                            DropdownMenuItem(
                                text = { Text(sim.displayLabelFa) },
                                leadingIcon = { Icon(Icons.Filled.SimCard, contentDescription = null) },
                                onClick = {
                                    showSimPickerMenu = false
                                    onSelectSenderSim(sim.slotNumber)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickRepliesPickerSheet(
    quickReplies: List<QuickReplyItem>,
    onDismiss: () -> Unit,
    onInsertLines: (List<String>) -> Unit,
    onOpenManager: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedIdsInOrder = remember(quickReplies) { mutableStateListOf<String>() }
    var selectedCategory by remember { mutableStateOf<QuickReplyCategory?>(null) }

    val filteredReplies = remember(quickReplies, selectedCategory) {
        if (selectedCategory == null) quickReplies
        else quickReplies.filter { it.category == selectedCategory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پاسخ‌های سریع و آماده",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "انتخاب تکی با + یا انتخاب چندتایی برای درج زیر هم به ترتیب",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onOpenManager,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("مدیریت پاسخ‌ها")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "qr_cat_all") {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("همه (${toPersianDigits(quickReplies.size.toString())})") }
                    )
                }
                items(QuickReplyCategory.entries, key = { "qr_cat_${it.name}" }) { cat ->
                    val count = quickReplies.count { it.category == cat }
                    if (count > 0) {
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = if (selectedCategory == cat) null else cat
                            },
                            label = { Text("${cat.titleFa} (${toPersianDigits(count.toString())})") }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredReplies, key = { _, item -> item.id }) { index, item ->
                    val selectionOrder = selectedIdsInOrder.indexOf(item.id)
                    val isSelected = selectionOrder >= 0
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (isSelected) BorderStroke(1.3.dp, MaterialTheme.colorScheme.primary)
                        else BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (isSelected) {
                                    selectedIdsInOrder.remove(item.id)
                                } else {
                                    selectedIdsInOrder.add(item.id)
                                }
                            }
                            .testTag("quick_reply_sheet_item_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Text(
                                        text = toPersianDigits((selectionOrder + 1).toString()),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text(
                                        text = toPersianDigits((index + 1).toString()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.category.titleFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            IconButton(
                                onClick = { onInsertLines(listOf(item.text)) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quick_reply_single_insert_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "درج فوری این مورد",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))

            if (selectedIdsInOrder.isNotEmpty()) {
                val replyById = remember(quickReplies) { quickReplies.associateBy { it.id } }
                val orderedPreview = selectedIdsInOrder.mapNotNull { replyById[it]?.text }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "پیش‌نمایش ترتیب درج (${toPersianDigits(orderedPreview.size.toString())} خط):",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = orderedPreview.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedIdsInOrder.clear() },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("پاک کردن انتخاب")
                    }
                    Button(
                        onClick = { onInsertLines(orderedPreview) },
                        modifier = Modifier
                            .weight(1.4f)
                            .minimumInteractiveComponentSize()
                            .testTag("quick_replies_confirm_batch_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("افزودن به پیام (${toPersianDigits(orderedPreview.size.toString())})")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "برای انتخاب دسته‌ای روی گزینه‌ها بزنید یا با + تکی درج کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConversationImeAutoScrollEffect(
    listState: androidx.compose.foundation.lazy.LazyListState,
    fallbackAddress: String,
    messageCount: Int,
    hasPerformedInitialScroll: Boolean,
    hasTargetOrHighlight: Boolean
) {
    val imeVisible = WindowInsets.isImeVisible
    var lastImeVisible by remember(fallbackAddress) { mutableStateOf(imeVisible) }
    val currentMessageCount by rememberUpdatedState(messageCount)
    val currentInitialDone by rememberUpdatedState(hasPerformedInitialScroll)
    val currentHasTargetOrHighlight by rememberUpdatedState(hasTargetOrHighlight)

    LaunchedEffect(fallbackAddress, imeVisible) {
        val imeOpened = imeVisible && !lastImeVisible
        lastImeVisible = imeVisible
        if (!imeOpened || !currentInitialDone || currentHasTargetOrHighlight) return@LaunchedEffect
        val total = currentMessageCount
        if (total <= 0) return@LaunchedEffect
        val isNearBottom = !listState.canScrollForward ||
            (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= total - 3
        if (isNearBottom) {
            listState.animateScrollToItem(total - 1)
        }
    }
}
