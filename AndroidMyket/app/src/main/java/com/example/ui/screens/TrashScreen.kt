package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SmsEntity
import com.example.data.model.SmsThreadSummary
import com.example.domain.classifier.IranianEntityMetadata
import com.example.ui.components.PaginationFooter
import com.example.ui.components.SelectableAvatarBox
import com.example.ui.components.SimCarrierBadgePill
import com.example.ui.components.categoryColors
import com.example.ui.components.categoryIcon
import com.example.ui.components.formatFullDateTimeFa
import com.example.ui.components.formatRelativeTimeFa
import com.example.ui.components.formatSimCarrierPillLabel
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrashScreen(
    trashThreads: List<SmsThreadSummary>,
    activeTrashSender: String?,
    activeTrashMessages: List<SmsEntity>,
    totalTrashCount: Int,
    totalTrashThreadsCount: Int,
    hasMore: Boolean,
    searchQuery: String,
    selectedTrashSenders: Set<String>,
    selectedTrashIds: Set<String>,
    onSearchChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenTrashSender: (String) -> Unit,
    onCloseTrashSender: () -> Unit,
    onToggleSelectSender: (String) -> Unit,
    onSelectAllSenders: () -> Unit,
    onClearSenderSelection: () -> Unit,
    onRestoreSelectedSenders: () -> Unit,
    onRestoreSingleSender: (SmsThreadSummary) -> Unit,
    onPermanentDeleteSelectedSenders: () -> Unit,
    onPermanentDeleteSingleSender: (SmsThreadSummary) -> Unit,
    onToggleSelectMessage: (String) -> Unit,
    onSelectAllMessages: () -> Unit,
    onClearMessageSelection: () -> Unit,
    onRestoreSingleMessage: (SmsEntity) -> Unit,
    onRestoreSelectedMessages: () -> Unit,
    onPermanentDeleteSingleMessage: (SmsEntity) -> Unit,
    onPermanentDeleteSelectedMessages: () -> Unit,
    onRestoreAll: () -> Unit,
    onEmptyTrash: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDetailMode = activeTrashSender != null
    val isSelectionMode = if (isDetailMode) {
        selectedTrashIds.isNotEmpty()
    } else {
        selectedTrashSenders.isNotEmpty()
    }

    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var showDeleteSelectedDialog by remember { mutableStateOf(false) }
    var pendingSingleMsgPermDelete by remember { mutableStateOf<SmsEntity?>(null) }
    var pendingSingleThreadPermDelete by remember { mutableStateOf<SmsThreadSummary?>(null) }

    val currentHasMore by rememberUpdatedState(hasMore && !isDetailMode)
    val currentVisibleCount by rememberUpdatedState(
        if (isDetailMode) activeTrashMessages.size else trashThreads.size
    )
    val threadsListState = rememberLazyListState()
    val detailListState = rememberLazyListState()
    val listState = if (isDetailMode) detailListState else threadsListState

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
        if (shouldLoadMore) onLoadMore()
    }

    LaunchedEffect(activeTrashSender) {
        if (activeTrashSender != null) {
            detailListState.scrollToItem(0)
        }
    }

    if (isSelectionMode) {
        BackHandler {
            if (isDetailMode) onClearMessageSelection() else onClearSenderSelection()
        }
    } else if (isDetailMode) {
        BackHandler {
            onCloseTrashSender()
        }
    }

    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            title = { Text("تخلیه کامل سطل زباله") },
            text = { Text("تمامی پیامک‌های داخل سطل زباله برای همیشه حذف می‌شوند و دیگر قابل بازیابی نیستند.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashDialog = false
                        onEmptyTrash()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف همیشگی همه") }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) { Text("انصراف") }
            }
        )
    }

    if (showDeleteSelectedDialog) {
        val count = if (isDetailMode) selectedTrashIds.size else selectedTrashSenders.size
        val label = if (isDetailMode) "پیامک" else "سرشماره"
        AlertDialog(
            onDismissRequest = { showDeleteSelectedDialog = false },
            title = { Text("حذف همیشگی موارد انتخاب‌شده") },
            text = { Text("${toPersianDigits(count.toString())} $label برای همیشه حذف شوند؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSelectedDialog = false
                        if (isDetailMode) onPermanentDeleteSelectedMessages() else onPermanentDeleteSelectedSenders()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف همیشگی") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedDialog = false }) { Text("انصراف") }
            }
        )
    }

    pendingSingleMsgPermDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingSingleMsgPermDelete = null },
            title = { Text("حذف همیشگی پیامک") },
            text = { Text("این پیامک از «${IranianEntityMetadata.formatSenderForRtl(target.displayTitle)}» برای همیشه حذف شود؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSingleMsgPermDelete = null
                        onPermanentDeleteSingleMessage(target)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف همیشگی") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSingleMsgPermDelete = null }) { Text("انصراف") }
            }
        )
    }

    pendingSingleThreadPermDelete?.let { targetThread ->
        AlertDialog(
            onDismissRequest = { pendingSingleThreadPermDelete = null },
            title = { Text("حذف همیشگی سرشماره") },
            text = {
                Text(
                    "تمام ${toPersianDigits(targetThread.messageCount.toString())} پیامک حذف‌شده از «${IranianEntityMetadata.formatSenderForRtl(targetThread.displayTitle)}» برای همیشه پاک شوند؟"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSingleThreadPermDelete = null
                        onPermanentDeleteSingleSender(targetThread)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("حذف همیشگی همه") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSingleThreadPermDelete = null }) { Text("انصراف") }
            }
        )
    }

    val activeThreadSummary = remember(activeTrashSender, trashThreads, activeTrashMessages) {
        if (activeTrashSender == null) null
        else trashThreads.firstOrNull { it.normalizedSender == activeTrashSender }
            ?: activeTrashMessages.firstOrNull()?.let { first ->
                SmsThreadSummary(
                    normalizedSender = first.normalizedSender,
                    displayTitle = first.displayTitle,
                    senderAddress = first.sender,
                    isContact = first.isContact,
                    latestBody = first.body,
                    latestTimestamp = first.deletedAt ?: first.timestamp,
                    messageCount = activeTrashMessages.size,
                    unreadCount = 0,
                    category = first.category,
                    extractedOtp = first.extractedOtp,
                    isLatestOutgoing = first.isOutgoing,
                    isPinned = false,
                    primarySimSlot = first.simSlot,
                    primaryCarrierNameFa = first.carrierNameFa,
                    allMessageIds = activeTrashMessages.map { it.id }
                )
            }
    }

    val appearance = LocalUiAppearance.current
    Column(modifier = modifier.fillMaxSize()) {
        // Fixed Non-Scrolling Top Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
        ) {
            if (isSelectionMode) {
                val selectedCount = if (isDetailMode) selectedTrashIds.size else selectedTrashSenders.size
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
                                onClick = {
                                    if (isDetailMode) onRestoreSelectedMessages() else onRestoreSelectedSenders()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.RestoreFromTrash,
                                    contentDescription = "بازیابی انتخاب‌شده‌ها",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { showDeleteSelectedDialog = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteForever,
                                    contentDescription = "حذف همیشگی انتخاب‌شده‌ها",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else if (isDetailMode && activeTrashSender != null) {
                val title = activeThreadSummary?.displayTitle ?: activeTrashSender
                val safeTitle = IranianEntityMetadata.formatSenderForRtl(title)
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onCloseTrashSender,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("trash_sender_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "بازگشت به فهرست سطل زباله"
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
                                Text(
                                    text = "${toPersianDigits(activeTrashMessages.size.toString())} پیامک حذف‌شده از این سرشماره",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (activeTrashMessages.isNotEmpty()) {
                                IconButton(
                                    onClick = onSelectAllMessages,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.CheckBox, contentDescription = "انتخاب همه")
                                }
                            }
                        }
                        if (activeThreadSummary != null && activeTrashMessages.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onRestoreSingleSender(activeThreadSummary) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("بازیابی همه پیام‌ها", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                FilledTonalButton(
                                    onClick = { pendingSingleThreadPermDelete = activeThreadSummary },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("حذف همیشگی همه", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("trash_drawer_button")
                            ) {
                                Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "سطل زباله (${toPersianDigits(totalTrashThreadsCount.toString())} سرشماره)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${toPersianDigits(totalTrashCount.toString())} پیامک حذف‌شده • لمس برای دیدن پیام‌های هر سرشماره",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (trashThreads.isNotEmpty()) {
                                IconButton(
                                    onClick = onSelectAllSenders,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.CheckBox, contentDescription = "انتخاب سرشماره‌ها")
                                }
                            }
                        }

                        if (trashThreads.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onRestoreAll,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("trash_restore_all_button")
                                ) {
                                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("بازیابی همه", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                FilledTonalButton(
                                    onClick = { showEmptyTrashDialog = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("trash_empty_all_button")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تخلیه سطل", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        val currentOnToggleSelectSender by rememberUpdatedState(onToggleSelectSender)
        val currentOnOpenTrashSender by rememberUpdatedState(onOpenTrashSender)
        val currentOnRestoreSingleSender by rememberUpdatedState(onRestoreSingleSender)
        val currentOnToggleSelectMessage by rememberUpdatedState(onToggleSelectMessage)
        val currentOnRestoreSingleMessage by rememberUpdatedState(onRestoreSingleMessage)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            if (isDetailMode) "جستجو در پیام‌های این سرشماره..."
                            else "جستجو در سرشماره و متن پیام‌های حذف‌شده..."
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        androidx.compose.animation.AnimatedVisibility(visible = searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "پاک کردن")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trash_search_input")
                )
            }

            if (!isDetailMode) {
                if (trashThreads.isEmpty()) {
                    item {
                        EmptyTrashSurface(
                            title = if (searchQuery.isNotBlank()) "سرشماره‌ای در سطل زباله پیدا نشد"
                            else "سطل زباله خالی است"
                        )
                    }
                } else {
                    items(
                        items = trashThreads,
                        key = { it.normalizedSender },
                        contentType = { "trash_thread" }
                    ) { thread ->
                        val onRowClick = remember(thread.normalizedSender, isSelectionMode) {
                            {
                                if (isSelectionMode) currentOnToggleSelectSender(thread.normalizedSender)
                                else currentOnOpenTrashSender(thread.normalizedSender)
                            }
                        }
                        val onRowToggleSelect = remember(thread.normalizedSender) {
                            { currentOnToggleSelectSender(thread.normalizedSender) }
                        }
                        val onRowRestore = remember(thread) { { currentOnRestoreSingleSender(thread) } }
                        val onRowPermDelete = remember(thread) { { pendingSingleThreadPermDelete = thread } }
                        TrashThreadSummaryCard(
                            thread = thread,
                            isSelected = thread.normalizedSender in selectedTrashSenders,
                            onClick = onRowClick,
                            onLongClick = onRowToggleSelect,
                            onToggleSelectAvatar = onRowToggleSelect,
                            onRestoreThread = onRowRestore,
                            onPermanentDeleteThread = onRowPermDelete
                        )
                    }

                    item {
                        PaginationFooter(
                            loadedCount = trashThreads.size,
                            hasMore = hasMore,
                            onLoadMore = onLoadMore
                        )
                    }
                }
            } else {
                if (activeTrashMessages.isEmpty()) {
                    item {
                        EmptyTrashSurface(title = "پیامک حذف‌شده‌ای برای این سرشماره باقی نمانده است")
                    }
                } else {
                    items(
                        items = activeTrashMessages,
                        key = { it.id },
                        contentType = { "trash_msg" }
                    ) { sms ->
                        val onMsgToggleSelect = remember(sms.id) { { currentOnToggleSelectMessage(sms.id) } }
                        val onMsgRestore = remember(sms) { { currentOnRestoreSingleMessage(sms) } }
                        val onMsgPermDelete = remember(sms) { { pendingSingleMsgPermDelete = sms } }
                        TrashMessageCard(
                            sms = sms,
                            isSelected = sms.id in selectedTrashIds,
                            onClick = onMsgToggleSelect,
                            onLongClick = onMsgToggleSelect,
                            onRestore = onMsgRestore,
                            onPermanentDelete = onMsgPermDelete
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTrashSurface(title: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(46.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "هر پیامکی را که از صندوق پیام‌ها یا تبلیغات حذف کنید، به صورت دسته‌بندی‌شده بر اساس سرشماره در اینجا نمایش داده می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TrashThreadSummaryCard(
    thread: SmsThreadSummary,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelectAvatar: () -> Unit,
    onRestoreThread: () -> Unit,
    onPermanentDeleteThread: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val appearance = LocalUiAppearance.current
    val (badgeBg, badgeFg) = categoryColors(thread.category)
    val safeTitle = remember(thread.displayTitle) { IranianEntityMetadata.formatSenderForRtl(thread.displayTitle) }
    val formattedTime = remember(thread.latestTimestamp) { formatRelativeTimeFa(thread.latestTimestamp) }
    val simLabel = remember(thread.primarySimSlot, thread.primaryCarrierNameFa) {
        formatSimCarrierPillLabel(thread.primarySimSlot, thread.primaryCarrierNameFa)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trash_thread_card_${thread.normalizedSender}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.medium,
        border = if (isSelected) BorderStroke(1.8.dp, ext.selectedCardBorder)
        else BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) ext.selectedCardBg else MaterialTheme.colorScheme.surfaceContainerLowest
        )
    ) {
        Column(modifier = Modifier.padding(appearance.uiDensity.cardPaddingDp.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectableAvatarBox(
                    size = 44.dp,
                    cornerRadius = 14.dp,
                    normalBackground = badgeBg,
                    isSelected = isSelected,
                    onToggleSelect = onToggleSelectAvatar
                ) {
                    Icon(
                        imageVector = categoryIcon(thread.category),
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = safeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                    Text(
                        text = "${toPersianDigits(thread.messageCount.toString())} پیام",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (simLabel != null) {
                Spacer(modifier = Modifier.height(6.dp))
                SimCarrierBadgePill(label = simLabel)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (thread.isLatestOutgoing) "شما: ${thread.latestBody}" else thread.latestBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalButton(
                    onClick = onRestoreThread,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (thread.messageCount > 1) "بازیابی همه" else "بازیابی",
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (thread.messageCount > 1) {
                        Text(
                            text = "مشاهده ${toPersianDigits(thread.messageCount.toString())} پیام",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    TextButton(
                        onClick = onPermanentDeleteThread,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("حذف همیشگی")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TrashMessageCard(
    sms: SmsEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val (badgeBg, badgeFg) = categoryColors(sms.category)
    val safeTitle = remember(sms.displayTitle) { IranianEntityMetadata.formatSenderForRtl(sms.displayTitle) }
    val formattedTimestamp = remember(sms.timestamp) { formatFullDateTimeFa(sms.timestamp) }
    val formattedDeletedAt = remember(sms.deletedAt) { sms.deletedAt?.let { formatFullDateTimeFa(it) } }
    val simLabel = remember(sms.simSlot, sms.carrierNameFa) {
        formatSimCarrierPillLabel(sms.simSlot, sms.carrierNameFa)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trash_card_${sms.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.medium,
        border = if (isSelected) BorderStroke(1.8.dp, ext.selectedCardBorder)
        else BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) ext.selectedCardBg else MaterialTheme.colorScheme.surfaceContainerLowest
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectableAvatarBox(
                    size = 42.dp,
                    cornerRadius = 14.dp,
                    normalBackground = badgeBg,
                    isSelected = isSelected,
                    onToggleSelect = onClick
                ) {
                    Icon(
                        imageVector = categoryIcon(sms.category),
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = safeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "دریافت: $formattedTimestamp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    formattedDeletedAt?.let { delStr ->
                        Text(
                            text = "حذف‌شده در: $delStr",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                    Text(
                        text = sms.bankNameFa ?: sms.billTypeFa ?: sms.category.shortLabelFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (simLabel != null) {
                Spacer(modifier = Modifier.height(6.dp))
                SimCarrierBadgePill(label = simLabel)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = sms.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )

            if (!sms.noteText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ext.noteBg,
                    border = BorderStroke(0.6.dp, ext.noteBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.StickyNote2, contentDescription = null, tint = ext.noteAccent, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = sms.noteText,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.onNote,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalButton(
                    onClick = onRestore,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("بازیابی پیامک")
                }
                TextButton(
                    onClick = onPermanentDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("حذف همیشگی")
                }
            }
        }
    }
}
