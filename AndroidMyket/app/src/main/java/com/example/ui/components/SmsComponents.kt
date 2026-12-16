package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import java.util.TimeZone
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.SmsEntity
import com.example.data.model.CardVisualStyle
import com.example.data.model.InboxFilterTab
import com.example.data.model.MoveThreadTarget
import com.example.data.model.NoteTagColor
import com.example.data.model.SmsCategory
import com.example.data.model.SmsThreadSummary
import com.example.data.model.UrlSafetyStatus
import com.example.domain.classifier.IranianEntityMetadata
import com.example.security.SecurityLockHelper
import com.example.security.SmartPhoneToken
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

fun toPersianDigits(input: String): String {
    var hasAsciiDigit = false
    for (i in 0 until input.length) {
        val ch = input[i]
        if (ch in '0'..'9') {
            hasAsciiDigit = true
            break
        }
    }
    if (!hasAsciiDigit) return input
    val sb = StringBuilder(input.length)
    for (i in 0 until input.length) {
        val ch = input[i]
        if (ch in '0'..'9') sb.append(PERSIAN_DIGITS[ch - '0']) else sb.append(ch)
    }
    return sb.toString()
}

fun formatSimCarrierPillLabel(simSlot: Int, carrierNameFa: String?): String? {
    val carrier = carrierNameFa?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        simSlot > 0 && carrier != null -> "سیم ${toPersianDigits(simSlot.toString())} • $carrier"
        simSlot > 0 -> "سیم ${toPersianDigits(simSlot.toString())}"
        carrier != null -> carrier
        else -> null
    }
}

@Composable
fun UrgentBadgePill(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.PriorityHigh,
                contentDescription = "پیامک فوری",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = "فوری",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SimCarrierBadgePill(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.SimCard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

private val timeFormatThreadLocal = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.US)
}

private val calendarThreadLocal = object : ThreadLocal<Calendar>() {
    override fun initialValue(): Calendar = Calendar.getInstance()
}

private data class DayBoundarySnapshot(
    val todayStartMs: Long,
    val tomorrowStartMs: Long,
    val yesterdayStartMs: Long,
    val todayDayOfWeekFa: String,
    val yesterdayDayOfWeekFa: String,
    val todayJalaliYear: Int,
    val tzOffsetMs: Int
)

@Volatile
private var cachedDayBoundary: DayBoundarySnapshot? = null
private val dayBoundaryLock = Any()

private const val MILLIS_PER_DAY = 86_400_000L
private const val MILLIS_PER_MINUTE = 60_000L

private val dayHeaderLruCache = object : LinkedHashMap<Long, String>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, String>?): Boolean = size > 256
}
private val compactDateLruCache = object : LinkedHashMap<Long, String>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, String>?): Boolean = size > 256
}
private val weekdayLruCache = object : LinkedHashMap<Long, String>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, String>?): Boolean = size > 128
}
private val timeOnlyLruCache = object : LinkedHashMap<Long, String>(128, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, String>?): Boolean = size > 256
}
@Volatile
private var dateCacheEpochStartMs: Long = -1L
@Volatile
private var dateCacheTzOffsetMs: Int = Int.MIN_VALUE

private fun localDayBucket(timestamp: Long): Long {
    val tzOffset = TimeZone.getDefault().getOffset(timestamp)
    return Math.floorDiv(timestamp + tzOffset, MILLIS_PER_DAY)
}

private fun localMinuteBucket(timestamp: Long): Long {
    val tzOffset = TimeZone.getDefault().getOffset(timestamp)
    return Math.floorDiv(timestamp + tzOffset, MILLIS_PER_MINUTE)
}

fun isSameLocalDay(ts1: Long, ts2: Long): Boolean {
    if (ts1 == Long.MIN_VALUE || ts2 == Long.MIN_VALUE) return false
    return localDayBucket(ts1) == localDayBucket(ts2)
}

private fun getDayBoundarySnapshot(now: Long = System.currentTimeMillis()): DayBoundarySnapshot {
    val tzOffset = TimeZone.getDefault().getOffset(now)
    val existing = cachedDayBoundary
    if (existing != null &&
        now >= existing.todayStartMs &&
        now < existing.tomorrowStartMs &&
        existing.tzOffsetMs == tzOffset
    ) {
        return existing
    }
    return synchronized(dayBoundaryLock) {
        val recheck = cachedDayBoundary
        if (recheck != null &&
            now >= recheck.todayStartMs &&
            now < recheck.tomorrowStartMs &&
            recheck.tzOffsetMs == tzOffset
        ) {
            return@synchronized recheck
        }
        val cal = (calendarThreadLocal.get() ?: Calendar.getInstance()).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMs = cal.timeInMillis
        val todayDow = IranianEntityMetadata.persianDayOfWeekFa(cal.get(Calendar.DAY_OF_WEEK))
        val (todayJy, _, _) = IranianEntityMetadata.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val tomorrowStartMs = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -2)
        val yesterdayStartMs = cal.timeInMillis
        val yesterdayDow = IranianEntityMetadata.persianDayOfWeekFa(cal.get(Calendar.DAY_OF_WEEK))

        if (dateCacheEpochStartMs != todayStartMs || dateCacheTzOffsetMs != tzOffset) {
            synchronized(dayHeaderLruCache) { dayHeaderLruCache.clear() }
            synchronized(compactDateLruCache) { compactDateLruCache.clear() }
            synchronized(weekdayLruCache) { weekdayLruCache.clear() }
            synchronized(timeOnlyLruCache) { timeOnlyLruCache.clear() }
            dateCacheEpochStartMs = todayStartMs
            dateCacheTzOffsetMs = tzOffset
        }

        DayBoundarySnapshot(
            todayStartMs = todayStartMs,
            tomorrowStartMs = tomorrowStartMs,
            yesterdayStartMs = yesterdayStartMs,
            todayDayOfWeekFa = todayDow,
            yesterdayDayOfWeekFa = yesterdayDow,
            todayJalaliYear = todayJy,
            tzOffsetMs = tzOffset
        ).also { cachedDayBoundary = it }
    }
}

fun formatFullDateTimeFa(timestamp: Long): String =
    IranianEntityMetadata.formatJalaliDateTimeFa(timestamp)

fun formatTimeOnlyFa(timestamp: Long): String {
    val minuteKey = localMinuteBucket(timestamp)
    synchronized(timeOnlyLruCache) {
        timeOnlyLruCache[minuteKey]?.let { return it }
    }
    val sdf = timeFormatThreadLocal.get() ?: SimpleDateFormat("HH:mm", Locale.US)
    val formatted = toPersianDigits(sdf.format(Date(timestamp)))
    synchronized(timeOnlyLruCache) {
        timeOnlyLruCache[minuteKey] = formatted
    }
    return formatted
}

fun formatRelativeTimeFa(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    val minutes = diff / 60_000L
    val snap = getDayBoundarySnapshot(now)

    if (minutes in 0..59) {
        val clock = formatTimeOnlyFa(timestamp)
        val dayOfWeek = when {
            timestamp >= snap.todayStartMs && timestamp < snap.tomorrowStartMs -> snap.todayDayOfWeekFa
            timestamp >= snap.yesterdayStartMs && timestamp < snap.todayStartMs -> snap.yesterdayDayOfWeekFa
            else -> formatWeekdayLabelFa(timestamp)
        }
        return if (minutes == 0L) {
            "هم‌اکنون • $clock • $dayOfWeek"
        } else {
            "${toPersianDigits(minutes.toString())} دقیقه پیش • $clock • $dayOfWeek"
        }
    }

    if (timestamp >= snap.todayStartMs && timestamp < snap.tomorrowStartMs) {
        return "امروز • ${formatTimeOnlyFa(timestamp)} • ${snap.todayDayOfWeekFa}"
    }
    if (timestamp >= snap.yesterdayStartMs && timestamp < snap.todayStartMs) {
        return "دیروز • ${formatTimeOnlyFa(timestamp)} • ${snap.yesterdayDayOfWeekFa}"
    }
    return IranianEntityMetadata.formatJalaliDateTimeFa(timestamp)
}

fun formatDayHeaderFa(timestamp: Long): String {
    val snap = getDayBoundarySnapshot()
    if (timestamp >= snap.todayStartMs && timestamp < snap.tomorrowStartMs) {
        return "امروز • ${snap.todayDayOfWeekFa}"
    }
    if (timestamp >= snap.yesterdayStartMs && timestamp < snap.todayStartMs) {
        return "دیروز • ${snap.yesterdayDayOfWeekFa}"
    }
    val dayKey = localDayBucket(timestamp)
    synchronized(dayHeaderLruCache) {
        dayHeaderLruCache[dayKey]?.let { return it }
    }
    val formatted = IranianEntityMetadata.formatJalaliDateOnlyFa(timestamp)
    synchronized(dayHeaderLruCache) {
        dayHeaderLruCache[dayKey] = formatted
    }
    return formatted
}

