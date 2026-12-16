package com.example.data.export

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.SmsEntity
import com.example.data.model.AppThemeSkin
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.NoteTagColor
import com.example.domain.classifier.IranianEntityMetadata
import com.example.security.SecurityLockHelper
import com.example.ui.theme.CUSTOM_FONTS_ASSET_DIR
import com.example.ui.theme.FONT_KEY_BUILTIN_IRANSANS
import com.example.ui.theme.FONT_KEY_BUILTIN_VAZIRMATN
import com.example.ui.theme.listAssetFontOptions
import com.example.ui.theme.skinPreviewSwatches
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** قالب خروجی گفتگو */
enum class ChatExportFormat { PDF, TEXT }

/** اقدام کاربر در منوی خروجی و چاپ گفتگو */
enum class ChatExportAction {
    PRINT,
    SAVE_PDF,
    SHARE_PDF,
    SHARE_TEXT
}

/** تنظیمات ظاهری خروجی شبیه‌سازی‌شده صفحه چت */
data class ChatExportAppearance(
    val bubbleStyle: ChatBubbleStyle = ChatBubbleStyle.MODERN,
    val primaryColorInt: Int = 0xFF046C58.toInt(),
    val primaryContainerColorInt: Int = 0xFFC9F2E3.toInt(),
    val onPrimaryContainerColorInt: Int = 0xFF002119.toInt(),
    val secondaryContainerColorInt: Int = 0xFFD6EEF8.toInt(),
    val onSecondaryContainerColorInt: Int = 0xFF052430.toInt(),
    val selectedFontKey: String = ""
) {
    companion object {
        fun fromTheme(
            themeSkin: AppThemeSkin,
            bubbleStyle: ChatBubbleStyle,
            selectedFontKey: String = ""
        ): ChatExportAppearance {
            val (primary, _, primaryContainer) = skinPreviewSwatches(themeSkin, darkTheme = false)
            fun composeColorToInt(c: androidx.compose.ui.graphics.Color): Int {
                val a = (c.alpha * 255f).roundToInt().coerceIn(0, 255)
                val r = (c.red * 255f).roundToInt().coerceIn(0, 255)
                val g = (c.green * 255f).roundToInt().coerceIn(0, 255)
                val b = (c.blue * 255f).roundToInt().coerceIn(0, 255)
                return Color.argb(a, r, g, b)
            }
            val pInt = composeColorToInt(primary)
            val pcInt = composeColorToInt(primaryContainer)
            return ChatExportAppearance(
                bubbleStyle = bubbleStyle,
                primaryColorInt = pInt,
                primaryContainerColorInt = pcInt,
                onPrimaryContainerColorInt = darkenColor(pInt, 0.45f),
                selectedFontKey = selectedFontKey
            )
        }

        private fun darkenColor(color: Int, factor: Float): Int {
            val r = (Color.red(color) * factor).roundToInt().coerceIn(0, 255)
            val g = (Color.green(color) * factor).roundToInt().coerceIn(0, 255)
            val b = (Color.blue(color) * factor).roundToInt().coerceIn(0, 255)
            return Color.rgb(r, g, b)
        }
    }
}

/**
 * خروجی گرفتن و چاپ کل یک گفتگو به صورت PDF شبیه‌سازی‌شده‌ی دقیق صفحه چت
 * (با فونت فارسی، حباب‌های چپ/راست RTL، برچسب‌های بانک/قبض/فوری/سیم‌کارت، یادداشت،
 * کد تایید، هشدار فیشینگ، شماره‌صفحه و پشتیبانی از چاپ مستقیم اندروید) یا فایل متنی.
 */
object ChatExportManager {

    const val DEFAULT_PAGE_WIDTH = 595 // A4 width at 72dpi
    const val DEFAULT_PAGE_HEIGHT = 842 // A4 height at 72dpi

    private const val PAGE_MARGIN_X = 28f
    private const val PAGE_MARGIN_TOP = 26f
    private const val FOOTER_RESERVED_HEIGHT = 38f
    private const val BUBBLE_PAD_H = 12f
    private const val BUBBLE_PAD_V = 9f
    private const val BUBBLE_GAP_Y = 9f

    fun toPersianDigits(input: String): String {
        val fa = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return input.map { if (it.isDigit()) fa[it - '0'] else it }.joinToString("")
    }

