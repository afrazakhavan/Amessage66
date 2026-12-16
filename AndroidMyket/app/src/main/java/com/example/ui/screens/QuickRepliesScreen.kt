package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.model.QuickReplyCategory
import com.example.data.model.QuickReplyItem
import com.example.ui.components.SetDialogImeResize
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance

@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun QuickRepliesScreen(
    quickReplies: List<QuickReplyItem>,
    onAddQuickReply: (String, QuickReplyCategory) -> Unit,
    onUpdateQuickReply: (id: String, newText: String, category: QuickReplyCategory) -> Unit,
    onDeleteQuickReply: (id: String) -> Unit,
    onDeleteQuickRepliesBatch: (List<String>) -> Unit,
    onMoveQuickReply: (fromIndex: Int, toIndex: Int) -> Unit,
    onResetDefaults: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalUiAppearance.current
    val ext = LocalExtendedColors.current

    var showAddSheet by remember { mutableStateOf(false) }
    var newReplyInput by remember { mutableStateOf("") }
    var newReplyCategory by remember { mutableStateOf(QuickReplyCategory.GENERAL) }
    var activeFilterCategory by remember { mutableStateOf<QuickReplyCategory?>(null) }

    var editingItem by remember { mutableStateOf<QuickReplyItem?>(null) }
    var editingText by remember { mutableStateOf("") }
    var editingCategory by remember { mutableStateOf(QuickReplyCategory.GENERAL) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val filteredReplies = remember(quickReplies, activeFilterCategory) {
        if (activeFilterCategory == null) quickReplies
        else quickReplies.filter { it.category == activeFilterCategory }
    }
    val fullIndexById = remember(quickReplies) {
        quickReplies.withIndex().associate { (idx, item) -> item.id to idx }
    }
    val isSelectionActive = selectionMode || selectedIds.isNotEmpty()

    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeightsPx = remember { mutableStateMapOf<String, Int>() }
    val latestFilteredReplies by rememberUpdatedState(filteredReplies)
    val latestFullIndexById by rememberUpdatedState(fullIndexById)
    val latestOnMoveQuickReply by rememberUpdatedState(onMoveQuickReply)

    editingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("ویرایش پاسخ سریع") },
            text = {
                SetDialogImeResize()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it.take(300) },
                        label = { Text("متن جمله") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_reply_edit_input")
                    )
                    Text(
                        text = "دسته‌بندی:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        QuickReplyCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = editingCategory == cat,
                                onClick = { editingCategory = cat },
                                label = { Text(cat.titleFa, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateQuickReply(target.id, editingText, editingCategory)
                        editingItem = null
                    },
                    enabled = editingText.isNotBlank(),
                    modifier = Modifier.testTag("quick_reply_edit_save_button")
                ) {
                    Text("ذخیره تغییرات")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showBatchDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("حذف دسته‌جمعی پاسخ‌های سریع") },
            text = {
                Text("آیا از حذف ${toPersianDigits(selectedIds.size.toString())} پاسخ سریع انتخاب‌شده مطمئن هستید؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = selectedIds.toList()
                        showBatchDeleteConfirm = false
                        selectionMode = false
                        selectedIds = emptySet()
                        onDeleteQuickRepliesBatch(ids)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("quick_reply_confirm_batch_delete_button")
                ) {
                    Text("حذف (${toPersianDigits(selectedIds.size.toString())})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("بازنشانی پاسخ‌های سریع") },
            text = {
                Text("آیا مطمئن هستید که می‌خواهید لیست پاسخ‌های سریع به حالت پیش‌فرض برنامه برگردد؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        selectionMode = false
                        selectedIds = emptySet()
                        onResetDefaults()
                    }
                ) {
                    Text("بازنشانی")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("انصراف")
                }
            }
        )
    }

    if (showAddSheet) {
        val addSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = addSheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.testTag("quick_replies_add_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "افزودن پاسخ سریع جدید",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { showAddSheet = false },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "بستن")
                    }
                }
                OutlinedTextField(
                    value = newReplyInput,
                    onValueChange = { newReplyInput = it.take(300) },
                    label = { Text("متن جمله یا پاسخ آماده") },
                    placeholder = { Text("مثلاً: لطفاً لوکیشن را بفرستید") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_reply_add_input")
                )
                Text(
                    text = "دسته‌بندی:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QuickReplyCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = newReplyCategory == cat,
                            onClick = { newReplyCategory = cat },
                            label = { Text(cat.titleFa, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("quick_reply_add_cat_${cat.name}")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAddSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("انصراف")
                    }
                    Button(
                        onClick = {
                            onAddQuickReply(newReplyInput, newReplyCategory)
                            newReplyInput = ""
                            showAddSheet = false
                        },
                        enabled = newReplyInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1.4f)
                            .minimumInteractiveComponentSize()
                            .testTag("quick_reply_add_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("افزودن به لیست")
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("quick_replies_screen")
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
                        .testTag("quick_replies_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پاسخ‌های سریع گفتگو",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "دسته‌بندی، افزودن، ویرایش، تغییر ترتیب و انتخاب چندتایی جملات",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("quick_reply_reset_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("پیش‌فرض")
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
            ) {

        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "در نوار بالای صفحه تایپ، ابتدا دکمه «بیشتر» و سپس ۳ پاسخ اول نمایش داده می‌شوند. برای جابجایی، دستگیره سمت چپ هر کارت را بکشید و رها کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Inline add card replaced by FAB + ModalBottomSheet overlay

        // Category Filter Row + Multi-select toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "فهرست جملات آماده (${toPersianDigits(filteredReplies.size.toString())} مورد)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (filteredReplies.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                if (isSelectionActive) {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                } else {
                                    selectionMode = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("quick_reply_toggle_selection")
                        ) {
                            Icon(
                                imageVector = if (isSelectionActive) Icons.Filled.Close else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSelectionActive) "انصراف" else "انتخاب چندتایی")
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = activeFilterCategory == null,
                            onClick = { activeFilterCategory = null },
                            label = { Text("همه دسته‌ها (${toPersianDigits(quickReplies.size.toString())})") },
                            modifier = Modifier.testTag("quick_reply_filter_ALL")
                        )
                    }
                    items(QuickReplyCategory.entries) { cat ->
                        val count = quickReplies.count { it.category == cat }
                        FilterChip(
                            selected = activeFilterCategory == cat,
                            onClick = { activeFilterCategory = if (activeFilterCategory == cat) null else cat },
                            label = { Text("${cat.titleFa} (${toPersianDigits(count.toString())})") },
                            modifier = Modifier.testTag("quick_reply_filter_${cat.name}")
                        )
                    }
                }
            }
        }

        // Batch Delete Toolbar
        item {
            androidx.compose.animation.AnimatedVisibility(visible = isSelectionActive && filteredReplies.isNotEmpty()) {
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
                            text = "${toPersianDigits(selectedIds.size.toString())} مورد انتخاب شده",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    val visibleIds = filteredReplies.map { it.id }.toSet()
                                    selectedIds = if (selectedIds.containsAll(visibleIds)) emptySet() else visibleIds
                                },
                                modifier = Modifier.testTag("quick_reply_select_all_button")
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("انتخاب همه")
                            }
                            Button(
                                onClick = { showBatchDeleteConfirm = true },
                                enabled = selectedIds.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("quick_reply_batch_delete_button")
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

        if (filteredReplies.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (quickReplies.isEmpty()) "هنوز پاسخ سریعی ثبت نشده است" else "در این دسته‌بندی پاسخی یافت نشد",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "از دکمه «افزودن پاسخ جدید» جمله اضافه کنید یا لیست پیش‌فرض را برگردانید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (quickReplies.isEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(onClick = onResetDefaults) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("بازگردانی پیش‌فرض‌ها")
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredReplies,
                key = { _, item -> item.id }
            ) { visibleIdx, item ->
                val fullIndex = fullIndexById[item.id] ?: visibleIdx
                val prevFullIndex = if (visibleIdx > 0) fullIndexById[filteredReplies[visibleIdx - 1].id] else null
                val nextFullIndex = if (visibleIdx < filteredReplies.lastIndex) fullIndexById[filteredReplies[visibleIdx + 1].id] else null
                val isShownInBar = fullIndex < 3
                val isSelected = selectedIds.contains(item.id)

                val isDragging = draggingItemId == item.id

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isDragging -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            isSelected -> ext.selectedCardBg
                            isShownInBar -> MaterialTheme.colorScheme.surfaceContainerLowest
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    ),
                    border = BorderStroke(
                        width = if (isDragging || isSelected || isShownInBar) 1.3.dp else 0.7.dp,
                        color = when {
                            isDragging -> MaterialTheme.colorScheme.primary
                            isSelected -> ext.selectedCardBorder
                            isShownInBar -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = if (isDragging) 8.dp else 0.dp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) draggingOffsetY else 0f
                            scaleX = if (isDragging) 1.015f else 1f
                            scaleY = if (isDragging) 1.015f else 1f
                        }
                        .onSizeChanged { size ->
                            itemHeightsPx[item.id] = size.height
                        }
                        .combinedClickable(
                            onClick = {
                                if (isSelectionActive) {
                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                }
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedIds = selectedIds + item.id
                            }
                        )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isSelectionActive) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isShownInBar) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = toPersianDigits((fullIndex + 1).toString()),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isShownInBar) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = item.category.titleFa,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (isShownInBar) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "نوار چت",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .pointerInput(item.id) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    draggingItemId = item.id
                                                    draggingOffsetY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    draggingOffsetY += dragAmount.y
                                                    val currentList = latestFilteredReplies
                                                    val fullMap = latestFullIndexById
                                                    val curVisIdx = currentList.indexOfFirst { it.id == item.id }
                                                    if (curVisIdx >= 0) {
                                                        if (draggingOffsetY > 0f && curVisIdx < currentList.lastIndex) {
                                                            val nextId = currentList[curVisIdx + 1].id
                                                            val stepPx = (itemHeightsPx[nextId] ?: itemHeightsPx[item.id] ?: 160)
                                                                .toFloat().coerceAtLeast(80f)
                                                            if (draggingOffsetY > stepPx * 0.55f) {
                                                                val fromFull = fullMap[item.id]
                                                                val toFull = fullMap[nextId]
                                                                if (fromFull != null && toFull != null && fromFull != toFull) {
                                                                    latestOnMoveQuickReply(fromFull, toFull)
                                                                    draggingOffsetY -= stepPx
                                                                }
                                                            }
                                                        } else if (draggingOffsetY < 0f && curVisIdx > 0) {
                                                            val prevId = currentList[curVisIdx - 1].id
                                                            val stepPx = (itemHeightsPx[prevId] ?: itemHeightsPx[item.id] ?: 160)
                                                                .toFloat().coerceAtLeast(80f)
                                                            if (draggingOffsetY < -stepPx * 0.55f) {
                                                                val fromFull = fullMap[item.id]
                                                                val toFull = fullMap[prevId]
                                                                if (fromFull != null && toFull != null && fromFull != toFull) {
                                                                    latestOnMoveQuickReply(fromFull, toFull)
                                                                    draggingOffsetY += stepPx
                                                                }
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggingItemId = null
                                                    draggingOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingItemId = null
                                                    draggingOffsetY = 0f
                                                }
                                            )
                                        }
                                        .testTag("quick_reply_drag_handle_${item.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DragHandle,
                                        contentDescription = "کشیدن برای تغییر ترتیب",
                                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (prevFullIndex != null) {
                                            onMoveQuickReply(fullIndex, prevFullIndex)
                                        }
                                    },
                                    enabled = prevFullIndex != null,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.cd_move_up)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (nextFullIndex != null) {
                                            onMoveQuickReply(fullIndex, nextFullIndex)
                                        }
                                    },
                                    enabled = nextFullIndex != null,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.cd_move_down)
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        editingItem = item
                                        editingText = item.text
                                        editingCategory = item.category
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.cd_edit_quick_reply),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteQuickReply(item.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_quick_reply),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        ExtendedFloatingActionButton(
            onClick = { showAddSheet = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = "افزودن پاسخ جدید") },
            text = { Text("افزودن پاسخ جدید") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .minimumInteractiveComponentSize()
                .testTag("quick_replies_add_fab")
        )
        }
    }
}