fun formatCompactDateLabelFa(timestamp: Long): String {
    val snap = getDayBoundarySnapshot()
    if (timestamp >= snap.todayStartMs && timestamp < snap.tomorrowStartMs) {
        return "امروز"
    }
    if (timestamp >= snap.yesterdayStartMs && timestamp < snap.todayStartMs) {
        return "دیروز"
    }
    val dayKey = localDayBucket(timestamp)
    synchronized(compactDateLruCache) {
        compactDateLruCache[dayKey]?.let { return it }
    }
    val calTarget = (calendarThreadLocal.get() ?: Calendar.getInstance()).apply { timeInMillis = timestamp }
    val (jy, jm, jd) = IranianEntityMetadata.gregorianToJalali(
        calTarget.get(Calendar.YEAR),
        calTarget.get(Calendar.MONTH) + 1,
        calTarget.get(Calendar.DAY_OF_MONTH)
    )
    val formatted = if (jy == snap.todayJalaliYear) {
        "${toPersianDigits(jd.toString())} ${IranianEntityMetadata.persianMonthNameFa(jm)}"
    } else {
        toPersianDigits(String.format(Locale.US, "%02d/%02d/%02d", jy % 100, jm, jd))
    }
    synchronized(compactDateLruCache) {
        compactDateLruCache[dayKey] = formatted
    }
    return formatted
}

fun formatWeekdayLabelFa(timestamp: Long): String {
    val snap = getDayBoundarySnapshot()
    if (timestamp >= snap.todayStartMs && timestamp < snap.tomorrowStartMs) {
        return snap.todayDayOfWeekFa
    }
    if (timestamp >= snap.yesterdayStartMs && timestamp < snap.todayStartMs) {
        return snap.yesterdayDayOfWeekFa
    }
    val dayKey = localDayBucket(timestamp)
    synchronized(weekdayLruCache) {
        weekdayLruCache[dayKey]?.let { return it }
    }
    val calTarget = (calendarThreadLocal.get() ?: Calendar.getInstance()).apply { timeInMillis = timestamp }
    val formatted = IranianEntityMetadata.persianDayOfWeekFa(calTarget.get(Calendar.DAY_OF_WEEK))
    synchronized(weekdayLruCache) {
        weekdayLruCache[dayKey] = formatted
    }
    return formatted
}

@Composable
fun categoryIcon(category: SmsCategory): ImageVector = when (category) {
    SmsCategory.AD_SPAM -> Icons.Filled.Report
    SmsCategory.BANK_IMPORTANT -> Icons.Filled.AccountBalance
    SmsCategory.OTP_SECURITY -> Icons.Filled.Key
    SmsCategory.BILLS -> Icons.Filled.ReceiptLong
    SmsCategory.SERVICE_BILL -> Icons.Filled.NotificationsActive
    SmsCategory.PERSONAL -> Icons.Filled.Person
}

@Composable
fun categoryColors(category: SmsCategory): Pair<Color, Color> {
    val ext = LocalExtendedColors.current
    return when (category) {
        SmsCategory.AD_SPAM -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        SmsCategory.BANK_IMPORTANT -> ext.bankChipBg to ext.onBankChip
        SmsCategory.OTP_SECURITY -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        SmsCategory.BILLS -> ext.billChipBg to ext.onBillChip
        SmsCategory.SERVICE_BILL -> ext.serviceChipBg to ext.onServiceChip
        SmsCategory.PERSONAL -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
}

@Composable
fun SelectableAvatarBox(
    size: Dp,
    cornerRadius: Dp,
    normalBackground: Color,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    onSelectedColor: Color = MaterialTheme.colorScheme.onPrimary,
    normalContent: @Composable () -> Unit
) {
    var hasEverBeenSelected by remember { mutableStateOf(isSelected) }
    if (isSelected) hasEverBeenSelected = true

    if (!isSelected && !hasEverBeenSelected) {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(normalBackground)
                .clickable(onClick = onToggleSelect),
            contentAlignment = Alignment.Center
        ) {
            normalContent()
        }
        return
    }

    val bg by animateColorAsState(
        targetValue = if (isSelected) selectedColor else normalBackground,
        animationSpec = tween(180),
        label = "avatarBg"
    )
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 0.94f else 1f,
        animationSpec = tween(180),
        label = "avatarScale"
    )
    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .clickable(onClick = onToggleSelect),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "انتخاب‌شده",
                tint = onSelectedColor,
                modifier = Modifier.size(size * 0.48f)
            )
        } else {
            normalContent()
        }
    }
}

