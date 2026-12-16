package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SmsEntity
import com.example.data.model.AdvancedSearchFilter
import com.example.data.model.AdvancedSearchThreadGroup
import com.example.data.model.InboxDateFilter
import com.example.data.model.SearchField
import com.example.data.model.SearchScope
import com.example.data.model.SmsCategory
import com.example.domain.classifier.IranianEntityMetadata
import com.example.ui.components.SimCarrierBadgePill
import com.example.ui.components.UrgentBadgePill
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
fun AdvancedSearchScreen(
    filter: AdvancedSearchFilter,
    results: List<AdvancedSearchThreadGroup>,
    onUpdateFilter: ((AdvancedSearchFilter) -> AdvancedSearchFilter) -> Unit,
    onResetFilter: () -> Unit,
    onOpenResultMessage: (SmsEntity) -> Unit,
    onOpenSenderThread: (AdvancedSearchThreadGroup) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalUiAppearance.current
    var activeGroupSender by remember { mutableStateOf<String?>(null) }

    val activeGroup = remember(activeGroupSender, results) {
        activeGroupSender?.let { key -> results.firstOrNull { it.normalizedSender == key } }
    }

    if (activeGroup != null) {
        BackHandler { activeGroupSender = null }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("advanced_search_screen")
    ) {
        // Fixed Non-Scrolling Top Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = {
                            if (activeGroup != null) activeGroupSender = null
                            else onNavigateBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("advanced_search_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "بازگشت"
                        )
                    }
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("advanced_search_drawer_button")
                    ) {
                        Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeGroup != null) {
                                IranianEntityMetadata.formatSenderForRtl(activeGroup.displayTitle)
                            } else {
                                "جستجوی پیشرفته"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeGroup != null) {
                                "${toPersianDigits(activeGroup.matchedMessages.size.toString())} پیام منطبق از این سرشماره"
                            } else {
                                "${toPersianDigits(results.size.toString())} سرشماره منطبق • جستجو در همه بخش‌ها و دسته‌ها"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (activeGroup != null) {
                    FilledTonalButton(
                        onClick = { onOpenSenderThread(activeGroup) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("advanced_search_open_thread_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("باز کردن", maxLines = 1)
                    }
                } else if (filter.hasActiveCriteria) {
                    TextButton(
                        onClick = onResetFilter,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("advanced_search_reset_button")
                    ) {
                        Icon(Icons.Filled.FilterAltOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("بازنشانی")
                    }
                }
            }
        }

        if (activeGroup != null) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
            ) {
                items(
                    items = activeGroup.matchedMessages,
                    key = { it.id },
                    contentType = { "search_matched_msg" }
                ) { sms ->
                    SearchMatchedMessageCard(
                        sms = sms,
                        onClick = { onOpenResultMessage(sms) }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = filter.query,
                        onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
                        placeholder = { Text("جستجوی سرشماره، متن پیام، بانک یا یادداشت...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            androidx.compose.animation.AnimatedVisibility(visible = filter.query.isNotEmpty()) {
                                IconButton(onClick = { onUpdateFilter { it.copy(query = "") } }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "پاک کردن")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advanced_search_input")
                    )
                }

                item {
                    SearchFilterSectionLabel("محدوده بخش")
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SearchScope.entries, key = { it.name }) { scope ->
                            FilterChip(
                                selected = filter.scope == scope,
                                onClick = { onUpdateFilter { it.copy(scope = scope) } },
                                label = { Text(scope.titleFa) },
                                modifier = Modifier.testTag("search_scope_${scope.name}")
                            )
                        }
                    }
                }

                item {
                    SearchFilterSectionLabel("جستجو در فیلد")
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SearchField.entries, key = { it.name }) { field ->
                            FilterChip(
                                selected = filter.field == field,
                                onClick = { onUpdateFilter { it.copy(field = field) } },
                                label = { Text(field.titleFa) },
                                modifier = Modifier.testTag("search_field_${field.name}")
                            )
                        }
                    }
                }

                item {
                    SearchFilterSectionLabel("دسته‌بندی پیام")
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = filter.category == null,
                                onClick = { onUpdateFilter { it.copy(category = null) } },
                                label = { Text("همه دسته‌ها") },
                                modifier = Modifier.testTag("search_category_ALL")
                            )
                        }
                        items(SmsCategory.entries, key = { it.name }) { category ->
                            FilterChip(
                                selected = filter.category == category,
                                onClick = {
                                    val next = if (filter.category == category) null else category
                                    onUpdateFilter { it.copy(category = next) }
                                },
                                label = { Text(category.titleFa) },
                                modifier = Modifier.testTag("search_category_${category.name}")
                            )
                        }
                    }
                }

                item {
                    SearchFilterSectionLabel("بازه زمانی و وضعیت")
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(InboxDateFilter.entries, key = { it.name }) { df ->
                            FilterChip(
                                selected = filter.dateFilter == df,
                                onClick = { onUpdateFilter { it.copy(dateFilter = df) } },
                                label = { Text(df.titleFa) },
                                modifier = Modifier.testTag("search_date_${df.name}")
                            )
                        }
                        item {
                            FilterChip(
                                selected = filter.onlyUnread,
                                onClick = { onUpdateFilter { it.copy(onlyUnread = !it.onlyUnread) } },
                                label = { Text("فقط خوانده‌نشده") },
                                modifier = Modifier.testTag("search_flag_unread")
                            )
                        }
                        item {
                            FilterChip(
                                selected = filter.onlyUrgent,
                                onClick = { onUpdateFilter { it.copy(onlyUrgent = !it.onlyUrgent) } },
                                label = { Text("فوری") },
                                modifier = Modifier.testTag("search_flag_urgent")
                            )
                        }
                        item {
                            FilterChip(
                                selected = filter.onlyWithNotes,
                                onClick = { onUpdateFilter { it.copy(onlyWithNotes = !it.onlyWithNotes) } },
                                label = { Text("دارای یادداشت") },
                                modifier = Modifier.testTag("search_flag_notes")
                            )
                        }
                    }
                }

                if (results.isEmpty()) {
                    item {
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
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (filter.hasActiveCriteria) "نتیجه‌ای با این فیلترها پیدا نشد"
                                    else "عبارت یا فیلتر موردنظر را انتخاب کنید",
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "می‌توانید در صندوق پیام‌ها، تبلیغات، بایگانی یا سطل زباله بر اساس سرشماره، متن پیام، دسته و یادداشت جستجو کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = results,
                        key = { it.normalizedSender },
                        contentType = { "search_group" }
                    ) { group ->
                        SearchThreadGroupCard(
                            group = group,
                            onClick = { activeGroupSender = group.normalizedSender }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchFilterSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchThreadGroupCard(
    group: AdvancedSearchThreadGroup,
    onClick: () -> Unit
) {
    val (badgeBg, badgeFg) = categoryColors(group.category)
    val safeTitle = remember(group.displayTitle) { IranianEntityMetadata.formatSenderForRtl(group.displayTitle) }
    val formattedTime = remember(group.latestTimestamp) { formatRelativeTimeFa(group.latestTimestamp) }
    val simLabel = remember(group.primarySimSlot, group.primaryCarrierNameFa) {
        formatSimCarrierPillLabel(group.primarySimSlot, group.primaryCarrierNameFa)
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("search_group_card_${group.normalizedSender}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeBg,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = categoryIcon(group.category),
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.padding(9.dp)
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${toPersianDigits(group.matchCount.toString())} پیام منطبق",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = group.latestBody.replace('\n', ' ').trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                    Text(
                        text = group.category.shortLabelFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (simLabel != null) {
                    SimCarrierBadgePill(label = simLabel)
                }
                if (group.hasArchivedMatches) {
                    SearchStatusBadge("بایگانی")
                }
                if (group.hasAdMatches) {
                    SearchStatusBadge("تبلیغ")
                }
                if (group.hasDeletedMatches) {
                    SearchStatusBadge("سطل زباله")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchMatchedMessageCard(
    sms: SmsEntity,
    onClick: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val (badgeBg, badgeFg) = categoryColors(sms.category)
    val formattedTime = remember(sms.timestamp) { formatFullDateTimeFa(sms.timestamp) }
    val simLabel = remember(sms.simSlot, sms.carrierNameFa) {
        formatSimCarrierPillLabel(sms.simSlot, sms.carrierNameFa)
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("search_matched_msg_${sms.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                    Text(
                        text = sms.bankNameFa ?: sms.billTypeFa ?: sms.category.shortLabelFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = sms.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            if (!sms.noteText.isNullOrBlank()) {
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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (sms.isUrgent) UrgentBadgePill()
                if (simLabel != null) SimCarrierBadgePill(label = simLabel)
                if (sms.isArchived) SearchStatusBadge("در بایگانی")
                if (sms.isAd) SearchStatusBadge("تبلیغ مسدود")
                if (sms.isDeleted) SearchStatusBadge("در سطل زباله")
            }
        }
    }
}

@Composable
private fun SearchStatusBadge(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
