package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ScheduledSmsEntity
import com.example.data.model.ScheduledSmsStatus
import com.example.domain.classifier.IranianEntityMetadata
import com.example.sms.ScheduledSmsManager
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleSmsDialog(
    recipientSummary: String,
    messagePreview: String,
    simLabel: String,
    onConfirmSchedule: (scheduledAtMillis: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val initialCal = remember {
        Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis() + 15 * 60_000L
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val initialJalali = remember(initialCal) {
        IranianEntityMetadata.gregorianToJalali(
            initialCal.get(Calendar.YEAR),
            initialCal.get(Calendar.MONTH) + 1,
            initialCal.get(Calendar.DAY_OF_MONTH)
        )
    }

    var jy by remember { mutableIntStateOf(initialJalali.first) }
    var jm by remember { mutableIntStateOf(initialJalali.second) }
    var jd by remember { mutableIntStateOf(initialJalali.third) }
    var hour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    val canExact = remember { ScheduledSmsManager.canScheduleExactAlarms(context) }

    fun applyEpochMillis(epochMillis: Long) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val (ny, nm, nd) = IranianEntityMetadata.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        jy = ny
        jm = nm
        jd = nd
        hour = cal.get(Calendar.HOUR_OF_DAY)
        minute = cal.get(Calendar.MINUTE)
    }

    val targetMillis = remember(jy, jm, jd, hour, minute) {
        val maxDay = IranianEntityMetadata.jalaliMonthLength(jy, jm)
        val clampedDay = jd.coerceIn(1, maxDay)
        val (gy, gm, gd) = IranianEntityMetadata.jalaliToGregorian(jy, jm, clampedDay)
        Calendar.getInstance().apply {
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val nowMillis = System.currentTimeMillis()
    val isFutureValid = targetMillis > nowMillis + 15_000L

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SetDialogImeResize()
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("schedule_sms_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ScheduleSend,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ارسال زمان‌بندی‌شده پیامک",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$recipientSummary • $simLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "بستن")
                    }
                }

                if (messagePreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = messagePreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!canExact) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "برای ارسال دقیق در ثانیه مقرر، مجوز «زنگ‌ها و یادآورها» را فعال کنید.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            TextButton(
                                onClick = {
                                    ScheduledSmsManager.createExactAlarmSettingsIntent(context)?.let { intent ->
                                        runCatching { context.startActivity(intent) }
                                    }
                                }
                            ) {
                                Text("فعال‌سازی")
                            }
                        }
                    }
                }

                Text(
                    text = "انتخاب سریع زمان",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SuggestionChip(
                        onClick = { applyEpochMillis(System.currentTimeMillis() + 15 * 60_000L) },
                        label = { Text("۱۵ دقیقه دیگر", style = MaterialTheme.typography.labelSmall) }
                    )
                    SuggestionChip(
                        onClick = { applyEpochMillis(System.currentTimeMillis() + 60 * 60_000L) },
                        label = { Text("۱ ساعت دیگر", style = MaterialTheme.typography.labelSmall) }
                    )
                    SuggestionChip(
                        onClick = {
                            val cal = Calendar.getInstance().apply {
                                set(Calendar.HOUR_OF_DAY, 21)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                                if (timeInMillis <= System.currentTimeMillis() + 60_000L) {
                                    add(Calendar.DAY_OF_YEAR, 1)
                                }
                            }
                            applyEpochMillis(cal.timeInMillis)
                        },
                        label = { Text("امشب ۲۱:۰۰", style = MaterialTheme.typography.labelSmall) }
                    )
                    SuggestionChip(
                        onClick = {
                            val cal = Calendar.getInstance().apply {
                                add(Calendar.DAY_OF_YEAR, 1)
                                set(Calendar.HOUR_OF_DAY, 9)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            applyEpochMillis(cal.timeInMillis)
                        },
                        label = { Text("فردا ۰۹:۰۰", style = MaterialTheme.typography.labelSmall) }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Jalali Date Stepper
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "تاریخ شمسی ارسال",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StepperUnitCard(
                        label = "روز",
                        valueText = toPersianDigits(jd.toString().padStart(2, '0')),
                        onIncrement = {
                            val maxDay = IranianEntityMetadata.jalaliMonthLength(jy, jm)
                            jd = if (jd >= maxDay) 1 else jd + 1
                        },
                        onDecrement = {
                            val maxDay = IranianEntityMetadata.jalaliMonthLength(jy, jm)
                            jd = if (jd <= 1) maxDay else jd - 1
                        },
                        testTagPrefix = "schedule_day",
                        modifier = Modifier.weight(1f)
                    )
                    StepperUnitCard(
                        label = "ماه",
                        valueText = IranianEntityMetadata.persianMonthNameFa(jm),
                        onIncrement = {
                            if (jm >= 12) {
                                jm = 1
                                jy += 1
                            } else {
                                jm += 1
                            }
                            jd = jd.coerceAtMost(IranianEntityMetadata.jalaliMonthLength(jy, jm))
                        },
                        onDecrement = {
                            if (jm <= 1) {
                                jm = 12
                                jy = (jy - 1).coerceAtLeast(1400)
                            } else {
                                jm -= 1
                            }
                            jd = jd.coerceAtMost(IranianEntityMetadata.jalaliMonthLength(jy, jm))
                        },
                        testTagPrefix = "schedule_month",
                        modifier = Modifier.weight(1.25f)
                    )
                    StepperUnitCard(
                        label = "سال",
                        valueText = toPersianDigits(jy.toString()),
                        onIncrement = {
                            jy += 1
                            jd = jd.coerceAtMost(IranianEntityMetadata.jalaliMonthLength(jy, jm))
                        },
                        onDecrement = {
                            jy = (jy - 1).coerceAtLeast(1400)
                            jd = jd.coerceAtMost(IranianEntityMetadata.jalaliMonthLength(jy, jm))
                        },
                        testTagPrefix = "schedule_year",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Time Stepper
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ساعت و دقیقه ارسال",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepperUnitCard(
                            label = "ساعت",
                            valueText = toPersianDigits(hour.toString().padStart(2, '0')),
                            onIncrement = { hour = (hour + 1) % 24 },
                            onDecrement = { hour = if (hour <= 0) 23 else hour - 1 },
                            testTagPrefix = "schedule_hour",
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        StepperUnitCard(
                            label = "دقیقه",
                            valueText = toPersianDigits(minute.toString().padStart(2, '0')),
                            onIncrement = { minute = (minute + 1) % 60 },
                            onDecrement = { minute = if (minute <= 0) 59 else minute - 1 },
                            testTagPrefix = "schedule_minute",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Live Preview Box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isFutureValid) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                    border = BorderStroke(
                        1.dp,
                        if (isFutureValid) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isFutureValid) Icons.Filled.Schedule else Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = if (isFutureValid) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = IranianEntityMetadata.formatJalaliDateTimeFa(targetMillis),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isFutureValid) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = if (isFutureValid) {
                                    "ارسال خودکار: ${IranianEntityMetadata.formatCountdownFa(targetMillis, nowMillis)}"
                                } else {
                                    "زمان انتخاب‌شده در گذشته است؛ لطفاً زمان آینده را انتخاب کنید."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isFutureValid) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("انصراف")
                    }
                    Button(
                        onClick = { onConfirmSchedule(targetMillis) },
                        enabled = isFutureValid,
                        modifier = Modifier
                            .weight(1.4f)
                            .minimumInteractiveComponentSize()
                            .testTag("schedule_sms_confirm_button")
                    ) {
                        Icon(Icons.Filled.ScheduleSend, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ثبت ارسال زمان‌دار")
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperUnitCard(
    label: String,
    valueText: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                modifier = Modifier
                    .size(40.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_inc")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "افزایش $label", modifier = Modifier.size(18.dp))
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 2.dp)
            )
            FilledTonalIconButton(
                onClick = onDecrement,
                modifier = Modifier
                    .size(40.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_dec")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "کاهش $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun ScheduledSmsScreen(
    items: List<ScheduledSmsEntity>,
    onSendNow: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val sortedItems = remember(items, searchQuery) {
        val q = searchQuery.trim()
        items
            .filter { item ->
                q.isEmpty() ||
                    item.displayTitle.contains(q, ignoreCase = true) ||
                    item.body.contains(q, ignoreCase = true) ||
                    item.recipientsJoined.contains(q, ignoreCase = true) ||
                    item.statusEnum.titleFa.contains(q, ignoreCase = true)
            }
            .sortedWith(
                compareBy<ScheduledSmsEntity> { it.statusEnum != ScheduledSmsStatus.PENDING }
                    .thenBy { if (it.statusEnum == ScheduledSmsStatus.PENDING) it.scheduledAt else -it.scheduledAt }
            )
    }
    val pendingCount = remember(items) { items.count { it.statusEnum == ScheduledSmsStatus.PENDING } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("scheduled_sms_screen")
    ) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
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
                        .testTag("scheduled_sms_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پیامک‌های زمان‌بندی‌شده",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "مدیریت ارسال‌های آینده، ارسال فوری، لغو یا حذف از صف.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (pendingCount > 0) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${toPersianDigits(pendingCount.toString())} در انتظار",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (pendingCount > 0) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("scheduled_sms_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (items.isNotEmpty()) {
                item {
                    androidx.compose.material3.OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجو در مخاطب، شماره یا متن پیامک...") },
                        leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "پاک کردن جستجو")
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scheduled_sms_search_input")
                    )
                }
            }

            if (sortedItems.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(42.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (items.isEmpty()) "هیچ پیامک زمان‌بندی‌شده‌ای ثبت نشده است"
                                else "موردی مطابق جستجوی شما پیدا نشد",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (items.isEmpty()) {
                                    "در صفحهٔ گفتگو یا ارسال پیام جدید، دکمهٔ ارسال را لمس طولانی کنید تا تاریخ و ساعت دلخواه را انتخاب کنید."
                                } else {
                                    "عبارت دیگری را امتحان کنید یا جستجو را پاک کنید."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(sortedItems, key = { it.id }) { item ->
                    ScheduledSmsCard(
                        item = item,
                        onSendNow = { onSendNow(item.id) },
                        onCancel = { onCancel(item.id) },
                        onDelete = { onDelete(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduledSmsCard(
    item: ScheduledSmsEntity,
    onSendNow: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val status = item.statusEnum
    val isPending = status == ScheduledSmsStatus.PENDING
    val (badgeBg, badgeFg, badgeIcon) = when (status) {
        ScheduledSmsStatus.PENDING -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Filled.Schedule
        )
        ScheduledSmsStatus.SENT -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Filled.CheckCircle
        )
        ScheduledSmsStatus.FAILED -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Filled.ErrorOutline
        )
        ScheduledSmsStatus.CANCELLED -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Filled.Close
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            if (isPending) 1.2.dp else 0.7.dp,
            if (isPending) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scheduled_item_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (item.isGroup) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = IranianEntityMetadata.formatSenderForRtl(item.displayTitle),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(badgeIcon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = status.titleFa,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                    }
                }
            }

            Text(
                text = item.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = buildString {
                    append("زمان مقرر: ")
                    append(IranianEntityMetadata.formatJalaliDateTimeFa(item.scheduledAt))
                    if (isPending) {
                        append(" • ")
                        append(IranianEntityMetadata.formatCountdownFa(item.scheduledAt))
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isPending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isPending) FontWeight.SemiBold else FontWeight.Normal
            )

            if (status == ScheduledSmsStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPending) {
                    Button(
                        onClick = onSendNow,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("scheduled_send_now_${item.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ارسال الان", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("scheduled_cancel_${item.id}")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("لغو زمان‌بندی", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("scheduled_delete_${item.id}")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حذف از تاریخچه", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