    fun suggestedFileName(displayTitle: String, ext: String): String {
        val safeSender = displayTitle.ifBlank { "chat" }
            .replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF_-]"), "_")
            .trim('_')
            .ifBlank { "chat" }
            .take(36)
        val stamp = System.currentTimeMillis() / 1000L
        return "AMessage_${safeSender}_$stamp.$ext"
    }

    /** خروجی کل گفتگو در پوشه exports/ برای اشتراک‌گذاری */
    fun exportThread(
        context: Context,
        displayTitle: String,
        messages: List<SmsEntity>,
        format: ChatExportFormat,
        rawAddress: String = displayTitle,
        appearance: ChatExportAppearance = ChatExportAppearance()
    ): File? {
        return try {
            val dir = File(context.filesDir, "exports").apply { if (!exists()) mkdirs() }
            val ext = if (format == ChatExportFormat.PDF) "pdf" else "txt"
            val out = File(dir, suggestedFileName(displayTitle.ifBlank { messages.firstOrNull()?.sender ?: "chat" }, ext))
            when (format) {
                ChatExportFormat.PDF -> {
                    val ok = FileOutputStream(out).use { fos ->
                        writePdfToOutputStream(
                            context = context,
                            outputStream = fos,
                            displayTitle = displayTitle,
                            rawAddress = rawAddress,
                            messages = messages,
                            appearance = appearance
                        )
                    }
                    if (ok) out else null
                }
                ChatExportFormat.TEXT -> {
                    out.writeText(buildPlainTextExport(displayTitle, rawAddress, messages))
                    out
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** نوشتن PDF شبیه‌سازی‌شده چت روی هر OutputStream دلخواه (فایل اشتراک یا SAF Save-as-PDF) */
    fun writePdfToOutputStream(
        context: Context,
        outputStream: OutputStream,
        displayTitle: String,
        rawAddress: String,
        messages: List<SmsEntity>,
        appearance: ChatExportAppearance = ChatExportAppearance(),
        pageWidth: Int = DEFAULT_PAGE_WIDTH,
        pageHeight: Int = DEFAULT_PAGE_HEIGHT
    ): Boolean {
        val document = PdfDocument()
        return try {
            val prepared = prepareChatDocument(
                context = context,
                displayTitle = displayTitle,
                rawAddress = rawAddress,
                messages = messages,
                appearance = appearance,
                pageWidth = pageWidth,
                pageHeight = pageHeight
            )
            for (pageIndex in prepared.pages.indices) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                renderPage(
                    canvas = page.canvas,
                    prepared = prepared,
                    pageIndex = pageIndex
                )
                document.finishPage(page)
            }
            document.writeTo(outputStream)
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { document.close() }
        }
    }

    /** چاپ مستقیم گفتگو با پیش‌نمایش و ابزار استاندارد پرینت اندروید */
    fun printThread(
        activity: Activity,
        displayTitle: String,
        rawAddress: String,
        messages: List<SmsEntity>,
        appearance: ChatExportAppearance = ChatExportAppearance(),
        onStartedOrFailed: (started: Boolean, errorMsg: String?) -> Unit = { _, _ -> }
    ) {
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            onStartedOrFailed(false, "سرویس چاپ در این دستگاه در دسترس نیست.")
            return
        }
        val cleanTitle = displayTitle.ifBlank { rawAddress.ifBlank { "گفتگو" } }
        val jobName = "AMessage - $cleanTitle"
        val adapter = ChatPrintDocumentAdapter(
            context = activity,
            jobName = jobName,
            displayTitle = cleanTitle,
            rawAddress = rawAddress,
            messages = messages,
            appearance = appearance
        )
        runCatching {
            val defaultAttrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, defaultAttrs)
            onStartedOrFailed(true, null)
        }.onFailure { err ->
            onStartedOrFailed(false, "شروع چاپ با خطا مواجه شد: ${err.localizedMessage ?: "خطای ناشناخته"}")
        }
    }

    private class ChatPrintDocumentAdapter(
        private val context: Context,
        private val jobName: String,
        private val displayTitle: String,
        private val rawAddress: String,
        private val messages: List<SmsEntity>,
        private val appearance: ChatExportAppearance
    ) : PrintDocumentAdapter() {

        private var activeAttributes: PrintAttributes? = null
        private var cachedPrepared: PreparedDocument? = null
        private var cachedWidth: Int = 0
        private var cachedHeight: Int = 0

        private fun resolvePageDimensions(attrs: PrintAttributes): Pair<Int, Int> {
            val mediaSize = attrs.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
            val w = ((mediaSize.widthMils / 1000f) * 72f).roundToInt().coerceIn(320, 1200)
            val h = ((mediaSize.heightMils / 1000f) * 72f).roundToInt().coerceIn(420, 1700)
            return w to h
        }

        private fun getOrPrepare(pageWidth: Int, pageHeight: Int): PreparedDocument {
            val existing = cachedPrepared
            if (existing != null && cachedWidth == pageWidth && cachedHeight == pageHeight) {
                return existing
            }
            val prepared = prepareChatDocument(
                context = context,
                displayTitle = displayTitle,
                rawAddress = rawAddress,
                messages = messages,
                appearance = appearance,
                pageWidth = pageWidth,
                pageHeight = pageHeight
            )
            cachedPrepared = prepared
            cachedWidth = pageWidth
            cachedHeight = pageHeight
            return prepared
        }

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            activeAttributes = newAttributes
            val (w, h) = resolvePageDimensions(newAttributes)
            val prepared = runCatching { getOrPrepare(w, h) }.getOrElse {
                callback.onLayoutFailed(it.localizedMessage ?: "خطا در آماده‌سازی سند")
                return
            }
            val changed = oldAttributes == null ||
                oldAttributes.mediaSize != newAttributes.mediaSize ||
                oldAttributes.colorMode != newAttributes.colorMode
            val info = PrintDocumentInfo.Builder(suggestedFileName(displayTitle, "pdf"))
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(prepared.pages.size.coerceAtLeast(1))
                .build()
            callback.onLayoutFinished(info, changed)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val attrs = activeAttributes ?: PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
            val (w, h) = resolvePageDimensions(attrs)
            val prepared = runCatching { getOrPrepare(w, h) }.getOrElse {
                callback.onWriteFailed(it.localizedMessage ?: "خطا در آماده‌سازی صفحات")
                return
            }
            val pdf = PrintedPdfDocument(context, attrs)
            val writtenRanges = mutableListOf<PageRange>()
            try {
                for (i in prepared.pages.indices) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        pdf.close()
                        return
                    }
                    if (!containsPage(pages, i)) continue
                    val page = pdf.startPage(i)
                    renderPage(page.canvas, prepared, i)
                    pdf.finishPage(page)
                    writtenRanges.add(PageRange(i, i))
                }
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback.onWriteFinished(
                    if (writtenRanges.isEmpty()) arrayOf(PageRange.ALL_PAGES)
                    else writtenRanges.toTypedArray()
                )
            } catch (e: Throwable) {
                callback.onWriteFailed(e.localizedMessage ?: "خطا در نوشتن فایل چاپ")
            } finally {
                runCatching { pdf.close() }
            }
        }

        private fun containsPage(ranges: Array<out PageRange>, pageIndex: Int): Boolean {
            return ranges.any { range ->
                range == PageRange.ALL_PAGES || (pageIndex >= range.start && pageIndex <= range.end)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Font & Text Helpers
    // -------------------------------------------------------------------------

    private data class FontPair(val regular: Typeface, val bold: Typeface)

    private fun resolveFontPair(context: Context, selectedFontKey: String): FontPair {
        val defaultRegular = runCatching { ResourcesCompat.getFont(context, R.font.iransan) }.getOrNull()
            ?: runCatching { ResourcesCompat.getFont(context, R.font.vazirmatn) }.getOrNull()
            ?: Typeface.SANS_SERIF
        val defaultBold = runCatching { ResourcesCompat.getFont(context, R.font.iransans_bold) }.getOrNull()
            ?: Typeface.create(defaultRegular, Typeface.BOLD)

        if (selectedFontKey == FONT_KEY_BUILTIN_VAZIRMATN) {
            val vazir = runCatching { ResourcesCompat.getFont(context, R.font.vazirmatn) }.getOrNull()
            if (vazir != null) {
                return FontPair(vazir, Typeface.create(vazir, Typeface.BOLD))
            }
        } else if (selectedFontKey.isNotBlank() && selectedFontKey != FONT_KEY_BUILTIN_IRANSANS) {
            val options = runCatching { listAssetFontOptions(context) }.getOrDefault(emptyList())
            val chosen = options.firstOrNull { it.key == selectedFontKey }
            if (chosen != null && chosen.assetFiles.isNotEmpty()) {
                val boldFile = chosen.assetFiles.firstOrNull { it.contains("bold", ignoreCase = true) }
                val regFile = chosen.assetFiles.firstOrNull {
                    it.contains("regular", ignoreCase = true) ||
                        it.contains("normal", ignoreCase = true) ||
                        !it.contains("bold", ignoreCase = true)
                } ?: chosen.assetFiles.first()
                val regTf = runCatching { Typeface.createFromAsset(context.assets, "$CUSTOM_FONTS_ASSET_DIR/$regFile") }.getOrNull()
                val boldTf = if (boldFile != null) {
                    runCatching { Typeface.createFromAsset(context.assets, "$CUSTOM_FONTS_ASSET_DIR/$boldFile") }.getOrNull()
                } else regTf?.let { Typeface.create(it, Typeface.BOLD) }
                if (regTf != null) {
                    return FontPair(regTf, boldTf ?: Typeface.create(regTf, Typeface.BOLD))
                }
            }
        }
        return FontPair(defaultRegular, defaultBold)
    }

    private fun newTextPaint(
        typeface: Typeface,
        size: Float,
        color: Int
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        this.textSize = size
        this.color = color
    }

    private fun buildLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        rtl: Boolean = true,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        lineMult: Float = 1.24f,
        forceRtlDirection: Boolean = false
    ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(16))
        .setAlignment(alignment)
        .setTextDirection(
            when {
                forceRtlDirection -> TextDirectionHeuristics.RTL
                rtl -> TextDirectionHeuristics.FIRSTSTRONG_RTL
                else -> TextDirectionHeuristics.LTR
            }
        )
        .setLineSpacing(0f, lineMult)
        .setIncludePad(false)
        .build()

    private fun maxLineWidth(layout: StaticLayout): Float {
        var maxW = 0f
        for (i in 0 until layout.lineCount) {
            maxW = max(maxW, layout.getLineWidth(i))
        }
        return maxW
    }

    private fun formatDayBannerLabel(timestamp: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        val dow = IranianEntityMetadata.persianDayOfWeekFa(cal.get(Calendar.DAY_OF_WEEK))
        val date = IranianEntityMetadata.formatJalaliDateOnlyFa(timestamp)
        return "$dow • $date"
    }

    private fun formatSimBadgeLabel(simSlot: Int, carrierNameFa: String?): String? {
        val carrier = carrierNameFa?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            simSlot > 0 && carrier != null -> "سیم ${toPersianDigits(simSlot.toString())} • $carrier"
            simSlot > 0 -> "سیم ${toPersianDigits(simSlot.toString())}"
            carrier != null -> carrier
            else -> null
        }
    }

    // -------------------------------------------------------------------------
    // Pre-Computed Paginated Model (Enables Page X of Y + PrintDocumentAdapter)
    // -------------------------------------------------------------------------

    private data class BadgePill(
        val text: String,
        val bgColor: Int,
        val textColor: Int,
        val borderColor: Int?,
        val width: Float,
        val height: Float
    )

    private sealed interface PageElement {
        val height: Float

        data class DayHeader(
            val text: String,
            val layout: StaticLayout,
            val pillWidth: Float,
            val pillHeight: Float,
            override val height: Float
        ) : PageElement

        data class ChatBubble(
            val isOutgoing: Boolean,
            val bubbleStyle: ChatBubbleStyle,
            val bubbleWidth: Float,
            override val height: Float,
            val fillColor: Int,
            val borderColor: Int?,
            val borderStrokeWidth: Float,
            val badgeRows: List<List<BadgePill>>,
            val badgesSectionHeight: Float,
            val scamLayout: StaticLayout?,
            val scamBoxHeight: Float,
            val mmsLayout: StaticLayout?,
            val mmsBoxHeight: Float,
            val bodyLayout: StaticLayout,
            val otpLabel: String?,
            val otpWidth: Float,
            val otpHeight: Float,
            val noteLayout: StaticLayout?,
            val noteTagLabel: String?,
            val noteBoxHeight: Float,
            val noteBgColor: Int,
            val noteBorderColor: Int,
            val noteTextColor: Int,
            val metaLayout: StaticLayout,
            val metaColor: Int,
            val isPinned: Boolean
        ) : PageElement
    }

    private data class PreparedPage(
        val startY: Float,
        val elements: List<Pair<Float, PageElement>>
    )

    private data class PreparedDocument(
        val pageWidth: Int,
        val pageHeight: Int,
        val displayTitle: String,
        val rawAddress: String,
        val messageCount: Int,
        val dateRangeText: String,
        val exportDateText: String,
        val appearance: ChatExportAppearance,
        val fonts: FontPair,
        val pages: List<PreparedPage>
    )

    private fun prepareChatDocument(
        context: Context,
        displayTitle: String,
        rawAddress: String,
        messages: List<SmsEntity>,
        appearance: ChatExportAppearance,
        pageWidth: Int,
        pageHeight: Int
    ): PreparedDocument {
        val fonts = resolveFontPair(context, appearance.selectedFontKey)
        val contentWidth = (pageWidth - PAGE_MARGIN_X * 2f).coerceAtLeast(220f)
        val maxBubbleWidth = (contentWidth * 0.76f).coerceIn(190f, 430f)
        val minBubbleWidth = 138f
        val page1StartY = PAGE_MARGIN_TOP + 76f
        val nextPageStartY = PAGE_MARGIN_TOP + 34f
        val maxContentBottomY = pageHeight - FOOTER_RESERVED_HEIGHT - 6f

        val bodyPaint = newTextPaint(fonts.regular, 10.2f, 0xFF101916.toInt())
        val bodyOutPaint = newTextPaint(fonts.regular, 10.2f, Color.WHITE)
        val badgePaint = newTextPaint(fonts.bold, 7.6f, 0xFF101916.toInt())
        val dayPaint = newTextPaint(fonts.bold, 8.3f, 0xFF42524D.toInt())
        val scamPaint = newTextPaint(fonts.bold, 8.2f, 0xFF991B1B.toInt())
        val mmsPaint = newTextPaint(fonts.bold, 8.2f, 0xFF1E3A5F.toInt())
        val notePaint = newTextPaint(fonts.bold, 8.2f, 0xFF5B3700.toInt())
        val otpPaint = newTextPaint(fonts.bold, 8.5f, appearance.onPrimaryContainerColorInt)
        val metaPaint = newTextPaint(fonts.regular, 7.6f, 0xFF5F706A.toInt())

        val elements = mutableListOf<PageElement>()
        var prevDayBanner: String? = null
        val maxBodyPageChars = 1100

        messages.forEach { sms ->
            val dayBanner = formatDayBannerLabel(sms.timestamp)
            if (dayBanner != prevDayBanner) {
                prevDayBanner = dayBanner
                val dayMeasured = dayPaint.measureText(dayBanner)
                val pillW = (dayMeasured + 22f).coerceAtMost(contentWidth - 24f)
                val dayLayout = buildLayout(
                    text = dayBanner,
                    paint = dayPaint,
                    width = (pillW - 16f).roundToInt(),
                    rtl = true,
                    alignment = Layout.Alignment.ALIGN_CENTER
                )
                val pillH = dayLayout.height + 10f
                elements += PageElement.DayHeader(
                    text = dayBanner,
                    layout = dayLayout,
                    pillWidth = pillW,
                    pillHeight = pillH,
                    height = pillH + 6f
                )
            }

            val fullBody = sms.body.ifBlank {
                if (sms.isMms) "پیام چندرسانه‌ای" else "بدون متن"
            }
            val bodyChunks = splitBodyIfHuge(fullBody, maxBodyPageChars)

            bodyChunks.forEachIndexed { chunkIdx, chunkText ->
                val isFirstChunk = chunkIdx == 0
                val isLastChunk = chunkIdx == bodyChunks.lastIndex
                val isOut = sms.isOutgoing
                val isMinimalOutline = appearance.bubbleStyle == ChatBubbleStyle.MINIMAL_OUTLINE

                // 1) Top badges (only on first chunk)
                val pills = mutableListOf<BadgePill>()
                if (isFirstChunk) {
                    val simLabel = formatSimBadgeLabel(sms.simSlot, sms.carrierNameFa)
                    if (!isOut) {
                        if (sms.isUrgent) {
                            pills += createPill("فوری", badgePaint, 0xFFFFE3E3.toInt(), 0xFFC92A2A.toInt(), 0xFFFCA5A5.toInt())
                        }
                        sms.bankNameFa?.takeIf { it.isNotBlank() }?.let { bank ->
                            pills += createPill(bank, badgePaint, 0xFFE3ECFF.toInt(), 0xFF173B87.toInt(), null)
                        }
                        sms.billTypeFa?.takeIf { it.isNotBlank() }?.let { bill ->
                            pills += createPill(bill, badgePaint, 0xFFFFEDD5.toInt(), 0xFF8A3800.toInt(), null)
                        }
                        if (simLabel != null) {
                            pills += createPill(simLabel, badgePaint, 0xFFE8EEEC.toInt(), 0xFF3E4D48.toInt(), null)
                        }
                        if (sms.isChatPinned) {
                            pills += createPill("سنجاق‌شده", badgePaint, appearance.primaryContainerColorInt, appearance.onPrimaryContainerColorInt, null)
                        }
                    } else {
                        if (simLabel != null) {
                            val pillBg = if (isMinimalOutline) 0xFFE8EEEC.toInt() else blendOverWhite(appearance.primaryColorInt, 0.82f)
                            val pillFg = if (isMinimalOutline) 0xFF3E4D48.toInt() else Color.WHITE
                            pills += createPill(simLabel, badgePaint, pillBg, pillFg, null)
                        }
                        if (sms.isChatPinned) {
                            val pillBg = if (isMinimalOutline) appearance.primaryContainerColorInt else blendOverWhite(appearance.primaryColorInt, 0.82f)
                            val pillFg = if (isMinimalOutline) appearance.onPrimaryContainerColorInt else Color.WHITE
                            pills += createPill("سنجاق‌شده", badgePaint, pillBg, pillFg, null)
                        }
                    }
                }

                // Determine target bubble width from intrinsic text + metadata
                val activeBodyPaint = if (isOut && !isMinimalOutline) bodyOutPaint else bodyPaint
                val probeLayout = buildLayout(chunkText, activeBodyPaint, (maxBubbleWidth - BUBBLE_PAD_H * 2f).roundToInt(), rtl = true)
                var intrinsicMaxInner = maxLineWidth(probeLayout)

                if (pills.isNotEmpty()) {
                    val pillsSum = pills.sumOf { (it.width + 4f).toDouble() }.toFloat()
                    intrinsicMaxInner = max(intrinsicMaxInner, pillsSum.coerceAtMost(maxBubbleWidth - BUBBLE_PAD_H * 2f))
                }
                val scamText = if (isFirstChunk && sms.isSuspicious && !sms.scamWarningFa.isNullOrBlank()) {
                    "⚠ هشدار امنیتی: ${sms.scamWarningFa}"
                } else null
                if (scamText != null) {
                    intrinsicMaxInner = max(intrinsicMaxInner, minOf(scamPaint.measureText(scamText) + 18f, maxBubbleWidth - BUBBLE_PAD_H * 2f))
                }
                val mmsText = if (isFirstChunk && (sms.isMms || !sms.attachmentName.isNullOrBlank())) {
                    "پیوست چندرسانه‌ای" + (sms.attachmentName?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                } else null
                if (mmsText != null) {
                    intrinsicMaxInner = max(intrinsicMaxInner, minOf(mmsPaint.measureText(mmsText) + 18f, maxBubbleWidth - BUBBLE_PAD_H * 2f))
                }
                val displayOtp = if (isLastChunk && !isOut && sms.extractedOtp != null) {
                    SecurityLockHelper.resolveOtpInOriginalScript(sms.body, sms.extractedOtp)
                } else null
                val otpLabel = displayOtp?.let { "کد تایید: \u2066$it\u2069" }
                val otpW = if (otpLabel != null) minOf(otpPaint.measureText(otpLabel) + 20f, maxBubbleWidth - BUBBLE_PAD_H * 2f) else 0f
                val otpH = if (otpLabel != null) 20f else 0f
                if (otpLabel != null) {
                    intrinsicMaxInner = max(intrinsicMaxInner, otpW)
                }

                val noteTag = if (isLastChunk) sms.noteTagEnum else null
                val noteBody = if (isLastChunk && !sms.noteText.isNullOrBlank()) {
                    val tagPrefix = noteTag?.let { "[${it.titleFa}] " } ?: ""
                    "یادداشت: $tagPrefix${sms.noteText}"
                } else null
                if (noteBody != null) {
                    intrinsicMaxInner = max(intrinsicMaxInner, minOf(notePaint.measureText(noteBody) + 18f, maxBubbleWidth - BUBBLE_PAD_H * 2f))
                }

                val timeStr = buildString {
                    append(IranianEntityMetadata.formatJalaliDateTimeFa(sms.timestamp))
                    if (isOut && sms.deliveryStatus.isNotBlank() && isLastChunk) {
                        append(" • ${sms.deliveryStatus}")
                    }
                    if (!isLastChunk) {
                        append(" • ادامه در زیر")
                    }
                }
                intrinsicMaxInner = max(intrinsicMaxInner, metaPaint.measureText(timeStr) + 6f)

                val bubbleWidth = (ceil(intrinsicMaxInner) + BUBBLE_PAD_H * 2f)
                    .coerceIn(minBubbleWidth, maxBubbleWidth)
                val innerWidth = (bubbleWidth - BUBBLE_PAD_H * 2f).roundToInt().coerceAtLeast(60)

                // Lay out badge rows RTL inside innerWidth
                val badgeRows = mutableListOf<List<BadgePill>>()
                var badgesSectionH = 0f
                if (pills.isNotEmpty()) {
                    var currentRow = mutableListOf<BadgePill>()
                    var rowUsed = 0f
                    pills.forEach { pill ->
                        val gap = if (currentRow.isEmpty()) 0f else 4f
                        if (currentRow.isNotEmpty() && rowUsed + gap + pill.width > innerWidth) {
                            badgeRows += currentRow
                            currentRow = mutableListOf(pill)
                            rowUsed = pill.width
                        } else {
                            currentRow += pill
                            rowUsed += gap + pill.width
                        }
                    }
                    if (currentRow.isNotEmpty()) badgeRows += currentRow
                    badgesSectionH = badgeRows.size * 17f + (badgeRows.size - 1) * 4f + 6f
                }

                val scamLayout = scamText?.let { buildLayout(it, scamPaint, (innerWidth - 14).coerceAtLeast(40), rtl = true) }
                val scamBoxH = scamLayout?.let { it.height + 10f } ?: 0f

                val mmsLayout = mmsText?.let { buildLayout(it, mmsPaint, (innerWidth - 14).coerceAtLeast(40), rtl = true) }
                val mmsBoxH = mmsLayout?.let { it.height + 10f } ?: 0f

                val bodyLayout = buildLayout(chunkText, activeBodyPaint, innerWidth, rtl = true)

                val noteLayout = noteBody?.let { buildLayout(it, notePaint, (innerWidth - 14).coerceAtLeast(40), rtl = true) }
                val noteBoxH = noteLayout?.let { it.height + 10f } ?: 0f

                val metaLayout = buildLayout(timeStr, metaPaint, innerWidth, rtl = true)

                val (fillColor, borderColor, borderStrokeWidth, metaColor) = resolveBubbleColors(
                    sms = sms,
                    isOut = isOut,
                    appearance = appearance
                )

                val (nBg, nBorder, nText) = resolveNoteColors(noteTag)

                var contentH = BUBBLE_PAD_V * 2f
                contentH += badgesSectionH
                if (scamLayout != null) contentH += scamBoxH + 5f
                if (mmsLayout != null) contentH += mmsBoxH + 5f
                contentH += bodyLayout.height
                if (otpLabel != null) contentH += 6f + otpH
                if (noteLayout != null) contentH += 6f + noteBoxH
                contentH += 5f + metaLayout.height

                elements += PageElement.ChatBubble(
                    isOutgoing = isOut,
                    bubbleStyle = appearance.bubbleStyle,
                    bubbleWidth = bubbleWidth,
                    height = contentH,
                    fillColor = fillColor,
                    borderColor = borderColor,
                    borderStrokeWidth = borderStrokeWidth,
                    badgeRows = badgeRows,
                    badgesSectionHeight = badgesSectionH,
                    scamLayout = scamLayout,
                    scamBoxHeight = scamBoxH,
                    mmsLayout = mmsLayout,
                    mmsBoxHeight = mmsBoxH,
                    bodyLayout = bodyLayout,
                    otpLabel = otpLabel,
                    otpWidth = otpW,
                    otpHeight = otpH,
                    noteLayout = noteLayout,
                    noteTagLabel = noteTag?.titleFa,
                    noteBoxHeight = noteBoxH,
                    noteBgColor = nBg,
                    noteBorderColor = nBorder,
                    noteTextColor = nText,
                    metaLayout = metaLayout,
                    metaColor = metaColor,
                    isPinned = sms.isChatPinned
                )
            }
        }

        // Paginate cleanly without splitting bubbles across pages
        val pages = mutableListOf<PreparedPage>()
        var currentStartY = page1StartY
        var y = currentStartY
        var currentItems = mutableListOf<Pair<Float, PageElement>>()

        for (elem in elements) {
            val spacing = if (currentItems.isEmpty()) 0f else BUBBLE_GAP_Y
            if (currentItems.isNotEmpty() && y + spacing + elem.height > maxContentBottomY) {
                pages += PreparedPage(currentStartY, currentItems)
                currentStartY = nextPageStartY
                y = currentStartY
                currentItems = mutableListOf()
                currentItems += y to elem
                y += elem.height
            } else {
                y += spacing
                currentItems += y to elem
                y += elem.height
            }
        }
        if (currentItems.isNotEmpty() || pages.isEmpty()) {
            pages += PreparedPage(currentStartY, currentItems)
        }

        val dateRange = if (messages.isNotEmpty()) {
            val first = IranianEntityMetadata.formatJalaliDateOnlyFa(messages.first().timestamp)
            val last = IranianEntityMetadata.formatJalaliDateOnlyFa(messages.last().timestamp)
            if (first == last) first else "$first تا $last"
        } else {
            ""
        }

        return PreparedDocument(
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            displayTitle = displayTitle.ifBlank { rawAddress.ifBlank { "گفتگو" } },
            rawAddress = rawAddress,
            messageCount = messages.size,
            dateRangeText = dateRange,
            exportDateText = IranianEntityMetadata.formatJalaliDateOnlyFa(System.currentTimeMillis()),
            appearance = appearance,
            fonts = fonts,
            pages = pages
        )
    }

    private fun createPill(
        text: String,
        paint: TextPaint,
        bgColor: Int,
        textColor: Int,
        borderColor: Int?
    ): BadgePill {
        val textW = paint.measureText(text)
        return BadgePill(
            text = text,
            bgColor = bgColor,
            textColor = textColor,
            borderColor = borderColor,
            width = textW + 12f,
            height = 16f
        )
    }

    private data class BubblePalette(
        val fill: Int,
        val border: Int?,
        val borderWidth: Float,
        val metaColor: Int
    )

    private fun resolveBubbleColors(
        sms: SmsEntity,
        isOut: Boolean,
        appearance: ChatExportAppearance
    ): BubblePalette {
        val isMinimalOutline = appearance.bubbleStyle == ChatBubbleStyle.MINIMAL_OUTLINE
        val fill = when {
            isOut && isMinimalOutline -> blendWithWhite(appearance.primaryContainerColorInt, 0.28f)
            isOut -> appearance.primaryColorInt
            isMinimalOutline -> Color.WHITE
            else -> Color.WHITE
        }
        val border: Int? = when {
            sms.hasNote -> 0xFFFCD34D.toInt()
            sms.isSuspicious && !isOut -> 0xFFFCA5A5.toInt()
            sms.isChatPinned && !isOut -> withAlpha(appearance.primaryColorInt, 175)
            isOut && isMinimalOutline -> withAlpha(appearance.primaryColorInt, 195)
            isOut -> null
            isMinimalOutline -> 0xFFB8C6C1.toInt()
            else -> 0xFFD2DDD9.toInt()
        }
        val borderW = when {
            sms.hasNote || (sms.isSuspicious && !isOut) -> 1.15f
            sms.isChatPinned && !isOut -> 1.0f
            isOut && isMinimalOutline -> 1.15f
            isMinimalOutline -> 0.9f
            else -> 0.7f
        }
        val metaColor = when {
            isOut && !isMinimalOutline -> Color.argb(222, 255, 255, 255)
            else -> 0xFF5F706A.toInt()
        }
        return BubblePalette(fill, border, borderW, metaColor)
    }

    private fun resolveNoteColors(tag: NoteTagColor?): Triple<Int, Int, Int> = when (tag) {
        NoteTagColor.IMPORTANT -> Triple(0xFFFEE2E2.toInt(), 0xFFFCA5A5.toInt(), 0xFF7F1D1D.toInt())
        NoteTagColor.WORK -> Triple(0xFFDBEAFE.toInt(), 0xFF93C5FD.toInt(), 0xFF1E3A8A.toInt())
        NoteTagColor.FOLLOW_UP -> Triple(0xFFFEF3C7.toInt(), 0xFFFCD34D.toInt(), 0xFF78350F.toInt())
        NoteTagColor.FINANCIAL -> Triple(0xFFD1FAE5.toInt(), 0xFF6EE7B7.toInt(), 0xFF064E3B.toInt())
        NoteTagColor.PERSONAL -> Triple(0xFFEDE9FE.toInt(), 0xFFC4B5FD.toInt(), 0xFF4C1D95.toInt())
        null -> Triple(0xFFFFFBEB.toInt(), 0xFFFCD34D.toInt(), 0xFF5B3700.toInt())
    }

    private fun splitBodyIfHuge(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val chunks = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            val endLimit = (idx + maxChars).coerceAtMost(text.length)
            var splitAt = endLimit
            if (endLimit < text.length) {
                val nl = text.lastIndexOf('\n', endLimit)
                val sp = text.lastIndexOf(' ', endLimit)
                splitAt = when {
                    nl > idx + maxChars / 2 -> nl + 1
                    sp > idx + maxChars / 2 -> sp + 1
                    else -> endLimit
                }
            }
            chunks += text.substring(idx, splitAt).trimEnd()
            idx = splitAt
        }
        return chunks.filter { it.isNotEmpty() }.ifEmpty { listOf(text) }
    }

    // -------------------------------------------------------------------------
    // Canvas Renderer
    // -------------------------------------------------------------------------

    private fun renderPage(
        canvas: Canvas,
        prepared: PreparedDocument,
        pageIndex: Int
    ) {
        val pageWidth = prepared.pageWidth.toFloat()
        val pageHeight = prepared.pageHeight.toFloat()
        val contentLeft = PAGE_MARGIN_X
        val contentRight = pageWidth - PAGE_MARGIN_X

        // Soft paper chat backdrop matching app surface
        val bgPaint = Paint().apply { color = 0xFFF4F7F6.toInt() }
        canvas.drawRect(0f, 0f, pageWidth, pageHeight, bgPaint)

        // Header
        if (pageIndex == 0) {
            drawFirstPageHeader(canvas, prepared, contentLeft, contentRight)
        } else {
            drawContinuationHeader(canvas, prepared, contentLeft, contentRight)
        }

        // Elements
        val page = prepared.pages[pageIndex]
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val pillTextPaint = newTextPaint(prepared.fonts.bold, 7.6f, Color.BLACK)
        val otpTextPaint = newTextPaint(prepared.fonts.bold, 8.5f, prepared.appearance.onPrimaryContainerColorInt)

        page.elements.forEach { (y, elem) ->
            when (elem) {
                is PageElement.DayHeader -> {
                    val pillLeft = (pageWidth - elem.pillWidth) / 2f
                    val pillRight = pillLeft + elem.pillWidth
                    val rect = RectF(pillLeft, y, pillRight, y + elem.pillHeight)
                    fillPaint.color = 0xFFE1E9E6.toInt()
                    canvas.drawRoundRect(rect, elem.pillHeight / 2f, elem.pillHeight / 2f, fillPaint)
                    drawStaticLayout(canvas, elem.layout, pillLeft + 8f, y + 5f)
                }

                is PageElement.ChatBubble -> {
                    // RTL chat screen placement:
                    // Outgoing -> Left side (Arrangement.End in RTL)
                    // Incoming -> Right side (Arrangement.Start in RTL)
                    val bubbleLeft = if (elem.isOutgoing) contentLeft else contentRight - elem.bubbleWidth
                    val bubbleRight = bubbleLeft + elem.bubbleWidth
                    val bubbleRect = RectF(bubbleLeft, y, bubbleRight, y + elem.height)

                    val radii = resolveCornerRadii(elem.bubbleStyle, elem.isOutgoing)
                    val path = Path().apply {
                        addRoundRect(bubbleRect, radii, Path.Direction.CW)
                    }
                    fillPaint.color = elem.fillColor
                    canvas.drawPath(path, fillPaint)

                    elem.borderColor?.let { bColor ->
                        strokePaint.color = bColor
                        strokePaint.strokeWidth = elem.borderStrokeWidth
                        canvas.drawPath(path, strokePaint)
                    }

                    var curY = y + BUBBLE_PAD_V
                    val innerLeft = bubbleLeft + BUBBLE_PAD_H
                    val innerRight = bubbleRight - BUBBLE_PAD_H

                    // Top badges row(s) aligned RTL (from innerRight towards left)
                    if (elem.badgeRows.isNotEmpty()) {
                        elem.badgeRows.forEach { row ->
                            var pillRightX = innerRight
                            row.forEach { pill ->
                                val pillLeftX = pillRightX - pill.width
                                val pillRect = RectF(pillLeftX, curY, pillRightX, curY + pill.height)
                                fillPaint.color = pill.bgColor
                                canvas.drawRoundRect(pillRect, 5f, 5f, fillPaint)
                                pill.borderColor?.let { bc ->
                                    strokePaint.color = bc
                                    strokePaint.strokeWidth = 0.6f
                                    canvas.drawRoundRect(pillRect, 5f, 5f, strokePaint)
                                }
                                pillTextPaint.color = pill.textColor
                                val baseline = curY + pill.height / 2f - (pillTextPaint.descent() + pillTextPaint.ascent()) / 2f
                                canvas.drawText(pill.text, pillLeftX + 6f, baseline, pillTextPaint)
                                pillRightX = pillLeftX - 4f
                            }
                            curY += 17f + 4f
                        }
                        curY += 2f
                    }

                    // Scam warning card
                    elem.scamLayout?.let { scamLayout ->
                        val boxRect = RectF(innerLeft, curY, innerRight, curY + elem.scamBoxHeight)
                        fillPaint.color = 0xFFFFF1F2.toInt()
                        canvas.drawRoundRect(boxRect, 6f, 6f, fillPaint)
                        strokePaint.color = 0xFFFCA5A5.toInt()
                        strokePaint.strokeWidth = 0.7f
                        canvas.drawRoundRect(boxRect, 6f, 6f, strokePaint)
                        drawStaticLayout(canvas, scamLayout, innerLeft + 7f, curY + 5f)
                        curY += elem.scamBoxHeight + 5f
                    }

                    // MMS attachment badge
                    elem.mmsLayout?.let { mmsLayout ->
                        val boxRect = RectF(innerLeft, curY, innerRight, curY + elem.mmsBoxHeight)
                        fillPaint.color = 0xFFEAF2FA.toInt()
                        canvas.drawRoundRect(boxRect, 6f, 6f, fillPaint)
                        strokePaint.color = 0xFFBFDBFE.toInt()
                        strokePaint.strokeWidth = 0.6f
                        canvas.drawRoundRect(boxRect, 6f, 6f, strokePaint)
                        drawStaticLayout(canvas, mmsLayout, innerLeft + 7f, curY + 5f)
                        curY += elem.mmsBoxHeight + 5f
                    }

                    // Body text
                    drawStaticLayout(canvas, elem.bodyLayout, innerLeft, curY)
                    curY += elem.bodyLayout.height

                    // OTP chip
                    elem.otpLabel?.let { otpText ->
                        curY += 6f
                        val otpRect = RectF(innerRight - elem.otpWidth, curY, innerRight, curY + elem.otpHeight)
                        fillPaint.color = prepared.appearance.primaryContainerColorInt
                        canvas.drawRoundRect(otpRect, 6f, 6f, fillPaint)
                        strokePaint.color = withAlpha(prepared.appearance.primaryColorInt, 140)
                        strokePaint.strokeWidth = 0.7f
                        canvas.drawRoundRect(otpRect, 6f, 6f, strokePaint)
                        val baseline = curY + elem.otpHeight / 2f - (otpTextPaint.descent() + otpTextPaint.ascent()) / 2f
                        canvas.drawText(otpText, otpRect.left + 10f, baseline, otpTextPaint)
                        curY += elem.otpHeight
                    }

                    // Personal note box
                    elem.noteLayout?.let { noteLayout ->
                        curY += 6f
                        val noteRect = RectF(innerLeft, curY, innerRight, curY + elem.noteBoxHeight)
                        fillPaint.color = elem.noteBgColor
                        canvas.drawRoundRect(noteRect, 7f, 7f, fillPaint)
                        strokePaint.color = elem.noteBorderColor
                        strokePaint.strokeWidth = 0.75f
                        canvas.drawRoundRect(noteRect, 7f, 7f, strokePaint)
                        drawStaticLayout(canvas, noteLayout, innerLeft + 7f, curY + 5f)
                        curY += elem.noteBoxHeight
                    }

                    // Timestamp + delivery status row
                    curY += 5f
                    elem.metaLayout.paint.color = elem.metaColor
                    drawStaticLayout(canvas, elem.metaLayout, innerLeft, curY)
                }
            }
        }

        // Page Footer
        drawPageFooter(canvas, prepared, pageIndex, contentLeft, contentRight, pageHeight)
    }

    private fun drawFirstPageHeader(
        canvas: Canvas,
        prepared: PreparedDocument,
        left: Float,
        right: Float
    ) {
        val headerTop = PAGE_MARGIN_TOP
        val headerHeight = 62f
        val headerRect = RectF(left, headerTop, right, headerTop + headerHeight)

        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD0DDD9.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        canvas.drawRoundRect(headerRect, 14f, 14f, cardFill)
        canvas.drawRoundRect(headerRect, 14f, 14f, cardBorder)

        // Avatar square on the right (matching ConversationScreen TopAppBar)
        val avatarSize = 38f
        val avatarRight = right - 12f
        val avatarLeft = avatarRight - avatarSize
        val avatarTop = headerTop + (headerHeight - avatarSize) / 2f
        val avatarRect = RectF(avatarLeft, avatarTop, avatarRight, avatarTop + avatarSize)
        val avatarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = prepared.appearance.primaryContainerColorInt
        }
        canvas.drawRoundRect(avatarRect, 11f, 11f, avatarPaint)

        val avatarLetter = prepared.displayTitle.trim().take(1).ifBlank { "؟" }
        val avatarTextPaint = newTextPaint(
            prepared.fonts.bold,
            16f,
            prepared.appearance.onPrimaryContainerColorInt
        ).apply {
            textAlign = Paint.Align.CENTER
        }
        val letterY = avatarRect.centerY() - (avatarTextPaint.descent() + avatarTextPaint.ascent()) / 2f
        canvas.drawText(avatarLetter, avatarRect.centerX(), letterY, avatarTextPaint)

        // Left summary badge ("AMessage" + count/date)
        val summaryTitle = "AMessage"
        val msgCountStr = "${toPersianDigits(prepared.messageCount.toString())} پیام"
        val rangeStr = prepared.dateRangeText

        val brandPaint = newTextPaint(prepared.fonts.bold, 8.5f, prepared.appearance.primaryColorInt)
        val brandTextW = brandPaint.measureText(summaryTitle)
        val brandPillRect = RectF(left + 12f, headerTop + 11f, left + 12f + brandTextW + 16f, headerTop + 28f)
        val brandPillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = prepared.appearance.primaryContainerColorInt
        }
        canvas.drawRoundRect(brandPillRect, 9f, 9f, brandPillFill)
        val brandBase = brandPillRect.centerY() - (brandPaint.descent() + brandPaint.ascent()) / 2f
        canvas.drawText(summaryTitle, brandPillRect.left + 8f, brandBase, brandPaint)

        val metaRightEdge = brandPillRect.right.coerceAtLeast(left + 135f)
        val countPaint = newTextPaint(prepared.fonts.bold, 8.5f, 0xFF3E4D48.toInt())
        canvas.drawText(msgCountStr, left + 12f, headerTop + 40f, countPaint)
        if (rangeStr.isNotBlank()) {
            val rangePaint = newTextPaint(prepared.fonts.regular, 7.6f, 0xFF5F706A.toInt())
            canvas.drawText(rangeStr, left + 12f, headerTop + 52f, rangePaint)
        }

        // Contact Title & Phone Number to the left of avatar
        val titleMaxWidth = (avatarLeft - 10f - (metaRightEdge + 12f)).roundToInt().coerceAtLeast(100)
        val titlePaint = newTextPaint(prepared.fonts.bold, 13.5f, 0xFF0F1A16.toInt())
        val safeTitle = IranianEntityMetadata.formatSenderForRtl(prepared.displayTitle)
        val titleLayout = buildLayout(safeTitle, titlePaint, titleMaxWidth, rtl = true, forceRtlDirection = true)
        val hasSeparateNumber = prepared.rawAddress.isNotBlank() && prepared.rawAddress != prepared.displayTitle
        val titleY = if (hasSeparateNumber) headerTop + 13f else headerTop + (headerHeight - titleLayout.height) / 2f
        drawStaticLayout(canvas, titleLayout, avatarLeft - 10f - titleMaxWidth, titleY)

        if (hasSeparateNumber) {
            val phonePaint = newTextPaint(prepared.fonts.regular, 9f, 0xFF5F706A.toInt())
            val phoneLayout = buildLayout(
                prepared.rawAddress,
                phonePaint,
                titleMaxWidth,
                rtl = false,
                alignment = Layout.Alignment.ALIGN_OPPOSITE
            )
            drawStaticLayout(canvas, phoneLayout, avatarLeft - 10f - titleMaxWidth, titleY + titleLayout.height + 3f)
        }
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        prepared: PreparedDocument,
        left: Float,
        right: Float
    ) {
        val headerY = PAGE_MARGIN_TOP
        val titlePaint = newTextPaint(prepared.fonts.bold, 9.5f, 0xFF3E4D48.toInt())
        val subPaint = newTextPaint(prepared.fonts.regular, 8.2f, 0xFF6B7B76.toInt())

        val rightText = if (prepared.rawAddress.isNotBlank() && prepared.rawAddress != prepared.displayTitle) {
            "${prepared.displayTitle} (${prepared.rawAddress})"
        } else {
            prepared.displayTitle
        }
        val rightLayout = buildLayout(rightText, titlePaint, ((right - left) * 0.62f).roundToInt(), rtl = true, forceRtlDirection = true)
        drawStaticLayout(canvas, rightLayout, right - rightLayout.width, headerY)

        canvas.drawText("ادامه گفتگو • AMessage", left, headerY + 11f, subPaint)

        val lineY = headerY + 22f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD0DDD9.toInt()
            strokeWidth = 0.7f
        }
        canvas.drawLine(left, lineY, right, lineY, linePaint)
    }

    private fun drawPageFooter(
        canvas: Canvas,
        prepared: PreparedDocument,
        pageIndex: Int,
        left: Float,
        right: Float,
        pageHeight: Float
    ) {
        val lineY = pageHeight - FOOTER_RESERVED_HEIGHT + 6f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD0DDD9.toInt()
            strokeWidth = 0.7f
        }
        canvas.drawLine(left, lineY, right, lineY, linePaint)

        val footerPaint = newTextPaint(prepared.fonts.regular, 8.2f, 0xFF5F706A.toInt())
        val pageLabel = "صفحه ${toPersianDigits((pageIndex + 1).toString())} از ${toPersianDigits(prepared.pages.size.toString())}"
        canvas.drawText(pageLabel, left, lineY + 15f, footerPaint)

        val rightFooter = "خروجی گفتگو • AMessage • ${prepared.exportDateText}"
        val rightW = footerPaint.measureText(rightFooter)
        canvas.drawText(rightFooter, right - rightW, lineY + 15f, footerPaint)
    }

    private fun drawStaticLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun resolveCornerRadii(style: ChatBubbleStyle, isOutgoing: Boolean): FloatArray {
        return when (style) {
            ChatBubbleStyle.MODERN -> if (isOutgoing) {
                // Outgoing on LEFT -> tail at bottom-left
                floatArrayOf(14f, 14f, 14f, 14f, 14f, 14f, 4f, 4f)
            } else {
                // Incoming on RIGHT -> tail at bottom-right
                floatArrayOf(14f, 14f, 14f, 14f, 4f, 4f, 14f, 14f)
            }
            ChatBubbleStyle.SOFT_PILL -> floatArrayOf(16f, 16f, 16f, 16f, 16f, 16f, 16f, 16f)
            ChatBubbleStyle.CLASSIC_FLAT -> floatArrayOf(7f, 7f, 7f, 7f, 7f, 7f, 7f, 7f)
            ChatBubbleStyle.MINIMAL_OUTLINE -> floatArrayOf(12f, 12f, 12f, 12f, 12f, 12f, 12f, 12f)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blendWithWhite(color: Int, colorWeight: Float): Int {
        val w = colorWeight.coerceIn(0f, 1f)
        val r = (Color.red(color) * w + 255f * (1f - w)).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * w + 255f * (1f - w)).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * w + 255f * (1f - w)).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun blendOverWhite(color: Int, darkenFactor: Float): Int {
        val r = (Color.red(color) * darkenFactor).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * darkenFactor).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * darkenFactor).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun buildPlainTextExport(
        displayTitle: String,
        rawAddress: String,
        messages: List<SmsEntity>
    ): String {
        val sb = StringBuilder()
        val headerTitle = if (rawAddress.isNotBlank() && rawAddress != displayTitle) {
            "$displayTitle ($rawAddress)"
        } else {
            displayTitle
        }
        sb.appendLine("خروجی گفتگو: $headerTitle")
        sb.appendLine("تعداد پیام‌ها: ${toPersianDigits(messages.size.toString())}")
        sb.appendLine("تاریخ خروجی: ${IranianEntityMetadata.formatJalaliDateOnlyFa(System.currentTimeMillis())}")
        sb.appendLine("اپلیکیشن AMessage")
        sb.appendLine("--------------------------------------------------")
        messages.forEachIndexed { index, message ->
            val who = if (message.isOutgoing) "شما" else (message.contactName?.takeIf { it.isNotBlank() } ?: message.sender)
            val time = IranianEntityMetadata.formatJalaliDateTimeFa(message.timestamp)
            sb.appendLine()
            sb.appendLine("[${toPersianDigits((index + 1).toString())}] $who ($time):")
            sb.appendLine(message.body.ifBlank { if (message.isMms) "پیام چندرسانه‌ای" else "بدون متن" })
            if (!message.noteText.isNullOrBlank()) {
                sb.appendLine("یادداشت: ${message.noteText}")
            }
        }
        return sb.toString()
    }
}
