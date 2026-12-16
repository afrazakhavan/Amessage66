package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SmsThreadSummary
import com.example.domain.classifier.IranianEntityMetadata
import com.example.ui.components.PaginationFooter
import com.example.ui.components.SimCarrierBadgePill
import com.example.ui.components.UrgentBadgePill
import com.example.ui.components.categoryColors
import com.example.ui.components.categoryIcon
import com.example.ui.components.formatCompactDateLabelFa
import com.example.ui.components.formatSimCarrierPillLabel
import com.example.ui.components.formatTimeOnlyFa
import com.example.ui.components.formatWeekdayLabelFa
import com.example.ui.components.noteTagAccentColor
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchiveScreen(
    archivedThreads: List<SmsThreadSummary>,
    totalArchivedCount: Int,
    hasMore: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenThread: (SmsThreadSummary) -> Unit,
    onUnarchiveThread: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalUiAppearance.current
    val currentHasMore by rememberUpdatedState(hasMore)
    val currentSize by rememberUpdatedState(archivedThreads.size)
    val listState = rememberLazyListState()

    val shouldLoadMore by remember {
        derivedStateOf {
            if (!currentHasMore || currentSize == 0) false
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("archive_screen")
    ) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("archive_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "بایگانی گفتگوها (${toPersianDigits(totalArchivedCount.toString())} گفتگو)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "گفتگوهای بایگانی‌شده از صندوق اصلی پنهان می‌شوند اما برای همیشه نگه داشته می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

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
                placeholder = { Text("جستجو در گفتگوهای بایگانی‌شده...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    AnimatedVisibility(visible = searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "پاک کردن")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("archive_search_input")
            )
        }

        if (archivedThreads.isEmpty()) {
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
                            imageVector = Icons.Filled.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "گفتگویی در بایگانی پیدا نشد"
                            else "بایگانی گفتگوها خالی است",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "از منوی بالای هر گفتگو می‌توانید آن را بدون حذف کردن، به بخش بایگانی منتقل کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = archivedThreads,
                key = { it.normalizedSender },
                contentType = { "archived_thread" }
            ) { thread ->
                ArchivedThreadCard(
                    thread = thread,
                    onClick = { onOpenThread(thread) },
                    onUnarchive = { onUnarchiveThread(thread.normalizedSender) }
                )
            }

            item {
                PaginationFooter(
                    loadedCount = archivedThreads.size,
                    hasMore = hasMore,
                    onLoadMore = onLoadMore
                )
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchivedThreadCard(
    thread: SmsThreadSummary,
    onClick: () -> Unit,
    onUnarchive: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val appearance = LocalUiAppearance.current
    val (badgeBg, badgeFg) = categoryColors(thread.category)
    val safeTitle = remember(thread.displayTitle) { IranianEntityMetadata.formatSenderForRtl(thread.displayTitle) }
    val clockTime = remember(thread.latestTimestamp) { formatTimeOnlyFa(thread.latestTimestamp) }
    val compactDate = remember(thread.latestTimestamp) { formatCompactDateLabelFa(thread.latestTimestamp) }
    val weekdayLabel = remember(thread.latestTimestamp) { formatWeekdayLabelFa(thread.latestTimestamp) }
    val simLabel = remember(thread.primarySimSlot, thread.primaryCarrierNameFa) {
        formatSimCarrierPillLabel(thread.primarySimSlot, thread.primaryCarrierNameFa)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("archived_thread_card_${thread.normalizedSender}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(appearance.uiDensity.cardPaddingDp.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(64.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (thread.isContact && thread.displayTitle.isNotBlank()) {
                        Text(
                            text = thread.displayTitle.trim().take(1),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                    } else {
                        Icon(
                            imageVector = categoryIcon(thread.category),
                            contentDescription = thread.category.titleFa,
                            tint = badgeFg,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = clockTime,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = compactDate,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (weekdayLabel.isNotBlank()) {
                            Text(
                                text = weekdayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = safeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (thread.isLatestOutgoing) "شما: ${thread.latestBody}" else thread.latestBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                        Text(
                            text = "${thread.category.shortLabelFa} • ${toPersianDigits(thread.messageCount.toString())} پیام",
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (thread.isUrgent) {
                        UrgentBadgePill()
                    }
                    if (simLabel != null) {
                        SimCarrierBadgePill(label = simLabel)
                    }
                    if (thread.hasNotes) {
                        val noteTag = thread.latestNoteTagColor
                        val tagAccent = noteTag?.let { noteTagAccentColor(it) } ?: ext.noteAccent
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (noteTag != null) tagAccent.copy(alpha = 0.14f) else ext.noteBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.StickyNote2,
                                    contentDescription = null,
                                    tint = tagAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = noteTag?.let { "یادداشت • ${it.titleFa}" } ?: "یادداشت",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (noteTag != null) tagAccent else ext.onNote
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onUnarchive,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("unarchive_thread_button_${thread.normalizedSender}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Unarchive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "خارج کردن از بایگانی (بازگشت به ${thread.category.shortLabelFa})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
