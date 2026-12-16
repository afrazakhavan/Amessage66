package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.model.SmsCategory
import com.example.data.model.SmsThreadSummary
import com.example.domain.classifier.IranianEntityMetadata
import com.example.ui.components.BlockedAdCard
import com.example.ui.components.BlockedAdThreadCard
import com.example.ui.components.PaginationFooter
import com.example.ui.components.RestoreCategoryPickerDialog
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalUiAppearance
import com.example.ui.viewmodel.DashboardStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockedAdsScreen(
    blockedThreads: List<SmsThreadSummary>,
    activeBlockedSender: String?,
    activeBlockedMessages: List<SmsEntity>,
    hasMore: Boolean,
    stats: DashboardStats,
    searchQuery: String,
    selectedBlockedSenders: Set<String>,
    selectedBlockedIds: Set<String>,
    onSearchChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onLoadAllForJumpToBottom: () -> Unit,
    onOpenBlockedSender: (String) -> Unit,
    onCloseBlockedSender: () -> Unit,
    onMessageClick: (SmsEntity) -> Unit,
    onToggleSelectSender: (String) -> Unit,
    onSelectAllSenders: () -> Unit,
    onClearSenderSelection: () -> Unit,
    onDeleteSelectedSenders: () -> Unit,
    onDeleteSingleSender: (SmsThreadSummary) -> Unit,
    onRestoreSenderToCategory: (SmsThreadSummary, SmsCategory, Boolean) -> Unit,
    onToggleSelectMessage: (String) -> Unit,
    onSelectAllMessages: () -> Unit,
    onClearMessageSelection: () -> Unit,
    onDeleteSelectedMessages: () -> Unit,
    onDeleteSingleMessage: (SmsEntity) -> Unit,
    onRestoreMessageToCategory: (SmsEntity, SmsCategory, Boolean) -> Unit,
    onOpenDrawer: () -> Unit = {},
    onClearAll: () -> Unit,
    settings: UserSettings = UserSettings(),
    onAdAutoDeleteConfigChange: (Boolean, Int) -> Unit = { _, _ -> },
    onRunManualCleanup: () -> Unit = {},
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDetailMode = activeBlockedSender != null
    val isSelectionMode = isVipActive && if (isDetailMode) {
        selectedBlockedIds.isNotEmpty()
    } else {
        selectedBlockedSenders.isNotEmpty()
    }

    var showClearDialog by remember { mutableStateOf(false) }
    var showVipDeleteAllDialog by remember { mutableStateOf(false) }
    var showVipSingleDeleteDialog by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    var showAutoDeleteDialog by remember { mutableStateOf(false) }
    var pendingJumpToBottom by remember { mutableStateOf(false) }
    var restoringSms by remember { mutableStateOf<SmsEntity?>(null) }
    var restoringThread by remember { mutableStateOf<SmsThreadSummary?>(null) }

    val currentHasMore by rememberUpdatedState(hasMore && !isDetailMode)
    val currentVisibleCount by rememberUpdatedState(
        if (isDetailMode) activeBlockedMessages.size else blockedThreads.size
    )

    val threadsListState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val listState = if (isDetailMode) detailListState else threadsListState
    val scope = rememberCoroutineScope()

    val showJumpTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }
    val showJumpBottom by remember(listState) {
        derivedStateOf { currentVisibleCount >= 6 && listState.canScrollForward }
    }

    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            if (!currentHasMore || currentVisibleCount == 0) false
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val totalItems = listState.layoutInfo.totalItemsCount
                totalItems > 0 && lastVisible >= totalItems - 5
            }
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    LaunchedEffect(activeBlockedSender) {
        if (activeBlockedSender != null) {
            detailListState.scrollToItem(0)
        }
    }

    LaunchedEffect(pendingJumpToBottom, blockedThreads.size, activeBlockedMessages.size, listState) {
        if (pendingJumpToBottom && currentVisibleCount > 0) {
            delay(80)
            val targetIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            listState.scrollToItem(targetIdx)
            pendingJumpToBottom = false
        }
    }

    if (isSelectionMode) {
        BackHandler {
            if (isDetailMode) onClearMessageSelection() else onClearSenderSelection()
        }
    } else if (isDetailMode) {
        BackHandler {
            onCloseBlockedSender()
        }
    }

    if (showClearDialog && isVipActive) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("حذف مستقیم همه تبلیغات") },
            text = { Text("تمام پیامک‌های تبلیغاتی قرنطینه به‌طور مستقیم و کامل حذف می‌شوند و به سطل زباله منتقل نخواهند شد.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف کامل") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showVipDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showVipDeleteAllDialog = false },
            icon = {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            title = { Text("حذف مستقیم تبلیغات (ویژه VIP)") },
            text = {
                Text("حذف مستقیم تبلیغات (چه به‌صورت تکی و چه یکجا) فقط برای کاربران اشتراک VIP فعال است. با تهیه اشتراک VIP می‌توانید تبلیغات را به‌صورت تکی، گروهی یا یکجا پاکسازی کنید.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVipDeleteAllDialog = false
                        onOpenSubscription()
                    },
                    modifier = Modifier.testTag("blocked_ads_vip_delete_all_upgrade_button")
                ) {
                    Text("خرید اشتراک VIP")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVipDeleteAllDialog = false }) { Text("بستن") }
            }
        )
    }

    if (showVipSingleDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showVipSingleDeleteDialog = false },
            icon = {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            title = { Text("حذف مستقیم تبلیغ (ویژه VIP)") },
            text = {
                Text("در نسخه رایگان امکان حذف مستقیم تبلیغات (حتی به‌صورت تکی) وجود ندارد. برای حذف مستقیم تبلیغات و دسترسی به پاکسازی کامل، اشتراک VIP تهیه کنید.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVipSingleDeleteDialog = false
                        onOpenSubscription()
                    },
                    modifier = Modifier.testTag("blocked_ads_vip_single_delete_upgrade_button")
                ) {
                    Text("خرید اشتراک VIP")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVipSingleDeleteDialog = false }) { Text("بستن") }
            }
        )
    }

    if (showDeleteSelectedDialog) {
        val count = if (isDetailMode) selectedBlockedIds.size else selectedBlockedSenders.size
        val itemLabel = if (isDetailMode) "پیامک تبلیغاتی" else "سرشماره تبلیغاتی"
        AlertDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            title = { Text("حذف مستقیم موارد انتخاب‌شده") },
            text = { Text("${toPersianDigits(count.toString())} $itemLabel به‌طور مستقیم و کامل حذف شود؟ (به سطل زباله منتقل نمی‌شود)") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSelectedDialog = false
                        if (isDetailMode) onDeleteSelectedMessages() else onDeleteSelectedSenders()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف مستقیم") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showAutoDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showAutoDeleteDialog = false },
            icon = {
                Icon(Icons.Filled.AutoDelete, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            title = { Text("حذف خودکار تبلیغات شناسایی‌شده") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AdAutoDeleteSettingsContent(
                        enabled = settings.adAutoDeleteEnabled,
                        selectedMinutes = settings.adAutoDeleteMinutes,
                        isVipActive = isVipActive,
                        onOpenSubscription = {
                            showAutoDeleteDialog = false
                            onOpenSubscription()
                        },
                        onConfigChange = onAdAutoDeleteConfigChange,
                        onSaved = { showAutoDeleteDialog = false },
                        onRunManualCleanup = {
                            onRunManualCleanup()
                            showAutoDeleteDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAutoDeleteDialog = false },
                    modifier = Modifier.testTag("blocked_ads_auto_delete_done_button")
                ) {
                    Text("بستن")
                }
            }
        )
    }

    restoringSms?.let { targetSms ->
        RestoreCategoryPickerDialog(
            senderTitle = IranianEntityMetadata.formatSenderForRtl(targetSms.displayTitle),
            currentCategory = targetSms.category,
            allowAdSpamOption = false,
            initialWhitelist = false,
            onConfirm = { chosenCategory, addRule, _ ->
                restoringSms = null
                onRestoreMessageToCategory(targetSms, chosenCategory, addRule)
            },
            onDismiss = { restoringSms = null }
        )
    }

    restoringThread?.let { targetThread ->
        RestoreCategoryPickerDialog(
            senderTitle = IranianEntityMetadata.formatSenderForRtl(targetThread.displayTitle),
            currentCategory = SmsCategory.AD_SPAM,
            allowAdSpamOption = false,
            initialWhitelist = true,
            onConfirm = { chosenCategory, addRule, _ ->
                restoringThread = null
                onRestoreSenderToCategory(targetThread, chosenCategory, addRule)
            },
            onDismiss = { restoringThread = null }
        )
    }

    val activeThreadSummary = remember(activeBlockedSender, blockedThreads, activeBlockedMessages) {
        if (activeBlockedSender == null) null
        else blockedThreads.firstOrNull { it.normalizedSender == activeBlockedSender }
            ?: activeBlockedMessages.firstOrNull()?.let { first ->
                SmsThreadSummary(
                    normalizedSender = first.normalizedSender,
                    displayTitle = first.displayTitle,
                    senderAddress = first.sender,
                    isContact = first.isContact,
                    latestBody = first.body,
                    latestTimestamp = first.timestamp,
                    messageCount = activeBlockedMessages.size,
                    unreadCount = 0,
                    category = SmsCategory.AD_SPAM,
                    extractedOtp = null,
                    isLatestOutgoing = false,
                    isPinned = false,
                    primarySimSlot = first.simSlot,
                    primaryCarrierNameFa = first.carrierNameFa,
                    allMessageIds = activeBlockedMessages.map { it.id }
                )
            }
    }

    val appearance = LocalUiAppearance.current
    Column(modifier = modifier.fillMaxSize()) {
        // Fixed Top Header (remains pinned while scrolling)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
        ) {
            if (isSelectionMode) {
                val selectedCount = if (isDetailMode) selectedBlockedIds.size else selectedBlockedSenders.size
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (isDetailMode) onClearMessageSelection() else onClearSenderSelection()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "لغو انتخاب")
                            }
                            Text(
                                text = "${toPersianDigits(selectedCount.toString())} مورد انتخاب‌شده",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (isDetailMode) onSelectAllMessages() else onSelectAllSenders()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = "انتخاب همه")
                            }
                            IconButton(
                                onClick = { showDeleteSelectedDialog = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "حذف انتخاب‌شده‌ها",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else if (isDetailMode && activeBlockedSender != null) {
                val title = activeThreadSummary?.displayTitle ?: activeBlockedSender
                val safeTitle = IranianEntityMetadata.formatSenderForRtl(title)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCloseBlockedSender,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("blocked_sender_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "بازگشت به فهرست سرشماره‌ها",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = safeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${toPersianDigits(activeBlockedMessages.size.toString())} پیامک تبلیغاتی از این سرشماره",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeBlockedMessages.isNotEmpty()) {
                            activeThreadSummary?.let { summary ->
                                IconButton(
                                    onClick = { restoringThread = summary },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Restore,
                                        contentDescription = "انتقال همه پیام‌های این سرشماره",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            if (isVipActive) {
                                IconButton(
                                    onClick = onSelectAllMessages,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckBox,
                                        contentDescription = stringResource(R.string.cd_select_mode),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("blocked_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "باز کردن منو",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${toPersianDigits(stats.blockedAdsCount.toString())} تبلیغ مسدود",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${toPersianDigits(stats.blockedThreadsCount.toString())} سرشماره")
                                    if (settings.adAutoDeleteEnabled) {
                                        append(" • حذف خودکار: ${UserPreferencesRepository.formatAdAutoDeleteDurationFa(settings.adAutoDeleteMinutes)}")
                                    } else {
                                        append(" • ${toPersianDigits(stats.blockPercentage.toString())}٪ قرنطینه")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { showAutoDeleteDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("blocked_ads_auto_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoDelete,
                                contentDescription = "تنظیمات حذف خودکار تبلیغات",
                                tint = if (settings.adAutoDeleteEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        }
                        if (blockedThreads.isNotEmpty()) {
                            if (isVipActive) {
                                IconButton(
                                    onClick = onSelectAllSenders,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckBox,
                                        contentDescription = stringResource(R.string.cd_select_mode),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (isVipActive) showClearDialog = true else showVipDeleteAllDialog = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_blocked_ads_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteSweep,
                                        contentDescription = if (isVipActive) "حذف همه تبلیغات" else "حذف همه تبلیغات (ویژه VIP)",
                                        tint = if (isVipActive) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.45f)
                                        }
                                    )
                                    if (!isVipActive) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val currentOnToggleSelectSender by rememberUpdatedState(onToggleSelectSender)
        val currentOnOpenBlockedSender by rememberUpdatedState(onOpenBlockedSender)
        val currentOnDeleteSingleSender by rememberUpdatedState(onDeleteSingleSender)
        val currentOnToggleSelectMessage by rememberUpdatedState(onToggleSelectMessage)
        val currentOnMessageClick by rememberUpdatedState(onMessageClick)
        val currentOnDeleteSingleMessage by rememberUpdatedState(onDeleteSingleMessage)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
            ) {

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            if (isDetailMode) "جستجو در پیام‌های این سرشماره..."
                            else "جستجو در سرشماره و متن تبلیغات..."
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search))
                    },
                    trailingIcon = {
                        androidx.compose.animation.AnimatedVisibility(visible = searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.cd_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocked_search_input")
                )
            }

            if (!isVipActive) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("blocked_ads_vip_lock_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "امکانات بخش تبلیغات با خرید اشتراک VIP",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            val adsVipPerks = listOf(
                                "قرنطینه کاملاً بی‌صدا: تبلیغات بدون زنگ، لرزش و اعلان از صندوق اصلی جدا می‌شوند.",
                                "حذف مستقیم تبلیغات (تکی و یکجا): امکان پاکسازی پیام‌ها یا کل سرشماره‌های تبلیغاتی.",
                                "حذف خودکار زمان‌بندی‌شده: پاکسازی خودکار پیام‌های تبلیغاتی قدیمی در بازه انتخابی شما.",
                                "انتخاب چندتایی سرشماره‌ها و پیام‌ها: حذف یا بازگردانی دسته‌جمعی چند سرشماره هم‌زمان.",
                                "به‌روزرسانی ابری ضداسپم: شناسایی دقیق‌تر سرشماره‌های مزاحم جدید از دیتابیس ابری."
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                adsVipPerks.forEach { perk ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(14.dp)
                                        )
                                        Text(
                                            text = perk,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.94f)
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = onOpenSubscription,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("blocked_ads_upgrade_vip_button")
                            ) {
                                Text("خرید و فعال‌سازی اشتراک VIP", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (!isDetailMode) {
                if (blockedThreads.isEmpty()) {
                    item {
                        EmptyBlockedSurface(
                            title = if (searchQuery.isNotBlank()) "سرشماره تبلیغاتی با این عبارت یافت نشد"
                            else "قرنطینه تبلیغات خالی است"
                        )
                    }
                } else {
                    items(
                        items = blockedThreads,
                        key = { it.normalizedSender },
                        contentType = { "blocked_thread" }
                    ) { thread ->
                        val isSelected = isVipActive && (thread.normalizedSender in selectedBlockedSenders)
                        val onRowClick = remember(thread.normalizedSender, isSelectionMode) {
                            {
                                if (isSelectionMode) currentOnToggleSelectSender(thread.normalizedSender)
                                else currentOnOpenBlockedSender(thread.normalizedSender)
                            }
                        }
                        val onRowToggleSelect = remember(thread.normalizedSender) {
                            { currentOnToggleSelectSender(thread.normalizedSender) }
                        }
                        val onRowRestore = remember(thread) { { restoringThread = thread } }
                        val onRowDelete = remember(thread, isVipActive) {
                            {
                                if (isVipActive) currentOnDeleteSingleSender(thread)
                                else showVipSingleDeleteDialog = true
                            }
                        }
                        BlockedAdThreadCard(
                            thread = thread,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onClick = onRowClick,
                            onLongClick = onRowToggleSelect,
                            onToggleSelectAvatar = onRowToggleSelect,
                            onQuickRestore = onRowRestore,
                            onDeleteThread = onRowDelete,
                            canDelete = isVipActive
                        )
                    }

                    item {
                        PaginationFooter(
                            loadedCount = blockedThreads.size,
                            hasMore = hasMore,
                            onLoadMore = onLoadMore
                        )
                    }
                }
            } else {
                if (activeBlockedMessages.isEmpty()) {
                    item {
                        EmptyBlockedSurface(title = "پیامک تبلیغاتی در این سرشماره باقی نمانده است")
                    }
                } else {
                    items(
                        items = activeBlockedMessages,
                        key = { it.id },
                        contentType = { "blocked_ad" }
                    ) { sms ->
                        val isSelected = isVipActive && (sms.id in selectedBlockedIds)
                        val onMsgClick = remember(sms, isSelectionMode) {
                            {
                                if (isSelectionMode) currentOnToggleSelectMessage(sms.id)
                                else currentOnMessageClick(sms)
                            }
                        }
                        val onMsgToggleSelect = remember(sms.id) {
                            { currentOnToggleSelectMessage(sms.id) }
                        }
                        val onMsgRestore = remember(sms) { { restoringSms = sms } }
                        val onMsgDelete = remember(sms, isVipActive) {
                            {
                                if (isVipActive) currentOnDeleteSingleMessage(sms)
                                else showVipSingleDeleteDialog = true
                            }
                        }
                        BlockedAdCard(
                            sms = sms,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onClick = onMsgClick,
                            onLongClick = onMsgToggleSelect,
                            onToggleSelectAvatar = onMsgToggleSelect,
                            onQuickRestore = onMsgRestore,
                            onDeleteSingle = onMsgDelete,
                            canDelete = isVipActive
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        if (showJumpTop || showJumpBottom) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showJumpTop) {
                    SmallFloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "پرش به اول صفحه")
                    }
                }
                if (showJumpBottom) {
                    SmallFloatingActionButton(
                        onClick = {
                            if (!isDetailMode) {
                                onLoadAllForJumpToBottom()
                            }
                            pendingJumpToBottom = true
                        },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "پرش به انتهای صفحه")
                    }
                }
            }
        }
    }
}
}

@Composable
private fun EmptyBlockedSurface(title: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "هر پیامک تبلیغاتی جدیدی به محض دریافت بدون هیچ صدا و اعلانی به اینجا منتقل می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