/**
 * Displays SMS body with:
 * - Partial substring selection/copy via SelectionContainer (optional for fast LazyColumn scrolling)
 * - Visual highlighting of links, phone numbers/USSDs, and numeric codes
 * - Safe link preview cards for contacts/verified domains & phishing/shortener warnings
 * - Interactive chips below the message to safely open/copy links, dial/copy numbers, or copy numeric codes
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichSmsMessageContent(
    text: String,
    textColor: Color,
    isOutgoing: Boolean,
    onCopyFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    enableTextSelection: Boolean = true,
    isContact: Boolean = false
) {
    val context = LocalContext.current
    val ext = LocalExtendedColors.current
    val entities = remember(text) { SecurityLockHelper.extractSmartEntities(text) }

    var pendingLink by remember { mutableStateOf<String?>(null) }
    var pendingPhone by remember { mutableStateOf<SmartPhoneToken?>(null) }

    val linkColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val phoneColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary
    val codeColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.tertiary

    val annotatedText = remember(text, entities, linkColor, phoneColor, codeColor) {
        buildAnnotatedString {
            append(text)
            val len = text.length
            entities.spans.linkRanges.forEach { range ->
                val s = range.first.coerceIn(0, len)
                val e = (range.last + 1).coerceIn(s, len)
                if (e > s) {
                    addStyle(
                        style = SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.SemiBold
                        ),
                        start = s,
                        end = e
                    )
                }
            }
            entities.spans.phoneRanges.forEach { range ->
                val s = range.first.coerceIn(0, len)
                val e = (range.last + 1).coerceIn(s, len)
                if (e > s) {
                    addStyle(
                        style = SpanStyle(
                            color = phoneColor,
                            textDecoration = TextDecoration.Underline,
                            fontWeight = FontWeight.Medium
                        ),
                        start = s,
                        end = e
                    )
                }
            }
            entities.spans.numberRanges.forEach { range ->
                val s = range.first.coerceIn(0, len)
                val e = (range.last + 1).coerceIn(s, len)
                if (e > s) {
                    addStyle(
                        style = SpanStyle(
                            color = codeColor,
                            fontWeight = FontWeight.Bold
                        ),
                        start = s,
                        end = e
                    )
                }
            }
        }
    }

    fun copyToClipboard(label: String, value: String, toastText: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        onCopyFeedback(toastText)
    }

    pendingLink?.let { url ->
        val linkInfo = remember(url, isContact) { SecurityLockHelper.analyzeUrlSafety(url, isContact) }
        val isDanger = linkInfo.status == UrlSafetyStatus.HIGH_RISK_PHISHING ||
            linkInfo.status == UrlSafetyStatus.SUSPICIOUS_SHORTENER
        var riskAcknowledged by remember(url) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { pendingLink = null },
            icon = {
                Icon(
                    imageVector = when (linkInfo.status) {
                        UrlSafetyStatus.SAFE_VERIFIED, UrlSafetyStatus.SAFE_CONTACT -> Icons.Filled.VerifiedUser
                        UrlSafetyStatus.HIGH_RISK_PHISHING -> Icons.Filled.GppBad
                        else -> Icons.Filled.WarningAmber
                    },
                    contentDescription = null,
                    tint = when (linkInfo.status) {
                        UrlSafetyStatus.SAFE_VERIFIED, UrlSafetyStatus.SAFE_CONTACT -> MaterialTheme.colorScheme.primary
                        UrlSafetyStatus.HIGH_RISK_PHISHING, UrlSafetyStatus.SUSPICIOUS_SHORTENER -> MaterialTheme.colorScheme.error
                        UrlSafetyStatus.NEUTRAL -> MaterialTheme.colorScheme.tertiary
                    }
                )
            },
            title = { Text(linkInfo.labelFa) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isDanger) {
                            "${linkInfo.detailFa} این لینک به‌صورت خودکار مسدود و محافظت شده است تا از خطر فیشینگ و سرقت اطلاعات بانکی جلوگیری شود."
                        } else {
                            "${linkInfo.detailFa} — پیش از ورود اطلاعات حساس، آدرس مرورگر را بررسی کنید."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\u2066$url\u2069",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    if (isDanger) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { riskAcknowledged = !riskAcknowledged }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = riskAcknowledged,
                                    onCheckedChange = { riskAcknowledged = it },
                                    modifier = Modifier.testTag("danger_link_ack_checkbox")
                                )
                                Text(
                                    text = "با آگاهی از ریسک امنیتی و فیشینگ، باز کردن این لینک را تأیید می‌کنم",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val safe = SecurityLockHelper.sanitizeExternalUrl(url)
                        pendingLink = null
                        if (safe != null) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe)))
                            }
                        }
                    },
                    enabled = !isDanger || riskAcknowledged,
                    colors = if (isDanger) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier.testTag("confirm_open_link_button")
                ) {
                    Text(if (isDanger) "باز کردن با احتیاط" else "باز کردن در مرورگر")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            copyToClipboard("SMS Link", url, "لینک کپی شد.")
                            pendingLink = null
                        }
                    ) {
                        Text("کپی لینک")
                    }
                    TextButton(onClick = { pendingLink = null }) {
                        Text("انصراف")
                    }
                }
            }
        )
    }

    pendingPhone?.let { phone ->
        AlertDialog(
            onDismissRequest = { pendingPhone = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("شماره تماس / کد دستوری") },
            text = { Text("مایلید با شماره «\u2066${phone.displayText}\u2069» تماس بگیرید یا آن را کپی کنید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        val safeDial = SecurityLockHelper.sanitizeSmsRecipient(phone.dialNumber)
                        pendingPhone = null
                        if (safeDial.isNotBlank()) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$safeDial")))
                            }
                        }
                    }
                ) {
                    Text("شماره‌گیری")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            copyToClipboard("SMS Phone", phone.displayText, "شماره \u2066${phone.displayText}\u2069 کپی شد.")
                            pendingPhone = null
                        }
                    ) {
                        Text("کپی شماره")
                    }
                    TextButton(onClick = { pendingPhone = null }) {
                        Text("بستن")
                    }
                }
            }
        )
    }

    Column(modifier = modifier) {
        if (enableTextSelection) {
            SelectionContainer {
                Text(
                    text = annotatedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    maxLines = maxLines,
                    overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = annotatedText,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
                maxLines = maxLines,
                overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis
            )
        }

        if (entities.links.isNotEmpty() || entities.phoneTokens.isNotEmpty() || entities.numberTokens.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                entities.links.take(3).forEach { link ->
                    val shortHost = link.removePrefix("https://").removePrefix("http://").take(24)
                    AssistChip(
                        onClick = { pendingLink = link },
                        modifier = Modifier.height(28.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "\u2066$shortHost\u2069",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            labelColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primary,
                            leadingIconContentColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primary
                        )
                    )
                }

                entities.phoneTokens.take(3).forEach { phoneToken ->
                    AssistChip(
                        onClick = { pendingPhone = phoneToken },
                        modifier = Modifier.height(28.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "\u2066${phoneToken.displayText}\u2069",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            labelColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.secondary,
                            leadingIconContentColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.secondary
                        )
                    )
                }

                entities.numberTokens.forEach { token ->
                    AssistChip(
                        onClick = {
                            copyToClipboard("SMS Number", token.copyValue, "مقدار \u2066${token.displayText}\u2069 کپی شد.")
                        },
                        modifier = Modifier.height(28.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "کپی ${token.displayText}",
                                modifier = Modifier.size(13.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "\u2066${token.displayText}\u2069",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface,
                            leadingIconContentColor = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }

        if (entities.links.isNotEmpty() && maxLines == Int.MAX_VALUE) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                entities.links.take(2).forEach { link ->
                    val info = remember(link, isContact) { SecurityLockHelper.analyzeUrlSafety(link, isContact) }
                    val cardBg: Color
                    val cardBorder: Color
                    val cardFg: Color
                    val iconVec: ImageVector
                    when (info.status) {
                        UrlSafetyStatus.SAFE_VERIFIED, UrlSafetyStatus.SAFE_CONTACT -> {
                            cardBg = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            cardBorder = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            cardFg = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onPrimaryContainer
                            iconVec = Icons.Filled.Verified
                        }
                        UrlSafetyStatus.SUSPICIOUS_SHORTENER, UrlSafetyStatus.HIGH_RISK_PHISHING -> {
                            cardBg = ext.scamBg
                            cardBorder = ext.scamBorder
                            cardFg = ext.onScam
                            iconVec = if (info.status == UrlSafetyStatus.HIGH_RISK_PHISHING) Icons.Filled.GppBad else Icons.Filled.WarningAmber
                        }
                        UrlSafetyStatus.NEUTRAL -> {
                            cardBg = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceContainerLow
                            cardBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            cardFg = if (isOutgoing) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                            iconVec = Icons.Filled.Language
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cardBg,
                        border = BorderStroke(0.8.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { pendingLink = info.url }
                            .testTag("link_safety_card_${info.status.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = iconVec,
                                contentDescription = info.labelFa,
                                tint = cardFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.labelFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cardFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = info.detailFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cardFg.copy(alpha = 0.88f),
                                    maxLines = 2,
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

@Composable
fun MmsAttachmentPreviewCard(
    sms: SmsEntity,
    isOutgoing: Boolean = false,
    onCopyFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!sms.isMms && sms.attachmentUri.isNullOrBlank() && sms.mmsSubject.isNullOrBlank()) return

    val context = LocalContext.current
    val mime = sms.attachmentMimeType.orEmpty()
    val isImage = mime.startsWith("image/", ignoreCase = true)
    val uriString = sms.attachmentUri
    var showFullImage by remember { mutableStateOf(false) }

    val loadedBitmap by produceState<Bitmap?>(initialValue = null, uriString, isImage) {
        value = if (isImage && !uriString.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(uriString)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    val maxDim = max(bounds.outWidth, bounds.outHeight)
                    var sample = 1
                    while (maxDim / sample > 900) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }.getOrNull()
            }
        } else {
            null
        }
    }

    if (showFullImage && loadedBitmap != null) {
        Dialog(
            onDismissRequest = { showFullImage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.94f),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        bitmap = loadedBitmap!!.asImageBitmap(),
                        contentDescription = sms.attachmentName ?: "تصویر پیامک چندرسانه‌ای MMS",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                    IconButton(
                        onClick = { showFullImage = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "بستن تصویر",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!sms.mmsSubject.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
            ) {
                Text(
                    text = "موضوع MMS: ${sms.mmsSubject}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isOutgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (!uriString.isNullOrBlank()) {
            if (isImage && loadedBitmap != null) {
                Image(
                    bitmap = loadedBitmap!!.asImageBitmap(),
                    contentDescription = sms.attachmentName ?: "تصویر پیوست MMS",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showFullImage = true }
                        .testTag("mms_image_preview_${sms.id}")
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            runCatching {
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(uriString), mime.ifBlank { "*/*" })
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(viewIntent)
                            }.onFailure {
                                onCopyFeedback("برنامه‌ای برای باز کردن این پیوست MMS یافت نشد.")
                            }
                        }
                        .testTag("mms_file_chip_${sms.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isImage) Icons.Filled.Image else Icons.Filled.AttachFile,
                            contentDescription = null,
                            tint = if (isOutgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sms.attachmentName?.takeIf { it.isNotBlank() } ?: if (isImage) "تصویر پیوست MMS" else "فایل پیوست MMS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isOutgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (mime.isNotBlank()) {
                                Text(
                                    text = mime,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOutgoing) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShieldDonutChart(
    totalCount: Int,
    cleanCount: Int,
    blockedCount: Int,
    chartSize: androidx.compose.ui.unit.Dp = 130.dp,
    modifier: Modifier = Modifier
) {
    val cleanRatio = if (totalCount == 0) 1f else cleanCount.toFloat() / totalCount.toFloat()
    val blockedRatio = if (totalCount == 0) 0f else blockedCount.toFloat() / totalCount.toFloat()

    val animClean by animateFloatAsState(
        targetValue = cleanRatio * 360f,
        animationSpec = tween(durationMillis = 650),
        label = "cleanSweep"
    )
    val animBlocked by animateFloatAsState(
        targetValue = blockedRatio * 360f,
        animationSpec = tween(durationMillis = 650),
        label = "blockedSweep"
    )

    val cleanColor = MaterialTheme.colorScheme.primary
    val blockedColor = MaterialTheme.colorScheme.error
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Box(modifier = modifier.size(chartSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val strokeWidth = if (chartSize < 120.dp) 11.dp.toPx() else 14.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            if (totalCount > 0) {
                drawArc(
                    color = cleanColor,
                    startAngle = -90f,
                    sweepAngle = animClean,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                if (animBlocked > 0.5f) {
                    drawArc(
                        color = blockedColor,
                        startAngle = -90f + animClean,
                        sweepAngle = animBlocked,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = toPersianDigits(totalCount.toString()),
                style = if (chartSize < 120.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = "کل پیامک‌ها",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

internal fun resolveThreadMetaBadge(
    thread: SmsThreadSummary,
    currentTab: InboxFilterTab
): Pair<String, Boolean>? {
    val specificEntity = thread.bankNameFa?.takeIf { it.isNotBlank() }
        ?: thread.billTypeFa?.takeIf { it.isNotBlank() }

    val showCategoryLabel = when {
        specificEntity != null -> true
        currentTab == InboxFilterTab.ALL || currentTab == InboxFilterTab.FAVORITES -> true
        (currentTab == InboxFilterTab.CONTACTS ||
            currentTab == InboxFilterTab.NON_CONTACTS ||
            currentTab == InboxFilterTab.SUSPICIOUS) && thread.category != SmsCategory.PERSONAL -> true
        else -> false
    }

    val labelPart = if (showCategoryLabel) {
        specificEntity ?: thread.category.shortLabelFa
    } else {
        null
    }
    val countPart = if (thread.messageCount > 1) {
        "${toPersianDigits(thread.messageCount.toString())} پیام"
    } else {
        null
    }

    return when {
        labelPart != null && countPart != null -> "$labelPart • $countPart" to true
        labelPart != null -> labelPart to true
        countPart != null -> countPart to false
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ThreadSummaryCard(
    thread: SmsThreadSummary,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelectAvatar: () -> Unit = onLongClick,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onMoveSender: () -> Unit = {},
    onDeleteThread: () -> Unit = {},
    currentTab: InboxFilterTab = InboxFilterTab.ALL,
    isContentBlurred: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val appearance = LocalUiAppearance.current
    val (badgeBg, badgeFg) = categoryColors(thread.category)
    val isUnread = thread.unreadCount > 0

    val containerColor = when {
        isSelected -> ext.selectedCardBg
        isUnread -> ext.unreadCardBg
        appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val borderStroke = when {
        isSelected -> BorderStroke(1.8.dp, ext.selectedCardBorder)
        thread.hasScamWarning -> BorderStroke(1.3.dp, ext.scamBorder)
        isUnread -> BorderStroke(1.3.dp, ext.unreadCardBorder)
        thread.isPinned -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
        appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> null
        appearance.cardVisualStyle == CardVisualStyle.ELEVATED -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }

    val cardElevation = when (appearance.cardVisualStyle) {
        CardVisualStyle.ELEVATED -> if (isSelected || isUnread || thread.isPinned) 5.dp else 3.dp
        CardVisualStyle.FLAT_TONAL -> 0.dp
        CardVisualStyle.OUTLINED -> 0.dp
    }

    val clockTime = remember(thread.latestTimestamp) { formatTimeOnlyFa(thread.latestTimestamp) }
    val compactDate = remember(thread.latestTimestamp) { formatCompactDateLabelFa(thread.latestTimestamp) }
    val weekdayLabel = remember(thread.latestTimestamp) { formatWeekdayLabelFa(thread.latestTimestamp) }
    val safeDisplayTitle = remember(thread.displayTitle) { IranianEntityMetadata.formatSenderForRtl(thread.displayTitle) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("thread_card_${thread.normalizedSender}")
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = MaterialTheme.shapes.medium,
        border = borderStroke,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(appearance.uiDensity.cardPaddingDp.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(66.dp)
            ) {
                SelectableAvatarBox(
                    size = 48.dp,
                    cornerRadius = 16.dp,
                    normalBackground = badgeBg,
                    isSelected = isSelected,
                    onToggleSelect = if (isSelectionMode) onClick else onToggleSelectAvatar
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
                    color = if (isUnread) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                    },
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
                            color = if (isUnread) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = compactDate,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = if (isUnread) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (weekdayLabel.isNotBlank()) {
                            Text(
                                text = weekdayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                color = if (isUnread) {
                                    MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (isUnread) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.error
                    ) {
                        Text(
                            text = "${toPersianDigits(thread.unreadCount.toString())} جدید",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onError,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }
                    if (thread.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "گفتگوی سنجاق‌شده",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = safeDisplayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isUnread) FontWeight.ExtraBold else FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = if (thread.isLatestOutgoing) "شما: ${thread.latestBody}" else thread.latestBody,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isUnread) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                if (thread.hasScamWarning) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ext.scamBg,
                        border = BorderStroke(0.6.dp, ext.scamBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GppBad,
                                contentDescription = null,
                                tint = ext.onScam,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "دارای هشدار کلاهبرداری / فیشینگ",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.onScam,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val metaBadge = remember(
                    thread.bankNameFa,
                    thread.billTypeFa,
                    thread.category,
                    thread.messageCount,
                    currentTab
                ) {
                    resolveThreadMetaBadge(thread, currentTab)
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (metaBadge != null) {
                        val (metaText, useCategoryStyle) = metaBadge
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (useCategoryStyle) badgeBg else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (useCategoryStyle) badgeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (thread.isContact) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "مخاطب",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (thread.category == SmsCategory.AD_SPAM) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "تبلیغ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (thread.isUrgent) {
                        UrgentBadgePill()
                    }

                    val threadSimLabel = remember(thread.primarySimSlot, thread.primaryCarrierNameFa) {
                        formatSimCarrierPillLabel(thread.primarySimSlot, thread.primaryCarrierNameFa)
                    }
                    if (threadSimLabel != null) {
                        SimCarrierBadgePill(label = threadSimLabel)
                    }

                    if (thread.hasNotes) {
                        val noteTag = thread.latestNoteTagColor
                        val tagAccent = noteTag?.let { noteTagAccentColor(it) } ?: ext.noteAccent
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (noteTag != null) tagAccent.copy(alpha = 0.14f) else ext.noteBg,
                            border = BorderStroke(0.6.dp, if (noteTag != null) tagAccent.copy(alpha = 0.55f) else ext.noteBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.StickyNote2,
                                    contentDescription = "دارای یادداشت",
                                    tint = tagAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = noteTag?.let { "یادداشت • ${it.titleFa}" } ?: "یادداشت",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (noteTag != null) tagAccent else ext.onNote,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (thread.hasMms) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = "دارای پیوست MMS",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "MMS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (thread.extractedOtp != null) {
                        val displayOtp = remember(thread.latestBody, thread.extractedOtp) {
                            SecurityLockHelper.resolveOtpInOriginalScript(thread.latestBody, thread.extractedOtp)
                        }
                        AssistChip(
                            onClick = { onCopyOtp(displayOtp) },
                            modifier = Modifier.height(26.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_otp),
                                    modifier = Modifier.size(13.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "کپی \u2066$displayOtp\u2069",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                labelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        FilledTonalButton(
                            onClick = onMoveSender,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("thread_move_btn_${thread.normalizedSender}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "انتقال",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("thread_favorite_btn_${thread.normalizedSender}")
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = if (isFavorite) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                                tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("thread_pin_btn_${thread.normalizedSender}")
                        ) {
                            Icon(
                                imageVector = if (thread.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (thread.isPinned) "برداشتن سنجاق" else "سنجاق گفتگو",
                                tint = if (thread.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onDeleteThread,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("thread_delete_btn_${thread.normalizedSender}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_thread),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Displays every individual SMS matching a category tab (Bank, OTP, Bills, Service, Suspicious)
 * with Jalali date/time, Bank/Bill tag, Scam Alert, Distinct Note card, and sleek avatar selection.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryMessageCard(
    sms: SmsEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelectAvatar: () -> Unit = onLongClick,
    onOpenThread: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditNote: () -> Unit = {},
    onCopyOtp: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onDeleteSingle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val appearance = LocalUiAppearance.current
    val (badgeBg, badgeFg) = categoryColors(sms.category)
    val isUnread = !sms.isRead
    val formattedDate = remember(sms.timestamp) { formatFullDateTimeFa(sms.timestamp) }
    val safeDisplayTitle = remember(sms.displayTitle) { IranianEntityMetadata.formatSenderForRtl(sms.displayTitle) }

    val containerColor = when {
        isSelected -> ext.selectedCardBg
        isUnread -> ext.unreadCardBg
        appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val borderStroke = when {
        isSelected -> BorderStroke(1.8.dp, ext.selectedCardBorder)
        sms.isSuspicious -> BorderStroke(1.2.dp, ext.scamBorder)
        sms.hasNote -> BorderStroke(1.1.dp, ext.noteBorder)
        isUnread -> BorderStroke(1.3.dp, ext.unreadCardBorder)
        sms.isPinned -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
        appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> null
        appearance.cardVisualStyle == CardVisualStyle.ELEVATED -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }

    val cardElevation = when (appearance.cardVisualStyle) {
        CardVisualStyle.ELEVATED -> if (isSelected || isUnread || sms.isPinned) 5.dp else 3.dp
        CardVisualStyle.FLAT_TONAL -> 0.dp
        CardVisualStyle.OUTLINED -> 0.dp
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("category_msg_card_${sms.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.medium,
        border = borderStroke,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation)
    ) {
        Column(modifier = Modifier.padding(appearance.uiDensity.cardPaddingDp.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectableAvatarBox(
                    size = 42.dp,
                    cornerRadius = 14.dp,
                    normalBackground = if (sms.isSuspicious) ext.scamBg else badgeBg,
                    isSelected = isSelected,
                    onToggleSelect = if (isSelectionMode) onClick else onToggleSelectAvatar
                ) {
                    Icon(
                        imageVector = if (sms.isSuspicious) Icons.Filled.GppBad else categoryIcon(sms.category),
                        contentDescription = sms.category.titleFa,
                        tint = if (sms.isSuspicious) ext.onScam else badgeFg,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (sms.isPinned) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = "سنجاق‌شده",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = safeDisplayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isUnread) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isUnread) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.error
                            ) {
                                Text(
                                    text = "جدید",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onError,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isUnread) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (sms.extractedOtp != null) {
                    val displayOtp = remember(sms.body, sms.extractedOtp) {
                        SecurityLockHelper.resolveOtpInOriginalScript(sms.body, sms.extractedOtp)
                    }
                    AssistChip(
                        onClick = { onCopyOtp(displayOtp) },
                        modifier = Modifier.height(30.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_otp),
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "\u2066$displayOtp\u2069",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            labelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            leadingIconContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    )
                }
            }

            val catSimLabel = remember(sms.simSlot, sms.carrierNameFa) {
                formatSimCarrierPillLabel(sms.simSlot, sms.carrierNameFa)
            }
            if (sms.isUrgent || catSimLabel != null || sms.bankNameFa != null || sms.billTypeFa != null) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (sms.isUrgent) {
                        UrgentBadgePill()
                    }
                    if (catSimLabel != null) {
                        SimCarrierBadgePill(label = catSimLabel)
                    }
                    sms.bankNameFa?.let { bank ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ext.bankChipBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = ext.onBankChip, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(bank, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ext.onBankChip)
                            }
                        }
                    }
                    sms.billTypeFa?.let { bill ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ext.billChipBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = ext.onBillChip, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(bill, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ext.onBillChip)
                            }
                        }
                    }
                }
            }

            if (sms.isSuspicious && !sms.scamWarningFa.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.scamBg,
                    border = BorderStroke(0.8.dp, ext.scamBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = ext.onScam,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = sms.scamWarningFa,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.onScam
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            RichSmsMessageContent(
                text = sms.body,
                textColor = MaterialTheme.colorScheme.onSurface,
                isOutgoing = false,
                onCopyFeedback = onCopyFeedback,
                maxLines = 6,
                enableTextSelection = false
            )

            if (!sms.noteText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                val noteTag = sms.noteTagEnum
                val tagAccent = noteTag?.let { noteTagAccentColor(it) } ?: ext.noteAccent
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (noteTag != null) tagAccent.copy(alpha = 0.12f) else ext.noteBg,
                    border = BorderStroke(0.8.dp, if (noteTag != null) tagAccent.copy(alpha = 0.5f) else ext.noteBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onEditNote)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.StickyNote2,
                            contentDescription = "یادداشت شخصی",
                            tint = tagAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        if (noteTag != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = tagAccent.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = noteTag.titleFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tagAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = "یادداشت: ${sms.noteText}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (noteTag != null) MaterialTheme.colorScheme.onSurface else ext.onNote
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = onOpenThread) {
                        Text("مشاهده گفتگو")
                    }
                    TextButton(onClick = onEditNote) {
                        Icon(
                            imageVector = Icons.Filled.StickyNote2,
                            contentDescription = null,
                            tint = if (sms.hasNote) ext.noteAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (sms.hasNote) "یادداشت" else "ثبت یادداشت")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "علاقه‌مندی",
                            tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (sms.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (sms.isPinned) "برداشتن سنجاق" else "سنجاق پیامک",
                            tint = if (sms.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDeleteSingle,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "انتقال به سطل زباله",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PaginationFooter(
    loadedCount: Int,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (hasMore) {
            OutlinedButton(
                onClick = onLoadMore,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("load_more_button")
            ) {
                Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نمایش ۳۰ مورد بعدی (نمایش فعلی: ${toPersianDigits(loadedCount.toString())})")
            }
        } else if (loadedCount > 0) {
            Text(
                text = "تمام ${toPersianDigits(loadedCount.toString())} مورد نمایش داده شد",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun BlockedAdCard(
    sms: SmsEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelectAvatar: () -> Unit = onLongClick,
    onQuickRestore: () -> Unit,
    onDeleteSingle: () -> Unit,
    canDelete: Boolean = true,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val appearance = LocalUiAppearance.current
    val formattedDate = remember(sms.timestamp) { formatFullDateTimeFa(sms.timestamp) }
    val safeDisplayTitle = remember(sms.displayTitle) { IranianEntityMetadata.formatSenderForRtl(sms.displayTitle) }
    val visibleTriggers = remember(sms.triggersJoined) { sms.triggers.take(3) }
    val simCarrierLabel = remember(sms.simSlot, sms.carrierNameFa) {
        formatSimCarrierPillLabel(sms.simSlot, sms.carrierNameFa)
    }
    val borderStroke = when {
        isSelected -> BorderStroke(1.8.dp, ext.selectedCardBorder)
        sms.isSuspicious -> BorderStroke(1.2.dp, ext.scamBorder)
        appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> null
        appearance.cardVisualStyle == CardVisualStyle.ELEVATED -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }
    val cardElevation = when (appearance.cardVisualStyle) {
        CardVisualStyle.ELEVATED -> if (isSelected) 5.dp else 3.dp
        CardVisualStyle.FLAT_TONAL -> 0.dp
        CardVisualStyle.OUTLINED -> if (isSelected) 2.dp else 0.5.dp
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("blocked_card_${sms.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.medium,
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> ext.selectedCardBg
                appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> MaterialTheme.colorScheme.surfaceContainerLow
                else -> MaterialTheme.colorScheme.surfaceContainerLowest
            }
        )
    ) {
        Column(modifier = Modifier.padding(appearance.uiDensity.cardPaddingDp.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectableAvatarBox(
                    size = 42.dp,
                    cornerRadius = 14.dp,
                    normalBackground = MaterialTheme.colorScheme.errorContainer,
                    isSelected = isSelected,
                    onToggleSelect = if (isSelectionMode) onClick else onToggleSelectAvatar,
                    selectedColor = ext.selectedCardBorder
                ) {
                    Icon(
                        imageVector = if (sms.isSuspicious) Icons.Filled.GppBad else Icons.Filled.Report,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = safeDisplayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$formattedDate • ${sms.source.labelFa}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "تبلیغ ${toPersianDigits(sms.confidence.toString())}٪",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (simCarrierLabel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                SimCarrierBadgePill(label = simCarrierLabel)
            }

            if (sms.isSuspicious && !sms.scamWarningFa.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.scamBg,
                    border = BorderStroke(0.8.dp, ext.scamBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.onScam, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(sms.scamWarningFa, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ext.onScam)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = sms.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            if (visibleTriggers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleTriggers.forEach { trigger ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = trigger,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalButton(
                    onClick = onQuickRestore,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "معتبر است (انتقال به پیام‌ها)",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onDeleteSingle,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("blocked_card_delete_${sms.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = if (canDelete) "حذف مستقیم تبلیغ" else "حذف مستقیم تبلیغ (ویژه VIP)",
                            tint = if (canDelete) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
                            }
                        )
                        if (!canDelete) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BlockedAdThreadCard(
    thread: SmsThreadSummary,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelectAvatar: () -> Unit = onLongClick,
    onQuickRestore: () -> Unit,
    onDeleteThread: () -> Unit,
    canDelete: Boolean = true,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val appearance = LocalUiAppearance.current
    val formattedTime = remember(thread.latestTimestamp) { formatRelativeTimeFa(thread.latestTimestamp) }
    val safeDisplayTitle = remember(thread.displayTitle) { IranianEntityMetadata.formatSenderForRtl(thread.displayTitle) }
    val threadSimLabel = remember(thread.primarySimSlot, thread.primaryCarrierNameFa) {
        formatSimCarrierPillLabel(thread.primarySimSlot, thread.primaryCarrierNameFa)
    }

    val borderStroke = when {
        isSelected -> BorderStroke(1.8.dp, ext.selectedCardBorder)
        thread.hasScamWarning -> BorderStroke(1.3.dp, ext.scamBorder)
        appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> null
        else -> BorderStroke(0.9.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
    }

    val cardElevation = when (appearance.cardVisualStyle) {
        CardVisualStyle.ELEVATED -> if (isSelected) 5.dp else 3.dp
        CardVisualStyle.FLAT_TONAL -> 0.dp
        CardVisualStyle.OUTLINED -> if (isSelected) 2.dp else 0.5.dp
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("blocked_thread_card_${thread.normalizedSender}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.medium,
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> ext.selectedCardBg
                appearance.cardVisualStyle == CardVisualStyle.FLAT_TONAL -> MaterialTheme.colorScheme.surfaceContainerLow
                else -> MaterialTheme.colorScheme.surfaceContainerLowest
            }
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
                    normalBackground = MaterialTheme.colorScheme.errorContainer,
                    isSelected = isSelected,
                    onToggleSelect = if (isSelectionMode) onClick else onToggleSelectAvatar,
                    selectedColor = ext.selectedCardBorder
                ) {
                    Icon(
                        imageVector = if (thread.hasScamWarning) Icons.Filled.GppBad else Icons.Filled.Report,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = safeDisplayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "${toPersianDigits(thread.messageCount.toString())} پیام تبلیغاتی",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (threadSimLabel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                SimCarrierBadgePill(label = threadSimLabel)
            }

            if (thread.hasScamWarning) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.scamBg,
                    border = BorderStroke(0.8.dp, ext.scamBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = ext.onScam, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "دارای پیام مشکوک یا کلاهبرداری از این سرشماره",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.onScam,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = thread.latestBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalButton(
                    onClick = onQuickRestore,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (thread.messageCount > 1) "معتبر است (انتقال همه)" else "معتبر است (انتقال به پیام‌ها)",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDeleteThread,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("blocked_thread_delete_${thread.normalizedSender}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = if (canDelete) "حذف مستقیم تبلیغات سرشماره" else "حذف مستقیم تبلیغات سرشماره (ویژه VIP)",
                                tint = if (canDelete) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
                                }
                            )
                            if (!canDelete) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmsDetailBottomSheet(
    sms: SmsEntity,
    isFavorite: Boolean,
    hasGeminiKey: Boolean,
    isAiLoading: Boolean,
    onDismiss: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePin: () -> Unit,
    onEditNote: () -> Unit = {},
    onAnalyzeWithAi: () -> Unit,
    onOverride: (markAsAd: Boolean, addRule: Boolean, targetCategory: SmsCategory?, reportAsSpam: Boolean) -> Unit,
    onDelete: () -> Unit,
    isVipActive: Boolean = false,
    onMarkSuspicious: (addRule: Boolean, reportToServer: Boolean) -> Unit = { _, _ -> }
) {
    val ext = LocalExtendedColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rememberSenderRule by remember(sms.id) { mutableStateOf(false) }
    var reportSenderAsSpam by remember(sms.id) { mutableStateOf(true) }
    var showCategoryRestoreDialog by remember(sms.id) { mutableStateOf(false) }
    val (badgeBg, badgeFg) = categoryColors(sms.category)

    if (showCategoryRestoreDialog) {
        RestoreCategoryPickerDialog(
            senderTitle = IranianEntityMetadata.formatSenderForRtl(sms.displayTitle),
            currentCategory = sms.category,
            allowAdSpamOption = !sms.isAd,
            initialWhitelist = rememberSenderRule,
            onConfirm = { chosenCategory, addRule, reportAsSpam ->
                showCategoryRestoreDialog = false
                onOverride(chosenCategory == SmsCategory.AD_SPAM, addRule, chosenCategory, reportAsSpam)
            },
            onDismiss = { showCategoryRestoreDialog = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = IranianEntityMetadata.formatSenderForRtl(sms.displayTitle),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${IranianEntityMetadata.formatSenderForRtl(sms.sender)} • ${formatFullDateTimeFa(sms.timestamp)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                    Text(
                        text = "${sms.bankNameFa ?: sms.billTypeFa ?: sms.category.titleFa} (${toPersianDigits(sms.confidence.toString())}٪)",
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            val detailSimLabel = remember(sms.simSlot, sms.carrierNameFa) {
                formatSimCarrierPillLabel(sms.simSlot, sms.carrierNameFa)
            }
            if (sms.isUrgent || detailSimLabel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (sms.isUrgent) {
                        UrgentBadgePill()
                        sms.urgencyReasonFa?.takeIf { it.isNotBlank() }?.let { reason ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (detailSimLabel != null) {
                        SimCarrierBadgePill(label = detailSimLabel)
                    }
                }
            }

            if (sms.isSuspicious && !sms.scamWarningFa.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.scamBg,
                    border = BorderStroke(1.dp, ext.scamBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.GppBad, contentDescription = null, tint = ext.onScam)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = sms.scamWarningFa,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.onScam
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onCopyText(sms.body) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("کپی کل متن", style = MaterialTheme.typography.labelMedium)
                }

                FilledTonalButton(
                    onClick = onEditNote,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.StickyNote2,
                        contentDescription = null,
                        tint = if (sms.hasNote) ext.noteAccent else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (sms.hasNote) "ویرایش یادداشت" else "افزودن یادداشت",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                FilledTonalButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = if (isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFavorite) "نشان‌شده" else "افزودن به علاقه‌مندی",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                if (!sms.isAd) {
                    FilledTonalButton(
                        onClick = onTogglePin,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (sms.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (sms.isPinned) "سنجاق شده" else "سنجاق پیام",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (!sms.noteText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                val noteTag = sms.noteTagEnum
                val tagAccent = noteTag?.let { noteTagAccentColor(it) } ?: ext.noteAccent
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (noteTag != null) tagAccent.copy(alpha = 0.12f) else ext.noteBg,
                    border = BorderStroke(1.dp, if (noteTag != null) tagAccent.copy(alpha = 0.55f) else ext.noteBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onEditNote)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.StickyNote2, contentDescription = null, tint = tagAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        if (noteTag != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = tagAccent.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = noteTag.titleFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tagAccent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = "یادداشت شما: ${sms.noteText}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (noteTag != null) MaterialTheme.colorScheme.onSurface else ext.onNote
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            MmsAttachmentPreviewCard(
                sms = sms,
                isOutgoing = sms.isOutgoing,
                onCopyFeedback = onCopyFeedback
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                RichSmsMessageContent(
                    text = sms.body,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    isOutgoing = false,
                    onCopyFeedback = onCopyFeedback,
                    isContact = sms.isContact,
                    modifier = Modifier.padding(16.dp)
                )
            }

            if (sms.extractedOtp != null) {
                val displayOtp = remember(sms.body, sms.extractedOtp) {
                    SecurityLockHelper.resolveOtpInOriginalScript(sms.body, sms.extractedOtp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { onCopyOtp(displayOtp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("کپی کد تایید: \u2066$displayOtp\u2069")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "تحلیل تشخیص (${sms.source.labelFa}):",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = sms.reasonFa,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (sms.triggers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sms.triggers.forEach { trigger ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                                ) {
                                    Text(
                                        text = trigger,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FilledTonalButton(
                onClick = onAnalyzeWithAi,
                enabled = !isAiLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                if (isAiLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("در حال بررسی با هوش مصنوعی Gemini...")
                } else {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (hasGeminiKey) "بررسی دقیق‌تر با کلید Gemini شما"
                        else "بررسی با هوش مصنوعی (افزودن کلید رایگان در تنظیمات)"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { rememberSenderRule = !rememberSenderRule }
                    .padding(vertical = 2.dp)
            ) {
                Checkbox(
                    checked = rememberSenderRule,
                    onCheckedChange = { rememberSenderRule = it },
                    modifier = Modifier.testTag("detail_remember_rule_checkbox")
                )
                Text(
                    text = if (sms.isAd) {
                        "فرستنده (${sms.sender}) را برای همیشه در لیست سفید بگذار"
                    } else {
                        "فرستنده (${sms.sender}) را برای همیشه در لیست سیاه مسدود کن"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (!sms.isAd) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { reportSenderAsSpam = !reportSenderAsSpam }
                        .padding(vertical = 2.dp)
                ) {
                    Checkbox(
                        checked = reportSenderAsSpam,
                        onCheckedChange = { reportSenderAsSpam = it },
                        modifier = Modifier.testTag("detail_report_spam_checkbox")
                    )
                    Text(
                        text = "گزارش سرشماره (${sms.sender}) به دیتابیس تبلیغات و صف سرور",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sms.isAd) {
                    Button(
                        onClick = { showCategoryRestoreDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("معتبر است (انتقال به پیام‌ها)")
                    }
                } else {
                    Button(
                        onClick = { onOverride(true, rememberSenderRule, SmsCategory.AD_SPAM, reportSenderAsSpam) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("detail_mark_spam_button")
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("تبلیغ و گزارش", maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = { showCategoryRestoreDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("detail_move_category_button")
                    ) {
                        Text("تغییر دسته", maxLines = 1)
                    }
                }

                val canDeleteThis = !sms.isAd || isVipActive
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = if (canDeleteThis) "حذف تکی پیامک" else "حذف مستقیم تبلیغ (ویژه VIP)",
                            tint = if (canDeleteThis) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
                            }
                        )
                        if (!canDeleteThis) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(12.dp)
                            )
                        }
                    }
                }
            }

            if (!sms.isAd && !sms.isSuspicious) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onMarkSuspicious(true, reportSenderAsSpam) },
                    border = BorderStroke(1.dp, ext.scamBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.onScam),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("detail_mark_suspicious_button")
                ) {
                    Icon(Icons.Filled.GppBad, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مشکوک و هشدار (ثبت و گزارش سرشماره)", maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun AppLockScreen(
    onVerifyPin: suspend (String) -> Boolean,
    expectedPinLength: Int = 0,
    biometricEnabled: Boolean = false,
    biometricAvailable: Boolean = false,
    onBiometricUnlockClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { /* Prevent back-button bypass while locked */ }

    val scope = rememberCoroutineScope()
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var autoPrompted by remember { mutableStateOf(false) }

    val configuredLength = expectedPinLength.takeIf { it in 4..8 } ?: 0
    val boxCount = if (configuredLength > 0) {
        configuredLength
    } else {
        maxOf(4, enteredPin.length.coerceAtMost(8))
    }

    LaunchedEffect(biometricEnabled, biometricAvailable) {
        if (biometricEnabled && biometricAvailable && !autoPrompted) {
            autoPrompted = true
            onBiometricUnlockClick()
        }
    }

    fun verifyPinAsync(candidate: String) {
        if (isVerifying || candidate.length < 4) return
        isVerifying = true
        scope.launch {
            val ok = try {
                onVerifyPin(candidate)
            } finally {
                isVerifying = false
            }
            if (ok) {
                enteredPin = ""
                isError = false
            } else {
                isError = true
                enteredPin = ""
            }
        }
    }

    fun submitDigit(digit: String) {
        val maxLen = if (configuredLength > 0) configuredLength else 8
        if (isVerifying || enteredPin.length >= maxLen) return
        val next = enteredPin + digit
        enteredPin = next
        isError = false
        if (configuredLength > 0 && next.length == configuredLength) {
            verifyPinAsync(next)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "قفل امنیتی برنامه",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "AMessage قفل است",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        isError -> "رمز عبور اشتباه است، دوباره تلاش کنید"
                        isVerifying -> "در حال بررسی رمز عبور..."
                        configuredLength > 0 -> "رمز ${toPersianDigits(configuredLength.toString())} رقمی خود را وارد کنید"
                        else -> "برای مشاهده پیامک‌ها رمز عبور را وارد کنید"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val boxSize = if (boxCount <= 6) 44.dp else 36.dp
                    val boxSpacing = if (boxCount <= 6) 10.dp else 6.dp
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(boxSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("app_lock_pin_boxes")
                    ) {
                        repeat(boxCount) { idx ->
                            val filled = idx < enteredPin.length
                            val isActive = idx == enteredPin.length && !isError
                            val borderColor = when {
                                isError -> MaterialTheme.colorScheme.error
                                filled || isActive -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                            val containerBg = when {
                                isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                                filled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = containerBg,
                                border = BorderStroke(
                                    width = if (isActive || filled || isError) 1.5.dp else 1.dp,
                                    color = borderColor
                                ),
                                modifier = Modifier
                                    .size(boxSize)
                                    .testTag("app_lock_pin_box_$idx")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (filled) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isError) MaterialTheme.colorScheme.error
                                                    else MaterialTheme.colorScheme.primary
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (biometricEnabled && biometricAvailable) {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = onBiometricUnlockClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("app_lock_biometric_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = stringResource(R.string.cd_biometric_unlock),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ورود با اثر انگشت / تشخیص چهره")
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    rows.forEach { rowDigits ->
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            rowDigits.forEach { digit ->
                                PinPadButton(
                                    label = toPersianDigits(digit),
                                    onClick = { submitDigit(digit) }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Surface(
                            onClick = {
                                if (!isVerifying && enteredPin.isNotEmpty()) {
                                    enteredPin = enteredPin.dropLast(1)
                                    isError = false
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "حذف رقم"
                                )
                            }
                        }

                        PinPadButton(
                            label = toPersianDigits("0"),
                            onClick = { submitDigit("0") }
                        )

                        val canSubmitManually = !isVerifying && enteredPin.length >= 4
                        Surface(
                            onClick = {
                                if (canSubmitManually) {
                                    verifyPinAsync(enteredPin)
                                }
                            },
                            shape = CircleShape,
                            color = if (canSubmitManually) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "تأیید رمز",
                                    tint = if (enteredPin.length >= 4) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun RestoreCategoryPickerDialog(
    senderTitle: String,
    currentCategory: SmsCategory = SmsCategory.AD_SPAM,
    allowAdSpamOption: Boolean = false,
    initialWhitelist: Boolean = false,
    onConfirm: (SmsCategory, addRule: Boolean, reportAsSpam: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val categories = remember(allowAdSpamOption) {
        buildList {
            add(SmsCategory.PERSONAL)
            add(SmsCategory.BANK_IMPORTANT)
            add(SmsCategory.OTP_SECURITY)
            add(SmsCategory.BILLS)
            add(SmsCategory.SERVICE_BILL)
            if (allowAdSpamOption) {
                add(SmsCategory.AD_SPAM)
            }
        }
    }
    var selectedCategory by remember(currentCategory, allowAdSpamOption) {
        mutableStateOf(
            if (allowAdSpamOption && currentCategory != SmsCategory.AD_SPAM) SmsCategory.AD_SPAM
            else SmsCategory.PERSONAL
        )
    }
    var addSenderRule by remember { mutableStateOf(initialWhitelist) }
    var reportAsSpam by remember { mutableStateOf(true) }

    val isMovingToSpam = selectedCategory == SmsCategory.AD_SPAM

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isMovingToSpam) Icons.Filled.Report else Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = if (isMovingToSpam) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(if (allowAdSpamOption) "تغییر دسته‌بندی یا گزارش تبلیغ" else "انتقال پیامک به دسته‌بندی") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "انتخاب کنید پیامک «$senderTitle» به کدام دسته منتقل شود:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                categories.forEach { cat ->
                    val (bg, fg) = categoryColors(cat)
                    val isSelected = selectedCategory == cat
                    Surface(
                        onClick = { selectedCategory = cat },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) bg else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.8.dp,
                            color = if (isSelected) {
                                if (cat == SmsCategory.AD_SPAM) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("category_picker_option_${cat.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = null,
                                    tint = if (isSelected) fg else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = cat.titleFa,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) fg else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "انتخاب‌شده",
                                    tint = if (cat == SmsCategory.AD_SPAM) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { addSenderRule = !addSenderRule }
                        .padding(top = 4.dp)
                ) {
                    Checkbox(
                        checked = addSenderRule,
                        onCheckedChange = { addSenderRule = it }
                    )
                    Text(
                        text = if (isMovingToSpam) {
                            "این سرشماره همیشه در لیست سیاه مسدود بماند"
                        } else {
                            "این فرستنده همیشه در لیست سفید بماند"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (isMovingToSpam) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { reportAsSpam = !reportAsSpam }
                    ) {
                        Checkbox(
                            checked = reportAsSpam,
                            onCheckedChange = { reportAsSpam = it }
                        )
                        Text(
                            text = "گزارش سرشماره به دیتابیس تبلیغات و ارسال به سرور",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedCategory, addSenderRule, isMovingToSpam && reportAsSpam) },
                colors = if (isMovingToSpam) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("confirm_restore_category_btn")
            ) {
                Text(if (isMovingToSpam) "انتقال و گزارش تبلیغ" else "انتقال به دسته انتخابی")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
fun MoveSenderTabDialog(
    thread: SmsThreadSummary,
    currentInboxTab: InboxFilterTab,
    onSelectTarget: (target: MoveThreadTarget, rememberRule: Boolean, reportAdToServer: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val safeSenderTitle = remember(thread.displayTitle) {
        IranianEntityMetadata.formatSenderForRtl(thread.displayTitle)
    }
    var rememberRule by remember(thread.normalizedSender) { mutableStateOf(true) }
    var reportAdToServer by remember(thread.normalizedSender) { mutableStateOf(true) }

    val currentTarget = remember(currentInboxTab, thread) {
        when (currentInboxTab) {
            InboxFilterTab.CONTACTS -> MoveThreadTarget.CONTACTS
            InboxFilterTab.NON_CONTACTS -> MoveThreadTarget.NON_CONTACTS
            InboxFilterTab.BANK_IMPORTANT -> MoveThreadTarget.BANK_IMPORTANT
            InboxFilterTab.OTP_SECURITY -> MoveThreadTarget.OTP_SECURITY
            InboxFilterTab.BILLS -> MoveThreadTarget.BILLS
            InboxFilterTab.SERVICE_BILL -> MoveThreadTarget.SERVICE_BILL
            InboxFilterTab.SUSPICIOUS -> MoveThreadTarget.SUSPICIOUS
            InboxFilterTab.ALL, InboxFilterTab.FAVORITES -> when {
                thread.hasScamWarning -> MoveThreadTarget.SUSPICIOUS
                thread.category == SmsCategory.BANK_IMPORTANT -> MoveThreadTarget.BANK_IMPORTANT
                thread.category == SmsCategory.OTP_SECURITY -> MoveThreadTarget.OTP_SECURITY
                thread.category == SmsCategory.BILLS -> MoveThreadTarget.BILLS
                thread.category == SmsCategory.SERVICE_BILL -> MoveThreadTarget.SERVICE_BILL
                thread.isContact -> MoveThreadTarget.CONTACTS
                else -> MoveThreadTarget.NON_CONTACTS
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("انتقال سرشماره به تب دیگر") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "انتخاب کنید «$safeSenderTitle» (${toPersianDigits(thread.messageCount.toString())} پیام) به کدام بخش منتقل شود. پس از انتخاب، این سرشماره از تب اشتباه حذف و به بخش انتخابی منتقل می‌شود:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                MoveThreadTarget.entries.forEach { target ->
                    val isCurrent = target == currentTarget
                    val (bgColor, fgColor, iconVec) = when (target) {
                        MoveThreadTarget.CONTACTS -> Triple(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            MaterialTheme.colorScheme.onPrimaryContainer,
                            Icons.Filled.Contacts
                        )
                        MoveThreadTarget.NON_CONTACTS -> Triple(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            MaterialTheme.colorScheme.onSecondaryContainer,
                            Icons.Filled.PersonOutline
                        )
                        MoveThreadTarget.BANK_IMPORTANT -> {
                            val (cBg, cFg) = categoryColors(SmsCategory.BANK_IMPORTANT)
                            Triple(cBg, cFg, categoryIcon(SmsCategory.BANK_IMPORTANT))
                        }
                        MoveThreadTarget.OTP_SECURITY -> {
                            val (cBg, cFg) = categoryColors(SmsCategory.OTP_SECURITY)
                            Triple(cBg, cFg, categoryIcon(SmsCategory.OTP_SECURITY))
                        }
                        MoveThreadTarget.BILLS -> {
                            val (cBg, cFg) = categoryColors(SmsCategory.BILLS)
                            Triple(cBg, cFg, categoryIcon(SmsCategory.BILLS))
                        }
                        MoveThreadTarget.SERVICE_BILL -> {
                            val (cBg, cFg) = categoryColors(SmsCategory.SERVICE_BILL)
                            Triple(cBg, cFg, categoryIcon(SmsCategory.SERVICE_BILL))
                        }
                        MoveThreadTarget.SUSPICIOUS -> Triple(
                            ext.scamBg,
                            ext.onScam,
                            Icons.Filled.GppBad
                        )
                        MoveThreadTarget.AD_SPAM -> Triple(
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                            Icons.Filled.Report
                        )
                    }

                    val borderColor = when {
                        target == MoveThreadTarget.AD_SPAM -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        target == MoveThreadTarget.SUSPICIOUS -> ext.scamBorder
                        isCurrent -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    }

                    Surface(
                        onClick = {
                            onSelectTarget(
                                target,
                                rememberRule,
                                (target == MoveThreadTarget.AD_SPAM || target == MoveThreadTarget.SUSPICIOUS) && reportAdToServer
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent || target == MoveThreadTarget.AD_SPAM || target == MoveThreadTarget.SUSPICIOUS) {
                            bgColor
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(if (isCurrent) 1.5.dp else 0.8.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("move_target_${target.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconVec,
                                    contentDescription = null,
                                    tint = fgColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.titleFa,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (target == MoveThreadTarget.AD_SPAM || target == MoveThreadTarget.SUSPICIOUS) {
                                        fgColor
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = target.subtitleFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (target == MoveThreadTarget.AD_SPAM || target == MoveThreadTarget.SUSPICIOUS) {
                                        fgColor.copy(alpha = 0.82f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCurrent) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = "فعلی",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { rememberRule = !rememberRule }
                ) {
                    Checkbox(
                        checked = rememberRule,
                        onCheckedChange = { rememberRule = it },
                        modifier = Modifier.testTag("move_remember_rule_checkbox")
                    )
                    Text(
                        text = "برای پیام‌های آینده این سرشماره هم اعمال شود",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { reportAdToServer = !reportAdToServer }
                ) {
                    Checkbox(
                        checked = reportAdToServer,
                        onCheckedChange = { reportAdToServer = it },
                        modifier = Modifier.testTag("move_report_ad_checkbox")
                    )
                    Text(
                        text = "در صورت انتقال به تبلیغات یا مشکوک و هشدار، سرشماره در بانک سرور ثبت شود",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        }
    )
}

@Composable
fun AskSimSlotDialog(
    availableSims: List<com.example.sms.SimSlotInfo>,
    onSelectSlot: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val simChoices = remember(availableSims) {
        if (availableSims.isNotEmpty()) availableSims
        else listOf(
            com.example.sms.SimSlotInfo(1, null, "سیم‌کارت ۱", "سیم‌کارت ۱"),
            com.example.sms.SimSlotInfo(2, null, "سیم‌کارت ۲", "سیم‌کارت ۲")
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("انتخاب سیم‌کارت برای ارسال") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "می‌خواهید این پیامک با کدام سیم‌کارت ارسال شود؟",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                simChoices.forEach { sim ->
                    Surface(
                        onClick = { onSelectSlot(sim.slotNumber) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ask_sim_option_${sim.slotNumber}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = sim.carrierName.ifBlank { "سیم‌کارت ${toPersianDigits(sim.slotNumber.toString())}" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "سیم‌کارت ${toPersianDigits(sim.slotNumber.toString())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "ارسال",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun PinPadButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        tonalElevation = 1.dp,
        modifier = Modifier.size(68.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AnimatedSyncProgressCard(
    syncProgress: Pair<Int, Int>?,
    modifier: Modifier = Modifier
) {
    val (done, total) = syncProgress ?: (0 to 0)
    val rawRatio = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedRatio by animateFloatAsState(
        targetValue = rawRatio,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "syncProgressRatio"
    )
    val percentInt = (animatedRatio * 100f).toInt().coerceIn(0, 100)

    val infiniteTransition = rememberInfiniteTransition(label = "syncAnim")
    val iconRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "syncIconRotation"
    )
    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "syncShimmer"
    )

    val stageLabel = when {
        total <= 0 -> "در حال اسکن صندوق پیامک..."
        animatedRatio < 0.35f -> "در حال اسکن و استخراج پیامک‌ها..."
        animatedRatio < 0.85f -> "پالایش هوشمند و دسته‌بندی پیام‌ها..."
        else -> "نهایی‌سازی و بروزرسانی آمار..."
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val trackColor = MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = primaryContainer.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.38f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("animated_sync_progress_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(primaryColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = "در حال بروزرسانی",
                            tint = primaryColor,
                            modifier = Modifier
                                .size(19.dp)
                                .rotate(iconRotation)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stageLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (total > 0) {
                            Text(
                                text = "${toPersianDigits(done.toString())} از ${toPersianDigits(total.toString())} پیامک",
                                style = MaterialTheme.typography.labelSmall,
                                color = onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                if (total > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = primaryColor
                    ) {
                        Text(
                            text = "${toPersianDigits(percentInt.toString())}٪",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(trackColor)
            ) {
                if (total > 0) {
                    val fillFraction = animatedRatio.coerceAtLeast(0.03f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        primaryColor,
                                        MaterialTheme.colorScheme.secondary,
                                        primaryColor
                                    )
                                )
                            )
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .height(10.dp)
                    ) {
                        val bandWidth = size.width * 0.35f
                        val startX = shimmerOffset * (size.width + bandWidth) - bandWidth
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.42f),
                                    Color.Transparent
                                ),
                                start = Offset(startX, 0f),
                                end = Offset(startX + bandWidth, size.height)
                            )
                        )
                    }
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    ) {
                        val bandWidth = size.width * 0.42f
                        val startX = shimmerOffset * (size.width + bandWidth) - bandWidth
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    primaryColor.copy(alpha = 0.85f),
                                    Color.Transparent
                                ),
                                start = Offset(startX, 0f),
                                end = Offset(startX + bandWidth, size.height)
                            )
                        )
                    }
                }
            }
        }
    }
}

