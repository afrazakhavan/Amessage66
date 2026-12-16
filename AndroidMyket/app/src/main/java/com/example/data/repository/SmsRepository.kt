package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.example.data.backup.BackupExportOutcome
import com.example.data.backup.BackupFileItem
import com.example.data.backup.BackupProgress
import com.example.data.backup.BackupSummaryResult
import com.example.data.backup.SmsBackupManager
import com.example.data.local.DbStatsSnapshot
import com.example.data.local.FavoriteSenderEntity
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.SenderRuleEntity
import com.example.data.local.SenderSimPreferenceEntity
import com.example.data.local.SmsDao
import com.example.data.local.SmsEntity
import com.example.data.local.SpamReportEntity
import com.example.data.local.ThreadAggregate
import com.example.data.local.TopBlockedReasonStat
import com.example.data.local.TopSpamSenderStat
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.BackupSelectionOptions
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.ClassificationSource
import com.example.data.model.FilterStrictness
import com.example.data.model.InboxDateFilter
import com.example.data.model.MoveThreadTarget
import com.example.data.model.NoteTagColor
import com.example.data.model.OtpExpireAction
import com.example.data.model.QuickReplyItem
import com.example.data.model.ScheduledSmsStatus
import com.example.data.model.SenderPrivacyMode
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsAnalysisResult
import com.example.data.model.SmsCategory
import com.example.data.model.SmsSortOrder
import com.example.data.model.SmsThreadSummary
import com.example.data.model.SpamReportSyncStatus
import com.example.data.model.ThemeMode
import com.example.data.model.UiDensityMode
import com.example.data.model.UnreadNotifFilterMode
import android.os.SystemClock
import com.example.data.remote.AdSenderBatchItem
import com.example.data.remote.CommunityBlocklistClient
import com.example.data.remote.GeminiBatchSmsInput
import com.example.data.remote.GeminiClassifierClient
import com.example.data.remote.GeminiResult
import com.example.data.remote.SepareBackendClient
import com.example.data.remote.SpamReportRemoteClient
import com.example.data.remote.SpamReportUploadResult
import com.example.domain.classifier.AdvancedRuleEngine
import com.example.domain.classifier.DefaultAntiSpamRules
import com.example.domain.classifier.IranianEntityMetadata
import com.example.domain.classifier.IranianSmsClassifier
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.RulePackCodec
import com.example.domain.classifier.UrgencyAnalyzer
import com.example.domain.classifier.UserRuleInput
import com.example.security.SecurityLockHelper
import com.example.sms.AdAutoDeleteManager
import com.example.sms.ContactsResolver
import com.example.sms.DeviceContact
import com.example.sms.DeviceInboxSnapshot
import com.example.sms.DeviceSmsItem
import com.example.sms.DeviceSmsReader
import com.example.sms.ScheduledSmsManager
import com.example.sms.SendSmsResult
import com.example.sms.SimCardHelper
import com.example.sms.SmsBroadcastReceiver
import com.example.sms.SmsSenderManager
import com.example.sms.UnreadTickerNotificationManager
import com.example.sms.UnreadTickerService
import com.example.widget.SepareWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.util.Calendar

data class SyncSummary(
    val totalSynced: Int,
    val adsDetected: Int,
    val aiReviewedCount: Int,
    val aiErrorMessage: String? = null
)

data class GroupSendSummary(
    val groupName: String,
    val totalRecipients: Int,
    val sentCount: Int,
    val failedCount: Int
)

data class ReportActionOutcome(
    val savedLocally: Boolean,
    val syncStatus: SpamReportSyncStatus,
    val serverConfigured: Boolean,
    val errorMessage: String? = null,
    val alreadyRegisteredOnServer: Boolean = false,
    val serverMessage: String? = null
)

data class SpamSyncSummary(
    val attemptedCount: Int,
    val syncedCount: Int,
    val failedCount: Int,
    val serverConfigured: Boolean,
    val lastError: String? = null,
    val alreadyRegisteredCount: Int = 0
)

data class TwoWaySpamSyncResult(
    val downloadedNewCount: Int,
    val uploadedNewCount: Int,
    val skippedDuplicateCount: Int,
    val syncIntervalHours: Int,
    val serverTotalRules: Int,
    val updatedFromServerCount: Int = 0
)

@Immutable
data class ReportsAnalyticsData(
    val todayBlockedCount: Int = 0,
    val todayCleanCount: Int = 0,
    val weekBlockedCount: Int = 0,
    val weekCleanCount: Int = 0,
    val monthBlockedCount: Int = 0,
    val monthCleanCount: Int = 0,
    val totalBlockedCount: Int = 0,
    val totalCleanCount: Int = 0,
    val bankCount: Int = 0,
    val otpCount: Int = 0,
    val billsCount: Int = 0,
    val serviceCount: Int = 0,
    val personalCount: Int = 0,
    val scamCount: Int = 0,
    val mmsCount: Int = 0,
    val notedCount: Int = 0,
    val userRuleClassifiedCount: Int = 0,
    val offlineHeuristicCount: Int = 0,
    val aiClassifiedCount: Int = 0,
    val whitelistRuleCount: Int = 0,
    val blacklistRuleCount: Int = 0,
    val keywordRuleCount: Int = 0,
    val topSpamSenders: List<TopSpamSenderStat> = emptyList(),
    val topBlockedReasons: List<TopBlockedReasonStat> = emptyList()
)

