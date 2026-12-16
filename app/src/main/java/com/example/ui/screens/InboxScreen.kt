package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SmsEntity
import com.example.data.model.InboxDateFilter
import com.example.data.model.InboxFilterTab
import com.example.data.model.MoveThreadTarget
import com.example.data.model.SmsSortOrder
import com.example.data.model.SmsThreadSummary
import com.example.domain.classifier.IranianEntityMetadata
import com.example.ui.components.AnimatedSyncProgressCard
import com.example.ui.components.CategoryMessageCard
import com.example.ui.components.MoveSenderTabDialog
import com.example.ui.components.PaginationFooter
import com.example.ui.components.ThreadSummaryCard
import com.example.ui.components.UrgentBadgePill
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalUiAppearance
import com.example.ui.viewmodel.DashboardStats
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.navigationBarsPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    threads: List<SmsThreadSummary>,
    categoryMessages: List<SmsEntity>,
    hasMore: Boolean,
    stats: DashboardStats,
    hasSmsPermission: Boolean,
    isSyncing: Boolean,
    syncProgress: Pair<Int, Int>? = null,
    searchQuery: String,
    selectedTab: InboxFilterTab,
    sortOrder: SmsSortOrder,
    favoriteSenderKeys: Set<String>,
    selectedThreadKeys: Set<String>,
    selectedCategoryMsgIds: Set<String>,
    onSearchChange: (String) -> Unit,
    onSelectTab: (InboxFilterTab) -> Unit,
    onSortOrderChange: (SmsSortOrder) -> Unit,
    onLoadMore: () -> Unit,
    onLoadAllForJumpToBottom: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSyncClick: () -> Unit,
    onOpenThread: (normalizedSender: String, rawAddress: String) -> Unit,
    onInspectMessage: (SmsEntity) -> Unit,
    onTogglePinThread: (SmsThreadSummary) -> Unit,
    onTogglePinCategoryMessage: (SmsEntity) -> Unit,
    onToggleFavorite: (normalizedSender: String, rawAddress: String, displayTitle: String) -> Unit,
    onToggleSelectThread: (String) -> Unit,
    onSelectAllThreads: () -> Unit,
    onClearThreadSelection: () -> Unit,
    onDeleteSelectedThreads: () -> Unit,
    onMarkSelectedThreadsRead: () -> Unit,
    onMoveSelectedThreadsToAds: (reportToServerAndDb: Boolean) -> Unit,
    onToggleSelectCategoryMsg: (String) -> Unit,
    onSelectAllCategoryMsgs: () -> Unit,
    onClearCategoryMsgSelection: () -> Unit,
    onDeleteSelectedCategoryMsgs: () -> Unit,
    onMarkSelectedCategoryMsgsRead: () -> Unit,
    onMoveSelectedCategoryMsgsToAds: () -> Unit,
    onDeleteSingleMessage: (SmsEntity) -> Unit,
    onMarkAllRead: () -> Unit,
    onDeleteAllClean: () -> Unit,
    onOpenDrawer: () -> Unit = {},
    onEditMessageNote: (SmsEntity) -> Unit = {},
    onOpenCompose: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    initialScrollIndex: Int = 0,
    initialScrollOffset: Int = 0,
    onSaveScrollPosition: (InboxFilterTab, Int, Int) -> Unit = { _, _, _ -> },
    onMoveThreadToTarget: (SmsThreadSummary, MoveThreadTarget, rememberRule: Boolean, reportAdToServer: Boolean) -> Unit = { _, _, _, _ -> },
    dateFilter: InboxDateFilter = InboxDateFilter.ALL,
    onlyUnread: Boolean = false,
    onlyWithNotes: Boolean = false,
    onDateFilterChange: (InboxDateFilter) -> Unit = {},
    onToggleOnlyUnread: () -> Unit = {},
    onToggleOnlyWithNotes: () -> Unit = {},
    onClearAdvancedFilters: () -> Unit = {},
    onDeleteSingleThread: (String) -> Unit = {},
    urgentMessages: List<SmsEntity> = emptyList(),
    onOpenAdvancedSearch: () -> Unit = {},
    onArchiveSelectedThreads: () -> Unit = {},
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isThreadMode = true
    val isLockedCategoryTab = !isVipActive &&
        selectedTab != InboxFilterTab.ALL &&
        selectedTab != InboxFilterTab.FAVORITES

    val selectedCount = selectedThreadKeys.size
    val isSelectionMode = selectedCount > 0 && !isLockedCategoryTab
    val visibleCount = threads.size
    val currentVisibleCount by rememberUpdatedState(visibleCount)
    val currentHasMore by rememberUpdatedState(hasMore)

    var showMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    var showMoveSelectedToAdsDialog by remember { mutableStateOf(false) }
    var reportSelectedToServerAndDb by remember { mutableStateOf(true) }
    var pendingJumpToBottom by remember { mutableStateOf(false) }
    var movingThread by remember { mutableStateOf<SmsThreadSummary?>(null) }
    var deletingThreadTarget by remember { mutableStateOf<SmsThreadSummary?>(null) }
    var showTabVipPaywallSheet by remember { mutableStateOf(false) }

    LaunchedEffect(isVipActive) {
        if (isVipActive) {
            showTabVipPaywallSheet = false
        }
    }
    LaunchedEffect(isLockedCategoryTab) {
        if (isLockedCategoryTab && selectedThreadKeys.isNotEmpty()) {
            onClearThreadSelection()
        }
    }

    val listState = key(selectedTab) {
        rememberLazyListState(
            initialFirstVisibleItemIndex = initialScrollIndex,
            initialFirstVisibleItemScrollOffset = initialScrollOffset
        )
    }
    val scope = rememberCoroutineScope()

    val currentTabState by rememberUpdatedState(selectedTab)
    val currentOnSaveScroll by rememberUpdatedState(onSaveScrollPosition)
    val currentOnOpenThread by rememberUpdatedState(onOpenThread)
    val currentOnToggleSelectThread by rememberUpdatedState(onToggleSelectThread)
    val currentOnTogglePinThread by rememberUpdatedState(onTogglePinThread)
    val currentOnToggleFavorite by rememberUpdatedState(onToggleFavorite)
    val currentOnCopyOtp by rememberUpdatedState(onCopyOtp)

    LaunchedEffect(selectedTab, listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { inProgress ->
                if (!inProgress && currentVisibleCount > 0) {
                    currentOnSaveScroll(
                        currentTabState,
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset
                    )
                }
            }
    }

    DisposableEffect(selectedTab, listState) {
        onDispose {
            if (currentVisibleCount > 0) {
                currentOnSaveScroll(
                    currentTabState,
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset
                )
            }
        }
    }

    var lastSortOrder by remember(selectedTab) { mutableStateOf(sortOrder) }
    LaunchedEffect(sortOrder) {
        if (lastSortOrder != sortOrder) {
            lastSortOrder = sortOrder
            listState.scrollToItem(0)
        }
    }

    var lastSearchQuery by remember(selectedTab) { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (lastSearchQuery != searchQuery) {
            lastSearchQuery = searchQuery
            listState.scrollToItem(0)
        }
    }

    val showJumpTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }
    val showJumpBottom by remember(listState) {
        derivedStateOf {
            currentVisibleCount >= 6 && listState.canScrollForward
        }
    }

    // Automatically load next 30 items when user scrolls within 4 rows of the bottom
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

    LaunchedEffect(pendingJumpToBottom, visibleCount, listState) {
        if (pendingJumpToBottom && visibleCount > 0) {
            delay(80)
            val targetIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            listState.scrollToItem(targetIdx)
            pendingJumpToBottom = false
        }
    }

    if (isSelectionMode) {
        BackHandler {
            if (isThreadMode) onClearThreadSelection() else onClearCategoryMsgSelection()
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("انتقال همه به سطل زباله") },
            text = { Text("تمام گفتگوهای این بخش به سطل زباله منتقل می‌شوند و در صورت نیاز از منوی سطل زباله قابل بازیابی هستند.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllDialog = false
                        onDeleteAllClean()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("انتقال به سطل زباله") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showDeleteSelectedDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            title = { Text(if (isThreadMode) "انتقال گفتگوها به سطل زباله" else "انتقال پیامک‌ها به سطل زباله") },
            text = {
                Text(
                    if (isThreadMode) "${toPersianDigits(selectedCount.toString())} گفتگو به سطل زباله منتقل شود؟ (قابل بازیابی)"
                    else "${toPersianDigits(selectedCount.toString())} پیامک انتخاب‌شده به سطل زباله منتقل شود؟"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSelectedDialog = false
                        if (isThreadMode) onDeleteSelectedThreads() else onDeleteSelectedCategoryMsgs()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("انتقال به سطل زباله") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showMoveSelectedToAdsDialog) {
        AlertDialog(
            onDismissRequest = { showMoveSelectedToAdsDialog = false },
            title = { Text("انتقال به تبلیغات و گزارش") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${toPersianDigits(selectedCount.toString())} سرشماره/گفتگو به بخش تبلیغات منتقل شود؟",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = reportSelectedToServerAndDb,
                            onCheckedChange = { reportSelectedToServerAndDb = it }
                        )
                        Text(
                            text = "مسدودسازی دائمی و ثبت سرشماره‌ها در دیتابیس برنامه و صف ارسال سرور تبلیغات",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMoveSelectedToAdsDialog = false
                        onMoveSelectedThreadsToAds(reportSelectedToServerAndDb)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("انتقال و ثبت") }
            },
            dismissButton = {
                TextButton(onClick = { showMoveSelectedToAdsDialog = false }) { Text("انصراف") }
            }
        )
    }

    movingThread?.let { targetThread ->
        MoveSenderTabDialog(
            thread = targetThread,
            currentInboxTab = selectedTab,
            onSelectTarget = { target, rememberRule, reportAdToServer ->
                movingThread = null
                onMoveThreadToTarget(targetThread, target, rememberRule, reportAdToServer)
            },
            onDismiss = { movingThread = null }
        )
    }

    deletingThreadTarget?.let { targetThread ->
        AlertDialog(
            onDismissRequest = { deletingThreadTarget = null },
            title = { Text("انتقال گفتگو به سطل زباله") },
            text = {
                Text("گفتگوی «${IranianEntityMetadata.formatSenderForRtl(targetThread.displayTitle)}» (${toPersianDigits(targetThread.messageCount.toString())} پیام) به سطل زباله منتقل شود؟")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val key = targetThread.normalizedSender
                        deletingThreadTarget = null
                        onDeleteSingleThread(key)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("انتقال به سطل زباله") }
            },
            dismissButton = {
                TextButton(onClick = { deletingThreadTarget = null }) { Text("انصراف") }
            }
        )
    }

    if (showTabVipPaywallSheet && !isVipActive) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTabVipPaywallSheet = false },
            sheetState = sheetState,
            modifier = Modifier.testTag("inbox_vip_paywall_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.WorkspacePremium,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "باز کردن تب «${selectedTab.titleFa}» با اشتراک VIP",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "در نسخه رایگان فقط تب‌های «همه» و «علاقه‌مندی‌ها» باز هستند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val perks = listOf(
                            "مشاهده کامل و بدون تارشدن تمام تب‌های دسته‌بندی (مخاطب‌ها، بانکی، کد تایید، قبوض، خدماتی و مشکوک)",
                            "تفکیک کاملاً بی‌صدای پیامک‌های تبلیغاتی بدون زنگ و اعلان",
                            "کپی فوری کدهای تایید و دسترسی سریع به متن پیام‌ها و گفتگوها",
                            "فعال‌سازی حذف خودکار تبلیغات، قوانین پیشرفته و مزاحم نشوید هوشمند"
                        )
                        perks.forEach { perk ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = perk,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showTabVipPaywallSheet = false
                        onOpenSubscription()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("inbox_vip_paywall_buy_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "مشاهده پلن‌ها و خرید اشتراک VIP",
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = { showTabVipPaywallSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("inbox_vip_paywall_dismiss_btn")
                ) {
                    Text("فعلاً بماند")
                }
            }
        }
    }

    // Chip counts always match 1:1 with the grouped senders rendered inside each tab!
    val allThreadsCount = if (isVipActive) stats.totalThreadsCount else stats.totalThreadsWithAdsCount
    val headerUnreadCount = if (isVipActive) stats.unreadCleanCount else stats.unreadWithAdsCount
    val categoryChips = remember(stats, isVipActive, allThreadsCount) {
        listOf(
            InboxFilterTab.ALL to allThreadsCount,
            InboxFilterTab.FAVORITES to stats.favoritesCount,
            InboxFilterTab.CONTACTS to stats.contactThreadsCount,
            InboxFilterTab.NON_CONTACTS to stats.nonContactThreadsCount,
            InboxFilterTab.BANK_IMPORTANT to stats.bankThreadsCount,
            InboxFilterTab.OTP_SECURITY to stats.otpThreadsCount,
            InboxFilterTab.BILLS to stats.billsThreadsCount,
            InboxFilterTab.SERVICE_BILL to stats.serviceThreadsCount,
            InboxFilterTab.SUSPICIOUS to stats.suspiciousThreadsCount
        )
    }

    val selectedTabIndex = remember(selectedTab, categoryChips) {
        categoryChips.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
    }
    val chipRowState = rememberLazyListState(
        initialFirstVisibleItemIndex = selectedTabIndex
    )

    LaunchedEffect(selectedTabIndex) {
        snapshotFlow { chipRowState.layoutInfo.totalItemsCount }
            .first { it > selectedTabIndex }
        val visibleItems = chipRowState.layoutInfo.visibleItemsInfo
        val viewportStart = chipRowState.layoutInfo.viewportStartOffset
        val viewportEnd = chipRowState.layoutInfo.viewportEndOffset
        val itemInfo = visibleItems.firstOrNull { it.index == selectedTabIndex }
        val isFullyVisible = itemInfo != null &&
            itemInfo.offset >= viewportStart &&
            (itemInfo.offset + itemInfo.size) <= viewportEnd
        if (!isFullyVisible) {
            chipRowState.animateScrollToItem(selectedTabIndex)
        }
    }

    val activeTabTotal = categoryChips.firstOrNull { it.first == selectedTab }?.second ?: visibleCount

    val appearance = LocalUiAppearance.current
    Column(modifier = modifier.fillMaxSize()) {
        // Fixed Top Header (remains pinned while scrolling)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (isSelectionMode) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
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
                                        if (isThreadMode) onClearThreadSelection() else onClearCategoryMsgSelection()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "لغو انتخاب")
                                }
                                Text(
                                    text = "${toPersianDigits(selectedCount.toString())} انتخاب‌شده",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (isThreadMode) onSelectAllThreads() else onSelectAllCategoryMsgs()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.SelectAll, contentDescription = "انتخاب همه")
                                }
                                IconButton(
                                    onClick = {
                                        if (isThreadMode) onMarkSelectedThreadsRead() else onMarkSelectedCategoryMsgsRead()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DoneAll, contentDescription = "خوانده شد")
                                }
                                IconButton(
                                    onClick = onArchiveSelectedThreads,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("inbox_archive_selected_button")
                                ) {
                                    Icon(Icons.Filled.Archive, contentDescription = "بایگانی گفتگوهای انتخاب‌شده")
                                }
                                IconButton(
                                    onClick = { showMoveSelectedToAdsDialog = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Block, contentDescription = "انتقال به تبلیغات و گزارش")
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
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("inbox_drawer_button")
                            ) {
                                Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "پیام‌ها و دسته‌بندی هوشمند",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isThreadMode) {
                                        "${toPersianDigits(activeTabTotal.toString())} گفتگو • ${toPersianDigits(headerUnreadCount.toString())} خوانده‌نشده"
                                    } else {
                                        "${toPersianDigits(activeTabTotal.toString())} پیامک در دسته «${selectedTab.titleFa}»"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val hasCombinedFilters = dateFilter != InboxDateFilter.ALL || onlyUnread || onlyWithNotes
                            val hasSortOrFilterActive = sortOrder != SmsSortOrder.NEWEST || hasCombinedFilters
                            Box {
                                IconButton(
                                    onClick = { showSortMenu = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("inbox_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "مرتب‌سازی و فیلتر پیام‌ها (${sortOrder.titleFa})",
                                        tint = if (hasSortOrFilterActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                    modifier = Modifier.testTag("inbox_sort_menu")
                                ) {
                                    Text(
                                        text = "مرتب‌سازی",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                    SmsSortOrder.entries.forEach { order ->
                                        val isActive = sortOrder == order
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = order.titleFa,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isActive) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = {
                                                if (isActive) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                showSortMenu = false
                                                onSortOrderChange(order)
                                            },
                                            modifier = Modifier.testTag("sort_option_${order.name}")
                                        )
                                    }

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                    Text(
                                        text = "بازه زمانی",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                    InboxDateFilter.entries.forEach { df ->
                                        val isActive = dateFilter == df
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = df.titleFa,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isActive) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.CalendarMonth,
                                                    contentDescription = null,
                                                    tint = if (isActive) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            trailingIcon = {
                                                if (isActive) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                val next = if (dateFilter == df && df != InboxDateFilter.ALL) {
                                                    InboxDateFilter.ALL
                                                } else {
                                                    df
                                                }
                                                onDateFilterChange(next)
                                                showSortMenu = false
                                            },
                                            modifier = Modifier.testTag("inbox_date_filter_${df.name}")
                                        )
                                    }

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                    Text(
                                        text = "فیلتر وضعیت",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "فقط خوانده‌نشده",
                                                fontWeight = if (onlyUnread) FontWeight.Bold else FontWeight.Normal,
                                                color = if (onlyUnread) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.MarkEmailUnread,
                                                contentDescription = null,
                                                tint = if (onlyUnread) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            if (onlyUnread) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        },
                                        onClick = {
                                            onToggleOnlyUnread()
                                        },
                                        modifier = Modifier.testTag("inbox_filter_only_unread")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "فقط دارای یادداشت",
                                                fontWeight = if (onlyWithNotes) FontWeight.Bold else FontWeight.Normal,
                                                color = if (onlyWithNotes) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.StickyNote2,
                                                contentDescription = null,
                                                tint = if (onlyWithNotes) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        trailingIcon = {
                                            if (onlyWithNotes) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        },
                                        onClick = {
                                            onToggleOnlyWithNotes()
                                        },
                                        modifier = Modifier.testTag("inbox_filter_only_notes")
                                    )

                                    if (hasCombinedFilters) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "پاک کردن فیلترها",
                                                    color = MaterialTheme.colorScheme.error,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.FilterAltOff,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showSortMenu = false
                                                onClearAdvancedFilters()
                                            },
                                            modifier = Modifier.testTag("inbox_clear_filters")
                                        )
                                    }
                                }
                            }

                            if (hasSmsPermission) {
                                IconButton(
                                    onClick = onSyncClick,
                                    enabled = !isSyncing,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = stringResource(R.string.cd_sync_sms),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { showMenu = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("inbox_more_menu")
                                ) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "منوی بیشتر")
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false }
                                ) {
                                    if (visibleCount > 0) {
                                        if (isLockedCategoryTab) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "باز کردن تب با اشتراک VIP",
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.LockOpen,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    showMenu = false
                                                    showTabVipPaywallSheet = true
                                                }
                                            )
                                        } else {
                                            DropdownMenuItem(
                                                text = { Text("انتخاب همه (کل موارد)") },
                                                leadingIcon = { Icon(Icons.Filled.SelectAll, contentDescription = null) },
                                                onClick = {
                                                    showMenu = false
                                                    if (isThreadMode) onSelectAllThreads() else onSelectAllCategoryMsgs()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("خوانده شدن همه پیام‌ها") },
                                                leadingIcon = { Icon(Icons.Filled.DoneAll, contentDescription = null) },
                                                onClick = {
                                                    showMenu = false
                                                    onMarkAllRead()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("حذف همه پیام‌ها", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.DeleteSweep,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showMenu = false
                                                    showDeleteAllDialog = true
                                                }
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(visible = isSyncing) {
                AnimatedSyncProgressCard(syncProgress = syncProgress)
            }

            if (!hasSmsPermission) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "برای خواندن و ارسال پیامک‌های گوشی، دسترسی‌ها را تأیید کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onRequestPermissions) {
                            Text("فعال‌سازی")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("جستجو در نام مخاطب، شماره یا متن...") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search))
                },
                trailingIcon = {
                    AnimatedVisibility(visible = searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.cd_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inbox_search_input")
            )

            LazyRow(
                state = chipRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categoryChips, key = { it.first.name }) { (tab, count) ->
                    val isTabLockedForFree = !isVipActive &&
                        tab != InboxFilterTab.ALL &&
                        tab != InboxFilterTab.FAVORITES
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        leadingIcon = when (tab) {
                            InboxFilterTab.FAVORITES -> {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            InboxFilterTab.SUSPICIOUS -> {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.GppBad,
                                        contentDescription = null,
                                        tint = if (count > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            else -> null
                        },
                        trailingIcon = if (isTabLockedForFree) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "نیازمند اشتراک VIP",
                                    tint = if (selectedTab == tab) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                    },
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        } else null,
                        label = {
                            Text("${tab.titleFa} (${toPersianDigits(count.toString())})")
                        },
                        modifier = Modifier.testTag("inbox_tab_${tab.name}")
                    )
                }
            }
        }

        val dataBlurModifier = if (isLockedCategoryTab) {
            Modifier.alpha(0.16f)
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                userScrollEnabled = !isLockedCategoryTab,
                modifier = Modifier
                    .fillMaxSize()
                    .then(dataBlurModifier),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
            ) {

            if (!isVipActive && selectedTab == InboxFilterTab.ALL && stats.blockedAdsCount > 0 && searchQuery.isBlank() && !isSelectionMode) {
                item(key = "free_ads_vip_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inbox_free_ads_vip_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${toPersianDigits(stats.blockedAdsCount.toString())} پیامک تبلیغاتی در صندوق شماست",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "با VIP تبلیغات بی‌صدا از صندوق اصلی جدا می‌شوند.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                                )
                            }
                            Button(
                                onClick = onOpenSubscription,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("inbox_free_ads_upgrade_button")
                            ) {
                                Text("خرید VIP", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (urgentMessages.isNotEmpty() && searchQuery.isBlank() && selectedTab == InboxFilterTab.ALL && !isSelectionMode) {
                item(key = "urgent_priority_banner") {
                    val urgentBlurModifier = if (isVipActive) {
                        Modifier
                    } else {
                        Modifier.alpha(0.20f)
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.34f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inbox_urgent_priority_banner")
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .then(urgentBlurModifier),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PriorityHigh,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "پیامک‌های فوری نیازمند اقدام سریع (${toPersianDigits(urgentMessages.size.toString())})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    UrgentBadgePill()
                                }

                                LazyRow(
                                    userScrollEnabled = isVipActive,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(urgentMessages, key = { "urgent_${it.id}" }) { urgentSms ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.38f)),
                                            modifier = Modifier
                                                .width(235.dp)
                                                .then(
                                                    if (isVipActive) {
                                                        Modifier.clickable {
                                                            onOpenThread(urgentSms.normalizedSender, urgentSms.sender)
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .testTag("urgent_top_item_${urgentSms.normalizedSender}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = urgentSms.displayTitle,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = MaterialTheme.colorScheme.errorContainer
                                                    ) {
                                                        Text(
                                                            text = urgentSms.urgencyReasonFa?.takeIf { it.isNotBlank() } ?: "فوری",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = urgentSms.body.replace('\n', ' ').trim(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // For free users, keep urgent cards blurred and absorb all taps without action
                            if (!isVipActive) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {}
                                        )
                                        .testTag("inbox_urgent_vip_blur_overlay"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                        shadowElevation = 2.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = "ویژه اشتراک VIP",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "پیامک‌های فوری (ویژه اشتراک VIP)",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (visibleCount == 0) {
                item {
                    val hasCombinedFilters = dateFilter != InboxDateFilter.ALL || onlyUnread || onlyWithNotes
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
                                imageVector = if (selectedTab == InboxFilterTab.FAVORITES) Icons.Filled.Star else Icons.Filled.MarkEmailRead,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "موردی با این عبارت یافت نشد"
                                    hasCombinedFilters -> "موردی با فیلترهای انتخابی یافت نشد"
                                    selectedTab == InboxFilterTab.FAVORITES -> "هنوز شماره‌ای را به علاقه‌مندی‌ها اضافه نکرده‌اید"
                                    else -> "در این دسته‌بندی پیامکی نیست"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            if (hasCombinedFilters) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(onClick = onClearAdvancedFilters) {
                                    Text("حذف فیلترهای تاریخ و وضعیت")
                                }
                            }
                        }
                    }
                }
            } else if (isThreadMode) {
                items(
                    items = threads,
                    key = { it.normalizedSender },
                    contentType = { "thread" }
                ) { thread ->
                    val isSelected = !isLockedCategoryTab && (thread.normalizedSender in selectedThreadKeys)
                    val isFav = thread.isFavorite || (thread.normalizedSender in favoriteSenderKeys)
                    val onRowClick = remember(thread.normalizedSender, thread.senderAddress, isLockedCategoryTab, isSelectionMode) {
                        {
                            if (isLockedCategoryTab) {
                                showTabVipPaywallSheet = true
                            } else if (isSelectionMode) {
                                currentOnToggleSelectThread(thread.normalizedSender)
                            } else {
                                currentOnOpenThread(thread.normalizedSender, thread.senderAddress)
                            }
                        }
                    }
                    val onRowToggleSelect = remember(thread.normalizedSender, isLockedCategoryTab) {
                        {
                            if (isLockedCategoryTab) showTabVipPaywallSheet = true
                            else currentOnToggleSelectThread(thread.normalizedSender)
                        }
                    }
                    val onRowTogglePin = remember(thread, isLockedCategoryTab) {
                        {
                            if (isLockedCategoryTab) showTabVipPaywallSheet = true
                            else currentOnTogglePinThread(thread)
                        }
                    }
                    val onRowToggleFavorite = remember(thread.normalizedSender, thread.senderAddress, thread.displayTitle, isLockedCategoryTab) {
                        {
                            if (isLockedCategoryTab) showTabVipPaywallSheet = true
                            else currentOnToggleFavorite(thread.normalizedSender, thread.senderAddress, thread.displayTitle)
                        }
                    }
                    val onRowCopyOtp: (String) -> Unit = remember(isLockedCategoryTab) {
                        { otp ->
                            if (isLockedCategoryTab) showTabVipPaywallSheet = true
                            else currentOnCopyOtp(otp)
                        }
                    }
                    val onRowMoveSender = remember(thread, isLockedCategoryTab) {
                        {
                            if (isLockedCategoryTab) showTabVipPaywallSheet = true
                            else movingThread = thread
                        }
                    }
                    val onRowDeleteThread = remember(thread, isLockedCategoryTab) {
                        {
                            if (isLockedCategoryTab) showTabVipPaywallSheet = true
                            else deletingThreadTarget = thread
                        }
                    }
                    ThreadSummaryCard(
                        thread = thread,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isFavorite = isFav,
                        currentTab = selectedTab,
                        isContentBlurred = false,
                        onClick = onRowClick,
                        onLongClick = onRowToggleSelect,
                        onToggleSelectAvatar = onRowToggleSelect,
                        onTogglePin = onRowTogglePin,
                        onToggleFavorite = onRowToggleFavorite,
                        onCopyOtp = onRowCopyOtp,
                        onMoveSender = onRowMoveSender,
                        onDeleteThread = onRowDeleteThread
                    )
                }
            } else {
                items(
                    items = categoryMessages,
                    key = { it.id },
                    contentType = { "category_msg" }
                ) { sms ->
                    val isSelected = sms.id in selectedCategoryMsgIds
                    val isFav = sms.normalizedSender in favoriteSenderKeys
                    CategoryMessageCard(
                        sms = sms,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isFavorite = isFav,
                        onClick = {
                            if (isSelectionMode) onToggleSelectCategoryMsg(sms.id)
                            else onInspectMessage(sms)
                        },
                        onLongClick = { onToggleSelectCategoryMsg(sms.id) },
                        onToggleSelectAvatar = { onToggleSelectCategoryMsg(sms.id) },
                        onOpenThread = { onOpenThread(sms.normalizedSender, sms.sender) },
                        onTogglePin = { onTogglePinCategoryMessage(sms) },
                        onToggleFavorite = {
                            onToggleFavorite(sms.normalizedSender, sms.sender, sms.displayTitle)
                        },
                        onEditNote = { onEditMessageNote(sms) },
                        onCopyOtp = onCopyOtp,
                        onCopyFeedback = onCopyFeedback,
                        onDeleteSingle = { onDeleteSingleMessage(sms) }
                    )
                }
            }

            if (visibleCount > 0) {
                item {
                    PaginationFooter(
                        loadedCount = visibleCount,
                        hasMore = hasMore,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }

        // Jump to Top & Jump to Bottom quick buttons (ideal for 3,000+ SMS lists)
        if (!isLockedCategoryTab && (showJumpTop || showJumpBottom)) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showJumpTop) {
                    SmallFloatingActionButton(
                        onClick = {
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("inbox_jump_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowUp,
                            contentDescription = "پرش به اول صفحه"
                        )
                    }
                }
                if (showJumpBottom) {
                    SmallFloatingActionButton(
                        onClick = {
                            onLoadAllForJumpToBottom()
                            pendingJumpToBottom = true
                        },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("inbox_jump_bottom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "پرش به انتهای صفحه"
                        )
                    }
                }
            }
        }

        if (!isLockedCategoryTab) {
            ExtendedFloatingActionButton(
                onClick = onOpenCompose,
                icon = { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_new_message)) },
                text = { Text("پیام جدید") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .testTag("fab_compose_sms")
            )
        }

        if (isLockedCategoryTab) {
            val overlayBgAlpha = 0.78f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = overlayBgAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .testTag("inbox_locked_tab_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.WorkspacePremium,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = "بخش «${selectedTab.titleFa}» ویژه اشتراک VIP است",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        if (activeTabTotal > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "${toPersianDigits(activeTabTotal.toString())} گفتگوی دسته‌بندی‌شده آماده مشاهده",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Text(
                            text = "در نسخه رایگان فقط تب‌های «همه» و «علاقه‌مندی‌ها» فعال هستند. برای دسترسی به پیام‌های تفکیک‌شده این بخش و سایر تب‌های هوشمند، اشتراک VIP تهیه کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onOpenSubscription,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("inbox_locked_tab_upgrade_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "خرید اشتراک VIP و باز کردن بخش",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