class SmsRepository(
    private val smsDao: SmsDao,
    private val deviceSmsReader: DeviceSmsReader,
    private val contactsResolver: ContactsResolver,
    private val smsSenderManager: SmsSenderManager,
    private val prefsRepo: UserPreferencesRepository,
    private val geminiClient: GeminiClassifierClient = GeminiClassifierClient(),
    private val spamReportClient: SpamReportRemoteClient = SpamReportRemoteClient(),
    private val communityBlocklistClient: CommunityBlocklistClient = CommunityBlocklistClient(),
    private val backendClient: SepareBackendClient = SepareBackendClient()
) {
    companion object {
        const val MAX_PINNED_FREE = 1
        const val MAX_PINNED_VIP = 10
        const val MAX_PINNED_PER_TAB = MAX_PINNED_VIP
        const val MAX_PINNED_PER_CHAT = MAX_PINNED_VIP
        const val MAX_FREE_FAVORITES = 3
        const val CURRENT_CLASSIFIER_VERSION = 14

        fun maxPinnedPerTab(isVipActive: Boolean): Int =
            if (isVipActive) MAX_PINNED_VIP else MAX_PINNED_FREE

        fun maxPinnedPerChat(isVipActive: Boolean): Int =
            if (isVipActive) MAX_PINNED_VIP else MAX_PINNED_FREE
    }

    enum class FavoriteToggleResult {
        ADDED,
        REMOVED,
        LIMIT_REACHED
    }

    private val adSenderHostSyncMutex = Mutex()

    @Volatile
    private var lastHostAdBatchSyncElapsedMs: Long = 0L

    @Volatile
    private var lastHostAdBatchSyncFailed: Boolean = false

    // آمار داشبورد سنگین است؛ با debounce از اجرای مکرر روی هر پیامک ورودی جلوگیری می‌شود
    // و distinctUntilChanged تغییرات بدون نتیجهٔ جدید را حذف می‌کند (شروع سریع برنامه).
    @OptIn(FlowPreview::class)
    val statsSnapshot: Flow<DbStatsSnapshot> = smsDao.observeStatsSnapshot()
        .debounce(500)
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
    val rules: Flow<List<SenderRuleEntity>> = smsDao.observeRules()
    val settings: Flow<UserSettings> = prefsRepo.settingsFlow
    val favoriteSenders: Flow<List<FavoriteSenderEntity>> = smsDao.observeFavoriteSenders()
    val favoriteSenderKeys: Flow<List<String>> = smsDao.observeFavoriteSenderKeys()
    val recentSpamReports: Flow<List<SpamReportEntity>> = smsDao.observeRecentSpamReports(limit = 60)
    val totalSpamReportsCount: Flow<Int> = smsDao.observeTotalSpamReportsCount()
    val pendingSpamReportsCount: Flow<Int> = smsDao.observePendingSpamReportsCount()
    val pendingScheduledSms: Flow<List<ScheduledSmsEntity>> = smsDao.observePendingScheduledSms()
    val allScheduledSms: Flow<List<ScheduledSmsEntity>> = smsDao.observeAllScheduledSms()
    val senderSimPrefs: Flow<Map<String, Int>> = smsDao.observeSenderSimPrefs()
        .map { list -> list.associate { it.normalizedSender to it.simSlot } }

    fun observePendingScheduledForSender(normalizedSender: String): Flow<List<ScheduledSmsEntity>> =
        smsDao.observePendingScheduledForSender(normalizedSender)

    private suspend fun loadCombinedRulesWithSpamReports(): List<UserRuleInput> {
        val allDbRules = smsDao.getRulesOnce()
        val baseRules = allDbRules
            .filter { it.isEnabled }
            .map { UserRuleInput(it.value, it.ruleType) }
        val whitelistedNorms = baseRules
            .filter { it.type == SenderRuleType.WHITELIST }
            .flatMap { expandSenderDedupKeys(it.value, PersianTextNormalizer.normalizeSender(it.value)) }
            .toSet()
        val disabledBlacklistNorms = allDbRules
            .filter { !it.isEnabled && it.ruleType == SenderRuleType.BLACKLIST }
            .flatMap { expandSenderDedupKeys(it.value, it.normalizedValue) }
            .toSet()
        val reportedBlacklist = smsDao.getReportedNormalizedSendersOnce()
            .asSequence()
            .map { PersianTextNormalizer.normalizeSender(it).ifBlank { it } }
            .filter { norm ->
                if (norm.isBlank()) return@filter false
                val keys = expandSenderDedupKeys(norm, norm)
                keys.none { it in whitelistedNorms || it in disabledBlacklistNorms }
            }
            .distinct()
            .map { UserRuleInput(it, SenderRuleType.BLACKLIST) }
            .toList()
        return baseRules + reportedBlacklist
    }

    private suspend fun enforceSilentAdQuarantineForMessages(
        adMessages: Collection<SmsEntity>,
        currentSettings: UserSettings,
        isVipActive: Boolean
    ) {
        if (!isVipActive || adMessages.isEmpty()) return
        val activeAds = adMessages.filter { it.isAd && !it.isDeleted }
        if (activeAds.isEmpty()) return

        val appCtx = prefsRepo.getApplicationContext()
        runCatching {
            SmsBroadcastReceiver.cancelSmsNotificationsForMessages(appCtx, activeAds)
        }

        if (currentSettings.autoMarkAdsRead) {
            val unreadIds = activeAds.filter { !it.isRead }.map { it.id }.distinct()
            if (unreadIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    for (chunk in unreadIds.chunked(300)) {
                        smsDao.markMessagesAsRead(chunk)
                    }
                }
            }
            val addrs = activeAds.map { it.sender }.filter { it.isNotBlank() }.distinct()
            val devIds = activeAds.mapNotNull { it.deviceSmsId }.distinct()
            if (addrs.isNotEmpty() || devIds.isNotEmpty()) {
                runCatching {
                    deviceSmsReader.markAddressReadInSystem(addrs, devIds)
                }
            }
        }

        runCatching { SepareWidgetProvider.requestUpdate(appCtx) }
        runCatching { AdAutoDeleteManager.scheduleNextCleanup(appCtx) }
        runCatching {
            if (UnreadTickerNotificationManager.shouldShow(appCtx, currentSettings)) {
                val unread = withContext(Dispatchers.IO) { smsDao.getUnreadCleanMessagesOnce(50) }
                UnreadTickerNotificationManager.pickNextAndPost(
                    context = appCtx,
                    unreadMessages = unread,
                    settings = currentSettings,
                    isAppLocked = currentSettings.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                    forceAdvance = false
                )
                UnreadTickerService.ensureRunningOrFallback(appCtx)
            } else {
                UnreadTickerService.stop(appCtx)
            }
        }
    }

    private fun startOfTodayMillis(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun minTimestampForSort(sortOrder: SmsSortOrder): Long {
        val now = System.currentTimeMillis()
        return when (sortOrder) {
            SmsSortOrder.THIS_WEEK -> now - 7L * 24 * 60 * 60 * 1000L
            SmsSortOrder.THIS_MONTH -> now - 30L * 24 * 60 * 60 * 1000L
            else -> 0L
        }
    }

    private fun minTimestampForInbox(dateFilter: InboxDateFilter, sortOrder: SmsSortOrder): Long {
        val now = System.currentTimeMillis()
        return when (dateFilter) {
            InboxDateFilter.TODAY -> startOfTodayMillis(now)
            InboxDateFilter.THIS_WEEK -> now - 7L * 24 * 60 * 60 * 1000L
            InboxDateFilter.THIS_MONTH -> now - 30L * 24 * 60 * 60 * 1000L
            InboxDateFilter.ALL -> minTimestampForSort(sortOrder)
        }
    }

    suspend fun loadReportsAnalytics(): ReportsAnalyticsData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val todayStart = startOfTodayMillis(now)
        val weekStart = now - 7L * 24 * 60 * 60 * 1000L
        val monthStart = now - 30L * 24 * 60 * 60 * 1000L

        coroutineScope {
            val snapshotDeferred = async { smsDao.getStatsSnapshotOnce() }
            val aggCountsDeferred = async {
                smsDao.getReportsAggregateCountsOnce(
                    todayStart = todayStart,
                    weekStart = weekStart,
                    monthStart = monthStart
                )
            }
            val ruleCountsDeferred = async { smsDao.getRuleTypeCountsOnce() }
            val topSendersDeferred = async { smsDao.getTopSpamSenders(8) }
            val topReasonsDeferred = async { smsDao.getTopBlockedReasons(5) }

            val snapshot = snapshotDeferred.await()
            val aggCounts = aggCountsDeferred.await()
            val ruleCounts = ruleCountsDeferred.await()
            val personalCount = (snapshot.cleanCount - snapshot.bankCount - snapshot.otpCount - snapshot.billsCount - snapshot.serviceCount)
                .coerceAtLeast(0)

            ReportsAnalyticsData(
                todayBlockedCount = aggCounts.todayBlockedCount,
                todayCleanCount = aggCounts.todayCleanCount,
                weekBlockedCount = aggCounts.weekBlockedCount,
                weekCleanCount = aggCounts.weekCleanCount,
                monthBlockedCount = aggCounts.monthBlockedCount,
                monthCleanCount = aggCounts.monthCleanCount,
                totalBlockedCount = snapshot.blockedAdsCount,
                totalCleanCount = snapshot.cleanCount,
                bankCount = snapshot.bankCount,
                otpCount = snapshot.otpCount,
                billsCount = snapshot.billsCount,
                serviceCount = snapshot.serviceCount,
                personalCount = personalCount,
                scamCount = snapshot.scamWarningCount,
                mmsCount = snapshot.mmsCount,
                notedCount = snapshot.notedCount,
                userRuleClassifiedCount = aggCounts.userRuleClassifiedCount,
                offlineHeuristicCount = aggCounts.offlineHeuristicCount,
                aiClassifiedCount = snapshot.aiClassifiedCount,
                whitelistRuleCount = ruleCounts.whitelistRuleCount,
                blacklistRuleCount = ruleCounts.blacklistRuleCount,
                keywordRuleCount = ruleCounts.keywordRuleCount,
                topSpamSenders = topSendersDeferred.await(),
                topBlockedReasons = topReasonsDeferred.await()
            )
        }
    }

    suspend fun ensureQuickRepliesCatalogUpgraded() {
        prefsRepo.migrateDefaultQuickRepliesIfNeeded()
    }

    fun observeTopUrgentMessages(limit: Int = 12): Flow<List<SmsEntity>> =
        smsDao.observeTopUrgentMessages(limit)

    fun observeUnreadInboxMessages(limit: Int = 50): Flow<List<SmsEntity>> =
        smsDao.observeUnreadCleanMessages(limit)

    private fun resolveThreadSimAndCarrier(latest: SmsEntity, agg: ThreadAggregate?): Pair<Int, String?> {
        if (latest.simSlot in 1..2) {
            return latest.simSlot to latest.carrierNameFa
        }
        val fallbackSlot = (agg?.primarySimSlot ?: 0).coerceIn(0, 2)
        return fallbackSlot to if (fallbackSlot in 1..2) agg?.primaryCarrierNameFa else null
    }

    @OptIn(FlowPreview::class)
    fun observeThreadSummariesPaged(
        onlyContacts: Int,
        onlyFavorites: Boolean,
        dateFilter: InboxDateFilter = InboxDateFilter.ALL,
        onlyUnread: Boolean = false,
        onlyWithNotes: Boolean = false,
        query: String,
        sortOrder: SmsSortOrder,
        limit: Int,
        includeAds: Boolean = false
    ): Flow<List<SmsThreadSummary>> {
        val cleanQuery = query.trim()
        val minTs = minTimestampForInbox(dateFilter, sortOrder)
        val includeAdsInt = if (includeAds) 1 else 0
        var cachedLatestList: List<SmsEntity>? = null
        var cachedAggregates: Map<String, ThreadAggregate> = emptyMap()
        return combine(
            smsDao.observeThreadLatestMessagesPaged(
                onlyContacts = onlyContacts,
                onlyFavorites = if (onlyFavorites) 1 else 0,
                onlyUnread = if (onlyUnread) 1 else 0,
                onlyWithNotes = if (onlyWithNotes) 1 else 0,
                query = cleanQuery,
                minTimestamp = minTs,
                sortMode = sortOrder.sortModeInt,
                limit = limit,
                includeAds = includeAdsInt
            )
                .debounce(40L)
                .distinctUntilChanged(),
            favoriteSenderKeys
        ) { latestList, favKeys ->
            if (latestList.isEmpty()) {
                cachedLatestList = latestList
                cachedAggregates = emptyMap()
                return@combine emptyList()
            }
            val favSet = favKeys.toSet()
            val aggregatesMap = if (cachedLatestList == latestList) {
                cachedAggregates
            } else {
                val senders = latestList.map { it.normalizedSender }.distinct()
                val fetched = HashMap<String, ThreadAggregate>(senders.size)
                for (chunk in senders.chunked(450)) {
                    smsDao.getThreadAggregates(chunk, includeAds = includeAdsInt).forEach { agg ->
                        fetched[agg.normalizedSender] = agg
                    }
                }
                cachedLatestList = latestList
                cachedAggregates = fetched
                fetched
            }
            latestList.map { latest ->
                val agg = aggregatesMap[latest.normalizedSender]
                val (simSlot, carrierName) = resolveThreadSimAndCarrier(latest, agg)
                SmsThreadSummary(
                    normalizedSender = latest.normalizedSender,
                    displayTitle = latest.displayTitle,
                    senderAddress = latest.sender,
                    isContact = latest.isContact,
                    latestBody = latest.body,
                    latestTimestamp = latest.timestamp,
                    messageCount = agg?.totalCount ?: 1,
                    unreadCount = agg?.unreadCount ?: if (!latest.isRead && !latest.isOutgoing) 1 else 0,
                    category = latest.category,
                    extractedOtp = latest.extractedOtp,
                    isLatestOutgoing = latest.isOutgoing,
                    isPinned = agg?.isPinned ?: latest.isPinned,
                    isFavorite = latest.normalizedSender in favSet,
                    hasNotes = agg?.hasNotes ?: latest.hasNote,
                    hasScamWarning = agg?.hasScamWarning ?: latest.isSuspicious,
                    bankNameFa = latest.bankNameFa,
                    billTypeFa = latest.billTypeFa,
                    chatPinnedCount = agg?.chatPinnedCount ?: if (latest.isChatPinned) 1 else 0,
                    hasMms = agg?.hasMms ?: latest.isMms,
                    isUrgent = agg?.isUrgent ?: latest.isUrgent,
                    urgencyReasonFa = latest.urgencyReasonFa,
                    latestNoteTagColor = NoteTagColor.fromKeyOrNull(agg?.latestNoteTagColor) ?: latest.noteTagEnum,
                    primarySimSlot = simSlot,
                    primaryCarrierNameFa = carrierName,
                    isArchived = latest.isArchived,
                    allMessageIds = listOf(latest.id)
                )
            }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(FlowPreview::class)
    fun observeCategoryThreadSummariesPaged(
        category: SmsCategory,
        dateFilter: InboxDateFilter = InboxDateFilter.ALL,
        onlyUnread: Boolean = false,
        onlyWithNotes: Boolean = false,
        query: String,
        sortOrder: SmsSortOrder,
        limit: Int
    ): Flow<List<SmsThreadSummary>> {
        val cleanQuery = query.trim()
        val minTs = minTimestampForInbox(dateFilter, sortOrder)
        var cachedLatestList: List<SmsEntity>? = null
        var cachedAggregates: Map<String, ThreadAggregate> = emptyMap()
        return combine(
            smsDao.observeCategoryThreadLatestMessagesPaged(
                categoryName = category.name,
                onlyUnread = if (onlyUnread) 1 else 0,
                onlyWithNotes = if (onlyWithNotes) 1 else 0,
                query = cleanQuery,
                minTimestamp = minTs,
                sortMode = sortOrder.sortModeInt,
                limit = limit
            )
                .debounce(40L)
                .distinctUntilChanged(),
            favoriteSenderKeys
        ) { latestList, favKeys ->
            if (latestList.isEmpty()) {
                cachedLatestList = latestList
                cachedAggregates = emptyMap()
                return@combine emptyList()
            }
            val favSet = favKeys.toSet()
            val aggregatesMap = if (cachedLatestList == latestList) {
                cachedAggregates
            } else {
                val senders = latestList.map { it.normalizedSender }.distinct()
                val fetched = HashMap<String, ThreadAggregate>(senders.size)
                for (chunk in senders.chunked(450)) {
                    smsDao.getCategoryThreadAggregates(category.name, chunk).forEach { agg ->
                        fetched[agg.normalizedSender] = agg
                    }
                }
                cachedLatestList = latestList
                cachedAggregates = fetched
                fetched
            }
            latestList.map { latest ->
                val agg = aggregatesMap[latest.normalizedSender]
                val (simSlot, carrierName) = resolveThreadSimAndCarrier(latest, agg)
                SmsThreadSummary(
                    normalizedSender = latest.normalizedSender,
                    displayTitle = latest.displayTitle,
                    senderAddress = latest.sender,
                    isContact = latest.isContact,
                    latestBody = latest.body,
                    latestTimestamp = latest.timestamp,
                    messageCount = agg?.totalCount ?: 1,
                    unreadCount = agg?.unreadCount ?: if (!latest.isRead && !latest.isOutgoing) 1 else 0,
                    category = latest.category,
                    extractedOtp = latest.extractedOtp,
                    isLatestOutgoing = latest.isOutgoing,
                    isPinned = agg?.isPinned ?: latest.isPinned,
                    isFavorite = latest.normalizedSender in favSet,
                    hasNotes = agg?.hasNotes ?: latest.hasNote,
                    hasScamWarning = agg?.hasScamWarning ?: latest.isSuspicious,
                    bankNameFa = latest.bankNameFa,
                    billTypeFa = latest.billTypeFa,
                    chatPinnedCount = agg?.chatPinnedCount ?: if (latest.isChatPinned) 1 else 0,
                    hasMms = agg?.hasMms ?: latest.isMms,
                    isUrgent = agg?.isUrgent ?: latest.isUrgent,
                    urgencyReasonFa = latest.urgencyReasonFa,
                    latestNoteTagColor = NoteTagColor.fromKeyOrNull(agg?.latestNoteTagColor) ?: latest.noteTagEnum,
                    primarySimSlot = simSlot,
                    primaryCarrierNameFa = carrierName,
                    isArchived = latest.isArchived,
                    allMessageIds = listOf(latest.id)
                )
            }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(FlowPreview::class)
    fun observeSuspiciousThreadSummariesPaged(
        dateFilter: InboxDateFilter = InboxDateFilter.ALL,
        onlyUnread: Boolean = false,
        onlyWithNotes: Boolean = false,
        query: String,
        sortOrder: SmsSortOrder,
        limit: Int
    ): Flow<List<SmsThreadSummary>> {
        val cleanQuery = query.trim()
        val minTs = minTimestampForInbox(dateFilter, sortOrder)
        var cachedLatestList: List<SmsEntity>? = null
        var cachedAggregates: Map<String, ThreadAggregate> = emptyMap()
        return combine(
            smsDao.observeSuspiciousThreadLatestMessagesPaged(
                onlyUnread = if (onlyUnread) 1 else 0,
                onlyWithNotes = if (onlyWithNotes) 1 else 0,
                query = cleanQuery,
                minTimestamp = minTs,
                sortMode = sortOrder.sortModeInt,
                limit = limit
            )
                .debounce(40L)
                .distinctUntilChanged(),
            favoriteSenderKeys
        ) { latestList, favKeys ->
            if (latestList.isEmpty()) {
                cachedLatestList = latestList
                cachedAggregates = emptyMap()
                return@combine emptyList()
            }
            val favSet = favKeys.toSet()
            val aggregatesMap = if (cachedLatestList == latestList) {
                cachedAggregates
            } else {
                val senders = latestList.map { it.normalizedSender }.distinct()
                val fetched = HashMap<String, ThreadAggregate>(senders.size)
                for (chunk in senders.chunked(450)) {
                    smsDao.getSuspiciousThreadAggregates(chunk).forEach { agg ->
                        fetched[agg.normalizedSender] = agg
                    }
                }
                cachedLatestList = latestList
                cachedAggregates = fetched
                fetched
            }
            latestList.map { latest ->
                val agg = aggregatesMap[latest.normalizedSender]
                val (simSlot, carrierName) = resolveThreadSimAndCarrier(latest, agg)
                SmsThreadSummary(
                    normalizedSender = latest.normalizedSender,
                    displayTitle = latest.displayTitle,
                    senderAddress = latest.sender,
                    isContact = latest.isContact,
                    latestBody = latest.body,
                    latestTimestamp = latest.timestamp,
                    messageCount = agg?.totalCount ?: 1,
                    unreadCount = agg?.unreadCount ?: if (!latest.isRead && !latest.isOutgoing) 1 else 0,
                    category = latest.category,
                    extractedOtp = latest.extractedOtp,
                    isLatestOutgoing = latest.isOutgoing,
                    isPinned = agg?.isPinned ?: latest.isPinned,
                    isFavorite = latest.normalizedSender in favSet,
                    hasNotes = agg?.hasNotes ?: latest.hasNote,
                    hasScamWarning = true,
                    bankNameFa = latest.bankNameFa,
                    billTypeFa = latest.billTypeFa,
                    chatPinnedCount = agg?.chatPinnedCount ?: if (latest.isChatPinned) 1 else 0,
                    hasMms = agg?.hasMms ?: latest.isMms,
                    isUrgent = agg?.isUrgent ?: latest.isUrgent,
                    urgencyReasonFa = latest.urgencyReasonFa,
                    latestNoteTagColor = NoteTagColor.fromKeyOrNull(agg?.latestNoteTagColor) ?: latest.noteTagEnum,
                    primarySimSlot = simSlot,
                    primaryCarrierNameFa = carrierName,
                    isArchived = latest.isArchived,
                    allMessageIds = listOf(latest.id)
                )
            }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(FlowPreview::class)
    fun observeArchivedThreadSummariesPaged(query: String, limit: Int): Flow<List<SmsThreadSummary>> {
        val cleanQuery = query.trim()
        var cachedLatestList: List<SmsEntity>? = null
        var cachedAggregates: Map<String, ThreadAggregate> = emptyMap()
        return combine(
            smsDao.observeArchivedThreadLatestMessagesPaged(cleanQuery, limit)
                .debounce(40L)
                .distinctUntilChanged(),
            favoriteSenderKeys
        ) { latestList, favKeys ->
            if (latestList.isEmpty()) {
                cachedLatestList = latestList
                cachedAggregates = emptyMap()
                return@combine emptyList()
            }
            val favSet = favKeys.toSet()
            val aggregatesMap = if (cachedLatestList == latestList) {
                cachedAggregates
            } else {
                val senders = latestList.map { it.normalizedSender }.distinct()
                val fetched = HashMap<String, ThreadAggregate>(senders.size)
                for (chunk in senders.chunked(450)) {
                    smsDao.getArchivedThreadAggregates(chunk).forEach { agg ->
                        fetched[agg.normalizedSender] = agg
                    }
                }
                cachedLatestList = latestList
                cachedAggregates = fetched
                fetched
            }
            latestList.map { latest ->
                val agg = aggregatesMap[latest.normalizedSender]
                val (simSlot, carrierName) = resolveThreadSimAndCarrier(latest, agg)
                SmsThreadSummary(
                    normalizedSender = latest.normalizedSender,
                    displayTitle = latest.displayTitle,
                    senderAddress = latest.sender,
                    isContact = latest.isContact,
                    latestBody = latest.body,
                    latestTimestamp = latest.timestamp,
                    messageCount = agg?.totalCount ?: 1,
                    unreadCount = agg?.unreadCount ?: 0,
                    category = latest.category,
                    extractedOtp = latest.extractedOtp,
                    isLatestOutgoing = latest.isOutgoing,
                    isPinned = false,
                    isFavorite = latest.normalizedSender in favSet,
                    hasNotes = agg?.hasNotes ?: latest.hasNote,
                    hasScamWarning = agg?.hasScamWarning ?: latest.isSuspicious,
                    bankNameFa = latest.bankNameFa,
                    billTypeFa = latest.billTypeFa,
                    chatPinnedCount = agg?.chatPinnedCount ?: if (latest.isChatPinned) 1 else 0,
                    hasMms = agg?.hasMms ?: latest.isMms,
                    isUrgent = agg?.isUrgent ?: latest.isUrgent,
                    urgencyReasonFa = latest.urgencyReasonFa,
                    latestNoteTagColor = NoteTagColor.fromKeyOrNull(agg?.latestNoteTagColor) ?: latest.noteTagEnum,
                    primarySimSlot = simSlot,
                    primaryCarrierNameFa = carrierName,
                    isArchived = true,
                    allMessageIds = listOf(latest.id)
                )
            }
        }.flowOn(Dispatchers.IO)
    }

    fun observeCleanByCategoryPaged(
        category: SmsCategory,
        query: String,
        sortOrder: SmsSortOrder,
        limit: Int
    ): Flow<List<SmsEntity>> = smsDao.observeCleanByCategoryPaged(
        categoryName = category.name,
        query = query.trim(),
        minTimestamp = minTimestampForSort(sortOrder),
        sortMode = sortOrder.sortModeInt,
        limit = limit
    )

    fun observeSuspiciousMessagesPaged(
        query: String,
        sortOrder: SmsSortOrder,
        limit: Int
    ): Flow<List<SmsEntity>> = smsDao.observeSuspiciousMessagesPaged(
        query = query.trim(),
        minTimestamp = minTimestampForSort(sortOrder),
        sortMode = sortOrder.sortModeInt,
        limit = limit
    )

    fun observeBlockedAdsPaged(query: String, limit: Int): Flow<List<SmsEntity>> =
        smsDao.observeBlockedAdsPaged(query.trim(), limit)

    @OptIn(FlowPreview::class)
    fun observeBlockedThreadSummariesPaged(query: String, limit: Int): Flow<List<SmsThreadSummary>> {
        val cleanQuery = query.trim()
        return smsDao.observeBlockedThreadLatestMessagesPaged(cleanQuery, limit)
            .debounce(40L)
            .distinctUntilChanged()
            .map { latestList ->
                if (latestList.isEmpty()) return@map emptyList()
                val senders = latestList.map { it.normalizedSender }.distinct()
                val aggregatesMap = HashMap<String, ThreadAggregate>(senders.size)
                for (chunk in senders.chunked(450)) {
                    smsDao.getBlockedThreadAggregates(chunk).forEach { agg ->
                        aggregatesMap[agg.normalizedSender] = agg
                    }
                }
                latestList.map { latest ->
                    val agg = aggregatesMap[latest.normalizedSender]
                    val (simSlot, carrierName) = resolveThreadSimAndCarrier(latest, agg)
                    SmsThreadSummary(
                        normalizedSender = latest.normalizedSender,
                        displayTitle = latest.displayTitle,
                        senderAddress = latest.sender,
                        isContact = latest.isContact,
                        latestBody = latest.body,
                        latestTimestamp = latest.timestamp,
                        messageCount = agg?.totalCount ?: 1,
                        unreadCount = 0,
                        category = SmsCategory.AD_SPAM,
                        extractedOtp = null,
                        isLatestOutgoing = latest.isOutgoing,
                        isPinned = false,
                        isFavorite = false,
                        hasNotes = agg?.hasNotes ?: latest.hasNote,
                        hasScamWarning = agg?.hasScamWarning ?: latest.isSuspicious,
                        bankNameFa = latest.bankNameFa,
                        billTypeFa = null,
                        chatPinnedCount = 0,
                        latestNoteTagColor = NoteTagColor.fromKeyOrNull(agg?.latestNoteTagColor) ?: latest.noteTagEnum,
                        primarySimSlot = simSlot,
                        primaryCarrierNameFa = carrierName,
                        allMessageIds = listOf(latest.id)
                    )
                }
            }
            .flowOn(Dispatchers.IO)
    }

    fun observeBlockedThreadMessages(normalizedSender: String, query: String = ""): Flow<List<SmsEntity>> =
        smsDao.observeBlockedThreadMessages(normalizedSender, query.trim())

    fun observeTrashMessagesPaged(query: String, limit: Int): Flow<List<SmsEntity>> =
        smsDao.observeTrashMessagesPaged(query.trim(), limit)

    @OptIn(FlowPreview::class)
    fun observeTrashThreadSummariesPaged(query: String, limit: Int): Flow<List<SmsThreadSummary>> {
        val cleanQuery = query.trim()
        return smsDao.observeTrashThreadLatestMessagesPaged(cleanQuery, limit)
            .debounce(40L)
            .distinctUntilChanged()
            .map { latestList ->
                if (latestList.isEmpty()) return@map emptyList()
                val senders = latestList.map { it.normalizedSender }.distinct()
                val aggregatesMap = HashMap<String, ThreadAggregate>(senders.size)
                for (chunk in senders.chunked(450)) {
                    smsDao.getTrashThreadAggregates(chunk).forEach { agg ->
                        aggregatesMap[agg.normalizedSender] = agg
                    }
                }
                latestList.map { latest ->
                    val agg = aggregatesMap[latest.normalizedSender]
                    val (simSlot, carrierName) = resolveThreadSimAndCarrier(latest, agg)
                    SmsThreadSummary(
                        normalizedSender = latest.normalizedSender,
                        displayTitle = latest.displayTitle,
                        senderAddress = latest.sender,
                        isContact = latest.isContact,
                        latestBody = latest.body,
                        latestTimestamp = latest.deletedAt ?: latest.timestamp,
                        messageCount = agg?.totalCount ?: 1,
                        unreadCount = 0,
                        category = latest.category,
                        extractedOtp = latest.extractedOtp,
                        isLatestOutgoing = latest.isOutgoing,
                        isPinned = false,
                        isFavorite = false,
                        hasNotes = agg?.hasNotes ?: latest.hasNote,
                        hasScamWarning = agg?.hasScamWarning ?: latest.isSuspicious,
                        bankNameFa = latest.bankNameFa,
                        billTypeFa = latest.billTypeFa,
                        chatPinnedCount = 0,
                        hasMms = agg?.hasMms ?: latest.isMms,
                        isUrgent = false,
                        latestNoteTagColor = NoteTagColor.fromKeyOrNull(agg?.latestNoteTagColor) ?: latest.noteTagEnum,
                        primarySimSlot = simSlot,
                        primaryCarrierNameFa = carrierName,
                        isArchived = false,
                        allMessageIds = listOf(latest.id)
                    )
                }
            }
            .flowOn(Dispatchers.IO)
    }

    fun observeTrashThreadMessages(normalizedSender: String, query: String = ""): Flow<List<SmsEntity>> =
        smsDao.observeTrashThreadMessages(normalizedSender, query.trim())

    suspend fun getAllMatchingTrashThreadSenders(query: String): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingTrashThreadSenders(query.trim())
    }

    suspend fun getTrashIdsForSenders(senders: List<String>): List<String> = withContext(Dispatchers.IO) {
        if (senders.isEmpty()) return@withContext emptyList()
        val ids = mutableListOf<String>()
        for (chunk in senders.chunked(450)) {
            ids.addAll(smsDao.getTrashIdsForSenders(chunk))
        }
        ids
    }

    suspend fun getAllTrashIdsForSender(normalizedSender: String, query: String = ""): List<String> =
        withContext(Dispatchers.IO) {
            smsDao.getAllTrashIdsForSender(normalizedSender, query.trim())
        }

    fun observeAdvancedSearchResults(filter: com.example.data.model.AdvancedSearchFilter): Flow<List<com.example.data.model.AdvancedSearchThreadGroup>> {
        val cleanQuery = filter.query.trim()
        val scopeMode = when (filter.scope) {
            com.example.data.model.SearchScope.ALL_SECTIONS -> 0
            com.example.data.model.SearchScope.INBOX_CLEAN -> 1
            com.example.data.model.SearchScope.BLOCKED_ADS -> 2
            com.example.data.model.SearchScope.ARCHIVED -> 3
            com.example.data.model.SearchScope.TRASH -> 4
        }
        val fieldMode = when (filter.field) {
            com.example.data.model.SearchField.ALL_FIELDS -> 0
            com.example.data.model.SearchField.SENDER_ONLY -> 1
            com.example.data.model.SearchField.BODY_ONLY -> 2
            com.example.data.model.SearchField.NOTE_ONLY -> 3
        }
        val minTs = minTimestampForInbox(filter.dateFilter, SmsSortOrder.NEWEST)
        return smsDao.observeAdvancedSearchMatches(
            query = cleanQuery,
            scopeMode = scopeMode,
            fieldMode = fieldMode,
            categoryName = filter.category?.name.orEmpty(),
            minTimestamp = minTs,
            onlyUnread = if (filter.onlyUnread) 1 else 0,
            onlyUrgent = if (filter.onlyUrgent) 1 else 0,
            onlyWithNotes = if (filter.onlyWithNotes) 1 else 0,
            limit = 50
        ).map { matches ->
            if (matches.isEmpty()) return@map emptyList()
            matches.groupBy { it.normalizedSender }
                .values
                .map { group ->
                    val latest = group.first()
                    com.example.data.model.AdvancedSearchThreadGroup(
                        normalizedSender = latest.normalizedSender,
                        displayTitle = latest.displayTitle,
                        senderAddress = latest.sender,
                        latestTimestamp = latest.timestamp,
                        latestBody = latest.body,
                        latestMessageId = latest.id,
                        category = latest.category,
                        matchCount = group.size,
                        hasArchivedMatches = group.any { it.isArchived },
                        hasAdMatches = group.any { it.isAd },
                        hasDeletedMatches = group.any { it.isDeleted },
                        primarySimSlot = latest.simSlot,
                        primaryCarrierNameFa = latest.carrierNameFa,
                        matchedMessages = group
                    )
                }
                .sortedByDescending { it.latestTimestamp }
        }
    }

    suspend fun getOldestUnreadMessageIdForThread(normalizedSender: String): String? = withContext(Dispatchers.IO) {
        smsDao.getOldestUnreadMessageIdForThread(normalizedSender)
    }

    fun observeThreadMessages(normalizedSender: String): Flow<List<SmsEntity>> =
        smsDao.observeThreadMessages(normalizedSender)

    suspend fun getAllMatchingThreadSenders(
        onlyContacts: Int,
        onlyFavorites: Boolean,
        dateFilter: InboxDateFilter = InboxDateFilter.ALL,
        onlyUnread: Boolean = false,
        onlyWithNotes: Boolean = false,
        query: String,
        sortOrder: SmsSortOrder,
        includeAds: Boolean = false
    ): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingThreadSenders(
            onlyContacts = onlyContacts,
            onlyFavorites = if (onlyFavorites) 1 else 0,
            onlyUnread = if (onlyUnread) 1 else 0,
            onlyWithNotes = if (onlyWithNotes) 1 else 0,
            query = query.trim(),
            minTimestamp = minTimestampForInbox(dateFilter, sortOrder),
            includeAds = if (includeAds) 1 else 0
        )
    }

    suspend fun getAllMatchingCategoryThreadSenders(
        category: SmsCategory,
        dateFilter: InboxDateFilter = InboxDateFilter.ALL,
        onlyUnread: Boolean = false,
        onlyWithNotes: Boolean = false,
        query: String,
        sortOrder: SmsSortOrder
    ): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingCategoryThreadSenders(
            categoryName = category.name,
            onlyUnread = if (onlyUnread) 1 else 0,
            onlyWithNotes = if (onlyWithNotes) 1 else 0,
            query = query.trim(),
            minTimestamp = minTimestampForInbox(dateFilter, sortOrder)
        )
    }

    suspend fun getAllMatchingSuspiciousThreadSenders(
        dateFilter: InboxDateFilter = InboxDateFilter.ALL,
        onlyUnread: Boolean = false,
        onlyWithNotes: Boolean = false,
        query: String,
        sortOrder: SmsSortOrder
    ): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingSuspiciousThreadSenders(
            onlyUnread = if (onlyUnread) 1 else 0,
            onlyWithNotes = if (onlyWithNotes) 1 else 0,
            query = query.trim(),
            minTimestamp = minTimestampForInbox(dateFilter, sortOrder)
        )
    }

    suspend fun getAllMatchingCategoryMsgIds(
        category: SmsCategory,
        query: String,
        sortOrder: SmsSortOrder
    ): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingCategoryMsgIds(
            categoryName = category.name,
            query = query.trim(),
            minTimestamp = minTimestampForSort(sortOrder)
        )
    }

    suspend fun getAllMatchingSuspiciousMsgIds(
        query: String,
        sortOrder: SmsSortOrder
    ): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingSuspiciousMsgIds(
            query = query.trim(),
            minTimestamp = minTimestampForSort(sortOrder)
        )
    }

    suspend fun getAllMatchingBlockedAdIds(query: String): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingBlockedAdIds(query.trim())
    }

    suspend fun getAllMatchingBlockedThreadSenders(query: String): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingBlockedThreadSenders(query.trim())
    }

    suspend fun getAllBlockedAdIdsForSender(normalizedSender: String, query: String): List<String> =
        withContext(Dispatchers.IO) {
            smsDao.getAllBlockedAdIdsForSender(normalizedSender, query.trim())
        }

    suspend fun getAllMatchingTrashIds(query: String): List<String> = withContext(Dispatchers.IO) {
        smsDao.getAllMatchingTrashIds(query.trim())
    }

    private suspend fun expandIdsForSenders(
        normalizedSenders: List<String>,
        includeAds: Boolean = false
    ): List<String> {
        if (normalizedSenders.isEmpty()) return emptyList()
        val allIds = ArrayList<String>(normalizedSenders.size * 2)
        for (chunk in normalizedSenders.chunked(400)) {
            allIds.addAll(
                if (includeAds) smsDao.getActiveIdsForSenders(chunk)
                else smsDao.getCleanIdsForSenders(chunk)
            )
        }
        return allIds
    }

    fun hasReadSmsPermission(): Boolean = deviceSmsReader.hasReadSmsPermission()

    suspend fun loadDeviceContacts(): List<DeviceContact> = contactsResolver.loadAllContacts(limit = 1000)

    suspend fun findExistingThreadSender(rawAddress: String): String? = withContext(Dispatchers.IO) {
        val sanitized = SecurityLockHelper.sanitizeSmsRecipient(rawAddress).trim()
        if (sanitized.isBlank()) return@withContext null

        val norm = PersianTextNormalizer.normalizeSender(sanitized).ifBlank { sanitized }
        val digits = norm.filter { it.isDigit() }
        val tail10 = if (digits.length >= 10) digits.takeLast(10) else ""
        val candidates = buildList {
            add(norm)
            if (sanitized != norm) add(sanitized)
            if (tail10.isNotEmpty()) {
                add(tail10)
                add("0$tail10")
                add("+98$tail10")
                add("98$tail10")
            }
        }.filter { it.isNotBlank() }.distinct()

        var matched = smsDao.findExistingThreadSender(candidates, tail10)
        if (matched == null && smsDao.getTotalMessageCountOnce() == 0 && deviceSmsReader.hasReadSmsPermission()) {
            runCatching {
                val currentSettings = prefsRepo.settingsFlow.first()
                syncDeviceInbox(isVipActive = prefsRepo.isStoredEntitlementVipActive(currentSettings))
            }
            matched = smsDao.findExistingThreadSender(candidates, tail10)
        }
        matched
    }

    private fun resolveContactFast(
        rawSender: String,
        normSender: String,
        phoneMap: Map<String, String>
    ): String? {
        if (phoneMap.isEmpty() || rawSender.none { it.isDigit() }) return null
        phoneMap[normSender]?.let { return it }
        val digits = normSender.filter { it.isDigit() }
        if (digits.length >= 10) {
            phoneMap["tail_${digits.takeLast(10)}"]?.let { return it }
        }
        return null
    }

    private fun applySecuritySettingsPostFilter(
        analysis: SmsAnalysisResult,
        body: String,
        isContact: Boolean,
        settings: UserSettings,
        sender: String = "",
        normalizedSender: String = ""
    ): SmsAnalysisResult {
        var resolved = analysis
        if (isContact && resolved.isAd &&
            resolved.source != ClassificationSource.USER_RULE &&
            resolved.source != ClassificationSource.CLOUD_RULE
        ) {
            resolved = resolved.copy(
                isAd = false,
                category = SmsCategory.PERSONAL,
                reasonFa = "مخاطب ذخیره‌شده در گوشی (حالت اعتماد به مخاطبین فعال است)",
                needsAiReview = false
            )
        } else if (!isContact && settings.blockLinksFromUnknown && !resolved.isAd &&
            resolved.category == SmsCategory.PERSONAL &&
            SecurityLockHelper.extractLinksOnly(body).isNotEmpty()
        ) {
            resolved = resolved.copy(
                isAd = true,
                category = SmsCategory.AD_SPAM,
                confidence = 88,
                reasonFa = "مسدودشده به دلیل وجود لینک از شماره ناشناس (سپر لینک‌های ناشناس)",
                extractedOtp = null,
                needsAiReview = false
            )
        } else if (isContact && !resolved.isAd && resolved.category == SmsCategory.SERVICE_BILL &&
            resolved.source != ClassificationSource.CLOUD_RULE
        ) {
            resolved = resolved.copy(
                category = SmsCategory.PERSONAL,
                reasonFa = "مخاطب ذخیره‌شده در گوشی (نمایش در بخش مخاطب‌ها)"
            )
        }

        if (!resolved.isAd && !resolved.isSuspicious &&
            resolved.source != ClassificationSource.USER_RULE &&
            resolved.source != ClassificationSource.CLOUD_RULE
        ) {
            val cloudSuspiciousReason = IranianSmsClassifier.matchesCloudSuspiciousRules(
                sender = sender,
                normalizedSender = normalizedSender,
                body = body,
                isContact = isContact,
                cloudSuspiciousSenders = settings.cloudSuspiciousSenders,
                cloudSuspiciousPrefixes = settings.cloudSuspiciousPrefixes,
                cloudSuspiciousKeywords = settings.cloudSuspiciousKeywords
            )
            if (cloudSuspiciousReason != null) {
                resolved = resolved.copy(
                    isSuspicious = true,
                    scamWarningFa = cloudSuspiciousReason
                )
            }
        }
        return resolved
    }

    private fun buildCloudRuleReasonFa(ruleCategory: String): String = when (ruleCategory) {
        "BANK_IMPORTANT" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش بانکی دسته‌بندی شد."
        "BILLS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش قبوض و صورتحساب دسته‌بندی شد."
        "SERVICE_BILL" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش خدماتی/دولتی دسته‌بندی شد."
        "OTP_SECURITY" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش کد تایید و امنیتی دسته‌بندی شد."
        "CONTACTS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش مخاطب‌ها دسته‌بندی شد."
        "NON_CONTACTS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش غیرمخاطب دسته‌بندی شد."
        "SUSPICIOUS" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش مشکوک و هشدار دسته‌بندی شد."
        "AD_SPAM" -> "طبق تعریف مدیر، این سرشماره/شماره در بخش تبلیغات و اسپم مسدود شد."
        else -> "طبق تعریف مدیر، این سرشماره/شماره در بخش شخصی دسته‌بندی شد."
    }

    private fun applyCloudMatchToEntity(
        entity: SmsEntity,
        cloudMatch: IranianSmsClassifier.CloudCategoryMatch,
        effectiveContactName: String?,
        realIsContact: Boolean,
        settings: UserSettings,
        isVipActive: Boolean
    ): SmsEntity {
        val normBody = PersianTextNormalizer.normalize(entity.body)
        val effectiveIsAd = cloudMatch.isAd
        val effectiveIsContact = cloudMatch.forcedIsContact ?: realIsContact
        val detectedScam = if (!effectiveIsAd && !entity.isOutgoing) {
            IranianEntityMetadata.detectScamWarningFa(entity.sender, entity.body, effectiveIsContact)
        } else {
            null
        }
        val effectiveIsSuspicious = cloudMatch.isSuspicious || (!effectiveIsAd && detectedScam != null)
        val effectiveScamWarning = when {
            cloudMatch.isSuspicious -> "طبق تعریف مدیر، این شماره/سرشماره در دسته مشکوک و هشدار قرار دارد."
            !effectiveIsAd -> detectedScam
            else -> null
        }
        val extractedOtp = if (effectiveIsAd || entity.isOutgoing) {
            null
        } else {
            entity.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody)
        }
        val bankNameFa = if (!effectiveIsAd && cloudMatch.category == SmsCategory.BANK_IMPORTANT) {
            entity.bankNameFa ?: IranianEntityMetadata.detectBankNameFa(entity.sender, entity.body, effectiveIsContact)
        } else {
            null
        }
        val billTypeFa = if (!effectiveIsAd && cloudMatch.category == SmsCategory.BILLS) {
            entity.billTypeFa ?: IranianEntityMetadata.detectBillTypeFa(entity.sender, entity.body)
        } else {
            null
        }
        val urgency = if (entity.isOutgoing || effectiveIsAd) {
            com.example.domain.classifier.UrgencyResult(false, null)
        } else {
            UrgencyAnalyzer.detectUrgency(
                normBody.lowercase(),
                isAd = false,
                isContact = effectiveIsContact,
                category = cloudMatch.category
            )
        }
        return entity.copy(
            contactName = effectiveContactName,
            isContact = effectiveIsContact,
            isAd = effectiveIsAd,
            categoryName = cloudMatch.category.name,
            confidence = 98,
            adScore = if (effectiveIsAd) 98 else 0,
            sourceName = ClassificationSource.CLOUD_RULE.name,
            triggersJoined = "CLOUD_CATEGORY_PREFIX",
            reasonFa = buildCloudRuleReasonFa(cloudMatch.ruleCategory),
            extractedOtp = extractedOtp,
            needsAiReview = false,
            userCorrected = false,
            bankNameFa = bankNameFa,
            billTypeFa = billTypeFa,
            isSuspicious = effectiveIsSuspicious,
            scamWarningFa = effectiveScamWarning,
            isUrgent = urgency.isUrgent,
            urgencyReasonFa = urgency.reasonFa,
            adMarkedAt = if (effectiveIsAd) (entity.adMarkedAt ?: entity.timestamp) else null,
            isRead = entity.isRead || (effectiveIsAd && settings.autoMarkAdsRead && isVipActive)
        )
    }

    private fun entityMatchesCloudTarget(
        entity: SmsEntity,
        cloudMatch: IranianSmsClassifier.CloudCategoryMatch,
        realIsContact: Boolean
    ): Boolean {
        val expectedIsContact = cloudMatch.forcedIsContact ?: realIsContact
        return entity.sourceName == ClassificationSource.CLOUD_RULE.name &&
            entity.isAd == cloudMatch.isAd &&
            entity.categoryName == cloudMatch.category.name &&
            (!cloudMatch.isSuspicious || entity.isSuspicious) &&
            entity.isContact == expectedIsContact &&
            !entity.userCorrected
    }

    suspend fun syncUnreadStatusFromDevice(): Int = withContext(Dispatchers.IO) {
        if (!deviceSmsReader.hasReadSmsPermission()) return@withContext 0
        val unreadSms = smsDao.getUnreadSmsDeviceRefs()
        val unreadMms = smsDao.getUnreadMmsDeviceRefs()
        if (unreadSms.isEmpty() && unreadMms.isEmpty()) return@withContext 0

        val readSmsIds = if (unreadSms.isNotEmpty()) {
            deviceSmsReader.filterReadSmsDeviceIds(unreadSms.map { it.deviceSmsId })
        } else {
            emptySet()
        }
        val readMmsIds = if (unreadMms.isNotEmpty()) {
            deviceSmsReader.filterReadMmsDeviceIds(unreadMms.map { it.deviceSmsId })
        } else {
            emptySet()
        }

        val entityIdsToMarkRead = ArrayList<String>(readSmsIds.size + readMmsIds.size)
        for (ref in unreadSms) {
            if (ref.deviceSmsId in readSmsIds) {
                entityIdsToMarkRead.add(ref.id)
            }
        }
        for (ref in unreadMms) {
            if (ref.deviceSmsId in readMmsIds) {
                entityIdsToMarkRead.add(ref.id)
            }
        }
        if (entityIdsToMarkRead.isNotEmpty()) {
            for (chunk in entityIdsToMarkRead.chunked(450)) {
                smsDao.markMessagesAsRead(chunk)
            }
        }
        entityIdsToMarkRead.size
    }

    suspend fun syncDeviceInbox(
        isVipActive: Boolean = false,
        forceReclassifyExisting: Boolean = false,
        forceFullScan: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): SyncSummary = withContext(Dispatchers.Default) {
        val currentSettings = prefsRepo.settingsFlow.first()

        if (isVipActive) {
            if (currentSettings.adAutoDeleteEnabled && currentSettings.adAutoDeleteMinutes > 0) {
                cleanupOldBlockedAdsByMinutes(currentSettings.adAutoDeleteMinutes)
            } else if (currentSettings.adAutoDeleteDays > 0) {
                cleanupOldBlockedAds(currentSettings.adAutoDeleteDays)
            }
        }
        if (currentSettings.otpAutoExpireHours > 0) {
            runExpiredOtpCleanup(currentSettings.otpAutoExpireHours, currentSettings.otpExpireAction)
        }

        val existingCount = withContext(Dispatchers.IO) {
            smsDao.getTotalMessageCountOnce()
        }
        val needsFullScan = forceFullScan ||
            forceReclassifyExisting ||
            existingCount == 0 ||
            currentSettings.lastClassifierVersion < CURRENT_CLASSIFIER_VERSION

        if (!needsFullScan) {
            return@withContext syncDeviceInboxIncremental(
                currentSettings = currentSettings,
                isVipActive = isVipActive,
                onProgress = onProgress
            )
        }

        val deviceMessages = deviceSmsReader.readAllMessages(limit = 10000)
        if (deviceMessages.isEmpty()) {
            val snap = deviceSmsReader.readDeviceInboxSnapshot()
            prefsRepo.updateLastSyncTimestamp(System.currentTimeMillis())
            prefsRepo.setLastDeviceInboxFingerprintsSync(snap.fullFingerprint, snap.contentFingerprint)
            return@withContext SyncSummary(totalSynced = 0, adsDetected = 0, aiReviewedCount = 0)
        }

        val existingList = withContext(Dispatchers.IO) {
            smsDao.getAllMessagesOnce()
        }
        val existingMap = existingList.associateBy { it.id }

        val summary = processDeviceMessages(
            deviceMessages = deviceMessages,
            existingMap = existingMap,
            existingListForCloudSeed = existingList,
            currentSettings = currentSettings,
            isVipActive = isVipActive,
            forceReclassifyExisting = forceReclassifyExisting,
            onProgress = onProgress
        )
        val afterSnap = deviceSmsReader.readDeviceInboxSnapshot()
        prefsRepo.setLastDeviceInboxFingerprintsSync(afterSnap.fullFingerprint, afterSnap.contentFingerprint)
        if ((forceReclassifyExisting || existingList.isEmpty()) &&
            currentSettings.lastClassifierVersion < CURRENT_CLASSIFIER_VERSION
        ) {
            prefsRepo.setLastClassifierVersion(CURRENT_CLASSIFIER_VERSION)
        }
        summary
    }

    private suspend fun syncDeviceInboxIncremental(
        currentSettings: UserSettings,
        isVipActive: Boolean,
        onProgress: (processed: Int, total: Int) -> Unit
    ): SyncSummary {
        syncUnreadStatusFromDevice()
        val snapshot = deviceSmsReader.readDeviceInboxSnapshot()
        if (!snapshot.hasPermission) {
            return SyncSummary(totalSynced = 0, adsDetected = 0, aiReviewedCount = 0)
        }

        val maxSmsId = withContext(Dispatchers.IO) { smsDao.getMaxSmsDeviceId() }
        val maxMmsId = withContext(Dispatchers.IO) { smsDao.getMaxMmsDeviceId() }

        val deltaSms = if (snapshot.latestSmsId > maxSmsId || maxSmsId == 0L) {
            deviceSmsReader.readSmsMessagesSince(
                afterSmsIdExclusive = (maxSmsId - 15L).coerceAtLeast(0L),
                limit = 500
            )
        } else {
            emptyList()
        }
        val deltaMms = if (snapshot.mmsCount > 0 && (snapshot.latestMmsId > maxMmsId || maxMmsId == 0L)) {
            deviceSmsReader.readMmsMessagesSince(
                afterMmsIdExclusive = (maxMmsId - 5L).coerceAtLeast(0L),
                limit = 100
            )
        } else {
            emptyList()
        }

        val deltaMessages = if (deltaMms.isEmpty()) {
            deltaSms
        } else {
            (deltaSms + deltaMms).sortedByDescending { it.timestamp }
        }

        if (deltaMessages.isEmpty()) {
            prefsRepo.updateLastSyncTimestamp(System.currentTimeMillis())
            prefsRepo.setLastDeviceInboxFingerprintsSync(snapshot.fullFingerprint, snapshot.contentFingerprint)
            return SyncSummary(totalSynced = 0, adsDetected = 0, aiReviewedCount = 0)
        }

        val deltaEntityIds = deltaMessages.map { sms ->
            if (sms.isMms) "mms_${sms.deviceSmsId}" else "dev_${sms.deviceSmsId}"
        }
        val existingMap = withContext(Dispatchers.IO) {
            buildMap<String, SmsEntity>(deltaEntityIds.size) {
                for (chunk in deltaEntityIds.chunked(450)) {
                    for (item in smsDao.getMessagesByIds(chunk)) {
                        put(item.id, item)
                    }
                }
            }
        }

        val summary = processDeviceMessages(
            deviceMessages = deltaMessages,
            existingMap = existingMap,
            existingListForCloudSeed = existingMap.values,
            currentSettings = currentSettings,
            isVipActive = isVipActive,
            forceReclassifyExisting = false,
            onProgress = onProgress
        )
        val afterSnap = deviceSmsReader.readDeviceInboxSnapshot()
        prefsRepo.setLastDeviceInboxFingerprintsSync(afterSnap.fullFingerprint, afterSnap.contentFingerprint)
        return summary
    }

    private suspend fun processDeviceMessages(
        deviceMessages: List<DeviceSmsItem>,
        existingMap: Map<String, SmsEntity>,
        existingListForCloudSeed: Collection<SmsEntity>,
        currentSettings: UserSettings,
        isVipActive: Boolean,
        forceReclassifyExisting: Boolean,
        onProgress: (processed: Int, total: Int) -> Unit
    ): SyncSummary = withContext(Dispatchers.Default) {
        val rulesInput = withContext(Dispatchers.IO) { loadCombinedRulesWithSpamReports() }
        val compiledClassifierContext = IranianSmsClassifier.compileContext(rulesInput)
        val phoneMap = contactsResolver.buildPhonebookLookupMap()

        val threadCloudMatchByNormSender = HashMap<String, IranianSmsClassifier.CloudCategoryMatch>()
        if (currentSettings.cloudCategoryPrefixes.isNotEmpty()) {
            for (ex in existingListForCloudSeed) {
                if (ex.isDeleted) continue
                if (ex.normalizedSender !in threadCloudMatchByNormSender) {
                    val m = IranianSmsClassifier.matchCloudRuleTarget(
                        sender = ex.sender,
                        normalizedSender = ex.normalizedSender,
                        cloudCategoryPrefixes = currentSettings.cloudCategoryPrefixes
                    )
                    if (m != null) threadCloudMatchByNormSender[ex.normalizedSender] = m
                }
            }
            for (sms in deviceMessages) {
                val normSender = PersianTextNormalizer.normalizeSender(sms.sender).ifBlank { sms.sender }
                if (normSender !in threadCloudMatchByNormSender) {
                    val m = IranianSmsClassifier.matchCloudRuleTarget(
                        sender = sms.sender,
                        normalizedSender = normSender,
                        cloudCategoryPrefixes = currentSettings.cloudCategoryPrefixes
                    )
                    if (m != null) threadCloudMatchByNormSender[normSender] = m
                }
            }
        }

        val total = deviceMessages.size
        var processed = 0
        var adsCount = 0
        val batchBuffer = ArrayList<SmsEntity>(300)
        val newlyAdMessages = ArrayList<SmsEntity>()
        val progressStep = maxOf(10, total / 35).coerceAtMost(50)
        onProgress(0, total)

        for (sms in deviceMessages) {
            val entityId = if (sms.isMms) "mms_${sms.deviceSmsId}" else "dev_${sms.deviceSmsId}"
            val normSender = PersianTextNormalizer.normalizeSender(sms.sender).ifBlank { sms.sender }
            val contactName = resolveContactFast(sms.sender, normSender, phoneMap)
            val isContact = !contactName.isNullOrBlank()

            val existing = existingMap[entityId]
            if (existing?.isDeleted == true) {
                // Keep soft-deleted status untouched until restored or permanently deleted
                processed++
                if (processed % progressStep == 0) {
                    onProgress(processed, total)
                }
                continue
            }

            val senderOverride = currentSettings.senderTabOverrides[normSender]
            val forcedCloudTarget = if (senderOverride == null && currentSettings.cloudCategoryPrefixes.isNotEmpty()) {
                threadCloudMatchByNormSender[normSender]
                    ?: IranianSmsClassifier.matchCloudRuleTarget(
                        sender = sms.sender,
                        normalizedSender = normSender,
                        cloudCategoryPrefixes = currentSettings.cloudCategoryPrefixes
                    )
            } else {
                null
            }

            if (existing != null && existing.userCorrected && senderOverride == null && forcedCloudTarget == null) {
                val syncedContactName = if (existing.isContact) contactName ?: existing.contactName else existing.contactName
                val syncedIsRead = existing.isRead || sms.isRead || (existing.isAd && currentSettings.autoMarkAdsRead && isVipActive)
                val syncedAttachment = existing.attachmentUri ?: sms.attachmentUri
                if (existing.contactName != syncedContactName || existing.isRead != syncedIsRead || existing.attachmentUri != syncedAttachment) {
                    val updatedUserCorrected = existing.copy(
                        contactName = syncedContactName,
                        isRead = syncedIsRead,
                        isMms = existing.isMms || sms.isMms,
                        mmsSubject = existing.mmsSubject ?: sms.mmsSubject,
                        attachmentUri = syncedAttachment,
                        attachmentMimeType = existing.attachmentMimeType ?: sms.attachmentMimeType,
                        attachmentName = existing.attachmentName ?: sms.attachmentName
                    )
                    batchBuffer.add(updatedUserCorrected)
                    if (updatedUserCorrected.isAd && !existing.isRead && syncedIsRead) {
                        newlyAdMessages.add(updatedUserCorrected)
                    }
                }
                if (existing.isAd) adsCount++
            } else if (existing != null && forcedCloudTarget != null && senderOverride == null) {
                val syncedContactName = contactName ?: existing.contactName
                val syncedIsRead = sms.isRead || existing.isRead || (forcedCloudTarget.isAd && currentSettings.autoMarkAdsRead && isVipActive)
                val mergedAttachment = existing.attachmentUri ?: sms.attachmentUri
                val mergedMmsSubject = existing.mmsSubject ?: sms.mmsSubject
                val mergedMime = existing.attachmentMimeType ?: sms.attachmentMimeType
                val mergedAttachName = existing.attachmentName ?: sms.attachmentName
                val mergedIsMms = existing.isMms || sms.isMms
                val mergedSimSlot = if (sms.simSlot in 1..2) sms.simSlot else existing.simSlot
                val mergedCarrier = when {
                    sms.simSlot in 1..2 && !sms.carrierNameFa.isNullOrBlank() -> sms.carrierNameFa
                    sms.simSlot in 1..2 && existing.simSlot == sms.simSlot -> existing.carrierNameFa
                    sms.simSlot in 1..2 -> null
                    else -> existing.carrierNameFa
                }
                val baseCloud = applyCloudMatchToEntity(
                    entity = existing.copy(
                        body = sms.body,
                        timestamp = sms.timestamp,
                        isRead = syncedIsRead,
                        isOutgoing = sms.isOutgoing,
                        isMms = mergedIsMms,
                        mmsSubject = mergedMmsSubject,
                        attachmentUri = mergedAttachment,
                        attachmentMimeType = mergedMime,
                        attachmentName = mergedAttachName,
                        simSlot = mergedSimSlot,
                        carrierNameFa = mergedCarrier
                    ),
                    cloudMatch = forcedCloudTarget,
                    effectiveContactName = syncedContactName,
                    realIsContact = isContact,
                    settings = currentSettings,
                    isVipActive = isVipActive
                )
                if (baseCloud != existing) {
                    batchBuffer.add(baseCloud)
                }
                if (baseCloud.isAd && (!existing.isAd || (!existing.isRead && baseCloud.isRead))) {
                    newlyAdMessages.add(baseCloud)
                }
                if (baseCloud.isAd) adsCount++
            } else if (sms.isOutgoing) {
                val mergedAttachment = existing?.attachmentUri ?: sms.attachmentUri
                val mergedMmsSubject = existing?.mmsSubject ?: sms.mmsSubject
                val mergedMime = existing?.attachmentMimeType ?: sms.attachmentMimeType
                val mergedAttachName = existing?.attachmentName ?: sms.attachmentName
                val mergedIsMms = (existing?.isMms == true) || sms.isMms
                val mergedSimSlot = if (sms.simSlot in 1..2) sms.simSlot else (existing?.simSlot ?: 0)
                val mergedCarrier = sms.carrierNameFa ?: existing?.carrierNameFa
                val outgoingCloudTarget = forcedCloudTarget
                val outgoingEffectiveIsContact = outgoingCloudTarget?.forcedIsContact ?: isContact
                val outgoingCategoryName = outgoingCloudTarget?.category?.name ?: SmsCategory.PERSONAL.name
                val outgoingIsAd = outgoingCloudTarget?.isAd ?: false
                val outgoingIsSuspicious = outgoingCloudTarget?.isSuspicious ?: false
                val outgoingSourceName = if (outgoingCloudTarget != null) {
                    ClassificationSource.CLOUD_RULE.name
                } else {
                    ClassificationSource.OFFLINE_HEURISTIC.name
                }
                val outgoingAdMarkedAt = if (outgoingIsAd) (existing?.adMarkedAt ?: sms.timestamp) else null
                val needsUpsert = existing == null ||
                    existing.contactName != contactName ||
                    existing.isContact != outgoingEffectiveIsContact ||
                    existing.body != sms.body ||
                    existing.timestamp != sms.timestamp ||
                    !existing.isOutgoing ||
                    existing.isAd != outgoingIsAd ||
                    existing.categoryName != outgoingCategoryName ||
                    existing.isSuspicious != outgoingIsSuspicious ||
                    existing.sourceName != outgoingSourceName ||
                    existing.adMarkedAt != outgoingAdMarkedAt ||
                    existing.isMms != mergedIsMms ||
                    existing.mmsSubject != mergedMmsSubject ||
                    existing.attachmentUri != mergedAttachment ||
                    existing.attachmentMimeType != mergedMime ||
                    existing.attachmentName != mergedAttachName ||
                    existing.simSlot != mergedSimSlot ||
                    existing.carrierNameFa != mergedCarrier
                if (needsUpsert) {
                    batchBuffer.add(
                        SmsEntity(
                            id = entityId,
                            deviceSmsId = sms.deviceSmsId,
                            sender = sms.sender,
                            normalizedSender = normSender,
                            contactName = contactName,
                            isContact = outgoingEffectiveIsContact,
                            body = sms.body,
                            timestamp = sms.timestamp,
                            isAd = outgoingIsAd,
                            categoryName = outgoingCategoryName,
                            confidence = 100,
                            adScore = if (outgoingIsAd) 98 else 0,
                            sourceName = outgoingSourceName,
                            triggersJoined = if (outgoingCloudTarget != null) "CLOUD_CATEGORY_PREFIX" else "",
                            reasonFa = if (outgoingCloudTarget != null) buildCloudRuleReasonFa(outgoingCloudTarget.ruleCategory) else if (mergedIsMms) "پیام چندرسانه‌ای ارسالی شما" else "پیامک ارسالی شما",
                            extractedOtp = null,
                            needsAiReview = false,
                            userCorrected = false,
                            isRead = true,
                            isOutgoing = true,
                            deliveryStatus = "ارسال شده",
                            isPinned = existing?.isPinned ?: false,
                            groupId = existing?.groupId,
                            groupName = existing?.groupName,
                            noteText = existing?.noteText,
                            isChatPinned = existing?.isChatPinned ?: false,
                            isMms = mergedIsMms,
                            mmsSubject = mergedMmsSubject,
                            attachmentUri = mergedAttachment,
                            attachmentMimeType = mergedMime,
                            attachmentName = mergedAttachName,
                            isArchived = existing?.isArchived ?: false,
                            archivedAt = existing?.archivedAt,
                            noteTagColor = existing?.noteTagColor,
                            simSlot = mergedSimSlot,
                            carrierNameFa = mergedCarrier,
                            isSuspicious = outgoingIsSuspicious,
                            scamWarningFa = if (outgoingIsSuspicious) "طبق تعریف مدیر، این شماره/سرشماره در دسته مشکوک و هشدار قرار دارد." else null,
                            adMarkedAt = outgoingAdMarkedAt
                        )
                    )
                }
            } else if (existing != null && existing.source == ClassificationSource.GEMINI_AI &&
                !shouldReEvaluateLegacyAiEntity(existing, isContact, currentSettings.cloudCategoryPrefixes)
            ) {
                val (safeCat, safeIsAd, safeBank, safeBill) = sanitizeAiVerdict(
                    sender = sms.sender,
                    body = sms.body,
                    isContact = isContact,
                    rawIsAd = existing.isAd,
                    rawCategory = existing.category,
                    existingBank = existing.bankNameFa,
                    existingBill = existing.billTypeFa
                )
                val scam = existing.scamWarningFa ?: IranianEntityMetadata.detectScamWarningFa(sms.sender, sms.body, isContact)
                val mergedSimSlot = if (sms.simSlot in 1..2) sms.simSlot else existing.simSlot
                val mergedCarrier = when {
                    sms.simSlot in 1..2 && !sms.carrierNameFa.isNullOrBlank() -> sms.carrierNameFa
                    sms.simSlot in 1..2 && existing.simSlot == sms.simSlot -> existing.carrierNameFa
                    sms.simSlot in 1..2 -> null
                    else -> existing.carrierNameFa
                }
                val syncedIsRead = sms.isRead || existing.isRead || (safeIsAd && currentSettings.autoMarkAdsRead && isVipActive)
                val nextAdMarkedAt = if (safeIsAd) (existing.adMarkedAt ?: sms.timestamp) else null
                val nextIsUrgent = if (safeIsAd) false else existing.isUrgent
                val nextUrgencyReason = if (safeIsAd) null else existing.urgencyReasonFa
                val nextOtp = if (safeIsAd) null else existing.extractedOtp
                if (existing.contactName != contactName || existing.isContact != isContact ||
                    existing.isRead != syncedIsRead || existing.category != safeCat || existing.isAd != safeIsAd ||
                    existing.bankNameFa != safeBank || existing.billTypeFa != safeBill || existing.scamWarningFa != scam ||
                    existing.adMarkedAt != nextAdMarkedAt || existing.isUrgent != nextIsUrgent ||
                    existing.attachmentUri != (existing.attachmentUri ?: sms.attachmentUri) ||
                    existing.simSlot != mergedSimSlot || existing.carrierNameFa != mergedCarrier
                ) {
                    val updatedAi = existing.copy(
                        contactName = contactName,
                        isContact = isContact,
                        isRead = syncedIsRead,
                        isAd = safeIsAd,
                        categoryName = safeCat.name,
                        extractedOtp = nextOtp,
                        bankNameFa = safeBank,
                        billTypeFa = safeBill,
                        isSuspicious = scam != null,
                        scamWarningFa = scam,
                        isUrgent = nextIsUrgent,
                        urgencyReasonFa = nextUrgencyReason,
                        adMarkedAt = nextAdMarkedAt,
                        isMms = existing.isMms || sms.isMms,
                        mmsSubject = existing.mmsSubject ?: sms.mmsSubject,
                        attachmentUri = existing.attachmentUri ?: sms.attachmentUri,
                        attachmentMimeType = existing.attachmentMimeType ?: sms.attachmentMimeType,
                        attachmentName = existing.attachmentName ?: sms.attachmentName,
                        simSlot = mergedSimSlot,
                        carrierNameFa = mergedCarrier
                    )
                    batchBuffer.add(updatedAi)
                    if (updatedAi.isAd && (!existing.isAd || (!existing.isRead && updatedAi.isRead))) {
                        newlyAdMessages.add(updatedAi)
                    }
                }
                if (safeIsAd) adsCount++
            } else {
                val mergedSimSlot = if (sms.simSlot in 1..2) sms.simSlot else (existing?.simSlot ?: 0)
                val mergedCarrier = when {
                    sms.simSlot in 1..2 && !sms.carrierNameFa.isNullOrBlank() -> sms.carrierNameFa
                    sms.simSlot in 1..2 && existing?.simSlot == sms.simSlot -> existing.carrierNameFa
                    sms.simSlot in 1..2 -> null
                    else -> existing?.carrierNameFa
                }
                val expectedIsContact = forcedCloudTarget?.forcedIsContact ?: isContact
                val mismatchedCloudCategory = forcedCloudTarget != null && existing != null &&
                    !entityMatchesCloudTarget(existing, forcedCloudTarget, isContact)
                val canFastSkipExisting = existing != null &&
                    senderOverride == null &&
                    !forceReclassifyExisting &&
                    !mismatchedCloudCategory &&
                    currentSettings.lastClassifierVersion >= CURRENT_CLASSIFIER_VERSION &&
                    existing.body == sms.body &&
                    existing.sender == sms.sender &&
                    existing.isContact == expectedIsContact &&
                    !existing.isOutgoing
                if (canFastSkipExisting && existing != null) {
                    val syncedAttachment = existing.attachmentUri ?: sms.attachmentUri
                    val syncedMmsSubject = existing.mmsSubject ?: sms.mmsSubject
                    val syncedMime = existing.attachmentMimeType ?: sms.attachmentMimeType
                    val syncedAttachName = existing.attachmentName ?: sms.attachmentName
                    val syncedIsMms = existing.isMms || sms.isMms
                    val syncedIsRead = sms.isRead || existing.isRead || (existing.isAd && currentSettings.autoMarkAdsRead && isVipActive)
                    if (existing.isAd) adsCount++
                    if (existing.contactName != contactName ||
                        existing.isRead != syncedIsRead ||
                        existing.isMms != syncedIsMms ||
                        existing.mmsSubject != syncedMmsSubject ||
                        existing.attachmentUri != syncedAttachment ||
                        existing.attachmentMimeType != syncedMime ||
                        existing.attachmentName != syncedAttachName ||
                        existing.simSlot != mergedSimSlot ||
                        existing.carrierNameFa != mergedCarrier
                    ) {
                        val fastSkipped = existing.copy(
                            contactName = contactName,
                            isRead = syncedIsRead,
                            isMms = syncedIsMms,
                            mmsSubject = syncedMmsSubject,
                            attachmentUri = syncedAttachment,
                            attachmentMimeType = syncedMime,
                            attachmentName = syncedAttachName,
                            simSlot = mergedSimSlot,
                            carrierNameFa = mergedCarrier
                        )
                        batchBuffer.add(fastSkipped)
                        if (fastSkipped.isAd && !existing.isRead && syncedIsRead) {
                            newlyAdMessages.add(fastSkipped)
                        }
                    }
                    processed++
                    if (batchBuffer.size >= 300) {
                        val chunk = batchBuffer.toList()
                        batchBuffer.clear()
                        withContext(Dispatchers.IO) {
                            smsDao.upsertMessages(chunk)
                        }
                        onProgress(processed, total)
                        yield()
                    } else if (processed % progressStep == 0) {
                        onProgress(processed, total)
                        yield()
                    }
                    continue
                }
                val baseEntity = if (senderOverride != null) {
                    val draft = SmsEntity(
                        id = entityId,
                        deviceSmsId = sms.deviceSmsId,
                        sender = sms.sender,
                        normalizedSender = normSender,
                        contactName = contactName,
                        isContact = isContact,
                        body = sms.body,
                        timestamp = sms.timestamp,
                        isAd = false,
                        categoryName = SmsCategory.PERSONAL.name,
                        confidence = 100,
                        adScore = 0,
                        sourceName = ClassificationSource.USER_RULE.name,
                        triggersJoined = "",
                        reasonFa = "",
                        extractedOtp = null,
                        needsAiReview = false,
                        userCorrected = true,
                        isRead = sms.isRead,
                        isOutgoing = false,
                        isPinned = existing?.isPinned ?: false,
                        noteText = existing?.noteText,
                        isChatPinned = existing?.isChatPinned ?: false,
                        isMms = sms.isMms,
                        mmsSubject = sms.mmsSubject,
                        attachmentUri = sms.attachmentUri,
                        attachmentMimeType = sms.attachmentMimeType,
                        attachmentName = sms.attachmentName,
                        isArchived = existing?.isArchived ?: false,
                        archivedAt = existing?.archivedAt,
                        noteTagColor = existing?.noteTagColor,
                        simSlot = mergedSimSlot,
                        carrierNameFa = mergedCarrier
                    )
                    val overridden = applyMoveTargetToEntity(
                        item = draft,
                        target = senderOverride,
                        adMarkTimeMillis = existing?.adMarkedAt ?: sms.timestamp
                    )
                    overridden.copy(isRead = sms.isRead || (overridden.isAd && currentSettings.autoMarkAdsRead && isVipActive))
                } else {
                    val baseAnalysis = IranianSmsClassifier.classifyWithContext(
                        context = compiledClassifierContext,
                        sender = sms.sender,
                        body = sms.body,
                        strictness = currentSettings.strictness,
                        isContact = isContact,
                        whiteQuarantineBulkEnabled = currentSettings.whiteQuarantineBulkEnabled,
                        learnedSenderScores = currentSettings.learnedSenderScores,
                        learnedTokenScores = currentSettings.learnedTokenScores,
                        cloudCategoryPrefixes = currentSettings.cloudCategoryPrefixes
                    )
                    val analysis = applySecuritySettingsPostFilter(
                        analysis = baseAnalysis,
                        body = sms.body,
                        isContact = isContact,
                        settings = currentSettings,
                        sender = sms.sender,
                        normalizedSender = normSender
                    )
                    val mergedAttachment = existing?.attachmentUri ?: sms.attachmentUri
                    val mergedMmsSubject = existing?.mmsSubject ?: sms.mmsSubject
                    val mergedMime = existing?.attachmentMimeType ?: sms.attachmentMimeType
                    val mergedAttachName = existing?.attachmentName ?: sms.attachmentName
                    val mergedIsMms = (existing?.isMms == true) || sms.isMms
                    val resolvedIsContact = analysis.forcedIsContact ?: isContact
                    val needsReviewFlag = analysis.needsAiReview && !resolvedIsContact
                    val nextIsRead = sms.isRead || (existing?.isRead == true) || (analysis.isAd && currentSettings.autoMarkAdsRead && isVipActive)
                    SmsEntity(
                        id = entityId,
                        deviceSmsId = sms.deviceSmsId,
                        sender = sms.sender,
                        normalizedSender = normSender,
                        contactName = contactName,
                        isContact = resolvedIsContact,
                        body = sms.body,
                        timestamp = sms.timestamp,
                        isAd = analysis.isAd,
                        categoryName = analysis.category.name,
                        confidence = analysis.confidence,
                        adScore = analysis.adScore,
                        sourceName = analysis.source.name,
                        triggersJoined = analysis.triggers.joinToString("||"),
                        reasonFa = analysis.reasonFa,
                        extractedOtp = analysis.extractedOtp,
                        needsAiReview = needsReviewFlag,
                        userCorrected = false,
                        isRead = nextIsRead,
                        isOutgoing = false,
                        isPinned = existing?.isPinned ?: false,
                        noteText = existing?.noteText,
                        isChatPinned = existing?.isChatPinned ?: false,
                        bankNameFa = analysis.bankNameFa,
                        billTypeFa = analysis.billTypeFa,
                        isSuspicious = analysis.isSuspicious,
                        scamWarningFa = analysis.scamWarningFa,
                        isMms = mergedIsMms,
                        mmsSubject = mergedMmsSubject,
                        attachmentUri = mergedAttachment,
                        attachmentMimeType = mergedMime,
                        attachmentName = mergedAttachName,
                        isArchived = existing?.isArchived ?: false,
                        archivedAt = existing?.archivedAt,
                        noteTagColor = existing?.noteTagColor,
                        simSlot = mergedSimSlot,
                        carrierNameFa = mergedCarrier,
                        isUrgent = analysis.isUrgent,
                        urgencyReasonFa = analysis.urgencyReasonFa,
                        adMarkedAt = if (analysis.isAd) (existing?.adMarkedAt ?: sms.timestamp) else null
                    )
                }
                if (baseEntity.isAd) adsCount++
                val needsUpsert = existing == null ||
                    existing.contactName != baseEntity.contactName ||
                    existing.isContact != baseEntity.isContact ||
                    existing.body != baseEntity.body ||
                    existing.timestamp != baseEntity.timestamp ||
                    existing.isAd != baseEntity.isAd ||
                    existing.categoryName != baseEntity.categoryName ||
                    existing.confidence != baseEntity.confidence ||
                    existing.adScore != baseEntity.adScore ||
                    existing.sourceName != baseEntity.sourceName ||
                    existing.triggersJoined != baseEntity.triggersJoined ||
                    existing.reasonFa != baseEntity.reasonFa ||
                    existing.extractedOtp != baseEntity.extractedOtp ||
                    existing.needsAiReview != baseEntity.needsAiReview ||
                    existing.userCorrected != baseEntity.userCorrected ||
                    existing.isRead != baseEntity.isRead ||
                    existing.isOutgoing != baseEntity.isOutgoing ||
                    existing.bankNameFa != baseEntity.bankNameFa ||
                    existing.billTypeFa != baseEntity.billTypeFa ||
                    existing.isSuspicious != baseEntity.isSuspicious ||
                    existing.scamWarningFa != baseEntity.scamWarningFa ||
                    existing.isMms != baseEntity.isMms ||
                    existing.mmsSubject != baseEntity.mmsSubject ||
                    existing.attachmentUri != baseEntity.attachmentUri ||
                    existing.simSlot != baseEntity.simSlot ||
                    existing.carrierNameFa != baseEntity.carrierNameFa ||
                    existing.isUrgent != baseEntity.isUrgent ||
                    existing.adMarkedAt != baseEntity.adMarkedAt
                if (needsUpsert) {
                    batchBuffer.add(baseEntity)
                }
                if (baseEntity.isAd && (existing == null || !existing.isAd || (!existing.isRead && baseEntity.isRead))) {
                    newlyAdMessages.add(baseEntity)
                }
            }

            processed++
            if (batchBuffer.size >= 300) {
                val chunk = batchBuffer.toList()
                batchBuffer.clear()
                withContext(Dispatchers.IO) {
                    smsDao.upsertMessages(chunk)
                }
                onProgress(processed, total)
                yield()
            } else if (processed % progressStep == 0) {
                onProgress(processed, total)
                yield()
            }
        }

        if (batchBuffer.isNotEmpty()) {
            val remaining = batchBuffer.toList()
            batchBuffer.clear()
            withContext(Dispatchers.IO) {
                smsDao.upsertMessages(remaining)
            }
        }
        onProgress(total, total)

        enforceSilentAdQuarantineForMessages(newlyAdMessages, currentSettings, isVipActive)

        val (aiCount, aiError) = runAiBatchAutoReview(currentSettings)

        prefsRepo.updateLastSyncTimestamp(System.currentTimeMillis())
        if (adsCount > 0 && backendClient.isConfigured()) {
            withContext(Dispatchers.IO) {
                runCatching { syncClassifiedAdSendersToHost(force = false) }
            }
        }
        return@withContext SyncSummary(
            totalSynced = deviceMessages.size,
            adsDetected = adsCount,
            aiReviewedCount = aiCount,
            aiErrorMessage = aiError
        )
    }

    private data class SanitizedAiOutcome(
        val category: SmsCategory,
        val isAd: Boolean,
        val bankNameFa: String?,
        val billTypeFa: String?
    )

    private fun shouldReEvaluateLegacyAiEntity(
        entity: SmsEntity,
        isContact: Boolean,
        cloudCategoryPrefixes: Map<String, String> = emptyMap()
    ): Boolean {
        if (cloudCategoryPrefixes.isNotEmpty() &&
            IranianSmsClassifier.matchCloudRuleTarget(
                sender = entity.sender,
                normalizedSender = entity.normalizedSender,
                cloudCategoryPrefixes = cloudCategoryPrefixes
            ) != null
        ) {
            return true
        }
        if (entity.category == SmsCategory.BANK_IMPORTANT) {
            val isOfficialBank = IranianEntityMetadata.isOfficialBankSender(entity.sender)
            if (isContact ||
                IranianEntityMetadata.isPersonalMobileSender(entity.sender) ||
                IranianEntityMetadata.isKnownNonBankOfficialSender(entity.sender) ||
                (!isOfficialBank && (
                    IranianEntityMetadata.hasNonBankOfficialBodyContext(entity.body) ||
                        IranianEntityMetadata.detectBankNameFa(entity.sender, entity.body, isContact) == null
                    ))
            ) {
                return true
            }
        }
        if (entity.isAd && IranianEntityMetadata.detectBillTypeFa(entity.sender, entity.body) != null) {
            return true
        }
        return false
    }

    private fun sanitizeAiVerdict(
        sender: String,
        body: String,
        isContact: Boolean,
        rawIsAd: Boolean,
        rawCategory: SmsCategory,
        existingBank: String?,
        existingBill: String?
    ): SanitizedAiOutcome {
        var isAd = rawIsAd || rawCategory == SmsCategory.AD_SPAM
        var category = if (isAd) SmsCategory.AD_SPAM else rawCategory
        val detectedBill = existingBill ?: IranianEntityMetadata.detectBillTypeFa(sender, body)
        val isOfficialBank = IranianEntityMetadata.isOfficialBankSender(sender)
        val isMobile = IranianEntityMetadata.isPersonalMobileSender(sender)
        val isKnownNonBank = IranianEntityMetadata.isKnownNonBankOfficialSender(sender)
        val detectedBank = existingBank ?: IranianEntityMetadata.detectBankNameFa(sender, body, isContact)

        if (isAd && detectedBill != null && !body.contains("لغو")) {
            isAd = false
            category = SmsCategory.BILLS
        }
        if (isContact && !isAd && category == SmsCategory.SERVICE_BILL) {
            category = SmsCategory.PERSONAL
        }
        if (!isAd && category == SmsCategory.BANK_IMPORTANT &&
            (isContact ||
                isMobile ||
                isKnownNonBank ||
                (!isOfficialBank && (
                    IranianEntityMetadata.hasNonBankOfficialBodyContext(body) ||
                        detectedBank == null
                    )))
        ) {
            category = if (isContact || isMobile) {
                SmsCategory.PERSONAL
            } else {
                SmsCategory.SERVICE_BILL
            }
        }
        val bankName = if (!isAd &&
            (category == SmsCategory.BANK_IMPORTANT || isOfficialBank)
        ) {
            detectedBank
        } else {
            null
        }
        val billType = if (!isAd && category == SmsCategory.BILLS) detectedBill else null
        return SanitizedAiOutcome(category, isAd, bankName, billType)
    }

    private suspend fun runAiBatchAutoReview(currentSettings: UserSettings): Pair<Int, String?> {
        if (!currentSettings.hasGeminiKey || !currentSettings.aiAutoReviewEnabled) {
            return 0 to null
        }
        val uncertain = withContext(Dispatchers.IO) {
            smsDao.getMessagesNeedingAiReview(limit = 45)
        }
        if (uncertain.isEmpty()) return 0 to null

        val isVipActive = prefsRepo.isStoredEntitlementVipActive(currentSettings)
        var aiCount = 0
        var aiError: String? = null
        val newlyDetectedAds = ArrayList<SmsEntity>()
        for (chunk in uncertain.chunked(15)) {
            val inputs = chunk.map {
                GeminiBatchSmsInput(
                    id = it.id,
                    sender = it.sender,
                    body = it.body,
                    isContact = it.isContact
                )
            }
            when (
                val aiRes = geminiClient.classifyBatch(
                    apiKey = currentSettings.geminiApiKey,
                    model = currentSettings.geminiModel,
                    items = inputs
                )
            ) {
                is GeminiResult.Success -> {
                    val verdictsMap = aiRes.data
                    val updatedList = chunk.mapNotNull { item ->
                        val v = verdictsMap[item.id] ?: return@mapNotNull null
                        val sanitized = sanitizeAiVerdict(
                            sender = item.sender,
                            body = item.body,
                            isContact = item.isContact,
                            rawIsAd = v.isAd,
                            rawCategory = SmsCategory.fromNameOrDefault(v.category),
                            existingBank = item.bankNameFa,
                            existingBill = item.billTypeFa
                        )
                        val normBody = PersianTextNormalizer.normalize(item.body)
                        val updatedOtp = if (sanitized.isAd) null else {
                            item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody)
                        }
                        item.copy(
                            isAd = sanitized.isAd,
                            categoryName = sanitized.category.name,
                            confidence = v.confidence,
                            sourceName = ClassificationSource.GEMINI_AI.name,
                            reasonFa = v.reasonFa,
                            needsAiReview = false,
                            extractedOtp = updatedOtp,
                            bankNameFa = sanitized.bankNameFa,
                            billTypeFa = sanitized.billTypeFa,
                            isUrgent = if (sanitized.isAd) false else item.isUrgent,
                            urgencyReasonFa = if (sanitized.isAd) null else item.urgencyReasonFa,
                            adMarkedAt = if (sanitized.isAd) (item.adMarkedAt ?: item.timestamp) else null,
                            isRead = item.isRead || (sanitized.isAd && currentSettings.autoMarkAdsRead && isVipActive)
                        )
                    }
                    if (updatedList.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            smsDao.upsertMessages(updatedList)
                        }
                        aiCount += updatedList.size
                        updatedList.filterTo(newlyDetectedAds) { it.isAd }
                    }
                }
                is GeminiResult.Error -> {
                    aiError = aiRes.messageFa
                    break
                }
            }
            yield()
        }
        enforceSilentAdQuarantineForMessages(newlyDetectedAds, currentSettings, isVipActive)
        return aiCount to aiError
    }

    suspend fun sendSmsMessage(
        destination: String,
        rawBody: String,
        groupId: String? = null,
        groupName: String? = null,
        simSlotOverride: Int? = null
    ): Result<String> {
        val currentSettings = prefsRepo.settingsFlow.first()
        val sanitizedDest = SecurityLockHelper.sanitizeSmsRecipient(destination)
        if (sanitizedDest.isBlank()) {
            return Result.failure(IllegalArgumentException("شماره گیرنده معتبر نیست."))
        }
        val normSender = PersianTextNormalizer.normalizeSender(sanitizedDest).ifBlank { sanitizedDest }
        val contactName = withContext(Dispatchers.IO) { contactsResolver.lookupContactName(sanitizedDest) }
        val isContact = !contactName.isNullOrBlank()

        val effectiveSim = simSlotOverride?.takeIf { it in 1..2 }
            ?: smsDao.getSenderSimSlot(normSender)?.takeIf { it in 1..2 }
            ?: currentSettings.preferredSimSlot.takeIf { it in 1..2 }
            ?: 0

        val tempId = "out_${System.currentTimeMillis()}_${normSender.hashCode()}"
        val res = smsSenderManager.sendSms(
            destination = sanitizedDest,
            rawBody = rawBody,
            signature = currentSettings.smsSignature,
            requestDeliveryReport = currentSettings.deliveryReportEnabled,
            simSlot = effectiveSim,
            onStatusUpdate = { }
        )

        return when (res) {
            is SendSmsResult.Sent -> {
                val sysId = withContext(Dispatchers.IO) {
                    deviceSmsReader.insertSentSmsToSystem(
                        address = sanitizedDest,
                        body = res.messageBody,
                        timestamp = res.timestamp
                    )
                }
                val finalId = sysId?.let { "dev_$it" } ?: tempId
                val deliveryText = if (effectiveSim in 1..2) {
                    "ارسال شد (${smsSenderManager.getCarrierOrSlotLabel(effectiveSim)})"
                } else {
                    "ارسال شد"
                }
                val carrierLabel = if (effectiveSim in 1..2) {
                    smsSenderManager.getCarrierOrSlotLabel(effectiveSim)
                        .takeIf { !it.startsWith("سیم‌کارت") }
                } else null
                smsDao.upsertMessage(
                    SmsEntity(
                        id = finalId,
                        deviceSmsId = sysId,
                        sender = sanitizedDest,
                        normalizedSender = normSender,
                        contactName = contactName,
                        isContact = isContact,
                        body = res.messageBody,
                        timestamp = res.timestamp,
                        isAd = false,
                        categoryName = SmsCategory.PERSONAL.name,
                        confidence = 100,
                        adScore = 0,
                        sourceName = ClassificationSource.OFFLINE_HEURISTIC.name,
                        triggersJoined = "",
                        reasonFa = if (groupName != null) "ارسال گروهی: $groupName" else "پیامک ارسالی شما",
                        extractedOtp = null,
                        needsAiReview = false,
                        userCorrected = false,
                        isRead = true,
                        isOutgoing = true,
                        deliveryStatus = deliveryText,
                        groupId = groupId,
                        groupName = groupName,
                        simSlot = effectiveSim,
                        carrierNameFa = carrierLabel
                    )
                )
                Result.success(normSender)
            }
            is SendSmsResult.Failed -> {
                Result.failure(IllegalStateException(res.errorFa))
            }
        }
    }

    suspend fun sendGroupSms(
        recipients: List<String>,
        groupNameInput: String,
        rawBody: String,
        simSlotOverride: Int? = null
    ): Result<GroupSendSummary> {
        val cleanRecipients = recipients
            .map { SecurityLockHelper.sanitizeSmsRecipient(it) }
            .filter { it.isNotBlank() }
            .distinct()
        if (cleanRecipients.isEmpty()) {
            return Result.failure(IllegalArgumentException("هیچ شماره گیرنده معتبری انتخاب نشده است."))
        }
        val effectiveGroupName = groupNameInput.trim().ifBlank {
            "گروه پیامکی (${cleanRecipients.size} نفر)"
        }
        val groupId = "grp_${System.currentTimeMillis()}"
        var sent = 0
        var failed = 0
        var lastErr: String? = null
        for (dest in cleanRecipients) {
            val res = sendSmsMessage(
                destination = dest,
                rawBody = rawBody,
                groupId = groupId,
                groupName = effectiveGroupName,
                simSlotOverride = simSlotOverride
            )
            if (res.isSuccess) sent++ else {
                failed++
                lastErr = res.exceptionOrNull()?.message
            }
        }
        return if (sent == 0) {
            Result.failure(IllegalStateException(lastErr ?: "ارسال پیامک گروهی ناموفق بود."))
        } else {
            Result.success(
                GroupSendSummary(
                    groupName = effectiveGroupName,
                    totalRecipients = cleanRecipients.size,
                    sentCount = sent,
                    failedCount = failed
                )
            )
        }
    }

    suspend fun scheduleSms(
        context: Context,
        recipients: List<String>,
        rawBody: String,
        scheduledAtMillis: Long,
        simSlotOverride: Int? = null,
        groupNameInput: String? = null
    ): Result<ScheduledSmsEntity> = withContext(Dispatchers.IO) {
        val cleanRecipients = recipients
            .map { SecurityLockHelper.sanitizeSmsRecipient(it) }
            .filter { it.isNotBlank() }
            .distinct()
        if (cleanRecipients.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("شماره گیرنده معتبر نیست."))
        }
        val cleanBody = rawBody.trim()
        if (cleanBody.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("متن پیامک نمی‌تواند خالی باشد."))
        }
        val safeTriggerAt = maxOf(scheduledAtMillis, System.currentTimeMillis() + 10_000L)
        val isGroup = cleanRecipients.size > 1
        val firstRecipient = cleanRecipients.first()
        val normSender = PersianTextNormalizer.normalizeSender(firstRecipient).ifBlank { firstRecipient }
        val contactName = if (!isGroup) contactsResolver.lookupContactName(firstRecipient) else null
        val effectiveGroupName = if (isGroup) {
            groupNameInput?.trim().orEmpty().ifBlank { "گروه پیامکی (${cleanRecipients.size} نفر)" }
        } else {
            null
        }
        val displayTitle = effectiveGroupName ?: contactName ?: firstRecipient

        val senderSim = if (!isGroup) smsDao.getSenderSimSlot(normSender)?.takeIf { it in 1..2 } else null
        val effectiveSim: Int = simSlotOverride?.takeIf { it in 1..2 }
            ?: senderSim
            ?: prefsRepo.settingsFlow.first().preferredSimSlot.takeIf { it in 1..2 }
            ?: 0

        val entity = ScheduledSmsEntity(
            recipientsJoined = cleanRecipients.joinToString("||"),
            normalizedSender = if (isGroup) "group_${safeTriggerAt}" else normSender,
            displayTitle = displayTitle,
            groupName = effectiveGroupName,
            isGroup = isGroup,
            body = cleanBody,
            simSlot = effectiveSim,
            scheduledAt = safeTriggerAt,
            status = ScheduledSmsStatus.PENDING.name
        )
        val rowId = smsDao.insertScheduledSms(entity)
        val saved = entity.copy(id = rowId)
        ScheduledSmsManager.scheduleAlarm(context.applicationContext, rowId, safeTriggerAt)
        Result.success(saved)
    }

    suspend fun cancelScheduledSms(context: Context, scheduledId: Long) = withContext(Dispatchers.IO) {
        ScheduledSmsManager.cancelAlarm(context.applicationContext, scheduledId)
        smsDao.updateScheduledSmsStatus(
            id = scheduledId,
            status = ScheduledSmsStatus.CANCELLED.name,
            errorMessage = null,
            sentAt = null
        )
    }

    suspend fun deleteScheduledSms(context: Context, scheduledId: Long) = withContext(Dispatchers.IO) {
        ScheduledSmsManager.cancelAlarm(context.applicationContext, scheduledId)
        smsDao.deleteScheduledSmsById(scheduledId)
    }

    suspend fun sendScheduledSmsNow(context: Context, scheduledId: Long): Result<String> = withContext(Dispatchers.IO) {
        ScheduledSmsManager.cancelAlarm(context.applicationContext, scheduledId)
        dispatchScheduledSmsFromAlarm(scheduledId)
    }

    suspend fun dispatchScheduledSmsFromAlarm(scheduledId: Long): Result<String> = withContext(Dispatchers.IO) {
        val item = smsDao.getScheduledSmsById(scheduledId)
            ?: return@withContext Result.failure(IllegalStateException("پیامک زمان‌بندی‌شده یافت نشد."))
        if (item.statusEnum != ScheduledSmsStatus.PENDING) {
            return@withContext Result.failure(IllegalStateException("این پیامک قبلاً پردازش شده است."))
        }
        val recipients = item.recipientsList
        if (recipients.isEmpty()) {
            smsDao.updateScheduledSmsStatus(item.id, ScheduledSmsStatus.FAILED.name, "گیرنده معتبر یافت نشد", null)
            return@withContext Result.failure(IllegalStateException("گیرنده معتبر یافت نشد."))
        }
        val simOverride = item.simSlot.takeIf { it in 1..2 }
        return@withContext if (item.isGroup || recipients.size > 1) {
            val res = sendGroupSms(
                recipients = recipients,
                groupNameInput = item.groupName ?: item.displayTitle,
                rawBody = item.body,
                simSlotOverride = simOverride
            )
            res.fold(
                onSuccess = { summary ->
                    smsDao.updateScheduledSmsStatus(item.id, ScheduledSmsStatus.SENT.name, null, System.currentTimeMillis())
                    Result.success("برای ${summary.sentCount} نفر ارسال شد")
                },
                onFailure = { err ->
                    smsDao.updateScheduledSmsStatus(item.id, ScheduledSmsStatus.FAILED.name, err.message, null)
                    Result.failure(err)
                }
            )
        } else {
            val res = sendSmsMessage(
                destination = recipients.first(),
                rawBody = item.body,
                simSlotOverride = simOverride
            )
            res.fold(
                onSuccess = {
                    smsDao.updateScheduledSmsStatus(item.id, ScheduledSmsStatus.SENT.name, null, System.currentTimeMillis())
                    Result.success("ارسال با موفقیت انجام شد")
                },
                onFailure = { err ->
                    smsDao.updateScheduledSmsStatus(item.id, ScheduledSmsStatus.FAILED.name, err.message, null)
                    Result.failure(err)
                }
            )
        }
    }

    suspend fun reschedulePendingAlarms(context: Context) = withContext(Dispatchers.IO) {
        ScheduledSmsManager.rescheduleAllPending(context.applicationContext)
    }

    suspend fun markThreadAsRead(normalizedSender: String, rawAddress: String) = withContext(Dispatchers.IO) {
        val unreadItems = smsDao.getUnreadMessagesForThreadOnce(normalizedSender)
        val devIds = unreadItems.mapNotNull { it.deviceSmsId }
        val addresses = (unreadItems.map { it.sender } + rawAddress).filter { it.isNotBlank() }.distinct()
        smsDao.markThreadAsRead(normalizedSender)
        deviceSmsReader.markAddressReadInSystem(addresses, devIds)
    }

    suspend fun markThreadsAsRead(
        normalizedSenders: List<String>,
        includeAds: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val allIds = expandIdsForSenders(normalizedSenders, includeAds = includeAds)
        markMessagesAsRead(allIds, onProgress)
        allIds.size
    }

    suspend fun markMessagesAsRead(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val total = ids.size
        var processed = 0
        onProgress(0, total)
        val addresses = mutableSetOf<String>()
        val devIds = mutableSetOf<Long>()
        for (chunk in ids.chunked(150)) {
            val targets = smsDao.getMessagesByIds(chunk)
            addresses.addAll(targets.map { it.sender })
            devIds.addAll(targets.mapNotNull { it.deviceSmsId })
            smsDao.markMessagesAsRead(chunk)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }
        deviceSmsReader.markAddressReadInSystem(addresses.toList(), devIds.toList())
    }

    suspend fun markAllCleanAsRead() = withContext(Dispatchers.IO) {
        val clean = smsDao.getAllActiveMessagesOnce().filter { !it.isAd && !it.isRead }
        smsDao.markAllCleanAsRead()
        deviceSmsReader.markAddressReadInSystem(
            addresses = clean.map { it.sender },
            deviceIds = clean.mapNotNull { it.deviceSmsId }
        )
    }

    suspend fun togglePinThreadWithLimit(
        normalizedSender: String,
        currentlyPinned: Boolean,
        isVipActive: Boolean = false
    ): Result<Boolean> {
        val maxLimit = maxPinnedPerTab(isVipActive)
        if (!currentlyPinned) {
            val count = smsDao.countPinnedThreads()
            if (count >= maxLimit) {
                val msg = if (isVipActive) {
                    "حداکثر ۱۰ گفتگو در این تب قابل سنجاق کردن است. ابتدا یکی را آزاد کنید."
                } else {
                    "در نسخه رایگان حداکثر ۱ گفتگو قابل سنجاق کردن است. برای سنجاق تا ۱۰ گفتگو، اشتراک VIP تهیه کنید."
                }
                return Result.failure(IllegalStateException(msg))
            }
        }
        val newPinned = !currentlyPinned
        smsDao.setThreadPinned(normalizedSender, newPinned)
        return Result.success(newPinned)
    }

    suspend fun togglePinMessageWithLimit(
        smsId: String,
        categoryName: String,
        currentlyPinned: Boolean,
        isVipActive: Boolean = false
    ): Result<Boolean> {
        val maxLimit = maxPinnedPerTab(isVipActive)
        if (!currentlyPinned) {
            val count = smsDao.countPinnedInCategory(categoryName)
            if (count >= maxLimit) {
                val msg = if (isVipActive) {
                    "حداکثر ۱۰ پیامک در این تب قابل سنجاق کردن است. ابتدا یکی را آزاد کنید."
                } else {
                    "در نسخه رایگان حداکثر ۱ پیامک قابل سنجاق کردن است. برای سنجاق تا ۱۰ پیامک، اشتراک VIP تهیه کنید."
                }
                return Result.failure(IllegalStateException(msg))
            }
        }
        val newPinned = !currentlyPinned
        smsDao.setMessagePinned(smsId, newPinned)
        return Result.success(newPinned)
    }

    suspend fun toggleChatPinMessageWithLimit(
        smsId: String,
        normalizedSender: String,
        currentlyChatPinned: Boolean,
        isVipActive: Boolean = false
    ): Result<Boolean> {
        val maxLimit = maxPinnedPerChat(isVipActive)
        if (!currentlyChatPinned) {
            val count = smsDao.countChatPinnedInThread(normalizedSender)
            if (count >= maxLimit) {
                val msg = if (isVipActive) {
                    "در هر گفتگو حداکثر ۱۰ پیامک قابل سنجاق است. ابتدا یکی را آزاد کنید."
                } else {
                    "در نسخه رایگان حداکثر ۱ پیامک در هر گفتگو قابل سنجاق است. برای سنجاق تا ۱۰ پیامک، اشتراک VIP تهیه کنید."
                }
                return Result.failure(IllegalStateException(msg))
            }
        }
        val newPinned = !currentlyChatPinned
        smsDao.setMessageChatPinned(smsId, newPinned)
        return Result.success(newPinned)
    }

    suspend fun saveMessageNote(
        smsId: String,
        noteText: String?,
        noteTagColor: NoteTagColor? = null
    ): Boolean {
        val cleaned = noteText?.trim()?.take(400)?.takeIf { it.isNotEmpty() }
        val tagKey = if (cleaned != null) noteTagColor?.key else null
        smsDao.updateMessageNoteWithTag(smsId, cleaned, tagKey)
        return cleaned != null
    }

    suspend fun setThreadArchived(normalizedSender: String, archived: Boolean) = withContext(Dispatchers.IO) {
        if (normalizedSender.isBlank()) return@withContext
        smsDao.setThreadArchived(
            normalizedSender = normalizedSender,
            archived = archived,
            archivedAt = if (archived) System.currentTimeMillis() else null
        )
    }

    suspend fun setThreadsArchived(normalizedSenders: List<String>, archived: Boolean) = withContext(Dispatchers.IO) {
        if (normalizedSenders.isEmpty()) return@withContext
        val now = if (archived) System.currentTimeMillis() else null
        for (chunk in normalizedSenders.chunked(400)) {
            smsDao.setThreadsArchived(chunk, archived, now)
        }
    }

    suspend fun setSenderSimSlot(normalizedSender: String, simSlot: Int) {
        if (normalizedSender.isBlank()) return
        smsDao.upsertSenderSimPref(
            SenderSimPreferenceEntity(
                normalizedSender,
                simSlot.coerceIn(com.example.sms.SimCardHelper.SIM_SLOT_ASK_EVERY_TIME, 2)
            )
        )
    }

    suspend fun toggleFavoriteSender(
        normalizedSender: String,
        senderAddress: String,
        displayTitle: String
    ): Boolean {
        return toggleFavoriteSenderWithLimit(
            normalizedSender = normalizedSender,
            senderAddress = senderAddress,
            displayTitle = displayTitle,
            maxLimit = null
        ) == FavoriteToggleResult.ADDED
    }

    suspend fun toggleFavoriteSenderWithLimit(
        normalizedSender: String,
        senderAddress: String,
        displayTitle: String,
        maxLimit: Int?
    ): FavoriteToggleResult {
        val cleanKey = normalizedSender.ifBlank { senderAddress }
        val exists = smsDao.isSenderFavorite(cleanKey)
        if (exists) {
            smsDao.deleteFavoriteSender(cleanKey)
            return FavoriteToggleResult.REMOVED
        }
        if (maxLimit != null && smsDao.countFavoriteSenders() >= maxLimit) {
            return FavoriteToggleResult.LIMIT_REACHED
        }
        smsDao.insertFavoriteSender(
            FavoriteSenderEntity(
                normalizedSender = cleanKey,
                senderAddress = senderAddress.ifBlank { cleanKey },
                displayTitle = displayTitle.ifBlank { senderAddress.ifBlank { cleanKey } }
            )
        )
        return FavoriteToggleResult.ADDED
    }

    suspend fun reclassifyAllOffline(
        isVipActive: Boolean? = null,
        onProgressFraction: ((Float) -> Unit)? = null
    ) = withContext(Dispatchers.Default) {
        val all = withContext(Dispatchers.IO) { smsDao.getAllActiveMessagesOnce() }
        if (all.isEmpty()) return@withContext
        val currentSettings = prefsRepo.settingsFlow.first()
        val effectiveVip = isVipActive ?: prefsRepo.isStoredEntitlementVipActive(currentSettings)
        val rulesInput = withContext(Dispatchers.IO) { loadCombinedRulesWithSpamReports() }
        val compiledContext = IranianSmsClassifier.compileContext(rulesInput)
        val phoneMap = contactsResolver.buildPhonebookLookupMap()
        val threadCloudMatchByNormSender = HashMap<String, IranianSmsClassifier.CloudCategoryMatch>()
        if (currentSettings.cloudCategoryPrefixes.isNotEmpty()) {
            for (entity in all) {
                if (entity.normalizedSender !in threadCloudMatchByNormSender) {
                    val m = IranianSmsClassifier.matchCloudRuleTarget(
                        sender = entity.sender,
                        normalizedSender = entity.normalizedSender,
                        cloudCategoryPrefixes = currentSettings.cloudCategoryPrefixes
                    )
                    if (m != null) threadCloudMatchByNormSender[entity.normalizedSender] = m
                }
            }
        }
        val buffer = ArrayList<SmsEntity>(300)
        val newlyAdMessages = ArrayList<SmsEntity>()
        val totalCount = all.size.coerceAtLeast(1)
        var processedCount = 0

        for (entity in all) {
            processedCount++
            if (processedCount % 60 == 0 || processedCount == totalCount) {
                onProgressFraction?.invoke((processedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f))
            }
            val realContactName = resolveContactFast(entity.sender, entity.normalizedSender, phoneMap)
            val realIsContact = !realContactName.isNullOrBlank()
            val effectiveContactName = realContactName ?: entity.contactName
            val senderOverride = currentSettings.senderTabOverrides[entity.normalizedSender]
            val threadCloudMatch = threadCloudMatchByNormSender[entity.normalizedSender]
            if (entity.userCorrected && senderOverride == null && threadCloudMatch == null) {
                continue
            }
            val updated = if (senderOverride != null) {
                val moved = applyMoveTargetToEntity(
                    item = entity.copy(contactName = effectiveContactName),
                    target = senderOverride,
                    adMarkTimeMillis = entity.adMarkedAt ?: entity.timestamp
                )
                moved.copy(
                    isRead = entity.isRead || (moved.isAd && currentSettings.autoMarkAdsRead && effectiveVip)
                )
            } else if (threadCloudMatch != null) {
                applyCloudMatchToEntity(
                    entity = entity,
                    cloudMatch = threadCloudMatch,
                    effectiveContactName = effectiveContactName,
                    realIsContact = realIsContact,
                    settings = currentSettings,
                    isVipActive = effectiveVip
                )
            } else if (entity.isOutgoing) {
                entity.copy(
                    contactName = effectiveContactName,
                    isContact = realIsContact,
                    isAd = false,
                    categoryName = SmsCategory.PERSONAL.name,
                    sourceName = ClassificationSource.OFFLINE_HEURISTIC.name,
                    triggersJoined = "",
                    isSuspicious = false,
                    scamWarningFa = null,
                    adMarkedAt = null
                )
            } else {
                val base = IranianSmsClassifier.classifyWithContext(
                    context = compiledContext,
                    sender = entity.sender,
                    body = entity.body,
                    strictness = currentSettings.strictness,
                    isContact = realIsContact,
                    whiteQuarantineBulkEnabled = currentSettings.whiteQuarantineBulkEnabled,
                    learnedSenderScores = currentSettings.learnedSenderScores,
                    learnedTokenScores = currentSettings.learnedTokenScores,
                    cloudCategoryPrefixes = currentSettings.cloudCategoryPrefixes
                )
                val analysis = applySecuritySettingsPostFilter(
                    analysis = base,
                    body = entity.body,
                    isContact = realIsContact,
                    settings = currentSettings,
                    sender = entity.sender,
                    normalizedSender = entity.normalizedSender
                )
                val resolvedIsContact = analysis.forcedIsContact ?: realIsContact
                entity.copy(
                    contactName = effectiveContactName,
                    isContact = resolvedIsContact,
                    isAd = analysis.isAd,
                    categoryName = analysis.category.name,
                    confidence = analysis.confidence,
                    adScore = analysis.adScore,
                    sourceName = analysis.source.name,
                    triggersJoined = analysis.triggers.joinToString("||"),
                    reasonFa = analysis.reasonFa,
                    extractedOtp = analysis.extractedOtp,
                    needsAiReview = analysis.needsAiReview && !resolvedIsContact,
                    bankNameFa = analysis.bankNameFa,
                    billTypeFa = analysis.billTypeFa,
                    isSuspicious = analysis.isSuspicious,
                    scamWarningFa = analysis.scamWarningFa,
                    isUrgent = if (analysis.isAd) false else analysis.isUrgent,
                    urgencyReasonFa = if (analysis.isAd) null else analysis.urgencyReasonFa,
                    adMarkedAt = if (analysis.isAd) (entity.adMarkedAt ?: entity.timestamp) else null,
                    isRead = entity.isRead || (analysis.isAd && currentSettings.autoMarkAdsRead && effectiveVip)
                )
            }
            if (updated != entity) {
                buffer.add(updated)
            }
            if (updated.isAd && (!entity.isAd || (!entity.isRead && updated.isRead))) {
                newlyAdMessages.add(updated)
            }
            if (buffer.size >= 300) {
                val chunk = buffer.toList()
                buffer.clear()
                withContext(Dispatchers.IO) { smsDao.upsertMessages(chunk) }
                yield()
            }
        }
        if (buffer.isNotEmpty()) {
            val remaining = buffer.toList()
            withContext(Dispatchers.IO) { smsDao.upsertMessages(remaining) }
        }
        enforceSilentAdQuarantineForMessages(newlyAdMessages, currentSettings, effectiveVip)
    }

    suspend fun reviewSingleSmsWithAi(smsId: String): GeminiResult<SmsEntity> {
        val currentSettings = prefsRepo.settingsFlow.first()
        if (!currentSettings.hasGeminiKey) {
            return GeminiResult.Error("ابتدا کلید رایگان Gemini خود را در تب تنظیمات ثبت کنید.")
        }
        val entity = smsDao.getMessageById(smsId)
            ?: return GeminiResult.Error("پیامک مورد نظر یافت نشد.")
        val isVipActive = prefsRepo.isStoredEntitlementVipActive(currentSettings)

        return when (
            val aiRes = geminiClient.classifySms(
                apiKey = currentSettings.geminiApiKey,
                model = currentSettings.geminiModel,
                sender = entity.sender,
                body = entity.body,
                isContact = entity.isContact
            )
        ) {
            is GeminiResult.Success -> {
                val v = aiRes.data
                val sanitized = sanitizeAiVerdict(
                    sender = entity.sender,
                    body = entity.body,
                    isContact = entity.isContact,
                    rawIsAd = v.isAd,
                    rawCategory = SmsCategory.fromNameOrDefault(v.category),
                    existingBank = entity.bankNameFa,
                    existingBill = entity.billTypeFa
                )
                val otp = if (sanitized.isAd) null else PersianTextNormalizer.extractOtpCode(
                    PersianTextNormalizer.normalize(entity.body)
                )
                val updated = entity.copy(
                    isAd = sanitized.isAd,
                    categoryName = sanitized.category.name,
                    confidence = v.confidence,
                    sourceName = ClassificationSource.GEMINI_AI.name,
                    reasonFa = v.reasonFa,
                    needsAiReview = false,
                    extractedOtp = otp,
                    bankNameFa = sanitized.bankNameFa,
                    billTypeFa = sanitized.billTypeFa,
                    isUrgent = if (sanitized.isAd) false else entity.isUrgent,
                    urgencyReasonFa = if (sanitized.isAd) null else entity.urgencyReasonFa,
                    adMarkedAt = if (sanitized.isAd) (entity.adMarkedAt ?: entity.timestamp) else null,
                    isRead = entity.isRead || (sanitized.isAd && currentSettings.autoMarkAdsRead && isVipActive)
                )
                smsDao.upsertMessage(updated)
                if (updated.isAd) {
                    enforceSilentAdQuarantineForMessages(listOf(updated), currentSettings, isVipActive)
                }
                GeminiResult.Success(updated)
            }
            is GeminiResult.Error -> aiRes
        }
    }

    suspend fun markUserOverride(
        entity: SmsEntity,
        markAsAd: Boolean,
        alsoAddSenderRule: Boolean,
        targetCategory: SmsCategory? = null
    ) {
        val resolvedTarget = if (markAsAd) {
            SmsCategory.AD_SPAM
        } else {
            targetCategory?.takeIf { it != SmsCategory.AD_SPAM }
                ?: if (entity.category == SmsCategory.AD_SPAM) SmsCategory.PERSONAL else entity.category
        }
        moveAndReportMessage(
            entity = entity,
            targetCategory = resolvedTarget,
            addSenderRule = alsoAddSenderRule,
            reportAsSpam = (resolvedTarget == SmsCategory.AD_SPAM)
        )
    }

    suspend fun moveAndReportMessage(
        entity: SmsEntity,
        targetCategory: SmsCategory,
        addSenderRule: Boolean,
        reportAsSpam: Boolean,
        reportReasonFa: String = "گزارش کاربر از دسته‌بندی اشتباه",
        markAsSuspicious: Boolean = false
    ): ReportActionOutcome = withContext(Dispatchers.IO) {
        val markAsAd = !markAsSuspicious && targetCategory == SmsCategory.AD_SPAM
        val resolvedCategory = when {
            markAsSuspicious && entity.category == SmsCategory.AD_SPAM -> SmsCategory.PERSONAL
            markAsSuspicious -> entity.category
            else -> targetCategory
        }
        val normBody = PersianTextNormalizer.normalize(entity.body)
        val updatedOtp = if (markAsAd) {
            null
        } else {
            entity.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody)
        }
        val updatedBank = if (resolvedCategory == SmsCategory.BANK_IMPORTANT || IranianEntityMetadata.isOfficialBankSender(entity.sender)) {
            entity.bankNameFa ?: IranianEntityMetadata.detectBankNameFa(entity.sender, entity.body, entity.isContact)
        } else {
            null
        }
        val updatedBill = if (markAsAd) null else {
            entity.billTypeFa ?: IranianEntityMetadata.detectBillTypeFa(entity.sender, entity.body)
        }

        val currentSettings = prefsRepo.settingsFlow.first()
        val effectiveVip = prefsRepo.isStoredEntitlementVipActive(currentSettings)
        val updatedEntity = entity.copy(
            isAd = markAsAd,
            categoryName = resolvedCategory.name,
            confidence = 100,
            sourceName = ClassificationSource.USER_RULE.name,
            isSuspicious = if (markAsSuspicious) true else if (markAsAd) entity.isSuspicious else false,
            scamWarningFa = if (markAsSuspicious) {
                entity.scamWarningFa ?: "این سرشماره توسط شما به عنوان مشکوک و هشدار علامت‌گذاری شد."
            } else if (markAsAd) {
                entity.scamWarningFa
            } else {
                null
            },
            reasonFa = when {
                markAsSuspicious && reportAsSpam -> "توسط شما به عنوان مشکوک و هشدار علامت‌گذاری و گزارش شد."
                markAsSuspicious -> "توسط شما به بخش «مشکوک و هشدار» منتقل شد."
                markAsAd && reportAsSpam -> "توسط شما به عنوان تبلیغ علامت‌گذاری و گزارش شد."
                markAsAd -> "توسط شما به عنوان تبلیغ علامت‌گذاری شد."
                else -> "توسط شما به دسته «${resolvedCategory.shortLabelFa}» منتقل شد."
            },
            extractedOtp = updatedOtp,
            bankNameFa = updatedBank,
            billTypeFa = updatedBill,
            isUrgent = if (markAsAd) false else entity.isUrgent,
            urgencyReasonFa = if (markAsAd) null else entity.urgencyReasonFa,
            isRead = entity.isRead || (markAsAd && currentSettings.autoMarkAdsRead && effectiveVip),
            userCorrected = true,
            needsAiReview = false,
            adMarkedAt = if (markAsAd) System.currentTimeMillis() else null
        )
        smsDao.upsertMessage(updatedEntity)
        if (markAsAd) {
            enforceSilentAdQuarantineForMessages(listOf(updatedEntity), currentSettings, effectiveVip)
        }

        // #5 On-Device Learning from user classification correction
        if (!markAsSuspicious) {
            prefsRepo.recordOnDeviceLearningCorrection(
                normalizedSender = entity.normalizedSender,
                body = entity.body,
                markedAsAd = markAsAd
            )
        }

        if (markAsSuspicious && addSenderRule && entity.sender.isNotBlank()) {
            val norm = PersianTextNormalizer.normalizeSender(entity.sender).ifBlank { entity.sender.trim() }
            val keys = listOf(entity.normalizedSender, norm).filter { it.isNotBlank() }.distinct()
            for (k in keys) {
                deleteSenderRulesByNormalizedValue(k)
            }
            prefsRepo.setSenderTabOverride(keys, MoveThreadTarget.SUSPICIOUS)
        } else if ((addSenderRule || (reportAsSpam && markAsAd)) && entity.sender.isNotBlank()) {
            val norm = PersianTextNormalizer.normalizeSender(entity.sender).ifBlank { entity.sender.trim() }
            deleteSenderRulesByNormalizedValue(norm)
            smsDao.insertRule(
                SenderRuleEntity(
                    value = entity.sender,
                    normalizedValue = norm,
                    ruleTypeName = if (markAsAd) SenderRuleType.BLACKLIST.name else SenderRuleType.WHITELIST.name
                )
            )
            reclassifyAllOffline()
        }

        if (markAsSuspicious && reportAsSpam) {
            reportSenderInternal(
                messageId = entity.id,
                sender = entity.sender,
                normalizedSender = entity.normalizedSender,
                sampleBody = entity.body.trim().take(600),
                originalCategory = "SUSPICIOUS",
                reportReasonFa = reportReasonFa
            )
        } else if (markAsAd && reportAsSpam) {
            reportSenderInternal(
                messageId = entity.id,
                sender = entity.sender,
                normalizedSender = entity.normalizedSender,
                sampleBody = entity.body.trim().take(600),
                originalCategory = entity.categoryName,
                reportReasonFa = reportReasonFa
            )
        } else {
            if (markAsAd || markAsSuspicious) {
                runCatching { syncClassifiedAdSendersToHost(force = true) }
            }
            ReportActionOutcome(
                savedLocally = false,
                syncStatus = SpamReportSyncStatus.PENDING,
                serverConfigured = backendClient.isConfigured()
            )
        }
    }

    suspend fun restoreBlockedSenderToCategory(
        normalizedSender: String,
        rawSender: String,
        targetCategory: SmsCategory,
        addWhitelistRule: Boolean,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val resolvedCategory = targetCategory.takeIf { it != SmsCategory.AD_SPAM } ?: SmsCategory.PERSONAL
        val ids = smsDao.getBlockedAdIdsForSenders(listOf(normalizedSender))
        val total = ids.size
        var processed = 0
        onProgress(0, total)
        for (chunk in ids.chunked(150)) {
            val items = smsDao.getMessagesByIds(chunk)
            val updated = items.map { item ->
                val normBody = PersianTextNormalizer.normalize(item.body)
                val otp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody)
                val bank = if (resolvedCategory == SmsCategory.BANK_IMPORTANT || IranianEntityMetadata.isOfficialBankSender(item.sender)) {
                    item.bankNameFa ?: IranianEntityMetadata.detectBankNameFa(item.sender, item.body, item.isContact)
                } else {
                    null
                }
                val bill = item.billTypeFa ?: IranianEntityMetadata.detectBillTypeFa(item.sender, item.body)
                item.copy(
                    isAd = false,
                    categoryName = resolvedCategory.name,
                    confidence = 100,
                    sourceName = ClassificationSource.USER_RULE.name,
                    reasonFa = "توسط شما به دسته «${resolvedCategory.shortLabelFa}» منتقل شد.",
                    extractedOtp = otp,
                    bankNameFa = bank,
                    billTypeFa = bill,
                    userCorrected = true,
                    needsAiReview = false,
                    adMarkedAt = null
                )
            }
            smsDao.upsertMessages(updated)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }
        val senderToRule = rawSender.ifBlank { normalizedSender }.trim()
        if (addWhitelistRule && senderToRule.isNotBlank()) {
            val norm = PersianTextNormalizer.normalizeSender(senderToRule).ifBlank { senderToRule }
            deleteSenderRulesByNormalizedValue(norm)
            smsDao.insertRule(
                SenderRuleEntity(
                    value = senderToRule,
                    normalizedValue = norm,
                    ruleTypeName = SenderRuleType.WHITELIST.name
                )
            )
            reclassifyAllOffline()
        }
        ids.size
    }

    private fun applyMoveTargetToEntity(
        item: SmsEntity,
        target: MoveThreadTarget,
        adMarkTimeMillis: Long = System.currentTimeMillis()
    ): SmsEntity {
        val normBody = PersianTextNormalizer.normalize(item.body)
        return when (target) {
            MoveThreadTarget.CONTACTS -> item.copy(
                isAd = false,
                categoryName = SmsCategory.PERSONAL.name,
                isContact = true,
                isSuspicious = false,
                scamWarningFa = null,
                bankNameFa = null,
                billTypeFa = null,
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به بخش «مخاطب‌ها» منتقل شد.",
                extractedOtp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody),
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.NON_CONTACTS -> item.copy(
                isAd = false,
                categoryName = SmsCategory.PERSONAL.name,
                isContact = false,
                isSuspicious = false,
                scamWarningFa = null,
                bankNameFa = null,
                billTypeFa = null,
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به بخش «غیرمخاطب» منتقل شد.",
                extractedOtp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody),
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.BANK_IMPORTANT -> item.copy(
                isAd = false,
                categoryName = SmsCategory.BANK_IMPORTANT.name,
                isContact = false,
                isSuspicious = false,
                scamWarningFa = null,
                bankNameFa = item.bankNameFa ?: IranianEntityMetadata.detectBankNameFa(item.sender, item.body, false),
                billTypeFa = null,
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به تب «بانکی» منتقل شد.",
                extractedOtp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody),
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.OTP_SECURITY -> item.copy(
                isAd = false,
                categoryName = SmsCategory.OTP_SECURITY.name,
                isContact = false,
                isSuspicious = false,
                scamWarningFa = null,
                bankNameFa = null,
                billTypeFa = null,
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به تب «کد تایید» منتقل شد.",
                extractedOtp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody),
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.BILLS -> item.copy(
                isAd = false,
                categoryName = SmsCategory.BILLS.name,
                isContact = false,
                isSuspicious = false,
                scamWarningFa = null,
                bankNameFa = null,
                billTypeFa = item.billTypeFa ?: IranianEntityMetadata.detectBillTypeFa(item.sender, item.body),
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به تب «قبوض» منتقل شد.",
                extractedOtp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody),
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.SERVICE_BILL -> item.copy(
                isAd = false,
                categoryName = SmsCategory.SERVICE_BILL.name,
                isContact = false,
                isSuspicious = false,
                scamWarningFa = null,
                bankNameFa = null,
                billTypeFa = null,
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به تب «خدماتی» منتقل شد.",
                extractedOtp = item.extractedOtp ?: PersianTextNormalizer.extractOtpCode(normBody),
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.SUSPICIOUS -> item.copy(
                isAd = false,
                isContact = false,
                isSuspicious = true,
                scamWarningFa = item.scamWarningFa ?: "این سرشماره توسط شما به عنوان مشکوک و هشدار علامت‌گذاری شد.",
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به تب «مشکوک و هشدار» منتقل شد.",
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = null
            )
            MoveThreadTarget.AD_SPAM -> item.copy(
                isAd = true,
                categoryName = SmsCategory.AD_SPAM.name,
                isContact = false,
                extractedOtp = null,
                bankNameFa = null,
                billTypeFa = null,
                isUrgent = false,
                urgencyReasonFa = null,
                confidence = 100,
                sourceName = ClassificationSource.USER_RULE.name,
                reasonFa = "توسط شما به تب «تبلیغات و اسپم» منتقل شد.",
                userCorrected = true,
                needsAiReview = false,
                adMarkedAt = adMarkTimeMillis
            )
        }
    }

    suspend fun quickMarkThreadAsSpamAndReport(
        normalizedSender: String,
        rawSender: String,
        fallbackBody: String = "",
        fallbackCategoryName: String = SmsCategory.PERSONAL.name,
        reportReasonFa: String = "انتقال سریع به تبلیغات و گزارش سرشماره توسط کاربر",
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Pair<Int, ReportActionOutcome> = withContext(Dispatchers.IO) {
        moveSenderThreadToTargetInternal(
            normalizedSender = normalizedSender,
            rawSender = rawSender,
            target = MoveThreadTarget.AD_SPAM,
            rememberRule = true,
            reportAdToServer = true,
            fallbackBody = fallbackBody,
            fallbackCategoryName = fallbackCategoryName,
            reportReasonFa = reportReasonFa,
            onProgress = onProgress
        )
    }

    suspend fun moveSenderThreadToTarget(
        normalizedSender: String,
        rawSender: String,
        target: MoveThreadTarget,
        rememberRule: Boolean = true,
        reportAdToServer: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        moveSenderThreadToTargetInternal(
            normalizedSender = normalizedSender,
            rawSender = rawSender,
            target = target,
            rememberRule = rememberRule,
            reportAdToServer = reportAdToServer,
            fallbackBody = "",
            fallbackCategoryName = SmsCategory.PERSONAL.name,
            reportReasonFa = "انتقال سرشماره به تبلیغات توسط کاربر",
            onProgress = onProgress
        ).first
    }

    suspend fun moveSenderThreadToTargetWithOutcome(
        normalizedSender: String,
        rawSender: String,
        target: MoveThreadTarget,
        rememberRule: Boolean = true,
        reportAdToServer: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Pair<Int, ReportActionOutcome> = withContext(Dispatchers.IO) {
        moveSenderThreadToTargetInternal(
            normalizedSender = normalizedSender,
            rawSender = rawSender,
            target = target,
            rememberRule = rememberRule,
            reportAdToServer = reportAdToServer,
            fallbackBody = "",
            fallbackCategoryName = SmsCategory.PERSONAL.name,
            reportReasonFa = "انتقال سرشماره به تبلیغات توسط کاربر",
            onProgress = onProgress
        )
    }

    private suspend fun moveSenderThreadToTargetInternal(
        normalizedSender: String,
        rawSender: String,
        target: MoveThreadTarget,
        rememberRule: Boolean,
        reportAdToServer: Boolean,
        fallbackBody: String,
        fallbackCategoryName: String,
        reportReasonFa: String,
        onProgress: (processed: Int, total: Int) -> Unit
    ): Pair<Int, ReportActionOutcome> {
        val currentSettings = prefsRepo.settingsFlow.first()
        val effectiveVip = prefsRepo.isStoredEntitlementVipActive(currentSettings)
        val unreadItemsBeforeMove = if (target == MoveThreadTarget.AD_SPAM) {
            smsDao.getUnreadMessagesForThreadOnce(normalizedSender)
        } else {
            emptyList()
        }
        val ids = smsDao.getAllActiveIdsForSender(normalizedSender)
        val total = ids.size
        var processed = 0
        var sampleForReport: SmsEntity? = null
        onProgress(0, total)
        for (chunk in ids.chunked(150)) {
            val items = smsDao.getMessagesByIds(chunk)
            if (sampleForReport == null) {
                sampleForReport = items.maxByOrNull { it.timestamp }
            }
            val updated = items.map { item ->
                val moved = applyMoveTargetToEntity(item, target)
                if (target == MoveThreadTarget.AD_SPAM) {
                    moved.copy(isRead = true)
                } else {
                    moved
                }
            }
            smsDao.upsertMessages(updated)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }

        if (target == MoveThreadTarget.AD_SPAM) {
            smsDao.markThreadAsRead(normalizedSender)
            val appCtx = prefsRepo.getApplicationContext()
            runCatching {
                SmsBroadcastReceiver.cancelSmsNotification(
                    context = appCtx,
                    rawSender = rawSender.ifBlank { normalizedSender },
                    normalizedSender = normalizedSender,
                    displaySender = sampleForReport?.contactName ?: rawSender.takeIf { it.isNotBlank() },
                    messageId = sampleForReport?.id
                )
            }
            val addrs = (unreadItemsBeforeMove.map { it.sender } + listOfNotNull(rawSender.takeIf { it.isNotBlank() }, sampleForReport?.sender)).distinct()
            val devIds = unreadItemsBeforeMove.mapNotNull { it.deviceSmsId }.distinct()
            if (addrs.isNotEmpty() || devIds.isNotEmpty()) {
                runCatching { deviceSmsReader.markAddressReadInSystem(addrs, devIds) }
            }
            if (effectiveVip) {
                runCatching { SepareWidgetProvider.requestUpdate(appCtx) }
                runCatching { AdAutoDeleteManager.scheduleNextCleanup(appCtx) }
                runCatching {
                    if (UnreadTickerNotificationManager.shouldShow(appCtx, currentSettings)) {
                        val unread = smsDao.getUnreadCleanMessagesOnce(50)
                        UnreadTickerNotificationManager.pickNextAndPost(
                            context = appCtx,
                            unreadMessages = unread,
                            settings = currentSettings,
                            isAppLocked = currentSettings.appLockEnabled && !UnreadTickerService.isSessionUnlocked,
                            forceAdvance = false
                        )
                        UnreadTickerService.ensureRunningOrFallback(appCtx)
                    } else {
                        UnreadTickerService.stop(appCtx)
                    }
                }
            }
        }

        val senderToRule = rawSender.ifBlank { normalizedSender }.trim()
        val normFromRaw = PersianTextNormalizer.normalizeSender(senderToRule).ifBlank { normalizedSender }
        val keys = listOf(normalizedSender, normFromRaw).distinct()
        var reportOutcome = ReportActionOutcome(
            savedLocally = false,
            syncStatus = SpamReportSyncStatus.PENDING,
            serverConfigured = false
        )

        if (rememberRule) {
            for (k in keys) {
                deleteSenderRulesByNormalizedValue(k)
            }
            if (target == MoveThreadTarget.AD_SPAM) {
                prefsRepo.setSenderTabOverride(keys, null)
                if (senderToRule.isNotBlank()) {
                    smsDao.insertRule(
                        SenderRuleEntity(
                            value = senderToRule,
                            normalizedValue = normFromRaw,
                            ruleTypeName = SenderRuleType.BLACKLIST.name
                        )
                    )
                }
            } else if (target == MoveThreadTarget.SUSPICIOUS) {
                // Keep suspicious tab override without blacklisting into AD_SPAM or wiping suspicious reports
                prefsRepo.setSenderTabOverride(keys, MoveThreadTarget.SUSPICIOUS)
            } else {
                for (k in keys) {
                    smsDao.deleteSpamReportsByNormalizedSender(k)
                }
                if (senderToRule.isNotBlank()) {
                    smsDao.insertRule(
                        SenderRuleEntity(
                            value = senderToRule,
                            normalizedValue = normFromRaw,
                            ruleTypeName = SenderRuleType.WHITELIST.name
                        )
                    )
                }
                prefsRepo.setSenderTabOverride(keys, target)
            }
        }

        // Report spam/ad OR suspicious/fraud sender independently of rememberRule so server sync never silently skips
        if (target == MoveThreadTarget.AD_SPAM || target == MoveThreadTarget.SUSPICIOUS) {
            val isSuspiciousTarget = (target == MoveThreadTarget.SUSPICIOUS)
            if (reportAdToServer) {
                val sample = sampleForReport
                val resolvedSampleBody = (
                    sample?.body?.takeIf { it.isNotBlank() }
                        ?: fallbackBody.takeIf { it.isNotBlank() }
                        ?: smsDao.getLatestInboundBodyForSender(normFromRaw).orEmpty()
                ).trim().take(600)
                reportOutcome = reportSenderInternal(
                    messageId = sample?.id ?: "move_${System.currentTimeMillis()}",
                    sender = senderToRule.ifBlank { normalizedSender },
                    normalizedSender = normFromRaw,
                    sampleBody = resolvedSampleBody,
                    originalCategory = if (isSuspiciousTarget) "SUSPICIOUS" else (sample?.categoryName ?: fallbackCategoryName),
                    reportReasonFa = if (isSuspiciousTarget) {
                        "گزارش سرشماره مشکوک و هشدار توسط کاربر"
                    } else {
                        reportReasonFa
                    }
                )
            } else {
                // Still synchronize classified ad/suspicious sender (sender only, no SMS body) with host bank
                runCatching { syncClassifiedAdSendersToHost(force = true) }
            }
        }

        // #5 On-Device Learning reinforcement when moving threads between Spam and Clean
        sampleForReport?.let { sample ->
            if (target == MoveThreadTarget.AD_SPAM || sample.isAd) {
                prefsRepo.recordOnDeviceLearningCorrection(
                    normalizedSender = sample.normalizedSender,
                    body = sample.body,
                    markedAsAd = (target == MoveThreadTarget.AD_SPAM)
                )
            }
        }
        return total to reportOutcome
    }

    suspend fun reportCustomSpamSender(
        senderInput: String,
        sampleNote: String
    ): ReportActionOutcome = withContext(Dispatchers.IO) {
        val cleanSender = senderInput.trim()
        if (cleanSender.isBlank()) {
            return@withContext ReportActionOutcome(
                savedLocally = false,
                syncStatus = SpamReportSyncStatus.FAILED,
                serverConfigured = false,
                errorMessage = "لطفاً شماره یا سرشماره معتبر وارد کنید."
            )
        }
        val norm = PersianTextNormalizer.normalizeSender(cleanSender).ifBlank { cleanSender }
        deleteSenderRulesByNormalizedValue(norm)
        smsDao.insertRule(
            SenderRuleEntity(
                value = cleanSender,
                normalizedValue = norm,
                ruleTypeName = SenderRuleType.BLACKLIST.name
            )
        )
        val outcome = reportSenderInternal(
            messageId = "manual_report_${System.currentTimeMillis()}_${norm.hashCode()}",
            sender = cleanSender,
            normalizedSender = norm,
            sampleBody = sampleNote.trim().take(600),
            originalCategory = SmsCategory.AD_SPAM.name,
            reportReasonFa = sampleNote.trim().ifBlank { "ثبت دستی سرشماره تبلیغاتی" }
        )
        reclassifyAllOffline()
        outcome
    }

    suspend fun removeSpamReport(report: SpamReportEntity) = withContext(Dispatchers.IO) {
        smsDao.deleteSpamReportById(report.id)
        if (report.normalizedSender.isNotBlank()) {
            deleteSenderRulesByNormalizedValue(report.normalizedSender)
        }
        reclassifyAllOffline()
    }

    private suspend fun reportSenderInternal(
        messageId: String,
        sender: String,
        normalizedSender: String,
        sampleBody: String,
        originalCategory: String,
        reportReasonFa: String
    ): ReportActionOutcome {
        val cleanSender = sender.ifBlank { normalizedSender }.ifBlank { "ناشناس" }
        val cleanNorm = PersianTextNormalizer.normalizeSender(cleanSender).ifBlank { cleanSender }
        val resolvedBody = sampleBody.trim().ifBlank {
            smsDao.getLatestInboundBodyForSender(cleanNorm).orEmpty().trim()
        }.take(600)
        // ثبت فوری با متن پیامک در وضعیت در حال ارسال و ارسال بلافاصله به سرور جهت بررسی مدیر
        val entity = SpamReportEntity(
            messageId = messageId,
            sender = cleanSender,
            normalizedSender = cleanNorm,
            sampleBody = resolvedBody,
            originalCategory = originalCategory,
            reportReasonFa = reportReasonFa,
            syncStatus = SpamReportSyncStatus.PENDING.name
        )
        val rowId = smsDao.insertSpamReport(entity)
        val inserted = entity.copy(id = rowId)
        return uploadSpamReportEntity(inserted)
    }

    /**
     * تایید گزارش در انتظار توسط کاربر: گزارش همراه متن پیامک به سرور ارسال
     * می‌شود تا مدیر بررسی کند و در صورت تایید برای همه کاربران اعمال گردد.
     */
    suspend fun confirmSpamReport(report: SpamReportEntity): ReportActionOutcome = withContext(Dispatchers.IO) {
        val current = smsDao.getSpamReportById(report.id) ?: report
        smsDao.updateSpamReportSyncState(
            id = current.id,
            status = SpamReportSyncStatus.PENDING.name,
            code = null,
            error = null,
            syncedAt = null
        )
        val fresh = current.copy(syncStatus = SpamReportSyncStatus.PENDING.name)
        val outcome = uploadSpamReportEntity(fresh)
        reclassifyAllOffline()
        outcome
    }

    private suspend fun uploadSpamReportEntity(inserted: SpamReportEntity): ReportActionOutcome {
        val rowId = inserted.id
        val cleanNorm = inserted.normalizedSender

        val currentSettings = prefsRepo.settingsFlow.first()
        val serverUrl = currentSettings.spamReportServerUrl.trim()
        val backendConfigured = backendClient.isConfigured()
        if (serverUrl.isBlank() && !backendConfigured) {
            return ReportActionOutcome(
                savedLocally = true,
                syncStatus = SpamReportSyncStatus.PENDING,
                serverConfigured = false
            )
        }

        val deviceHash = prefsRepo.computeDeviceHash()
        val authToken = currentSettings.backendAuthToken.takeIf { it.isNotBlank() }
        val appMarket = prefsRepo.detectInstalledAppMarket()
        val resolvedKind = if (
            inserted.originalCategory.equals("SUSPICIOUS", ignoreCase = true) ||
            inserted.originalCategory.equals("SUSPICIOUS_FRAUD", ignoreCase = true)
        ) {
            "suspicious_fraud"
        } else {
            "ad_spam"
        }

        // Always report sender-only to host backend when configured; also forward to custom URL if set
        val backendUpload = if (backendConfigured) {
            backendClient.submitSpamReport(
                authToken = authToken,
                report = inserted,
                deviceHash = deviceHash,
                appMarket = appMarket,
                reportKind = resolvedKind
            )
        } else {
            null
        }
        val customUpload = if (serverUrl.isNotBlank()) {
            spamReportClient.submitReport(serverUrl, inserted)
        } else {
            null
        }
        val upload = backendUpload ?: customUpload ?: SpamReportUploadResult.EndpointNotConfigured

        return when (upload) {
            SpamReportUploadResult.EndpointNotConfigured -> {
                ReportActionOutcome(
                    savedLocally = true,
                    syncStatus = SpamReportSyncStatus.PENDING,
                    serverConfigured = false
                )
            }
            is SpamReportUploadResult.Uploaded -> {
                smsDao.updateSpamReportSyncState(
                    id = rowId,
                    status = SpamReportSyncStatus.SYNCED.name,
                    code = upload.httpCode,
                    error = null,
                    syncedAt = System.currentTimeMillis()
                )
                if (resolvedKind == "suspicious_fraud") {
                    prefsRepo.addSyncedHostSuspiciousSenders(listOf(cleanNorm))
                } else {
                    prefsRepo.addSyncedHostAdSenders(listOf(cleanNorm))
                }
                ReportActionOutcome(
                    savedLocally = true,
                    syncStatus = SpamReportSyncStatus.SYNCED,
                    serverConfigured = true,
                    alreadyRegisteredOnServer = upload.alreadyRegistered,
                    serverMessage = upload.serverMessage
                )
            }
            is SpamReportUploadResult.Failed -> {
                smsDao.updateSpamReportSyncState(
                    id = rowId,
                    status = SpamReportSyncStatus.FAILED.name,
                    code = upload.httpCode,
                    error = upload.errorMessage,
                    syncedAt = null
                )
                ReportActionOutcome(
                    savedLocally = true,
                    syncStatus = SpamReportSyncStatus.FAILED,
                    serverConfigured = true,
                    errorMessage = upload.errorMessage
                )
            }
        }
    }

    suspend fun syncPendingSpamReports(): SpamSyncSummary = syncClassifiedAdSendersToHost(force = true)

    suspend fun syncClassifiedAdSendersToHost(force: Boolean = false): SpamSyncSummary = withContext(Dispatchers.IO) {
        adSenderHostSyncMutex.withLock {
            val currentSettings = prefsRepo.settingsFlow.first()
            val serverUrl = currentSettings.spamReportServerUrl.trim()
            val backendConfigured = backendClient.isConfigured()
            val pending = smsDao.getPendingSpamReports()
            if (serverUrl.isBlank() && !backendConfigured) {
                return@withContext SpamSyncSummary(
                    attemptedCount = 0,
                    syncedCount = 0,
                    failedCount = pending.size,
                    serverConfigured = false,
                    lastError = "آدرس سرور گزارش تبلیغات هنوز تنظیم نشده است."
                )
            }

            if (serverUrl.isNotBlank() && pending.isNotEmpty()) {
                var synced = 0
                var failed = 0
                var alreadyReg = 0
                var lastError: String? = null
                for (report in pending) {
                    val res = spamReportClient.submitReport(serverUrl, report)
                    when (res) {
                        is SpamReportUploadResult.Uploaded -> {
                            synced++
                            if (res.alreadyRegistered) alreadyReg++
                            if (!backendConfigured) {
                                smsDao.updateSpamReportSyncState(
                                    id = report.id,
                                    status = SpamReportSyncStatus.SYNCED.name,
                                    code = res.httpCode,
                                    error = null,
                                    syncedAt = System.currentTimeMillis()
                                )
                                prefsRepo.addSyncedHostAdSenders(listOf(report.normalizedSender))
                            }
                        }
                        is SpamReportUploadResult.Failed -> {
                            failed++
                            lastError = res.errorMessage
                            if (!backendConfigured) {
                                smsDao.updateSpamReportSyncState(
                                    id = report.id,
                                    status = SpamReportSyncStatus.FAILED.name,
                                    code = res.httpCode,
                                    error = res.errorMessage,
                                    syncedAt = null
                                )
                            }
                        }
                        SpamReportUploadResult.EndpointNotConfigured -> Unit
                    }
                    yield()
                }
                if (!backendConfigured) {
                    return@withContext SpamSyncSummary(
                        attemptedCount = pending.size,
                        syncedCount = synced,
                        failedCount = failed,
                        serverConfigured = true,
                        lastError = lastError,
                        alreadyRegisteredCount = alreadyReg
                    )
                }
            } else if (!backendConfigured) {
                return@withContext SpamSyncSummary(
                    attemptedCount = 0,
                    syncedCount = 0,
                    failedCount = 0,
                    serverConfigured = true
                )
            }

            val nowElapsed = SystemClock.elapsedRealtime()
            if (!force &&
                lastHostAdBatchSyncFailed &&
                lastHostAdBatchSyncElapsedMs > 0L &&
                (nowElapsed - lastHostAdBatchSyncElapsedMs) < 25_000L
            ) {
                return@withContext SpamSyncSummary(
                    attemptedCount = 0,
                    syncedCount = 0,
                    failedCount = 0,
                    serverConfigured = true
                )
            }

            val allRules = smsDao.getRulesOnce()
            val whitelistNorms = allRules
                .filter { it.isEnabled && it.ruleType == SenderRuleType.WHITELIST }
                .mapNotNull { rule ->
                    PersianTextNormalizer.normalizeSender(rule.value).ifBlank { rule.normalizedValue }.takeIf { it.isNotBlank() }
                }
                .toHashSet()
            val alreadySyncedAds = currentSettings.syncedHostAdSenders
            val alreadySyncedSuspicious = currentSettings.syncedHostSuspiciousSenders
            val suspiciousTabOverrideNorms = currentSettings.senderTabOverrides
                .filterValues { it == MoveThreadTarget.SUSPICIOUS }
                .keys

            val candidates = linkedMapOf<String, AdSenderBatchItem>()
            val pendingByKey = linkedMapOf<String, MutableList<SpamReportEntity>>()

            fun resolveKind(category: String, explicitKind: String = ""): String {
                if (explicitKind.equals("suspicious_fraud", ignoreCase = true)) return "suspicious_fraud"
                return if (
                    category.equals("SUSPICIOUS", ignoreCase = true) ||
                    category.equals("SUSPICIOUS_FRAUD", ignoreCase = true)
                ) {
                    "suspicious_fraud"
                } else {
                    "ad_spam"
                }
            }

            fun considerCandidate(
                rawSender: String,
                normHint: String,
                category: String,
                reason: String,
                reportKind: String = "",
                sampleBody: String = ""
            ) {
                val cleanSender = rawSender.ifBlank { normHint }.trim()
                val cleanNorm = PersianTextNormalizer.normalizeSender(cleanSender)
                    .ifBlank { normHint.trim() }
                val kind = resolveKind(category, reportKind)
                val skipWhitelist = cleanNorm in whitelistNorms &&
                    !(kind == "suspicious_fraud" && cleanNorm in suspiciousTabOverrideNorms)
                if (cleanNorm.length < 2 || cleanSender == "ناشناس" || skipWhitelist) return
                val key = "$kind|$cleanNorm"
                val existing = candidates[key]
                if (existing == null) {
                    candidates[key] = AdSenderBatchItem(
                        sender = cleanSender,
                        normalizedSender = cleanNorm,
                        originalCategory = category,
                        reportReasonFa = reason,
                        reportKind = kind,
                        sampleBody = sampleBody.trim().take(600)
                    )
                } else if (existing.sampleBody.isBlank() && sampleBody.isNotBlank()) {
                    candidates[key] = existing.copy(sampleBody = sampleBody.trim().take(600))
                }
            }

            for (report in pending) {
                val cleanNorm = PersianTextNormalizer.normalizeSender(report.sender)
                    .ifBlank { report.normalizedSender.trim() }
                val kind = resolveKind(report.originalCategory)
                val skipWhitelist = cleanNorm in whitelistNorms &&
                    !(kind == "suspicious_fraud" && cleanNorm in suspiciousTabOverrideNorms)
                if (cleanNorm.length >= 2 && cleanNorm != "ناشناس" && !skipWhitelist) {
                    val resolvedSample = report.sampleBody.trim().ifBlank {
                        smsDao.getLatestInboundBodyForSender(cleanNorm).orEmpty().trim()
                    }.take(600)
                    pendingByKey.getOrPut("$kind|$cleanNorm") { mutableListOf() }.add(report)
                    considerCandidate(
                        rawSender = report.sender,
                        normHint = cleanNorm,
                        category = report.originalCategory,
                        reason = report.reportReasonFa,
                        reportKind = kind,
                        sampleBody = resolvedSample
                    )
                }
            }

            for (adTuple in smsDao.getDistinctActiveAdSendersOnce()) {
                val cleanNorm = PersianTextNormalizer.normalizeSender(adTuple.sender)
                    .ifBlank { adTuple.normalizedSender.trim() }
                if (cleanNorm !in alreadySyncedAds) {
                    considerCandidate(
                        rawSender = adTuple.sender,
                        normHint = cleanNorm,
                        category = adTuple.categoryName,
                        reason = "همگام‌سازی خودکار سرشماره تبلیغاتی",
                        reportKind = "ad_spam"
                    )
                }
            }

            for (suspTuple in smsDao.getDistinctActiveSuspiciousSendersOnce()) {
                val cleanNorm = PersianTextNormalizer.normalizeSender(suspTuple.sender)
                    .ifBlank { suspTuple.normalizedSender.trim() }
                if (cleanNorm !in alreadySyncedSuspicious) {
                    considerCandidate(
                        rawSender = suspTuple.sender,
                        normHint = cleanNorm,
                        category = "SUSPICIOUS",
                        reason = "همگام‌سازی خودکار سرشماره مشکوک و هشدار",
                        reportKind = "suspicious_fraud"
                    )
                }
            }

            for (rule in allRules) {
                if (rule.ruleType == SenderRuleType.BLACKLIST) {
                    val cleanNorm = PersianTextNormalizer.normalizeSender(rule.value)
                        .ifBlank { rule.normalizedValue.trim() }
                    if (cleanNorm !in alreadySyncedAds) {
                        considerCandidate(
                            rawSender = rule.value,
                            normHint = cleanNorm,
                            category = SmsCategory.AD_SPAM.name,
                            reason = "لیست سیاه سرشماره‌های کاربر",
                            reportKind = "ad_spam"
                        )
                    }
                }
            }

            if (candidates.isEmpty()) {
                lastHostAdBatchSyncElapsedMs = nowElapsed
                lastHostAdBatchSyncFailed = false
                return@withContext SpamSyncSummary(
                    attemptedCount = 0,
                    syncedCount = 0,
                    failedCount = 0,
                    serverConfigured = true
                )
            }

            val authToken = currentSettings.backendAuthToken.takeIf { it.isNotBlank() }
            val deviceHash = prefsRepo.computeDeviceHash()
            val appMarket = prefsRepo.detectInstalledAppMarket()
            var synced = 0
            var failed = 0
            var alreadyReg = 0
            var lastError: String? = null
            val candidateList = candidates.values.toList()

            for (chunk in candidateList.chunked(50)) {
                val res = backendClient.submitSpamSendersBatch(authToken, chunk, deviceHash, appMarket)
                res.onSuccess { batchResult ->
                    val syncedAdNorms = chunk.filter { it.reportKind != "suspicious_fraud" }.map { it.normalizedSender }
                    val syncedSuspNorms = chunk.filter { it.reportKind == "suspicious_fraud" }.map { it.normalizedSender }
                    if (syncedAdNorms.isNotEmpty()) prefsRepo.addSyncedHostAdSenders(syncedAdNorms)
                    if (syncedSuspNorms.isNotEmpty()) prefsRepo.addSyncedHostSuspiciousSenders(syncedSuspNorms)
                    val nowWall = System.currentTimeMillis()
                    for (item in chunk) {
                        val k = "${item.reportKind}|${item.normalizedSender}"
                        pendingByKey[k]?.forEach { r ->
                            smsDao.updateSpamReportSyncState(
                                id = r.id,
                                status = SpamReportSyncStatus.SYNCED.name,
                                code = 200,
                                error = null,
                                syncedAt = nowWall
                            )
                        }
                    }
                    val handledInChunk = if (batchResult.insertedCount + batchResult.alreadyCount > 0) {
                        batchResult.insertedCount + batchResult.alreadyCount
                    } else {
                        chunk.size
                    }
                    synced += handledInChunk
                    alreadyReg += batchResult.alreadyCount
                }.onFailure { err ->
                    failed += chunk.size
                    lastError = err.message
                    val httpCode = (err as? com.example.data.remote.BackendApiException)?.httpCode
                    for (item in chunk) {
                        val k = "${item.reportKind}|${item.normalizedSender}"
                        pendingByKey[k]?.forEach { r ->
                            smsDao.updateSpamReportSyncState(
                                id = r.id,
                                status = SpamReportSyncStatus.FAILED.name,
                                code = httpCode,
                                error = err.message,
                                syncedAt = null
                            )
                        }
                    }
                }
                yield()
            }

            lastHostAdBatchSyncElapsedMs = SystemClock.elapsedRealtime()
            lastHostAdBatchSyncFailed = failed > 0
            SpamSyncSummary(
                attemptedCount = candidateList.size,
                syncedCount = synced,
                failedCount = failed,
                serverConfigured = true,
                lastError = lastError,
                alreadyRegisteredCount = alreadyReg
            )
        }
    }

    suspend fun reportThreadsAndMoveToAds(
        normalizedSenders: List<String>,
        includeAds: Boolean = false,
        addBlacklistRule: Boolean = true,
        reportReasonFa: String = "گزارش گروهی سرشماره تبلیغاتی",
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Pair<Int, SpamSyncSummary> = withContext(Dispatchers.IO) {
        val allIds = expandIdsForSenders(normalizedSenders, includeAds = includeAds)
        val total = allIds.size
        var processed = 0
        val markTimestamp = System.currentTimeMillis()
        val senderMetaMap = linkedMapOf<String, Triple<String, String, String>>()
        onProgress(0, total)
        for (chunk in allIds.chunked(150)) {
            val targets = smsDao.getMessagesByIds(chunk)
            val updated = targets.map { item ->
                val cleanRaw = item.sender.ifBlank { item.normalizedSender }.trim()
                val norm = PersianTextNormalizer.normalizeSender(cleanRaw).ifBlank { item.normalizedSender }
                if (norm.isNotBlank() && !senderMetaMap.containsKey(norm)) {
                    senderMetaMap[norm] = Triple(cleanRaw, item.categoryName, item.body.trim().take(600))
                }
                item.copy(
                    isAd = true,
                    categoryName = SmsCategory.AD_SPAM.name,
                    confidence = 100,
                    sourceName = ClassificationSource.USER_RULE.name,
                    reasonFa = "توسط شما به قرنطینه تبلیغات منتقل و گزارش شد.",
                    extractedOtp = null,
                    billTypeFa = null,
                    userCorrected = true,
                    adMarkedAt = markTimestamp
                )
            }
            smsDao.upsertMessages(updated)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }

        // Also include any selected senders whose messages were already in AD_SPAM
        for (rawNorm in normalizedSenders) {
            val norm = PersianTextNormalizer.normalizeSender(rawNorm).ifBlank { rawNorm.trim() }
            if (norm.isNotBlank() && !senderMetaMap.containsKey(norm)) {
                senderMetaMap[norm] = Triple(norm, SmsCategory.AD_SPAM.name, smsDao.getLatestInboundBodyForSender(norm).orEmpty().trim().take(600))
            }
        }

        for ((norm, meta) in senderMetaMap) {
            val (rawSender, originalCat, sampleBody) = meta
            if (addBlacklistRule && rawSender.isNotBlank()) {
                deleteSenderRulesByNormalizedValue(norm)
                smsDao.insertRule(
                    SenderRuleEntity(
                        value = rawSender,
                        normalizedValue = norm,
                        ruleTypeName = SenderRuleType.BLACKLIST.name
                    )
                )
            }
            val resolvedBody = sampleBody.ifBlank {
                smsDao.getLatestInboundBodyForSender(norm).orEmpty().trim().take(600)
            }
            smsDao.insertSpamReport(
                SpamReportEntity(
                    messageId = "thread_report_${System.currentTimeMillis()}_${norm.hashCode()}",
                    sender = rawSender,
                    normalizedSender = norm,
                    sampleBody = resolvedBody,
                    originalCategory = originalCat,
                    reportReasonFa = reportReasonFa,
                    syncStatus = SpamReportSyncStatus.PENDING.name
                )
            )
        }

        val syncSummary = syncClassifiedAdSendersToHost(force = true)
        allIds.size to syncSummary
    }

    suspend fun reportMessagesAndMoveToAds(
        ids: List<String>,
        addBlacklistRule: Boolean = true,
        reportReasonFa: String = "انتقال پیامک به قرنطینه تبلیغات",
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Pair<Int, SpamSyncSummary> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) {
            return@withContext 0 to SpamSyncSummary(
                attemptedCount = 0,
                syncedCount = 0,
                failedCount = 0,
                serverConfigured = backendClient.isConfigured()
            )
        }
        val total = ids.size
        var processed = 0
        val markTimestamp = System.currentTimeMillis()
        val senderMetaMap = linkedMapOf<String, Triple<String, String, String>>()
        onProgress(0, total)
        for (chunk in ids.chunked(150)) {
            val targets = smsDao.getMessagesByIds(chunk)
            val updated = targets.map { item ->
                val cleanRaw = item.sender.ifBlank { item.normalizedSender }.trim()
                val norm = PersianTextNormalizer.normalizeSender(cleanRaw).ifBlank { item.normalizedSender }
                if (norm.isNotBlank() && !senderMetaMap.containsKey(norm)) {
                    senderMetaMap[norm] = Triple(cleanRaw, item.categoryName, item.body.trim().take(600))
                }
                item.copy(
                    isAd = true,
                    categoryName = SmsCategory.AD_SPAM.name,
                    confidence = 100,
                    sourceName = ClassificationSource.USER_RULE.name,
                    reasonFa = "توسط شما به قرنطینه تبلیغات منتقل شد.",
                    extractedOtp = null,
                    billTypeFa = null,
                    userCorrected = true,
                    adMarkedAt = markTimestamp
                )
            }
            smsDao.upsertMessages(updated)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }

        for ((norm, meta) in senderMetaMap) {
            val (rawSender, originalCat, sampleBody) = meta
            if (addBlacklistRule && rawSender.isNotBlank()) {
                deleteSenderRulesByNormalizedValue(norm)
                smsDao.insertRule(
                    SenderRuleEntity(
                        value = rawSender,
                        normalizedValue = norm,
                        ruleTypeName = SenderRuleType.BLACKLIST.name
                    )
                )
            }
            val resolvedBody = sampleBody.ifBlank {
                smsDao.getLatestInboundBodyForSender(norm).orEmpty().trim().take(600)
            }
            smsDao.insertSpamReport(
                SpamReportEntity(
                    messageId = "msg_report_${System.currentTimeMillis()}_${norm.hashCode()}",
                    sender = rawSender,
                    normalizedSender = norm,
                    sampleBody = resolvedBody,
                    originalCategory = originalCat,
                    reportReasonFa = reportReasonFa,
                    syncStatus = SpamReportSyncStatus.PENDING.name
                )
            )
        }

        val syncSummary = syncClassifiedAdSendersToHost(force = true)
        total to syncSummary
    }

    suspend fun moveThreadsToAds(
        normalizedSenders: List<String>,
        includeAds: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val allIds = expandIdsForSenders(normalizedSenders, includeAds = includeAds)
        moveMessagesToAds(allIds, onProgress)
        allIds.size
    }

    suspend fun moveMessagesToAds(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val total = ids.size
        var processed = 0
        val markTimestamp = System.currentTimeMillis()
        onProgress(0, total)
        for (chunk in ids.chunked(150)) {
            val targets = smsDao.getMessagesByIds(chunk)
            val updated = targets.map {
                it.copy(
                    isAd = true,
                    categoryName = SmsCategory.AD_SPAM.name,
                    confidence = 100,
                    sourceName = ClassificationSource.USER_RULE.name,
                    reasonFa = "توسط شما به قرنطینه تبلیغات منتقل شد.",
                    extractedOtp = null,
                    billTypeFa = null,
                    userCorrected = true,
                    adMarkedAt = markTimestamp
                )
            }
            smsDao.upsertMessages(updated)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }
        runCatching { syncClassifiedAdSendersToHost(force = true) }
    }

    private suspend fun deleteSenderRulesByNormalizedValue(norm: String) {
        if (norm.isBlank()) return
        val matchingIds = smsDao.getRulesOnce()
            .filter { it.normalizedValue == norm && it.ruleType != SenderRuleType.KEYWORD_BLOCK }
            .map { it.id }
        if (matchingIds.isNotEmpty()) {
            smsDao.deleteRulesByIds(matchingIds)
        }
    }

    private fun normalizeRuleValue(clean: String, type: SenderRuleType): String {
        return when (type) {
            SenderRuleType.KEYWORD_BLOCK -> PersianTextNormalizer.deobfuscate(clean).lowercase()
            SenderRuleType.PREFIX_BLOCK -> PersianTextNormalizer.normalizeDigits(clean).trim()
            SenderRuleType.REGEX_COMPOUND -> clean.trim()
            SenderRuleType.WHITELIST, SenderRuleType.BLACKLIST ->
                PersianTextNormalizer.normalizeSender(clean).ifBlank { clean }
        }
    }

    suspend fun addCustomRule(value: String, type: SenderRuleType): Result<Boolean> {
        val clean = value.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("مقدار قانون نمی‌تواند خالی باشد."))
        }
        val norm = normalizeRuleValue(clean, type)
        if (norm.isBlank()) {
            return Result.failure(IllegalArgumentException("مقدار واردشده معتبر نیست."))
        }
        if (smsDao.ruleExists(type.name, norm)) {
            return Result.failure(IllegalStateException("این قانون از قبل در این لیست ثبت شده است."))
        }
        if (type == SenderRuleType.WHITELIST || type == SenderRuleType.BLACKLIST) {
            // Ensure sender doesn't hold conflicting WHITELIST and BLACKLIST rules simultaneously,
            // while never wiping out KEYWORD_BLOCK rules.
            deleteSenderRulesByNormalizedValue(norm)
        }
        smsDao.insertRule(
            SenderRuleEntity(
                value = clean,
                normalizedValue = norm,
                ruleTypeName = type.name
            )
        )
        reclassifyAllOffline()
        if (type == SenderRuleType.BLACKLIST) {
            runCatching { syncClassifiedAdSendersToHost(force = true) }
        }
        return Result.success(true)
    }

    suspend fun addSimultaneousRules(
        whitelistInput: String,
        blacklistInput: String,
        keywordInput: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        fun splitTokens(raw: String): List<String> =
            raw.split('\n', ',', '،', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()

        val groups = listOf(
            SenderRuleType.WHITELIST to splitTokens(whitelistInput),
            SenderRuleType.BLACKLIST to splitTokens(blacklistInput),
            SenderRuleType.KEYWORD_BLOCK to splitTokens(keywordInput)
        )
        if (groups.all { it.second.isEmpty() }) {
            return@withContext Result.failure(IllegalArgumentException("حداقل یکی از سه بخش قانون را تکمیل کنید."))
        }

        var inserted = 0
        var insertedBlacklist = false
        for ((type, tokens) in groups) {
            for (token in tokens) {
                val norm = normalizeRuleValue(token, type)
                if (norm.isBlank()) continue
                if (smsDao.ruleExists(type.name, norm)) continue
                if (type == SenderRuleType.WHITELIST || type == SenderRuleType.BLACKLIST) {
                    deleteSenderRulesByNormalizedValue(norm)
                }
                smsDao.insertRule(
                    SenderRuleEntity(
                        value = token,
                        normalizedValue = norm,
                        ruleTypeName = type.name
                    )
                )
                inserted++
                if (type == SenderRuleType.BLACKLIST) insertedBlacklist = true
            }
        }
        if (inserted == 0) {
            return@withContext Result.failure(IllegalStateException("همه موارد واردشده از قبل در قوانین ثبت شده‌اند."))
        }
        reclassifyAllOffline()
        if (insertedBlacklist) {
            runCatching { syncClassifiedAdSendersToHost(force = true) }
        }
        Result.success(inserted)
    }

    suspend fun updateCustomRule(ruleId: Long, value: String, type: SenderRuleType): Result<Boolean> {
        val clean = value.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("مقدار قانون نمی‌تواند خالی باشد."))
        }
        val norm = normalizeRuleValue(clean, type)
        if (norm.isBlank()) {
            return Result.failure(IllegalArgumentException("مقدار واردشده معتبر نیست."))
        }
        if (smsDao.ruleExists(type.name, norm, excludeId = ruleId)) {
            return Result.failure(IllegalStateException("قانون مشابهی از قبل در لیست وجود دارد."))
        }
        smsDao.updateRuleById(
            ruleId = ruleId,
            value = clean,
            normalizedValue = norm,
            ruleTypeName = type.name
        )
        reclassifyAllOffline()
        return Result.success(true)
    }

    suspend fun deleteRule(ruleId: Long) {
        smsDao.deleteRuleById(ruleId)
        reclassifyAllOffline()
    }

    suspend fun setRuleEnabled(ruleId: Long, isEnabled: Boolean) {
        smsDao.updateRuleEnabled(ruleId, isEnabled)
        reclassifyAllOffline()
    }

    suspend fun deleteRulesByIds(ruleIds: List<Long>) {
        if (ruleIds.isEmpty()) return
        for (chunk in ruleIds.chunked(400)) {
            smsDao.deleteRulesByIds(chunk)
        }
        reclassifyAllOffline()
    }

    suspend fun reapplyAllRulesNow() {
        reclassifyAllOffline()
    }

    suspend fun getMessageById(id: String): SmsEntity? = withContext(Dispatchers.IO) {
        smsDao.getMessageById(id)
    }

    // Soft-delete normal messages into Trash; blocked ads are deleted directly and permanently
    suspend fun deleteMessage(id: String): Boolean = withContext(Dispatchers.IO) {
        val existing = smsDao.getMessageById(id)
        if (existing?.isAd == true) {
            permanentlyDeleteFromTrash(listOf(id))
            true
        } else {
            smsDao.softDeleteMessagesByIds(listOf(id), System.currentTimeMillis())
            false
        }
    }

    data class DeleteMessagesOutcome(
        val trashedCount: Int,
        val directlyDeletedAdsCount: Int
    ) {
        val totalAffected: Int get() = trashedCount + directlyDeletedAdsCount
    }

    suspend fun deleteThreadsBySenders(
        normalizedSenders: List<String>,
        includeAds: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = deleteThreadsBySendersWithOutcome(normalizedSenders, includeAds, onProgress).totalAffected

    suspend fun deleteThreadsBySendersWithOutcome(
        normalizedSenders: List<String>,
        includeAds: Boolean = false,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): DeleteMessagesOutcome = withContext(Dispatchers.IO) {
        val allIds = expandIdsForSenders(normalizedSenders, includeAds = includeAds)
        deleteMessagesSplittingAds(allIds, onProgress)
    }

    suspend fun deleteBlockedThreadsBySenders(
        normalizedSenders: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        if (normalizedSenders.isEmpty()) return@withContext 0
        val allIds = ArrayList<String>(normalizedSenders.size * 2)
        for (chunk in normalizedSenders.chunked(400)) {
            allIds.addAll(smsDao.getBlockedAdIdsForSenders(chunk))
        }
        permanentlyDeleteFromTrash(allIds, onProgress)
        allIds.size
    }

    suspend fun deleteBlockedAdsByIds(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ) = permanentlyDeleteFromTrash(ids, onProgress)

    suspend fun deleteMessagesByIds(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ) {
        deleteMessagesSplittingAds(ids, onProgress)
    }

    suspend fun deleteMessagesSplittingAds(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): DeleteMessagesOutcome = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext DeleteMessagesOutcome(0, 0)
        val total = ids.size
        var processed = 0
        var trashedCount = 0
        var directlyDeletedAdsCount = 0
        onProgress(0, total)
        val now = System.currentTimeMillis()
        val devIdsToDeleteFromSystem = mutableListOf<Long>()
        for (chunk in ids.chunked(150)) {
            val items = smsDao.getMessagesByIds(chunk)
            val adItems = items.filter { it.isAd }
            val normalIds = items.filter { !it.isAd }.map { it.id }
            if (adItems.isNotEmpty()) {
                devIdsToDeleteFromSystem.addAll(adItems.filter { !it.isMms }.mapNotNull { it.deviceSmsId })
                smsDao.deleteMessagesByIds(adItems.map { it.id })
                directlyDeletedAdsCount += adItems.size
            }
            if (normalIds.isNotEmpty()) {
                smsDao.softDeleteMessagesByIds(normalIds, now)
                trashedCount += normalIds.size
            }
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }
        if (devIdsToDeleteFromSystem.isNotEmpty()) {
            deviceSmsReader.deleteFromSystemByDeviceIds(devIdsToDeleteFromSystem)
        }
        DeleteMessagesOutcome(trashedCount = trashedCount, directlyDeletedAdsCount = directlyDeletedAdsCount)
    }

    suspend fun clearAllBlockedAds(
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val ids = smsDao.getAllBlockedAdIds()
        permanentlyDeleteFromTrash(ids, onProgress)
        ids.size
    }

    suspend fun clearAllCleanMessages(
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val ids = smsDao.getAllCleanIds()
        deleteMessagesByIds(ids, onProgress)
        ids.size
    }

    // Trash Restore & Permanent Delete
    suspend fun restoreMessagesFromTrash(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val total = ids.size
        var processed = 0
        onProgress(0, total)
        for (chunk in ids.chunked(150)) {
            smsDao.restoreMessagesByIds(chunk)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }
    }

    suspend fun restoreAllTrash(
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val ids = smsDao.getAllTrashIds()
        restoreMessagesFromTrash(ids, onProgress)
        ids.size
    }

    suspend fun permanentlyDeleteFromTrash(
        ids: List<String>,
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val total = ids.size
        var processed = 0
        onProgress(0, total)
        val devIds = mutableListOf<Long>()
        for (chunk in ids.chunked(150)) {
            val items = smsDao.getMessagesByIds(chunk)
            devIds.addAll(items.filter { !it.isMms }.mapNotNull { it.deviceSmsId })
            smsDao.deleteMessagesByIds(chunk)
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
            yield()
        }
        deviceSmsReader.deleteFromSystemByDeviceIds(devIds)
    }

    suspend fun emptyTrash(
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val ids = smsDao.getAllTrashIds()
        permanentlyDeleteFromTrash(ids, onProgress)
        ids.size
    }

    suspend fun cleanupOldBlockedAds(days: Int): Int =
        cleanupOldBlockedAdsByMinutes(days * 24 * 60)

    suspend fun cleanupOldBlockedAdsByMinutes(minutes: Int): Int = withContext(Dispatchers.IO) {
        if (minutes <= 0) return@withContext 0
        val cutoff = System.currentTimeMillis() - minutes.toLong() * 60_000L
        val devIds = smsDao.getOldAdDeviceIds(cutoff)
        val deleted = smsDao.deleteOldAdsOlderThan(cutoff)
        if (devIds.isNotEmpty()) {
            deviceSmsReader.deleteFromSystemByDeviceIds(devIds)
        }
        deleted
    }

    suspend fun getOldestActiveAdTimestamp(): Long? = withContext(Dispatchers.IO) {
        smsDao.getOldestActiveAdTimestamp()
    }

    // Backup & Restore via Managed Vault + SAF
    suspend fun listManagedBackups(context: Context): List<BackupFileItem> =
        SmsBackupManager(context, smsDao, prefsRepo).listManagedBackups()

    suspend fun createManagedBackup(
        context: Context,
        password: String? = null,
        selection: BackupSelectionOptions = BackupSelectionOptions(),
        onProgress: (BackupProgress) -> Unit
    ): Result<Pair<BackupFileItem, BackupSummaryResult>> =
        SmsBackupManager(context, smsDao, prefsRepo).createManagedBackup(password, selection, onProgress)

    suspend fun exportBackupToUri(
        context: Context,
        uri: Uri,
        password: String? = null,
        selection: BackupSelectionOptions = BackupSelectionOptions(),
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupExportOutcome> =
        SmsBackupManager(context, smsDao, prefsRepo).exportToUri(uri, password, selection, onProgress)

    suspend fun copyBackupFileToUri(
        context: Context,
        filePath: String,
        destUri: Uri
    ): Result<Unit> = SmsBackupManager(context, smsDao, prefsRepo).copyBackupFileToUri(filePath, destUri)

    fun getShareableBackupFile(context: Context, filePath: String): java.io.File? =
        SmsBackupManager(context, smsDao, prefsRepo).getShareableBackupFile(filePath)

    suspend fun deleteManagedBackups(context: Context, filePaths: List<String>): Int =
        SmsBackupManager(context, smsDao, prefsRepo).deleteBackupFiles(filePaths)

    suspend fun restoreBackupFromFile(
        context: Context,
        filePath: String,
        password: String? = null,
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupSummaryResult> = SmsBackupManager(context, smsDao, prefsRepo).restoreFromFile(filePath, password, onProgress)

    suspend fun importBackupFromUri(
        context: Context,
        uri: Uri,
        password: String? = null,
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupSummaryResult> = SmsBackupManager(context, smsDao, prefsRepo).importFromUri(uri, password, onProgress)

    suspend fun testAndSaveGeminiKey(apiKey: String, model: String): GeminiResult<String> {
        val res = geminiClient.testApiKey(apiKey, model)
        if (res is GeminiResult.Success) {
            prefsRepo.saveGeminiConfig(apiKey, model)
        }
        return res
    }

    suspend fun clearGeminiKey() = prefsRepo.clearGeminiKey()

    suspend fun setAiAutoReview(enabled: Boolean) = prefsRepo.setAiAutoReview(enabled)

    suspend fun setStrictness(strictness: FilterStrictness) {
        prefsRepo.setStrictness(strictness)
        reclassifyAllOffline()
    }

    suspend fun setThemeMode(mode: ThemeMode) = prefsRepo.setThemeMode(mode)

    suspend fun setSelectedFontKey(fontKey: String) = prefsRepo.setSelectedFontKey(fontKey)

    suspend fun setThemeSkin(skin: AppThemeSkin) = prefsRepo.setThemeSkin(skin)

    suspend fun setFontScale(scale: AppFontScale) = prefsRepo.setFontScale(scale)

    suspend fun setCornerStyle(style: AppCornerStyle) = prefsRepo.setCornerStyle(style)

    suspend fun setUiDensity(density: UiDensityMode) = prefsRepo.setUiDensity(density)

    suspend fun setCardVisualStyle(style: CardVisualStyle) = prefsRepo.setCardVisualStyle(style)

    suspend fun setAmoledDarkEnabled(enabled: Boolean) = prefsRepo.setAmoledDarkEnabled(enabled)

    suspend fun setChatBubbleStyle(style: ChatBubbleStyle) = prefsRepo.setChatBubbleStyle(style)

    suspend fun applyAppearancePreset(
        skin: AppThemeSkin,
        themeMode: ThemeMode,
        amoledDarkEnabled: Boolean,
        cornerStyle: AppCornerStyle,
        cardVisualStyle: CardVisualStyle,
        chatBubbleStyle: ChatBubbleStyle,
        fontScale: AppFontScale,
        uiDensity: UiDensityMode
    ) = prefsRepo.applyAppearancePreset(
        skin = skin,
        themeMode = themeMode,
        amoledDarkEnabled = amoledDarkEnabled,
        cornerStyle = cornerStyle,
        cardVisualStyle = cardVisualStyle,
        chatBubbleStyle = chatBubbleStyle,
        fontScale = fontScale,
        uiDensity = uiDensity
    )

    suspend fun resetAppearanceDefaults() = prefsRepo.resetAppearanceDefaults()

    suspend fun setNotifyImportantSms(enabled: Boolean) = prefsRepo.setNotifyImportantSms(enabled)

    suspend fun setAutoMarkAdsRead(enabled: Boolean) = prefsRepo.setAutoMarkAdsRead(enabled)

    suspend fun setDeliveryReportEnabled(enabled: Boolean) = prefsRepo.setDeliveryReportEnabled(enabled)

    suspend fun setSmsSignature(signature: String) = prefsRepo.setSmsSignature(signature)

    suspend fun saveQuickReplies(items: List<String>) = prefsRepo.saveQuickReplies(items)

    suspend fun saveQuickReplyItems(items: List<QuickReplyItem>) = prefsRepo.saveQuickReplyItems(items)

    suspend fun resetQuickRepliesToDefaults() = prefsRepo.resetQuickRepliesToDefaults()

    suspend fun setPreferredSimSlot(slot: Int) = prefsRepo.setPreferredSimSlot(slot)

    suspend fun setDefaultAppInitialSyncDone(done: Boolean) = prefsRepo.setDefaultAppInitialSyncDone(done)

    suspend fun setDefaultActiveBannerDismissed(dismissed: Boolean) =
        prefsRepo.setDefaultActiveBannerDismissed(dismissed)

    suspend fun setPrivacyScreenShield(enabled: Boolean) = prefsRepo.setPrivacyScreenShield(enabled)

    suspend fun setKeepScreenOn(enabled: Boolean) = prefsRepo.setKeepScreenOn(enabled)

    suspend fun enableAppLockWithPin(pin: String) = prefsRepo.enableAppLockWithPin(pin)

    suspend fun disableAppLock() = prefsRepo.disableAppLock()

    suspend fun setBiometricLockEnabled(enabled: Boolean) = prefsRepo.setBiometricLockEnabled(enabled)

    suspend fun saveResolvedPinLength(pinLength: Int) = prefsRepo.saveResolvedPinLength(pinLength)

    suspend fun setDndEnabled(enabled: Boolean) = prefsRepo.setDndEnabled(enabled)

    suspend fun setSpamBankAutoSyncEnabled(enabled: Boolean) = prefsRepo.setSpamBankAutoSyncEnabled(enabled)

    suspend fun setDndQuietHours(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) =
        prefsRepo.setDndQuietHours(startHour, startMinute, endHour, endMinute)

    suspend fun setHomeShortcutPrompted(prompted: Boolean) = prefsRepo.setHomeShortcutPrompted(prompted)

    suspend fun setConfirmBeforeSend(enabled: Boolean) = prefsRepo.setConfirmBeforeSend(enabled)

    suspend fun setBlockLinksFromUnknown(enabled: Boolean) {
        prefsRepo.setBlockLinksFromUnknown(enabled)
        reclassifyAllOffline()
    }

    suspend fun setAlwaysTrustContacts(enabled: Boolean) {
        prefsRepo.setAlwaysTrustContacts(enabled)
        reclassifyAllOffline()
    }

    suspend fun setAdAutoDeleteDays(days: Int) {
        prefsRepo.setAdAutoDeleteDays(days)
        if (days > 0) cleanupOldBlockedAds(days)
    }

    suspend fun setSpamReportServerUrl(url: String) {
        prefsRepo.setSpamReportServerUrl(url)
    }

    suspend fun ensureDefaultAntiSpamRulesSeeded(): Boolean {
        if (prefsRepo.isDefaultAntiSpamRulesSeeded()) return false
        val seedEntities = DefaultAntiSpamRules.buildSeedEntities()
        val missing = withContext(Dispatchers.IO) {
            seedEntities.filter { !smsDao.ruleExists(SenderRuleType.KEYWORD_BLOCK.name, it.normalizedValue) }
        }
        if (missing.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                smsDao.insertRules(missing)
            }
        }
        prefsRepo.setDefaultAntiSpamRulesSeeded(true)
        return missing.isNotEmpty()
    }

    suspend fun restoreDefaultAntiSpamRules(): Int {
        val seedEntities = DefaultAntiSpamRules.buildSeedEntities()
        val missing = withContext(Dispatchers.IO) {
            seedEntities.filter { !smsDao.ruleExists(SenderRuleType.KEYWORD_BLOCK.name, it.normalizedValue) }
        }
        if (missing.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                smsDao.insertRules(missing)
            }
        }
        prefsRepo.setDefaultAntiSpamRulesSeeded(true)
        reclassifyAllOffline()
        return missing.size
    }

    suspend fun markClassifierVersionCurrentIfNeeded() {
        val currentSettings = prefsRepo.settingsFlow.first()
        if (currentSettings.lastClassifierVersion < CURRENT_CLASSIFIER_VERSION) {
            prefsRepo.setLastClassifierVersion(CURRENT_CLASSIFIER_VERSION)
        }
    }

    suspend fun ensureClassifierUpToDate(): Boolean {
        val currentSettings = prefsRepo.settingsFlow.first()
        if (currentSettings.lastClassifierVersion < CURRENT_CLASSIFIER_VERSION) {
            reclassifyAllOffline()
            prefsRepo.setLastClassifierVersion(CURRENT_CLASSIFIER_VERSION)
            if (currentSettings.hasGeminiKey && currentSettings.aiAutoReviewEnabled) {
                runAiBatchAutoReview(currentSettings)
            }
            return true
        }
        return false
    }

    // #3 Expired OTP Auto-Cleanup
    suspend fun runExpiredOtpCleanup(hours: Int, action: OtpExpireAction): Int = withContext(Dispatchers.IO) {
        if (hours <= 0) return@withContext 0
        val now = System.currentTimeMillis()
        val cutoff = now - hours.toLong() * 60L * 60L * 1000L
        when (action) {
            OtpExpireAction.ARCHIVE -> smsDao.archiveExpiredOtpMessages(cutoff, now)
            OtpExpireAction.TRASH -> smsDao.trashExpiredOtpMessages(cutoff, now)
        }
    }

    // #6 Rule Pack Export / Import
    suspend fun exportRulePackJson(): String = withContext(Dispatchers.IO) {
        val allRules = smsDao.getRulesOnce()
        val overrides = prefsRepo.settingsFlow.first().senderTabOverrides
        RulePackCodec.encodeRulePackJson(rules = allRules, tabOverrides = overrides)
    }

    suspend fun importRulePackJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        val decoded = RulePackCodec.decodeRulePackJson(rawJson)
        if (decoded.isFailure) {
            return@withContext Result.failure(
                decoded.exceptionOrNull() ?: IllegalArgumentException("خطا در خواندن بسته قوانین")
            )
        }
        val payload = decoded.getOrThrow()
        var inserted = 0
        for (rule in payload.rules) {
            if (!smsDao.ruleExists(rule.ruleTypeName, rule.normalizedValue)) {
                smsDao.insertRule(rule)
                inserted++
            }
        }
        if (payload.tabOverrides.isNotEmpty()) {
            prefsRepo.mergeSenderTabOverrides(payload.tabOverrides)
        }
        if (inserted > 0 || payload.tabOverrides.isNotEmpty()) {
            reclassifyAllOffline()
        }
        Result.success(inserted)
    }

    // #7 Community Blocklist Sync
    suspend fun syncCommunityBlocklist(): Result<Int> = withContext(Dispatchers.IO) {
        val url = prefsRepo.settingsFlow.first().communityBlocklistUrl.trim()
        val fetchRes = communityBlocklistClient.fetchBlocklist(url)
        if (fetchRes.isFailure) {
            return@withContext Result.failure(
                fetchRes.exceptionOrNull() ?: IllegalStateException("همگام‌سازی لیست عمومی ناموفق بود.")
            )
        }
        val data = fetchRes.getOrThrow()
        var added = 0
        for (item in data.fetchedRules) {
            val norm = normalizeRuleValue(item.value, item.type)
            if (norm.isBlank()) continue
            if (!smsDao.ruleExists(item.type.name, norm)) {
                smsDao.insertRule(
                    SenderRuleEntity(
                        value = item.value,
                        normalizedValue = norm,
                        ruleTypeName = item.type.name,
                        createdAt = System.currentTimeMillis()
                    )
                )
                added++
            }
        }
        prefsRepo.updateCommunityBlocklistLastSync(System.currentTimeMillis())
        if (added > 0) {
            reclassifyAllOffline()
        }
        Result.success(added)
    }

    suspend fun syncVipCloudBlocklist(authToken: String?, deviceHash: String): Result<Int> =
        syncPeriodicSpamBankTwoWay(
            authToken = authToken,
            deviceHash = deviceHash,
            forceDownloadFull = true
        ).map { it.downloadedNewCount }

    private fun expandSenderDedupKeys(raw: String, normHint: String = ""): Set<String> {
        val keys = linkedSetOf<String>()
        val candidates = listOf(
            raw.trim(),
            normHint.trim(),
            PersianTextNormalizer.normalizeSender(raw.ifBlank { normHint })
        ).filter { it.isNotBlank() }

        for (c in candidates) {
            keys.add(c)
            keys.add(c.lowercase())
            val digits = c.filter { it.isDigit() }
            if (digits.length >= 6) {
                keys.add(digits)
                when {
                    digits.startsWith("09") && digits.length == 11 -> {
                        val tail = digits.substring(1)
                        keys.add("98$tail")
                        keys.add("+98$tail")
                        keys.add(tail)
                    }
                    digits.startsWith("989") && digits.length == 12 -> {
                        val tail = digits.substring(2)
                        keys.add("0$tail")
                        keys.add("+$digits")
                        keys.add(tail)
                    }
                    digits.startsWith("9") && digits.length == 10 -> {
                        keys.add("0$digits")
                        keys.add("98$digits")
                        keys.add("+98$digits")
                    }
                }
            }
        }
        return keys
    }

    suspend fun syncPeriodicSpamBankTwoWay(
        authToken: String?,
        deviceHash: String,
        forceDownloadFull: Boolean = true,
        reclassifyAfterSync: Boolean = true,
        onProgress: (String) -> Unit = {},
        onProgressDetail: ((Float, String) -> Unit)? = null
    ): Result<TwoWaySpamSyncResult> = withContext(Dispatchers.IO) {
        if (!backendClient.isConfigured()) {
            return@withContext Result.failure(IllegalStateException("در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید."))
        }

        fun emitProgress(fraction: Float, stageFa: String) {
            onProgress(stageFa)
            onProgressDetail?.invoke(fraction.coerceIn(0f, 1f), stageFa)
        }

        adSenderHostSyncMutex.withLock {
            val currentSettings = prefsRepo.settingsFlow.first()
            val effectiveSinceVersion = if (forceDownloadFull) 0 else currentSettings.lastVipBlocklistVersion

            emitProgress(0.12f, "در حال دریافت تازه‌ترین بانک از سرور…")
            // Step 1: Download complete active spam database from server so new & existing phones are in sync
            val fetchRes = backendClient.fetchVipBlocklist(
                authToken = authToken,
                deviceHash = deviceHash,
                sinceVersion = effectiveSinceVersion
            )
            if (fetchRes.isFailure) {
                return@withContext Result.failure(
                    fetchRes.exceptionOrNull() ?: IllegalStateException("خطا در همگام‌سازی بانک ابری اسپم، تبلیغات و کلاهبرداری.")
                )
            }
            val payload = fetchRes.getOrThrow()
            emitProgress(0.28f, "در حال افزودن قوانین تازه و بازبینی پیامک‌ها…")
            var addedFromServer = 0
            var updatedFromServer = 0

            val existingRules = smsDao.getRulesOnce()
            val serverEntries = if (payload.ruleMetas.isNotEmpty()) {
                payload.ruleMetas.filter { !it.reportKind.equals("suspicious_fraud", ignoreCase = true) }
            } else {
                payload.rules.map {
                    com.example.data.remote.ServerSpamRuleMeta(
                        id = 0L,
                        value = it.value,
                        type = it.type,
                        reportKind = "ad_spam"
                    )
                }
            }
            val serverExactKeys = HashSet<String>((serverEntries.size + existingRules.size) * 2 + 16)
            val serverPrefixKeys = HashSet<String>()

            if (payload.upToDate) {
                for (existing in existingRules) {
                    if (existing.origin == "SERVER") {
                        when (existing.ruleType) {
                            SenderRuleType.BLACKLIST -> serverExactKeys.addAll(
                                expandSenderDedupKeys(existing.value, existing.normalizedValue)
                            )
                            SenderRuleType.PREFIX_BLOCK -> {
                                serverPrefixKeys.add(existing.normalizedValue)
                                serverPrefixKeys.add(existing.value.trim().lowercase())
                            }
                            else -> Unit
                        }
                    }
                }
                emitProgress(0.38f, "در حال افزودن قوانین تازه و بازبینی پیامک‌ها…")
            } else {
                val byServerId = HashMap<Long, SenderRuleEntity>(existingRules.size)
                val byRuleKey = HashMap<String, SenderRuleEntity>(existingRules.size)
                for (existing in existingRules) {
                    val sid = existing.serverRuleId
                    if (sid != null && sid > 0L) {
                        byServerId[sid] = existing
                    }
                    byRuleKey.putIfAbsent("${existing.ruleTypeName}|${existing.normalizedValue}", existing)
                }

                val missingRules = ArrayList<SenderRuleEntity>()
                val queuedKeys = HashSet<String>()
                val seenServerIds = HashSet<Long>(serverEntries.size)
                val nowRuleTs = System.currentTimeMillis()
                val totalServerRules = serverEntries.size.coerceAtLeast(1)

                for ((idx, item) in serverEntries.withIndex()) {
                    val cleanValue = item.value.trim()
                    val norm = normalizeRuleValue(cleanValue, item.type)
                    if (norm.isBlank()) continue
                    when (item.type) {
                        SenderRuleType.BLACKLIST -> serverExactKeys.addAll(expandSenderDedupKeys(cleanValue, norm))
                        SenderRuleType.PREFIX_BLOCK -> {
                            serverPrefixKeys.add(norm)
                            serverPrefixKeys.add(cleanValue.lowercase())
                        }
                        else -> Unit
                    }
                    if (item.id > 0L) {
                        seenServerIds.add(item.id)
                    }

                    val ruleKey = "${item.type.name}|$norm"
                    val matchedById = if (item.id > 0L) byServerId[item.id] else null

                    if (matchedById != null) {
                        val needsEdit = matchedById.value != cleanValue ||
                            matchedById.normalizedValue != norm ||
                            matchedById.ruleTypeName != item.type.name
                        if (needsEdit) {
                            val collision = byRuleKey[ruleKey]
                            if (collision != null && collision.id != matchedById.id) {
                                smsDao.deleteRuleById(collision.id)
                                byRuleKey.remove(ruleKey)
                            }
                            byRuleKey.remove("${matchedById.ruleTypeName}|${matchedById.normalizedValue}")
                            smsDao.updateSyncedRuleById(
                                ruleId = matchedById.id,
                                value = cleanValue,
                                normalizedValue = norm,
                                ruleTypeName = item.type.name,
                                serverRuleId = item.id,
                                origin = "SERVER"
                            )
                            val updatedEntity = matchedById.copy(
                                value = cleanValue,
                                normalizedValue = norm,
                                ruleTypeName = item.type.name,
                                serverRuleId = item.id,
                                origin = "SERVER"
                            )
                            byRuleKey[ruleKey] = updatedEntity
                            byServerId[item.id] = updatedEntity
                            updatedFromServer++
                        }
                    } else {
                        val matchedByKey = byRuleKey[ruleKey]
                        if (matchedByKey != null) {
                            val isServerOrigin = matchedByKey.origin == "SERVER"
                            val needsServerIdLink = item.id > 0L && isServerOrigin && matchedByKey.serverRuleId != item.id
                            val needsValueUpdate = isServerOrigin && matchedByKey.value != cleanValue
                            if (needsServerIdLink || needsValueUpdate) {
                                smsDao.updateSyncedRuleById(
                                    ruleId = matchedByKey.id,
                                    value = if (isServerOrigin) cleanValue else matchedByKey.value,
                                    normalizedValue = matchedByKey.normalizedValue,
                                    ruleTypeName = matchedByKey.ruleTypeName,
                                    serverRuleId = if (item.id > 0L) item.id else matchedByKey.serverRuleId,
                                    origin = matchedByKey.origin
                                )
                                val updatedEntity = matchedByKey.copy(
                                    value = if (isServerOrigin) cleanValue else matchedByKey.value,
                                    serverRuleId = if (item.id > 0L) item.id else matchedByKey.serverRuleId
                                )
                                byRuleKey[ruleKey] = updatedEntity
                                if (item.id > 0L && isServerOrigin) {
                                    byServerId[item.id] = updatedEntity
                                }
                                if (needsValueUpdate) {
                                    updatedFromServer++
                                }
                            }
                        } else if (queuedKeys.add(ruleKey)) {
                            missingRules.add(
                                SenderRuleEntity(
                                    value = cleanValue,
                                    normalizedValue = norm,
                                    ruleTypeName = item.type.name,
                                    createdAt = nowRuleTs,
                                    isEnabled = true,
                                    serverRuleId = item.id.takeIf { it > 0L },
                                    origin = "SERVER"
                                )
                            )
                        }
                    }

                    if ((idx + 1) % 250 == 0) {
                        val scanFraction = (idx + 1).toFloat() / totalServerRules.toFloat()
                        emitProgress(
                            0.28f + scanFraction * 0.05f,
                            "در حال افزودن قوانین تازه و بازبینی پیامک‌ها…"
                        )
                        yield()
                    }
                }

                if (missingRules.isNotEmpty()) {
                    val insertChunks = missingRules.chunked(200)
                    for ((chunkIdx, chunk) in insertChunks.withIndex()) {
                        smsDao.insertRules(chunk)
                        addedFromServer += chunk.size
                        val insertFraction = (chunkIdx + 1).toFloat() / insertChunks.size.toFloat()
                        emitProgress(
                            0.33f + insertFraction * 0.05f,
                            "در حال افزودن قوانین تازه و بازبینی پیامک‌ها…"
                        )
                        yield()
                    }
                } else {
                    emitProgress(0.38f, "در حال افزودن قوانین تازه و بازبینی پیامک‌ها…")
                }

                if (!payload.truncated && payload.ruleMetas.isNotEmpty() && seenServerIds.isNotEmpty()) {
                    val removedRuleIds = existingRules
                        .filter { it.origin == "SERVER" && it.serverRuleId != null && it.serverRuleId !in seenServerIds }
                        .map { it.id }
                    if (removedRuleIds.isNotEmpty()) {
                        for (chunk in removedRuleIds.chunked(400)) {
                            smsDao.deleteRulesByIds(chunk)
                        }
                        updatedFromServer += removedRuleIds.size
                    }
                }
            }

            var cloudSuspiciousUpdated = false
            var cloudCategoriesUpdated = false
            val effectiveSuspiciousSenders: Set<String>
            val effectiveSuspiciousPrefixes: Set<String>
            val suspiciousChanged = if (!payload.upToDate) {
                payload.suspiciousSenders != currentSettings.cloudSuspiciousSenders ||
                    payload.suspiciousPrefixes != currentSettings.cloudSuspiciousPrefixes ||
                    payload.suspiciousKeywords != currentSettings.cloudSuspiciousKeywords
            } else {
                false
            }
            if (!payload.upToDate) {
                if (suspiciousChanged) cloudSuspiciousUpdated = true
                effectiveSuspiciousSenders = payload.suspiciousSenders
                effectiveSuspiciousPrefixes = payload.suspiciousPrefixes
            } else {
                effectiveSuspiciousSenders = currentSettings.cloudSuspiciousSenders
                effectiveSuspiciousPrefixes = currentSettings.cloudSuspiciousPrefixes
            }

            // قواعد دسته‌بندی سرشماره‌ها (تعریف مدیر، حتی در صورت upToDate) — تغییر یعنی بازطبقه‌بندی کامل
            val changedCategoryPrefixes = payload.categoryPrefixes.filter { (k, v) ->
                currentSettings.cloudCategoryPrefixes[k] != v
            }
            val conflictingOverrideKeys = if (changedCategoryPrefixes.isNotEmpty() && currentSettings.senderTabOverrides.isNotEmpty()) {
                currentSettings.senderTabOverrides.keys.filter { overrideKey ->
                    IranianSmsClassifier.matchCloudRuleTarget(
                        sender = overrideKey,
                        normalizedSender = overrideKey,
                        cloudCategoryPrefixes = changedCategoryPrefixes
                    ) != null
                }
            } else {
                emptyList()
            }
            val categoriesChanged = payload.categoryPrefixes != currentSettings.cloudCategoryPrefixes
            if (categoriesChanged) {
                cloudCategoriesUpdated = true
            }

            // Single batched DataStore edit instead of 5 sequential disk flushes
            prefsRepo.applyPeriodicSpamBankMetaBatch(
                vipBlocklistVersion = payload.version,
                spamSyncIntervalHours = 24,
                communityBlocklistLastSyncMs = System.currentTimeMillis(),
                cloudSuspiciousSenders = if (suspiciousChanged) payload.suspiciousSenders else null,
                cloudSuspiciousPrefixes = if (suspiciousChanged) payload.suspiciousPrefixes else null,
                cloudSuspiciousKeywords = if (suspiciousChanged) payload.suspiciousKeywords else null,
                cloudCategoryPrefixes = if (categoriesChanged) payload.categoryPrefixes else null,
                removeTabOverrideKeys = conflictingOverrideKeys.takeIf { it.isNotEmpty() }
            )

            if (reclassifyAfterSync && (addedFromServer > 0 || updatedFromServer > 0 || cloudSuspiciousUpdated || cloudCategoriesUpdated)) {
                emitProgress(0.39f, "در حال تطبیق قوانین و بازبینی پیامک‌ها…")
                reclassifyAllOffline { frac ->
                    emitProgress(0.39f + frac * 0.08f, "در حال تطبیق قوانین و بازبینی پیامک‌ها…")
                }
            }

            val serverSuspiciousExactKeys = HashSet<String>(effectiveSuspiciousSenders.size * 3 + 8)
            for (s in effectiveSuspiciousSenders) {
                val norm = PersianTextNormalizer.normalizeSender(s).ifBlank { s.trim() }
                serverSuspiciousExactKeys.addAll(expandSenderDedupKeys(s, norm))
            }
            val serverSuspiciousPrefixKeys = effectiveSuspiciousPrefixes
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toHashSet()

            emitProgress(0.48f, "در حال بررسی گزارش‌های تبلیغاتی و پیامک‌های مشکوک…")
            // Step 2: Compare all local ad & suspicious senders against server database + already-synced cache
            val allRules = smsDao.getRulesOnce()
            val whitelistNorms = allRules
                .filter { it.isEnabled && it.ruleType == SenderRuleType.WHITELIST }
                .flatMap { expandSenderDedupKeys(it.value, it.normalizedValue) }
                .toHashSet()
            val suspiciousTabOverrideNorms = currentSettings.senderTabOverrides
                .filterValues { it == MoveThreadTarget.SUSPICIOUS }
                .keys
            val alreadySyncedAds = currentSettings.syncedHostAdSenders
            val alreadySyncedSuspicious = currentSettings.syncedHostSuspiciousSenders
            val pending = smsDao.getPendingSpamReports()
            val pendingByKey = linkedMapOf<String, MutableList<SpamReportEntity>>()
            val candidatesToUpload = linkedMapOf<String, AdSenderBatchItem>()
            var skippedDuplicateCount = 0
            val matchedAdAlreadyOnServerNorms = linkedSetOf<String>()
            val matchedSuspAlreadyOnServerNorms = linkedSetOf<String>()

            fun resolveKind(category: String, explicitKind: String = ""): String {
                if (explicitKind.equals("suspicious_fraud", ignoreCase = true)) return "suspicious_fraud"
                return if (
                    category.equals("SUSPICIOUS", ignoreCase = true) ||
                    category.equals("SUSPICIOUS_FRAUD", ignoreCase = true)
                ) {
                    "suspicious_fraud"
                } else {
                    "ad_spam"
                }
            }

            fun isAlreadyOnServer(rawSender: String, norm: String, kind: String): Boolean {
                val keys = expandSenderDedupKeys(rawSender, norm)
                if (kind == "suspicious_fraud") {
                    if (keys.any { it in serverSuspiciousExactKeys }) return true
                    if (serverSuspiciousPrefixKeys.isNotEmpty() && keys.any { k -> serverSuspiciousPrefixKeys.any { p -> k.startsWith(p) } }) {
                        return true
                    }
                    return false
                }
                if (keys.any { it in serverExactKeys }) return true
                if (serverPrefixKeys.isNotEmpty() && keys.any { k -> serverPrefixKeys.any { p -> k.startsWith(p) } }) {
                    return true
                }
                return false
            }

            fun considerForUpload(
                rawSender: String,
                normHint: String,
                category: String,
                reason: String,
                fromPending: Boolean,
                reportKind: String = "",
                sampleBody: String = ""
            ) {
                val cleanSender = rawSender.ifBlank { normHint }.trim()
                val cleanNorm = PersianTextNormalizer.normalizeSender(cleanSender)
                    .ifBlank { normHint.trim() }
                if (cleanNorm.length < 2 || cleanSender == "ناشناس") return
                val kind = resolveKind(category, reportKind)
                val senderKeys = expandSenderDedupKeys(cleanSender, cleanNorm)
                val isOverriddenSuspicious = (kind == "suspicious_fraud" && cleanNorm in suspiciousTabOverrideNorms)
                if (!isOverriddenSuspicious && senderKeys.any { it in whitelistNorms }) return

                if (isAlreadyOnServer(cleanSender, cleanNorm, kind) && !(fromPending && sampleBody.isNotBlank())) {
                    skippedDuplicateCount++
                    if (kind == "suspicious_fraud") {
                        matchedSuspAlreadyOnServerNorms.add(cleanNorm)
                    } else {
                        matchedAdAlreadyOnServerNorms.add(cleanNorm)
                    }
                    return
                }
                val isCachedSynced = if (kind == "suspicious_fraud") {
                    cleanNorm in alreadySyncedSuspicious
                } else {
                    cleanNorm in alreadySyncedAds
                }
                if (!fromPending && isCachedSynced) {
                    skippedDuplicateCount++
                    return
                }
                val key = "$kind|$cleanNorm"
                val existing = candidatesToUpload[key]
                if (existing == null) {
                    candidatesToUpload[key] = AdSenderBatchItem(
                        sender = cleanSender,
                        normalizedSender = cleanNorm,
                        originalCategory = category,
                        reportReasonFa = reason,
                        reportKind = kind,
                        sampleBody = sampleBody.trim().take(600)
                    )
                } else if (existing.sampleBody.isBlank() && sampleBody.isNotBlank()) {
                    candidatesToUpload[key] = existing.copy(sampleBody = sampleBody.trim().take(600))
                }
            }

            for (report in pending) {
                val cleanNorm = PersianTextNormalizer.normalizeSender(report.sender)
                    .ifBlank { report.normalizedSender.trim() }
                if (cleanNorm.length >= 2 && cleanNorm != "ناشناس") {
                    val kind = resolveKind(report.originalCategory)
                    val resolvedSample = report.sampleBody.trim().ifBlank {
                        smsDao.getLatestInboundBodyForSender(cleanNorm).orEmpty().trim()
                    }.take(600)
                    pendingByKey.getOrPut("$kind|$cleanNorm") { mutableListOf() }.add(report)
                    considerForUpload(
                        rawSender = report.sender,
                        normHint = cleanNorm,
                        category = report.originalCategory,
                        reason = report.reportReasonFa,
                        fromPending = true,
                        reportKind = kind,
                        sampleBody = resolvedSample
                    )
                }
            }

            emitProgress(0.54f, "در حال بررسی گزارش‌های تبلیغاتی و پیامک‌های مشکوک…")

            for (adTuple in smsDao.getDistinctActiveAdSendersOnce()) {
                val cleanNorm = PersianTextNormalizer.normalizeSender(adTuple.sender)
                    .ifBlank { adTuple.normalizedSender.trim() }
                considerForUpload(
                    rawSender = adTuple.sender,
                    normHint = cleanNorm,
                    category = adTuple.categoryName,
                    reason = "همگام‌سازی دوره‌ای سرشماره تبلیغاتی",
                    fromPending = false,
                    reportKind = "ad_spam"
                )
            }

            for (suspTuple in smsDao.getDistinctActiveSuspiciousSendersOnce()) {
                val cleanNorm = PersianTextNormalizer.normalizeSender(suspTuple.sender)
                    .ifBlank { suspTuple.normalizedSender.trim() }
                considerForUpload(
                    rawSender = suspTuple.sender,
                    normHint = cleanNorm,
                    category = "SUSPICIOUS",
                    reason = "همگام‌سازی دوره‌ای سرشماره مشکوک و هشدار",
                    fromPending = false,
                    reportKind = "suspicious_fraud"
                )
            }

            emitProgress(0.59f, "در حال بررسی گزارش‌های تبلیغاتی و پیامک‌های مشکوک…")

            for (rule in allRules) {
                if (rule.isEnabled && rule.ruleType == SenderRuleType.BLACKLIST) {
                    val cleanNorm = PersianTextNormalizer.normalizeSender(rule.value)
                        .ifBlank { rule.normalizedValue.trim() }
                    considerForUpload(
                        rawSender = rule.value,
                        normHint = cleanNorm,
                        category = SmsCategory.AD_SPAM.name,
                        reason = "لیست سیاه سرشماره‌های کاربر",
                        fromPending = false,
                        reportKind = "ad_spam"
                    )
                }
            }

            val nowWall = System.currentTimeMillis()
            if (matchedAdAlreadyOnServerNorms.isNotEmpty()) {
                prefsRepo.addSyncedHostAdSenders(matchedAdAlreadyOnServerNorms)
                for (norm in matchedAdAlreadyOnServerNorms) {
                    pendingByKey["ad_spam|$norm"]?.forEach { r ->
                        smsDao.updateSpamReportSyncState(
                            id = r.id,
                            status = SpamReportSyncStatus.SYNCED.name,
                            code = 200,
                            error = null,
                            syncedAt = nowWall
                        )
                    }
                }
            }
            if (matchedSuspAlreadyOnServerNorms.isNotEmpty()) {
                prefsRepo.addSyncedHostSuspiciousSenders(matchedSuspAlreadyOnServerNorms)
                for (norm in matchedSuspAlreadyOnServerNorms) {
                    pendingByKey["suspicious_fraud|$norm"]?.forEach { r ->
                        smsDao.updateSpamReportSyncState(
                            id = r.id,
                            status = SpamReportSyncStatus.SYNCED.name,
                            code = 200,
                            error = null,
                            syncedAt = nowWall
                        )
                    }
                }
            }

            emitProgress(0.63f, "در حال بررسی گزارش‌های تبلیغاتی و پیامک‌های مشکوک…")

            // Step 3: Upload strictly novel senders not yet registered on server
            var uploadedNewCount = 0
            var uploadFailed = false
            val appMarket = prefsRepo.detectInstalledAppMarket()
            val candidateList = candidatesToUpload.values.toList()
            val uploadChunks = candidateList.chunked(50)
            if (uploadChunks.isNotEmpty()) {
                emitProgress(0.64f, "در حال ارسال گزارش‌های تازه به بانک ابری اسپم، تبلیغات و کلاهبرداری…")
            }
            for ((chunkIndex, chunk) in uploadChunks.withIndex()) {
                val processedCount = (chunkIndex * 50).coerceAtMost(candidateList.size)
                val chunkStartFraction = 0.68f + (chunkIndex.toFloat() / uploadChunks.size.toFloat()) * 0.26f
                emitProgress(chunkStartFraction, "در حال همگام‌سازی سرشماره‌ها (${processedCount}/${candidateList.size})…")
                val uploadRes = backendClient.submitSpamSendersBatch(authToken, chunk, deviceHash, appMarket)
                uploadRes.onSuccess { batch ->
                    val adNorms = chunk.filter { it.reportKind != "suspicious_fraud" }.map { it.normalizedSender }
                    val suspNorms = chunk.filter { it.reportKind == "suspicious_fraud" }.map { it.normalizedSender }
                    if (adNorms.isNotEmpty()) prefsRepo.addSyncedHostAdSenders(adNorms)
                    if (suspNorms.isNotEmpty()) prefsRepo.addSyncedHostSuspiciousSenders(suspNorms)
                    val chunkWall = System.currentTimeMillis()
                    for (item in chunk) {
                        val k = "${item.reportKind}|${item.normalizedSender}"
                        pendingByKey[k]?.forEach { r ->
                            smsDao.updateSpamReportSyncState(
                                id = r.id,
                                status = SpamReportSyncStatus.SYNCED.name,
                                code = 200,
                                error = null,
                                syncedAt = chunkWall
                            )
                        }
                    }
                    uploadedNewCount += batch.insertedCount
                    skippedDuplicateCount += batch.alreadyCount
                }.onFailure { err ->
                    uploadFailed = true
                    val httpCode = (err as? com.example.data.remote.BackendApiException)?.httpCode
                    for (item in chunk) {
                        val k = "${item.reportKind}|${item.normalizedSender}"
                        pendingByKey[k]?.forEach { r ->
                            smsDao.updateSpamReportSyncState(
                                id = r.id,
                                status = SpamReportSyncStatus.FAILED.name,
                                code = httpCode,
                                error = err.message,
                                syncedAt = null
                            )
                        }
                    }
                }
                val doneCount = ((chunkIndex + 1) * 50).coerceAtMost(candidateList.size)
                val chunkEndFraction = 0.68f + ((chunkIndex + 1).toFloat() / uploadChunks.size.toFloat()) * 0.26f
                emitProgress(chunkEndFraction, "در حال همگام‌سازی سرشماره‌ها (${doneCount}/${candidateList.size})…")
                yield()
            }

            emitProgress(0.96f, "در حال نهایی‌سازی و ذخیره زمان همگام‌سازی روزانه…")
            if (!uploadFailed) {
                prefsRepo.markPeriodicSpamSyncCompleted(System.currentTimeMillis())
                lastHostAdBatchSyncElapsedMs = SystemClock.elapsedRealtime()
                lastHostAdBatchSyncFailed = false
            } else {
                lastHostAdBatchSyncElapsedMs = SystemClock.elapsedRealtime()
                lastHostAdBatchSyncFailed = true
            }

            Result.success(
                TwoWaySpamSyncResult(
                    downloadedNewCount = addedFromServer,
                    uploadedNewCount = uploadedNewCount,
                    skippedDuplicateCount = skippedDuplicateCount,
                    syncIntervalHours = 24,
                    serverTotalRules = maxOf(serverEntries.size, existingRules.count { it.origin == "SERVER" }) +
                        effectiveSuspiciousSenders.size + effectiveSuspiciousPrefixes.size,
                    updatedFromServerCount = updatedFromServer
                )
            )
        }
    }

    // New Preferences Delegations (#2, #3, #4, #5, #7, #30, #36, #45, #50)
    suspend fun setWhiteQuarantineBulkEnabled(enabled: Boolean) {
        prefsRepo.setWhiteQuarantineBulkEnabled(enabled)
        reclassifyAllOffline()
    }

    suspend fun setOtpAutoExpireConfig(hours: Int, action: OtpExpireAction) {
        prefsRepo.setOtpAutoExpireConfig(hours, action)
        if (hours > 0) {
            runExpiredOtpCleanup(hours, action)
        }
    }

    suspend fun setAutoCopyOtpOnReceive(enabled: Boolean) = prefsRepo.setAutoCopyOtpOnReceive(enabled)

    suspend fun setFloatingOtpOverlayEnabled(enabled: Boolean) = prefsRepo.setFloatingOtpOverlayEnabled(enabled)

    suspend fun setAlwaysShowOtpNotifications(enabled: Boolean) = prefsRepo.setAlwaysShowOtpNotifications(enabled)

    suspend fun resetOnDeviceLearning() {
        prefsRepo.resetOnDeviceLearning()
        reclassifyAllOffline()
    }

    suspend fun setCommunityBlocklistUrl(url: String) = prefsRepo.setCommunityBlocklistUrl(url)

    suspend fun setAutoResponderConfig(enabled: Boolean, message: String) =
        prefsRepo.setAutoResponderConfig(enabled, message)

    suspend fun setSenderNotificationPrivacy(normalizedSender: String, mode: SenderPrivacyMode) =
        prefsRepo.setSenderNotificationPrivacy(normalizedSender, mode)

    suspend fun saveDashboardCustomization(tileOrder: List<String>, hiddenTiles: Set<String>) =
        prefsRepo.saveDashboardCustomization(tileOrder, hiddenTiles)

    suspend fun resetDashboardCustomization() = prefsRepo.resetDashboardCustomization()

    fun hasSyncSecuritySnapshot(): Boolean = prefsRepo.hasSyncSecuritySnapshot()

    fun getInitialUserSettingsSync(): UserSettings = prefsRepo.getInitialUserSettingsSync()

    fun isOnboardingCompletedSync(): Boolean = prefsRepo.isOnboardingCompletedSync()

    fun setOnboardingCompletedSync(completed: Boolean) = prefsRepo.setOnboardingCompletedSync(completed)

    suspend fun getTotalMessageCountOnce(): Int = withContext(Dispatchers.IO) { smsDao.getTotalMessageCountOnce() }

    suspend fun getMaxSmsDeviceId(): Long = withContext(Dispatchers.IO) { smsDao.getMaxSmsDeviceId() }

    suspend fun getMaxMmsDeviceId(): Long = withContext(Dispatchers.IO) { smsDao.getMaxMmsDeviceId() }

    suspend fun readDeviceInboxSnapshot(): DeviceInboxSnapshot = deviceSmsReader.readDeviceInboxSnapshot()

    suspend fun readDeviceInboxFingerprint(): String = deviceSmsReader.readDeviceInboxFingerprint()

    fun getLastDeviceInboxFingerprintSync(): String = prefsRepo.getLastDeviceInboxFingerprintSync()

    fun setLastDeviceInboxFingerprintSync(fingerprint: String) =
        prefsRepo.setLastDeviceInboxFingerprintSync(fingerprint)

    fun getLastDeviceInboxContentFingerprintSync(): String =
        prefsRepo.getLastDeviceInboxContentFingerprintSync()

    fun setLastDeviceInboxFingerprintsSync(fullFingerprint: String, contentFingerprint: String) =
        prefsRepo.setLastDeviceInboxFingerprintsSync(fullFingerprint, contentFingerprint)

    suspend fun setOnboardingCompleted(completed: Boolean) = prefsRepo.setOnboardingCompleted(completed)

    suspend fun setPermissionsGuideShownAfterDefaultSms(shown: Boolean) =
        prefsRepo.setPermissionsGuideShownAfterDefaultSms(shown)

    suspend fun setDashboardUnreadTickerEnabled(enabled: Boolean) =
        prefsRepo.setDashboardUnreadTickerEnabled(enabled)

    suspend fun setUnreadTickerIntervalSeconds(seconds: Int) =
        prefsRepo.setUnreadTickerIntervalSeconds(seconds)

    suspend fun setUnreadNotifTickerEnabled(enabled: Boolean) =
        prefsRepo.setUnreadNotifTickerEnabled(enabled)

    suspend fun setUnreadNotifShowContent(showContent: Boolean) =
        prefsRepo.setUnreadNotifShowContent(showContent)

    suspend fun setUnreadNotifOngoing(ongoing: Boolean) =
        prefsRepo.setUnreadNotifOngoing(ongoing)

    suspend fun setUnreadNotifPauseInDnd(pause: Boolean) =
        prefsRepo.setUnreadNotifPauseInDnd(pause)

    suspend fun setUnreadNotifFilterMode(mode: UnreadNotifFilterMode) =
        prefsRepo.setUnreadNotifFilterMode(mode)

    suspend fun setAdAutoDeleteConfig(enabled: Boolean, minutes: Int): Int {
        prefsRepo.setAdAutoDeleteConfig(enabled, minutes)
        return if (enabled && minutes > 0) {
            cleanupOldBlockedAdsByMinutes(minutes)
        } else {
            0
        }
    }
}
