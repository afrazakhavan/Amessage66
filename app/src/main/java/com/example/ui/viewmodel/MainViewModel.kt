package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.activity.result.ActivityResultRegistry
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.billing.AccountSessionUiState
import com.example.billing.AccountSubscriptionCoordinator
import com.example.billing.CloudSpamBankSyncUiState
import com.example.billing.RemoteDialogDto
import com.example.billing.SubscriptionPlanDto
import com.example.data.backup.BackupFileItem
import com.example.data.backup.BackupProgress
import com.example.data.export.ChatExportAppearance
import com.example.data.export.ChatExportFormat
import com.example.data.export.ChatExportManager
import com.example.data.local.AppDatabase
import com.example.data.local.DbStatsSnapshot
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.SenderRuleEntity
import com.example.data.local.SmsEntity
import com.example.data.local.SpamReportEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.domain.classifier.AdvancedRuleEngine
import com.example.domain.classifier.CompoundRuleSpec
import com.example.domain.classifier.CompoundSenderMode
import com.example.domain.classifier.IranianEntityMetadata
import com.example.domain.classifier.PersianTextNormalizer
import com.example.domain.classifier.RuleConflictDetector
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.BackupSelectionOptions
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.FilterStrictness
import com.example.data.model.InboxDateFilter
import com.example.data.model.InboxFilterTab
import com.example.data.model.MoveThreadTarget
import com.example.data.model.NoteTagColor
import com.example.data.model.OtpExpireAction
import com.example.data.model.QuickReplyCategory
import com.example.data.model.QuickReplyItem
import com.example.data.model.RuleConflictItem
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
import com.example.data.remote.GeminiResult
import com.example.data.repository.ReportsAnalyticsData
import com.example.data.repository.SmsRepository
import com.example.security.SecurityLockHelper
import com.example.sms.AdAutoDeleteManager
import com.example.sms.ContactsResolver
import com.example.sms.DefaultSmsHelper
import com.example.sms.DeviceContact
import com.example.sms.DeviceSmsReader
import com.example.sms.OtpFloatingPillManager
import com.example.sms.OtpPillEvent
import com.example.sms.PermissionStatusSnapshot
import com.example.sms.SimCardHelper
import com.example.sms.SimSlotInfo
import com.example.sms.SmsSenderManager
import com.example.sms.SpamBankSyncScheduler
import com.example.sms.UnreadTickerService
import com.example.widget.SepareWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

sealed interface AiKeyTestState {
    data object Idle : AiKeyTestState
    data object Testing : AiKeyTestState
    data class Success(val message: String) : AiKeyTestState
    data class Error(val message: String) : AiKeyTestState
}

sealed interface BackupRestoreUiState {
    data object Idle : BackupRestoreUiState
    data class Running(
        val isExport: Boolean,
        val progress: BackupProgress
    ) : BackupRestoreUiState
    data class NeedsPassword(
        val isVaultFile: Boolean,
        val errorMessageFa: String? = null
    ) : BackupRestoreUiState
    data class Finished(
        val isExport: Boolean,
        val isSuccess: Boolean,
        val titleFa: String,
        val detailFa: String,
        val shareableBackupItem: BackupFileItem? = null
    ) : BackupRestoreUiState
}

sealed interface BulkOperationUiState {
    data object Idle : BulkOperationUiState
    data class Running(
        val titleFa: String,
        val processed: Int,
        val total: Int
    ) : BulkOperationUiState {
        val fraction: Float
            get() = if (total <= 0) 0f else (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val percent: Int
            get() = (fraction * 100).toInt().coerceIn(0, 100)
    }
}

@Immutable
data class DashboardStats(
    val totalMessages: Int = 0,
    val blockedAdsCount: Int = 0,
    val cleanCount: Int = 0,
    val unreadCleanCount: Int = 0,
    val contactsCount: Int = 0,
    val nonContactsCount: Int = 0,
    val bankCount: Int = 0,
    val otpCount: Int = 0,
    val billsCount: Int = 0,
    val serviceCount: Int = 0,
    val outgoingCount: Int = 0,
    val aiClassifiedCount: Int = 0,
    val totalThreadsCount: Int = 0,
    val contactThreadsCount: Int = 0,
    val nonContactThreadsCount: Int = 0,
    val bankThreadsCount: Int = 0,
    val otpThreadsCount: Int = 0,
    val billsThreadsCount: Int = 0,
    val serviceThreadsCount: Int = 0,
    val suspiciousThreadsCount: Int = 0,
    val favoritesCount: Int = 0,
    val unreadContactsCount: Int = 0,
    val unreadNonContactsCount: Int = 0,
    val unreadBankCount: Int = 0,
    val unreadOtpCount: Int = 0,
    val unreadBillsCount: Int = 0,
    val unreadServiceCount: Int = 0,
    val unreadFavoritesCount: Int = 0,
    val scamWarningCount: Int = 0,
    val unreadScamCount: Int = 0,
    val trashCount: Int = 0,
    val trashThreadsCount: Int = 0,
    val totalSpamReportsCount: Int = 0,
    val pendingSpamReportsCount: Int = 0,
    val blockedThreadsCount: Int = 0,
    val archivedThreadsCount: Int = 0,
    val urgentCount: Int = 0,
    val totalThreadsWithAdsCount: Int = 0,
    val unreadWithAdsCount: Int = 0
) {
    val blockPercentage: Int
        get() = if (totalMessages == 0) 0 else ((blockedAdsCount * 100f) / totalMessages).toInt()

    val cleanPercentage: Int
        get() = if (totalMessages == 0) 0 else (100 - blockPercentage)
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val PAGE_SIZE = 30
    }

    private val prefsRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application)
    }

    private val repository: SmsRepository by lazy {
        val db = AppDatabase.getInstance(application)
        SmsRepository(
            smsDao = db.smsDao(),
            deviceSmsReader = DeviceSmsReader(application),
            contactsResolver = ContactsResolver(application),
            smsSenderManager = SmsSenderManager(application),
            prefsRepo = prefsRepository
        )
    }

    private val accountCoordinator: AccountSubscriptionCoordinator by lazy {
        AccountSubscriptionCoordinator(
            context = application,
            scope = viewModelScope,
            prefsRepo = prefsRepository,
            repository = repository,
            onNotify = { msg -> _snackbarEvents.emit(msg) }
        )
    }

    val accountState: StateFlow<AccountSessionUiState>
        get() = accountCoordinator.state

    val cloudSpamBankSyncState: StateFlow<CloudSpamBankSyncUiState>
        get() = accountCoordinator.cloudSpamBankSyncState

    private fun isVipActiveNow(): Boolean = accountState.value.isVipActive

    private fun emitVipLockedMessage(featureFa: String) {
        viewModelScope.launch {
            _vipSnackbarEvents.emit("«$featureFa» مخصوص اشتراک ویژه (VIP) است.")
        }
    }

    fun notifyVipRequired(featureFa: String) {
        emitVipLockedMessage(featureFa)
    }

    private val _hasLoadedSettings = MutableStateFlow(prefsRepository.hasSyncSecuritySnapshot())
    val hasLoadedSettings: StateFlow<Boolean> = _hasLoadedSettings.asStateFlow()

    private val _permissionSnapshot = MutableStateFlow(PermissionStatusSnapshot())
    val permissionSnapshot: StateFlow<PermissionStatusSnapshot> = _permissionSnapshot.asStateFlow()

    private val _availableSims = MutableStateFlow<List<SimSlotInfo>>(emptyList())
    val availableSims: StateFlow<List<SimSlotInfo>> = _availableSims.asStateFlow()

    private val isForegroundCheckRunning = AtomicBoolean(false)
    private val isPermissionPromptInFlight = AtomicBoolean(false)
    private val fullSetupSyncMutex = Mutex()

    fun setPermissionPromptInFlight(inFlight: Boolean) {
        isPermissionPromptInFlight.set(inFlight)
    }

    @Volatile
    private var lastForegroundSyncCheckElapsedMs: Long = 0L

    @Volatile
    private var lastOtpCleanupElapsedMs: Long = 0L

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val syncProgress: StateFlow<Pair<Int, Int>?> = _syncProgress.asStateFlow()

    private val _backupRestoreState = MutableStateFlow<BackupRestoreUiState>(BackupRestoreUiState.Idle)
    val backupRestoreState: StateFlow<BackupRestoreUiState> = _backupRestoreState.asStateFlow()

    private sealed interface PendingEncryptedRestore {
        data class FileRestore(val filePath: String) : PendingEncryptedRestore
        data class UriImport(val uri: Uri) : PendingEncryptedRestore
    }

    private var pendingEncryptedRestore: PendingEncryptedRestore? = null

    private val _managedBackups = MutableStateFlow<List<BackupFileItem>>(emptyList())
    val managedBackups: StateFlow<List<BackupFileItem>> = _managedBackups.asStateFlow()

    private val _selectedBackupPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedBackupPaths: StateFlow<Set<String>> = _selectedBackupPaths.asStateFlow()

    private val _bulkOperationState = MutableStateFlow<BulkOperationUiState>(BulkOperationUiState.Idle)
    val bulkOperationState: StateFlow<BulkOperationUiState> = _bulkOperationState.asStateFlow()

    private val _inboxSearchQuery = MutableStateFlow("")
    val inboxSearchQuery: StateFlow<String> = _inboxSearchQuery.asStateFlow()
    private val _debouncedInboxSearchQuery: StateFlow<String> = _inboxSearchQuery
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _selectedInboxTab = MutableStateFlow(InboxFilterTab.ALL)
    val selectedInboxTab: StateFlow<InboxFilterTab> = _selectedInboxTab.asStateFlow()

    private val _inboxSortOrder = MutableStateFlow(SmsSortOrder.NEWEST)
    val inboxSortOrder: StateFlow<SmsSortOrder> = _inboxSortOrder.asStateFlow()

    private val _inboxDateFilter = MutableStateFlow(InboxDateFilter.ALL)
    val inboxDateFilter: StateFlow<InboxDateFilter> = _inboxDateFilter.asStateFlow()

    private val _inboxOnlyUnread = MutableStateFlow(false)
    val inboxOnlyUnread: StateFlow<Boolean> = _inboxOnlyUnread.asStateFlow()

    private val _inboxOnlyWithNotes = MutableStateFlow(false)
    val inboxOnlyWithNotes: StateFlow<Boolean> = _inboxOnlyWithNotes.asStateFlow()

    private val _inboxLimit = MutableStateFlow(PAGE_SIZE)

    // Preserve exact LazyColumn scroll position per inbox tab across Conversation / Dashboard navigation
    private val _inboxScrollPositions = mutableMapOf<InboxFilterTab, Pair<Int, Int>>()

    private val _blockedSearchQuery = MutableStateFlow("")
    val blockedSearchQuery: StateFlow<String> = _blockedSearchQuery.asStateFlow()
    private val _debouncedBlockedSearchQuery: StateFlow<String> = _blockedSearchQuery
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _blockedLimit = MutableStateFlow(PAGE_SIZE)

    private val _trashSearchQuery = MutableStateFlow("")
    val trashSearchQuery: StateFlow<String> = _trashSearchQuery.asStateFlow()
    private val _debouncedTrashSearchQuery: StateFlow<String> = _trashSearchQuery
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _trashLimit = MutableStateFlow(PAGE_SIZE)

    private val _archiveSearchQuery = MutableStateFlow("")
    val archiveSearchQuery: StateFlow<String> = _archiveSearchQuery.asStateFlow()
    private val _debouncedArchiveSearchQuery: StateFlow<String> = _archiveSearchQuery
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val _archiveLimit = MutableStateFlow(PAGE_SIZE)

    private val _backupSelection = MutableStateFlow(BackupSelectionOptions())
    val backupSelection: StateFlow<BackupSelectionOptions> = _backupSelection.asStateFlow()

    private val _isSyncingCommunityBlocklist = MutableStateFlow(false)
    val isSyncingCommunityBlocklist: StateFlow<Boolean> = _isSyncingCommunityBlocklist.asStateFlow()

    val activeInAppOtpPill: StateFlow<OtpPillEvent?> = OtpFloatingPillManager.activeInAppPill

    // Multi-select state for Threads (ALL / FAVORITES / CONTACTS / NON_CONTACTS)
    private val _selectedThreadKeys = MutableStateFlow<Set<String>>(emptySet())
    val selectedThreadKeys: StateFlow<Set<String>> = _selectedThreadKeys.asStateFlow()

    // Multi-select state for individual Category / Suspicious messages
    private val _selectedCategoryMsgIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedCategoryMsgIds: StateFlow<Set<String>> = _selectedCategoryMsgIds.asStateFlow()

    // Multi-select state for Blocked Ads (both grouped senders and individual sender messages)
    private val _selectedBlockedThreadSenders = MutableStateFlow<Set<String>>(emptySet())
    val selectedBlockedThreadSenders: StateFlow<Set<String>> = _selectedBlockedThreadSenders.asStateFlow()

    private val _selectedBlockedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedBlockedIds: StateFlow<Set<String>> = _selectedBlockedIds.asStateFlow()

    private val _activeBlockedSender = MutableStateFlow<String?>(null)
    val activeBlockedSender: StateFlow<String?> = _activeBlockedSender.asStateFlow()

    // Multi-select state for Trash (both grouped senders and individual sender messages)
    private val _selectedTrashThreadSenders = MutableStateFlow<Set<String>>(emptySet())
    val selectedTrashThreadSenders: StateFlow<Set<String>> = _selectedTrashThreadSenders.asStateFlow()

    private val _selectedTrashIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedTrashIds: StateFlow<Set<String>> = _selectedTrashIds.asStateFlow()

    private val _activeTrashSender = MutableStateFlow<String?>(null)
    val activeTrashSender: StateFlow<String?> = _activeTrashSender.asStateFlow()

    // Active conversation thread & draft preservation
    private val _activeThreadSender = MutableStateFlow<String?>(null)
    val activeThreadSender: StateFlow<String?> = _activeThreadSender.asStateFlow()

    private val _targetScrollMessageId = MutableStateFlow<String?>(null)
    val targetScrollMessageId: StateFlow<String?> = _targetScrollMessageId.asStateFlow()

    private val _unreadAnchorMessageId = MutableStateFlow<String?>(null)
    val unreadAnchorMessageId: StateFlow<String?> = _unreadAnchorMessageId.asStateFlow()

    private val _unreadAnchorResolved = MutableStateFlow(true)
    val unreadAnchorResolved: StateFlow<Boolean> = _unreadAnchorResolved.asStateFlow()

    private var capturingUnreadAnchorForSender: String? = null

    private val _reportsRefreshTick = MutableStateFlow(0)

    private val _draftReplies = MutableStateFlow<Map<String, String>>(emptyMap())
    val draftReplies: StateFlow<Map<String, String>> = _draftReplies.asStateFlow()

    private val _isSendingSms = MutableStateFlow(false)
    val isSendingSms: StateFlow<Boolean> = _isSendingSms.asStateFlow()

    private val _deviceContacts = MutableStateFlow<List<DeviceContact>>(emptyList())
    val deviceContacts: StateFlow<List<DeviceContact>> = _deviceContacts.asStateFlow()

    private val _selectedDetailSms = MutableStateFlow<SmsEntity?>(null)
    val selectedDetailSms: StateFlow<SmsEntity?> = _selectedDetailSms.asStateFlow()

    private val _isSingleAiLoading = MutableStateFlow(false)
    val isSingleAiLoading: StateFlow<Boolean> = _isSingleAiLoading.asStateFlow()

    private val _aiKeyTestState = MutableStateFlow<AiKeyTestState>(AiKeyTestState.Idle)
    val aiKeyTestState: StateFlow<AiKeyTestState> = _aiKeyTestState.asStateFlow()

    private val _isSyncingSpamReports = MutableStateFlow(false)
    val isSyncingSpamReports: StateFlow<Boolean> = _isSyncingSpamReports.asStateFlow()

    // App Lock security gate
    private val _isUnlockedThisSession = MutableStateFlow(false)
    val isUnlockedThisSession: StateFlow<Boolean> = _isUnlockedThisSession.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _vipSnackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val vipSnackbarEvents = _vipSnackbarEvents.asSharedFlow()

    private val _shareBackupEvents = MutableSharedFlow<BackupFileItem>()
    val shareBackupEvents = _shareBackupEvents.asSharedFlow()

    private val _optimisticThemeMode = MutableStateFlow<ThemeMode?>(null)

    val settings: StateFlow<UserSettings> = combine(
        prefsRepository.settingsFlow,
        _optimisticThemeMode
    ) { persisted, optimistic ->
        if (optimistic != null && optimistic != persisted.themeMode) {
            persisted.copy(themeMode = optimistic)
        } else {
            persisted
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = prefsRepository.getInitialUserSettingsSync()
    )

    val senderSimPrefs: StateFlow<Map<String, Int>> = repository.senderSimPrefs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = emptyMap()
    )

    val rules: StateFlow<List<SenderRuleEntity>> = repository.rules.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = emptyList()
    )

    val recentSpamReports: StateFlow<List<SpamReportEntity>> = repository.recentSpamReports.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(15_000L),
        initialValue = emptyList()
    )

    val pendingScheduledSms: StateFlow<List<ScheduledSmsEntity>> = repository.pendingScheduledSms.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = emptyList()
    )

    val allScheduledSms: StateFlow<List<ScheduledSmsEntity>> = repository.allScheduledSms.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(15_000L),
        initialValue = emptyList()
    )

    val favoriteSenderKeys: StateFlow<Set<String>> = repository.favoriteSenderKeys
        .map { it.toSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = emptySet()
        )

    val stats: StateFlow<DashboardStats> = combine(
        repository.statsSnapshot,
        repository.totalSpamReportsCount,
        repository.pendingSpamReportsCount
    ) { snap: DbStatsSnapshot, totalReports: Int, pendingReports: Int ->
        DashboardStats(
            totalMessages = snap.totalMessages,
            blockedAdsCount = snap.blockedAdsCount,
            cleanCount = snap.cleanCount,
            unreadCleanCount = snap.unreadCleanCount,
            contactsCount = snap.contactsMessagesCount,
            nonContactsCount = snap.nonContactsMessagesCount,
            bankCount = snap.bankCount,
            otpCount = snap.otpCount,
            billsCount = snap.billsCount,
            serviceCount = snap.serviceCount,
            outgoingCount = snap.outgoingCount,
            aiClassifiedCount = snap.aiClassifiedCount,
            totalThreadsCount = snap.totalThreadsCount,
            contactThreadsCount = snap.contactThreadsCount,
            nonContactThreadsCount = snap.nonContactThreadsCount,
            bankThreadsCount = snap.bankThreadsCount,
            otpThreadsCount = snap.otpThreadsCount,
            billsThreadsCount = snap.billsThreadsCount,
            serviceThreadsCount = snap.serviceThreadsCount,
            suspiciousThreadsCount = snap.suspiciousThreadsCount,
            favoritesCount = snap.favoritesCount,
            unreadContactsCount = snap.unreadContactsCount,
            unreadNonContactsCount = snap.unreadNonContactsCount,
            unreadBankCount = snap.unreadBankCount,
            unreadOtpCount = snap.unreadOtpCount,
            unreadBillsCount = snap.unreadBillsCount,
            unreadServiceCount = snap.unreadServiceCount,
            unreadFavoritesCount = snap.unreadFavoritesCount,
            scamWarningCount = snap.scamWarningCount,
            unreadScamCount = snap.unreadScamCount,
            trashCount = snap.trashCount,
            trashThreadsCount = snap.trashThreadsCount,
            totalSpamReportsCount = totalReports,
            pendingSpamReportsCount = pendingReports,
            blockedThreadsCount = snap.blockedThreadsCount,
            archivedThreadsCount = snap.archivedThreadsCount,
            urgentCount = snap.urgentCount,
            totalThreadsWithAdsCount = snap.totalThreadsWithAdsCount,
            unreadWithAdsCount = snap.unreadWithAdsCount
        )
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = DashboardStats()
        )

    val reportsAnalytics: StateFlow<ReportsAnalyticsData> = combine(
        stats,
        _reportsRefreshTick
    ) { _, tick -> tick }
        .debounce(150L)
        .flatMapLatest {
            flow {
                emit(repository.loadReportsAnalytics())
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(15_000L),
            initialValue = ReportsAnalyticsData()
        )

    fun refreshReportsAnalytics() {
        _reportsRefreshTick.value += 1
    }

    private data class InboxQueryParams(
        val tab: InboxFilterTab,
        val query: String,
        val sort: SmsSortOrder,
        val dateFilter: InboxDateFilter,
        val onlyUnread: Boolean,
        val onlyWithNotes: Boolean,
        val limit: Int,
        val isVipActive: Boolean
    )

    // Grouped thread summaries across ALL 9 Inbox tabs (every sender/shortcode shown once)
    val inboxThreads: StateFlow<List<SmsThreadSummary>> = combine<Any, InboxQueryParams>(
        _selectedInboxTab,
        _debouncedInboxSearchQuery,
        _inboxSortOrder,
        _inboxDateFilter,
        _inboxOnlyUnread,
        _inboxOnlyWithNotes,
        _inboxLimit,
        accountState.map { it.isVipActive }.distinctUntilChanged()
    ) { values ->
        InboxQueryParams(
            tab = values[0] as InboxFilterTab,
            query = values[1] as String,
            sort = values[2] as SmsSortOrder,
            dateFilter = values[3] as InboxDateFilter,
            onlyUnread = values[4] as Boolean,
            onlyWithNotes = values[5] as Boolean,
            limit = values[6] as Int,
            isVipActive = values[7] as Boolean
        )
    }
        .flatMapLatest { params ->
            when (params.tab) {
                InboxFilterTab.ALL -> repository.observeThreadSummariesPaged(
                    onlyContacts = -1,
                    onlyFavorites = false,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit,
                    includeAds = !params.isVipActive
                )
                InboxFilterTab.FAVORITES -> repository.observeThreadSummariesPaged(
                    onlyContacts = -1,
                    onlyFavorites = true,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.CONTACTS -> repository.observeThreadSummariesPaged(
                    onlyContacts = 1,
                    onlyFavorites = false,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.NON_CONTACTS -> repository.observeThreadSummariesPaged(
                    onlyContacts = 0,
                    onlyFavorites = false,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.BANK_IMPORTANT -> repository.observeCategoryThreadSummariesPaged(
                    category = SmsCategory.BANK_IMPORTANT,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.OTP_SECURITY -> repository.observeCategoryThreadSummariesPaged(
                    category = SmsCategory.OTP_SECURITY,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.BILLS -> repository.observeCategoryThreadSummariesPaged(
                    category = SmsCategory.BILLS,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.SERVICE_BILL -> repository.observeCategoryThreadSummariesPaged(
                    category = SmsCategory.SERVICE_BILL,
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
                InboxFilterTab.SUSPICIOUS -> repository.observeSuspiciousThreadSummariesPaged(
                    dateFilter = params.dateFilter,
                    onlyUnread = params.onlyUnread,
                    onlyWithNotes = params.onlyWithNotes,
                    query = params.query,
                    sortOrder = params.sort,
                    limit = params.limit
                )
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = emptyList()
        )

    // Kept empty because all Inbox tabs now group by sender/shortcode in inboxThreads
    val categoryMessages: StateFlow<List<SmsEntity>> = flowOf(emptyList<SmsEntity>())
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = emptyList()
        )

    val urgentHighlightMessages: StateFlow<List<SmsEntity>> = repository.observeTopUrgentMessages(limit = 12)
        .map { items ->
            items.distinctBy { it.normalizedSender }.take(5)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = emptyList()
        )

    val hasMoreInbox: StateFlow<Boolean> = combine(
        _selectedInboxTab,
        _debouncedInboxSearchQuery,
        _inboxSortOrder,
        _inboxDateFilter,
        _inboxOnlyUnread,
        _inboxOnlyWithNotes,
        _inboxLimit,
        inboxThreads,
        stats,
        accountState.map { it.isVipActive }.distinctUntilChanged()
    ) { values ->
        val tab = values[0] as InboxFilterTab
        val query = values[1] as String
        val sort = values[2] as SmsSortOrder
        val dateFilter = values[3] as InboxDateFilter
        val onlyUnread = values[4] as Boolean
        val onlyWithNotes = values[5] as Boolean
        val limit = values[6] as Int
        @Suppress("UNCHECKED_CAST")
        val threads = values[7] as List<SmsThreadSummary>
        val s = values[8] as DashboardStats
        val isVipActive = values[9] as Boolean

        val loadedCount = threads.size
        val hasAdvancedFilter = query.isNotBlank() ||
            dateFilter != InboxDateFilter.ALL ||
            onlyUnread ||
            onlyWithNotes ||
            sort == SmsSortOrder.THIS_WEEK ||
            sort == SmsSortOrder.THIS_MONTH
        if (hasAdvancedFilter) {
            loadedCount >= limit
        } else {
            val totalForTab = when (tab) {
                InboxFilterTab.ALL -> if (isVipActive) s.totalThreadsCount else s.totalThreadsWithAdsCount
                InboxFilterTab.FAVORITES -> s.favoritesCount
                InboxFilterTab.CONTACTS -> s.contactThreadsCount
                InboxFilterTab.NON_CONTACTS -> s.nonContactThreadsCount
                InboxFilterTab.BANK_IMPORTANT -> s.bankThreadsCount
                InboxFilterTab.OTP_SECURITY -> s.otpThreadsCount
                InboxFilterTab.BILLS -> s.billsThreadsCount
                InboxFilterTab.SERVICE_BILL -> s.serviceThreadsCount
                InboxFilterTab.SUSPICIOUS -> s.suspiciousThreadsCount
            }
            loadedCount < totalForTab
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = false
    )

    val blockedThreads: StateFlow<List<SmsThreadSummary>> = combine(
        _debouncedBlockedSearchQuery,
        _blockedLimit
    ) { query, limit -> query to limit }
        .flatMapLatest { (query, limit) ->
            repository.observeBlockedThreadSummariesPaged(query, limit)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = emptyList()
        )

    val blockedAds: StateFlow<List<SmsEntity>> = combine(
        _debouncedBlockedSearchQuery,
        _blockedLimit
    ) { query, limit -> query to limit }
        .flatMapLatest { (query, limit) ->
            repository.observeBlockedAdsPaged(query, limit)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(15_000L),
            initialValue = emptyList()
        )

    val hasMoreBlocked: StateFlow<Boolean> = combine(
        _debouncedBlockedSearchQuery,
        _blockedLimit,
        blockedThreads,
        stats
    ) { query, limit, loaded, s ->
        if (query.isNotBlank()) loaded.size >= limit
        else loaded.size < s.blockedThreadsCount
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(60_000L),
        initialValue = false
    )

    val trashThreads: StateFlow<List<SmsThreadSummary>> = combine(
        _debouncedTrashSearchQuery,
        _trashLimit
    ) { query, limit -> query to limit }
        .flatMapLatest { (query, limit) ->
            repository.observeTrashThreadSummariesPaged(query, limit)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(15_000L),
            initialValue = emptyList()
        )

    val trashMessages: StateFlow<List<SmsEntity>> = combine(
        _debouncedTrashSearchQuery,
        _trashLimit
    ) { query, limit -> query to limit }
        .flatMapLatest { (query, limit) ->
            repository.observeTrashMessagesPaged(query, limit)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(15_000L),
            initialValue = emptyList()
        )

    val hasMoreTrash: StateFlow<Boolean> = combine(
        _debouncedTrashSearchQuery,
        _trashLimit,
        trashThreads,
        stats
    ) { query, limit, loaded, s ->
        if (query.isNotBlank()) loaded.size >= limit
        else loaded.size < s.trashThreadsCount
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(15_000L),
        initialValue = false
    )

    val unreadInboxMessages: StateFlow<List<SmsEntity>> = repository.observeUnreadInboxMessages(50)
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(60_000L),
            initialValue = emptyList()
        )

    val archivedThreads: StateFlow<List<SmsThreadSummary>> = combine(
        _debouncedArchiveSearchQuery,
        _archiveLimit
    ) { query, limit -> query to limit }
        .flatMapLatest { (query, limit) ->
            repository.observeArchivedThreadSummariesPaged(query, limit)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(15_000L),
            initialValue = emptyList()
        )

    val hasMoreArchived: StateFlow<Boolean> = combine(
        _debouncedArchiveSearchQuery,
        _archiveLimit,
        archivedThreads,
        stats
    ) { query, limit, loaded, s ->
        if (query.isNotBlank()) loaded.size >= limit
        else loaded.size < s.archivedThreadsCount
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(15_000L),
        initialValue = false
    )

    val ruleConflicts: StateFlow<List<RuleConflictItem>> = rules
        .map { RuleConflictDetector.detectConflicts(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val currentSettings = repository.settings.first()
            // رابط کاربری در اولین فریم آزاد می‌شود تا برنامه بلافاصله باز شود؛
            // بررسی مجوزها و سیم‌کارت‌ها پس از آن و در همین کوروتین ادامه می‌یابد.
            if (currentSettings.onboardingCompleted) {
                repository.setOnboardingCompletedSync(true)
            }
            _hasLoadedSettings.value = true

            val snap = DefaultSmsHelper.getPermissionSnapshot(getApplication())
            _permissionSnapshot.value = snap
            _availableSims.value = SimCardHelper.getAvailableSims(getApplication())
            if (!snap.isFullyConfigured && currentSettings.defaultActiveBannerDismissed) {
                repository.setDefaultActiveBannerDismissed(false)
            }
            fullSetupSyncMutex.withLock {
                val latestSettings = repository.settings.first()
                runSetupPreStepSafely { repository.ensureQuickRepliesCatalogUpgraded() }
                val seededDefaults = runSetupPreStepSafely { repository.ensureDefaultAntiSpamRulesSeeded() } ?: false
                val guestGateReady = accountCoordinator.hasCompletedInitialGuestGate(latestSettings, snap)
                val shouldSyncCloudBankNow = guestGateReady && latestSettings.lastPeriodicSpamSyncAt == 0L
                val willScanDeviceInbox = if (!snap.isDefaultSmsApp) {
                    if (latestSettings.defaultAppInitialSyncDone) {
                        repository.setDefaultAppInitialSyncDone(false)
                    }
                    if (snap.hasReadSms) {
                        val dbCount = repository.getTotalMessageCountOnce()
                        val snapshot = repository.readDeviceInboxSnapshot()
                        val lastContentFp = repository.getLastDeviceInboxContentFingerprintSync()
                        val lastFullFp = repository.getLastDeviceInboxFingerprintSync()
                        val maxSmsId = repository.getMaxSmsDeviceId()
                        val maxMmsId = repository.getMaxMmsDeviceId()
                        val needsSync = dbCount == 0 ||
                            lastContentFp.isBlank() ||
                            snapshot.contentFingerprint != lastContentFp ||
                            snapshot.latestSmsId > maxSmsId ||
                            (snapshot.mmsCount > 0 && snapshot.latestMmsId > maxMmsId)
                        if (!needsSync && snapshot.fullFingerprint != lastFullFp) {
                            repository.syncUnreadStatusFromDevice()
                            repository.setLastDeviceInboxFingerprintsSync(
                                fullFingerprint = snapshot.fullFingerprint,
                                contentFingerprint = snapshot.contentFingerprint
                            )
                        }
                        needsSync
                    } else {
                        false
                    }
                } else {
                    !latestSettings.defaultAppInitialSyncDone && snap.hasReadSms
                }

                if (guestGateReady) {
                    runSetupPreStepSafely {
                        accountCoordinator.bootstrapAndSync(
                            force = false,
                            syncSpamBankIfNeeded = !shouldSyncCloudBankNow && !willScanDeviceInbox
                        )
                    }
                    if (shouldSyncCloudBankNow) {
                        runSetupPreStepSafely {
                            accountCoordinator.syncCloudSpamBankSuspend(
                                showUiProgress = false,
                                emitNotificationToast = false,
                                reclassifyAfterSync = !willScanDeviceInbox
                            )
                        }
                    }
                }

                if (willScanDeviceInbox) {
                    syncDeviceInboxInternal(
                        silent = true,
                        markDefaultSyncDoneOnSuccess = snap.isDefaultSmsApp,
                        forceReclassifyExisting = snap.isDefaultSmsApp ||
                            seededDefaults ||
                            latestSettings.lastClassifierVersion < SmsRepository.CURRENT_CLASSIFIER_VERSION
                    )
                } else {
                    val reclassifiedForVersion = repository.ensureClassifierUpToDate()
                    if (seededDefaults && !reclassifiedForVersion) {
                        repository.reclassifyAllOffline()
                    }
                }
            }
            repository.reschedulePendingAlarms(getApplication())
            if (currentSettings.otpAutoExpireHours > 0) {
                repository.runExpiredOtpCleanup(currentSettings.otpAutoExpireHours, currentSettings.otpExpireAction)
                lastOtpCleanupElapsedMs = SystemClock.elapsedRealtime()
            }
            refreshManagedBackups()
            if (currentSettings.onboardingCompleted && snap.hasSimReadPermissions) {
                runSetupPreStepSafely { accountCoordinator.registerGuestFromSimAfterPermissionsIfNeeded() }
            }
            if (snap.hasReadContacts && _deviceContacts.value.isEmpty()) {
                delay(600L)
                if (_deviceContacts.value.isEmpty()) {
                    loadContacts()
                }
            }
        }
        viewModelScope.launch {
            accountCoordinator.state
                .map { it.isVipActive }
                .distinctUntilChanged()
                .collect { vip ->
                    if (!vip) {
                        UnreadTickerService.stop(getApplication())
                    } else if (settings.value.unreadNotifTickerEnabled) {
                        UnreadTickerService.ensureRunningOrFallback(getApplication())
                    }
                }
        }
    }

    fun observeThreadMessages(normalizedSender: String): Flow<List<SmsEntity>> =
        repository.observeThreadMessages(normalizedSender)

    fun observePendingScheduledForSender(normalizedSender: String): Flow<List<ScheduledSmsEntity>> =
        repository.observePendingScheduledForSender(normalizedSender)

    fun observeBlockedThreadMessages(normalizedSender: String, query: String = ""): Flow<List<SmsEntity>> =
        repository.observeBlockedThreadMessages(normalizedSender, query)

    fun observeTrashThreadMessages(normalizedSender: String, query: String = ""): Flow<List<SmsEntity>> =
        repository.observeTrashThreadMessages(normalizedSender, query)

    fun dismissDefaultActiveBanner() {
        viewModelScope.launch {
            repository.setDefaultActiveBannerDismissed(true)
        }
    }

    fun onAppForegrounded() {
        if (isPermissionPromptInFlight.get()) return
        if (!isForegroundCheckRunning.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (isPermissionPromptInFlight.get()) return@launch
                val snap = DefaultSmsHelper.getPermissionSnapshot(getApplication())
                val prevDefault = _permissionSnapshot.value.isDefaultSmsApp
                _permissionSnapshot.value = snap

                val currentSettingsForSync = repository.settings.first()
                if (currentSettingsForSync.onboardingCompleted && snap.hasSimReadPermissions) {
                    accountCoordinator.registerGuestFromSimAfterPermissionsIfNeeded()
                }

                val transitionedToDefault = !prevDefault && snap.isDefaultSmsApp
                val willRunSetupSync = snap.hasReadSms && (
                    currentSettingsForSync.lastPeriodicSpamSyncAt == 0L ||
                        (snap.isDefaultSmsApp && (transitionedToDefault || !currentSettingsForSync.defaultAppInitialSyncDone))
                    )
                if (accountCoordinator.hasCompletedInitialGuestGate(currentSettingsForSync, snap)) {
                    accountCoordinator.bootstrapAndSync(
                        force = false,
                        syncSpamBankIfNeeded = !willRunSetupSync
                    )
                }

                val nowElapsed = SystemClock.elapsedRealtime()
                if (!transitionedToDefault &&
                    lastForegroundSyncCheckElapsedMs > 0L &&
                    (nowElapsed - lastForegroundSyncCheckElapsedMs) < 90_000L
                ) {
                    return@launch
                }
                lastForegroundSyncCheckElapsedMs = nowElapsed

                if (_availableSims.value.isEmpty() || transitionedToDefault) {
                    _availableSims.value = SimCardHelper.getAvailableSims(
                        context = getApplication(),
                        forceRefresh = transitionedToDefault
                    )
                }
                if (snap.hasReadContacts && _deviceContacts.value.isEmpty()) {
                    loadContacts()
                }
                val currentSettings = repository.settings.first()
                if (!snap.isFullyConfigured && currentSettings.defaultActiveBannerDismissed) {
                    repository.setDefaultActiveBannerDismissed(false)
                }
                if (!snap.isDefaultSmsApp) {
                    if (currentSettings.defaultAppInitialSyncDone) {
                        repository.setDefaultAppInitialSyncDone(false)
                    }
                    if (snap.hasReadSms && !_isSyncing.value) {
                        fullSetupSyncMutex.withLock {
                            val latestSettings = repository.settings.first()
                            val dbCount = repository.getTotalMessageCountOnce()
                            val snapshot = repository.readDeviceInboxSnapshot()
                            val lastContentFp = repository.getLastDeviceInboxContentFingerprintSync()
                            val lastFullFp = repository.getLastDeviceInboxFingerprintSync()
                            val maxSmsId = repository.getMaxSmsDeviceId()
                            val maxMmsId = repository.getMaxMmsDeviceId()
                            val needsSync = dbCount == 0 ||
                                lastContentFp.isBlank() ||
                                snapshot.contentFingerprint != lastContentFp ||
                                snapshot.latestSmsId > maxSmsId ||
                                (snapshot.mmsCount > 0 && snapshot.latestMmsId > maxMmsId)
                            if (needsSync) {
                                runSetupPreStepSafely { repository.ensureDefaultAntiSpamRulesSeeded() }
                                val needCloudFirst = latestSettings.lastPeriodicSpamSyncAt == 0L
                                if (needCloudFirst) {
                                    runSetupPreStepSafely {
                                        accountCoordinator.syncCloudSpamBankSuspend(
                                            showUiProgress = false,
                                            emitNotificationToast = false,
                                            reclassifyAfterSync = false
                                        )
                                    }
                                }
                                syncDeviceInboxInternal(
                                    silent = true,
                                    forceReclassifyExisting = needCloudFirst
                                )
                            } else if (snapshot.fullFingerprint != lastFullFp) {
                                repository.syncUnreadStatusFromDevice()
                                repository.setLastDeviceInboxFingerprintsSync(
                                    fullFingerprint = snapshot.fullFingerprint,
                                    contentFingerprint = snapshot.contentFingerprint
                                )
                            }
                        }
                    }
                } else if ((transitionedToDefault || !currentSettings.defaultAppInitialSyncDone) && snap.hasReadSms && !_isSyncing.value) {
                    fullSetupSyncMutex.withLock {
                        val latestSettings = repository.settings.first()
                        if (!latestSettings.defaultAppInitialSyncDone || transitionedToDefault) {
                            runSetupPreStepSafely { repository.ensureDefaultAntiSpamRulesSeeded() }
                            runSetupPreStepSafely {
                                accountCoordinator.bootstrapAndSync(
                                    force = true,
                                    syncSpamBankIfNeeded = false
                                )
                            }
                            runSetupPreStepSafely {
                                accountCoordinator.syncCloudSpamBankSuspend(
                                    showUiProgress = transitionedToDefault,
                                    emitNotificationToast = false,
                                    reclassifyAfterSync = false
                                )
                            }
                            syncDeviceInboxInternal(
                                silent = true,
                                markDefaultSyncDoneOnSuccess = true,
                                forceReclassifyExisting = true
                            )
                        }
                    }
                }
                if (currentSettings.otpAutoExpireHours > 0 &&
                    (nowElapsed - lastOtpCleanupElapsedMs) >= 15L * 60_000L
                ) {
                    repository.runExpiredOtpCleanup(currentSettings.otpAutoExpireHours, currentSettings.otpExpireAction)
                    lastOtpCleanupElapsedMs = nowElapsed
                }
                if (accountCoordinator.hasCompletedInitialGuestGate(currentSettings, snap)) {
                    scheduleBackgroundAdSenderSync()
                }
            } finally {
                isForegroundCheckRunning.set(false)
            }
        }
    }

    private fun scheduleBackgroundAdSenderSync() {
        viewModelScope.launch(Dispatchers.IO) {
            val s = repository.settings.first()
            if (!s.spamBankAutoSyncEnabled) {
                runCatching { SpamBankSyncScheduler.cancelSync(getApplication()) }
                return@launch
            }
            if (SpamBankSyncScheduler.isDueForSync(s.lastPeriodicSpamSyncAt, s.spamSyncIntervalHours)) {
                runCatching { SpamBankSyncScheduler.enqueueImmediateBackgroundSync(getApplication()) }
            } else {
                SpamBankSyncScheduler.scheduleNextSync(
                    context = getApplication(),
                    intervalHours = s.spamSyncIntervalHours,
                    lastSyncAtMs = s.lastPeriodicSpamSyncAt
                )
            }
        }
    }

    fun refreshPermissionSnapshotOnly() {
        val snap = DefaultSmsHelper.getPermissionSnapshot(getApplication())
        _permissionSnapshot.value = snap
        lastForegroundSyncCheckElapsedMs = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            _availableSims.value = SimCardHelper.getAvailableSims(getApplication(), forceRefresh = true)
            if (snap.hasReadContacts) {
                loadContacts()
            }
            val currentSettings = repository.settings.first()
            if (!snap.isFullyConfigured && currentSettings.defaultActiveBannerDismissed) {
                repository.setDefaultActiveBannerDismissed(false)
            }
            if (currentSettings.onboardingCompleted && snap.hasSimReadPermissions) {
                accountCoordinator.registerGuestFromSimAfterPermissionsIfNeeded()
            }
        }
    }

    private suspend inline fun <T> runSetupPreStepSafely(block: suspend () -> T): T? {
        return try {
            block()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
    }

    fun refreshPermissionsAndSync(
        showToast: Boolean = false,
        forceSync: Boolean = false,
        includeCloudBank: Boolean = false
    ) {
        val prevSnap = _permissionSnapshot.value
        val prevDefault = prevSnap.isDefaultSmsApp
        val prevHasReadSms = prevSnap.hasReadSms
        val initialSnap = DefaultSmsHelper.getPermissionSnapshot(getApplication())
        _permissionSnapshot.value = initialSnap
        lastForegroundSyncCheckElapsedMs = SystemClock.elapsedRealtime()

        viewModelScope.launch(Dispatchers.IO) {
            _availableSims.value = SimCardHelper.getAvailableSims(getApplication(), forceRefresh = true)
            if (initialSnap.hasReadContacts) {
                loadContacts()
            }
            fullSetupSyncMutex.withLock {
                val snap = DefaultSmsHelper.getPermissionSnapshot(getApplication())
                _permissionSnapshot.value = snap
                runSetupPreStepSafely { repository.ensureQuickRepliesCatalogUpgraded() }
                runSetupPreStepSafely { repository.ensureDefaultAntiSpamRulesSeeded() }
                val currentSettings = repository.settings.first()
                if (!snap.isFullyConfigured && currentSettings.defaultActiveBannerDismissed) {
                    repository.setDefaultActiveBannerDismissed(false)
                }
                if (currentSettings.onboardingCompleted && snap.hasSimReadPermissions) {
                    runSetupPreStepSafely { accountCoordinator.registerGuestFromSimAfterPermissionsIfNeeded() }
                }

                val transitionedToDefault = !prevDefault && snap.isDefaultSmsApp
                val transitionedToReadSms = !prevHasReadSms && snap.hasReadSms
                val needsFullSetupSync = includeCloudBank ||
                    forceSync ||
                    transitionedToDefault ||
                    transitionedToReadSms ||
                    (snap.hasReadSms && (!currentSettings.defaultAppInitialSyncDone || currentSettings.lastPeriodicSpamSyncAt == 0L || currentSettings.lastSyncTimestamp == 0L))

                if (needsFullSetupSync) {
                    runSetupPreStepSafely {
                        accountCoordinator.bootstrapAndSync(
                            force = true,
                            syncSpamBankIfNeeded = false
                        )
                    }
                    runSetupPreStepSafely {
                        accountCoordinator.syncCloudSpamBankSuspend(
                            showUiProgress = true,
                            emitNotificationToast = showToast && !snap.hasReadSms,
                            reclassifyAfterSync = !snap.hasReadSms
                        )
                    }
                    if (snap.hasReadSms) {
                        if (!snap.isDefaultSmsApp && currentSettings.defaultAppInitialSyncDone) {
                            repository.setDefaultAppInitialSyncDone(false)
                        }
                        syncDeviceInboxInternal(
                            silent = !showToast,
                            markDefaultSyncDoneOnSuccess = snap.isDefaultSmsApp,
                            forceReclassifyExisting = true
                        )
                    } else if (!snap.isDefaultSmsApp && currentSettings.defaultAppInitialSyncDone) {
                        repository.setDefaultAppInitialSyncDone(false)
                    }
                } else if (snap.hasReadSms) {
                    if (!snap.isDefaultSmsApp) {
                        if (currentSettings.defaultAppInitialSyncDone) {
                            repository.setDefaultAppInitialSyncDone(false)
                        }
                        syncDeviceInboxInternal(silent = !showToast)
                    } else if (!prevDefault || !currentSettings.defaultAppInitialSyncDone) {
                        syncDeviceInboxInternal(
                            silent = !showToast,
                            markDefaultSyncDoneOnSuccess = true,
                            forceReclassifyExisting = true
                        )
                    }
                }
            }
        }
    }

    fun loadContacts() {
        viewModelScope.launch {
            try {
                _deviceContacts.value = repository.loadDeviceContacts()
            } catch (_: Exception) {
                _deviceContacts.value = emptyList()
            }
        }
    }

    fun syncDeviceInbox(
        silent: Boolean = false,
        markDefaultSyncDoneOnSuccess: Boolean = false,
        forceReclassifyExisting: Boolean = false
    ) {
        viewModelScope.launch {
            syncDeviceInboxInternal(
                silent = silent,
                markDefaultSyncDoneOnSuccess = markDefaultSyncDoneOnSuccess,
                forceReclassifyExisting = forceReclassifyExisting
            )
        }
    }

    private suspend fun syncDeviceInboxInternal(
        silent: Boolean = false,
        markDefaultSyncDoneOnSuccess: Boolean = false,
        forceReclassifyExisting: Boolean = false
    ) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        _syncProgress.value = 0 to 0
        try {
            repository.syncDeviceInbox(
                isVipActive = isVipActiveNow(),
                forceReclassifyExisting = forceReclassifyExisting
            ) { processed, total ->
                _syncProgress.value = processed to total
            }
            if (markDefaultSyncDoneOnSuccess || DefaultSmsHelper.isDefaultSmsApp(getApplication())) {
                repository.setDefaultAppInitialSyncDone(true)
            }
            SepareWidgetProvider.requestUpdate(getApplication())
            scheduleBackgroundAdSenderSync()
        } catch (_: Exception) {
            if (!silent) {
                _snackbarEvents.emit("خطا در همگام‌سازی پیامک‌ها؛ لطفاً دوباره تلاش کنید.")
            }
        } finally {
            _isSyncing.value = false
            _syncProgress.value = null
        }
    }

    fun getInboxScrollPosition(tab: InboxFilterTab): Pair<Int, Int> =
        _inboxScrollPositions[tab] ?: (0 to 0)

    fun saveInboxScrollPosition(tab: InboxFilterTab, index: Int, offset: Int) {
        _inboxScrollPositions[tab] = index.coerceAtLeast(0) to offset.coerceAtLeast(0)
    }

    fun updateInboxSearch(query: String) {
        if (_inboxSearchQuery.value != query) {
            _inboxSearchQuery.value = query
            _inboxLimit.value = PAGE_SIZE
            _inboxScrollPositions[_selectedInboxTab.value] = 0 to 0
        }
    }

    fun selectInboxTab(tab: InboxFilterTab) {
        if (_selectedInboxTab.value != tab) {
            _selectedInboxTab.value = tab
            _inboxLimit.value = PAGE_SIZE
            _selectedThreadKeys.value = emptySet()
            _selectedCategoryMsgIds.value = emptySet()
        }
    }

    fun setInboxSortOrder(order: SmsSortOrder) {
        if (_inboxSortOrder.value != order) {
            _inboxSortOrder.value = order
            _inboxLimit.value = PAGE_SIZE
            _inboxScrollPositions[_selectedInboxTab.value] = 0 to 0
        }
    }

    fun setInboxDateFilter(filter: InboxDateFilter) {
        if (_inboxDateFilter.value != filter) {
            _inboxDateFilter.value = filter
            _inboxLimit.value = PAGE_SIZE
            _inboxScrollPositions[_selectedInboxTab.value] = 0 to 0
        }
    }

    fun toggleInboxOnlyUnread() {
        _inboxOnlyUnread.value = !_inboxOnlyUnread.value
        _inboxLimit.value = PAGE_SIZE
        _inboxScrollPositions[_selectedInboxTab.value] = 0 to 0
    }

    fun toggleInboxOnlyWithNotes() {
        _inboxOnlyWithNotes.value = !_inboxOnlyWithNotes.value
        _inboxLimit.value = PAGE_SIZE
        _inboxScrollPositions[_selectedInboxTab.value] = 0 to 0
    }

    fun clearInboxAdvancedFilters() {
        _inboxDateFilter.value = InboxDateFilter.ALL
        _inboxOnlyUnread.value = false
        _inboxOnlyWithNotes.value = false
        _inboxLimit.value = PAGE_SIZE
        _inboxScrollPositions[_selectedInboxTab.value] = 0 to 0
    }

    fun loadMoreInbox() {
        if (hasMoreInbox.value) {
            _inboxLimit.value += PAGE_SIZE
        }
    }

    fun loadAllForJumpToBottom() {
        _inboxLimit.value = maxOf(_inboxLimit.value, 5000)
    }

    fun updateBlockedSearch(query: String) {
        _blockedSearchQuery.value = query
        _blockedLimit.value = PAGE_SIZE
    }

    fun loadMoreBlocked() {
        if (hasMoreBlocked.value) {
            _blockedLimit.value += PAGE_SIZE
        }
    }

    fun loadAllBlockedForJumpToBottom() {
        _blockedLimit.value = maxOf(_blockedLimit.value, 5000)
    }

    // Trash Management
    fun updateTrashSearch(query: String) {
        _trashSearchQuery.value = query
        _trashLimit.value = PAGE_SIZE
    }

    fun loadMoreTrash() {
        if (hasMoreTrash.value) {
            _trashLimit.value += PAGE_SIZE
        }
    }

    fun openTrashSender(normalizedSender: String) {
        _activeTrashSender.value = normalizedSender
        _selectedTrashIds.value = emptySet()
        _selectedTrashThreadSenders.value = emptySet()
    }

    fun closeTrashSender() {
        _activeTrashSender.value = null
        _selectedTrashIds.value = emptySet()
    }

    fun toggleTrashSenderSelection(normalizedSender: String) {
        val current = _selectedTrashThreadSenders.value.toMutableSet()
        if (!current.add(normalizedSender)) current.remove(normalizedSender)
        _selectedTrashThreadSenders.value = current
    }

    fun selectAllVisibleTrashSenders() {
        viewModelScope.launch {
            val senders = repository.getAllMatchingTrashThreadSenders(_trashSearchQuery.value)
            _selectedTrashThreadSenders.value = senders.toSet()
        }
    }

    fun clearTrashSenderSelection() {
        _selectedTrashThreadSenders.value = emptySet()
    }

    fun restoreSelectedTrashSenders() {
        val senders = _selectedTrashThreadSenders.value.toList()
        if (senders.isEmpty()) return
        viewModelScope.launch {
            try {
                val ids = repository.getTrashIdsForSenders(senders)
                if (ids.isNotEmpty()) {
                    repository.restoreMessagesFromTrash(ids) { processed, total ->
                        reportBulkProgress("در حال بازیابی سرشماره‌های انتخاب‌شده...", processed, total)
                    }
                }
                _selectedTrashThreadSenders.value = emptySet()
                if (_activeTrashSender.value in senders) {
                    _activeTrashSender.value = null
                }
                _snackbarEvents.emit("${senders.size} سرشماره (${ids.size} پیامک) از سطل زباله بازیابی شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun restoreTrashSenderThread(normalizedSender: String) {
        viewModelScope.launch {
            try {
                val ids = repository.getTrashIdsForSenders(listOf(normalizedSender))
                if (ids.isNotEmpty()) {
                    repository.restoreMessagesFromTrash(ids) { processed, total ->
                        reportBulkProgress("در حال بازیابی پیامک‌های این سرشماره...", processed, total)
                    }
                }
                _selectedTrashThreadSenders.value = _selectedTrashThreadSenders.value - normalizedSender
                if (_activeTrashSender.value == normalizedSender) {
                    _activeTrashSender.value = null
                }
                _selectedTrashIds.value = emptySet()
                _snackbarEvents.emit("${ids.size} پیامک از سطل زباله بازیابی شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun permanentlyDeleteSelectedTrashSenders() {
        val senders = _selectedTrashThreadSenders.value.toList()
        if (senders.isEmpty()) return
        viewModelScope.launch {
            try {
                val ids = repository.getTrashIdsForSenders(senders)
                if (ids.isNotEmpty()) {
                    repository.permanentlyDeleteFromTrash(ids) { processed, total ->
                        reportBulkProgress("در حال حذف همیشگی سرشماره‌های انتخاب‌شده...", processed, total)
                    }
                }
                _selectedTrashThreadSenders.value = emptySet()
                if (_activeTrashSender.value in senders) {
                    _activeTrashSender.value = null
                }
                _snackbarEvents.emit("${senders.size} سرشماره (${ids.size} پیامک) برای همیشه حذف شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun permanentlyDeleteTrashSenderThread(normalizedSender: String) {
        viewModelScope.launch {
            try {
                val ids = repository.getTrashIdsForSenders(listOf(normalizedSender))
                if (ids.isNotEmpty()) {
                    repository.permanentlyDeleteFromTrash(ids) { processed, total ->
                        reportBulkProgress("در حال حذف همیشگی پیامک‌های این سرشماره...", processed, total)
                    }
                }
                _selectedTrashThreadSenders.value = _selectedTrashThreadSenders.value - normalizedSender
                if (_activeTrashSender.value == normalizedSender) {
                    _activeTrashSender.value = null
                }
                _selectedTrashIds.value = emptySet()
                _snackbarEvents.emit("${ids.size} پیامک برای همیشه حذف شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun toggleTrashSelection(id: String) {
        val current = _selectedTrashIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _selectedTrashIds.value = current
    }

    private fun reportBulkProgress(titleFa: String, processed: Int, total: Int) {
        if (total > 10) {
            _bulkOperationState.value = BulkOperationUiState.Running(
                titleFa = titleFa,
                processed = processed,
                total = total
            )
        }
    }

    fun selectAllVisibleTrash() {
        val activeSender = _activeTrashSender.value
        viewModelScope.launch {
            val allIds = if (activeSender != null) {
                repository.getAllTrashIdsForSender(activeSender, _trashSearchQuery.value)
            } else {
                repository.getAllMatchingTrashIds(_trashSearchQuery.value)
            }
            _selectedTrashIds.value = allIds.toSet()
        }
    }

    fun clearTrashSelection() {
        _selectedTrashIds.value = emptySet()
    }

    fun restoreFromTrash(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.restoreMessagesFromTrash(ids) { processed, total ->
                    reportBulkProgress("در حال بازیابی پیامک‌ها از سطل زباله...", processed, total)
                }
                _selectedTrashIds.value = emptySet()
                _snackbarEvents.emit("${ids.size} پیامک با موفقیت بازیابی شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun restoreAllTrash() {
        viewModelScope.launch {
            try {
                val count = repository.restoreAllTrash { processed, total ->
                    reportBulkProgress("در حال بازیابی کل سطل زباله...", processed, total)
                }
                _selectedTrashIds.value = emptySet()
                _selectedTrashThreadSenders.value = emptySet()
                _activeTrashSender.value = null
                _snackbarEvents.emit(
                    if (count > 0) "$count پیامک از سطل زباله بازیابی شدند."
                    else "سطل زباله خالی است."
                )
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun permanentlyDeleteTrashIds(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.permanentlyDeleteFromTrash(ids) { processed, total ->
                    reportBulkProgress("در حال حذف همیشگی پیامک‌ها...", processed, total)
                }
                _selectedTrashIds.value = emptySet()
                _snackbarEvents.emit("${ids.size} پیامک برای همیشه حذف شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            try {
                val count = repository.emptyTrash { processed, total ->
                    reportBulkProgress("در حال تخلیه کامل سطل زباله...", processed, total)
                }
                _selectedTrashIds.value = emptySet()
                _selectedTrashThreadSenders.value = emptySet()
                _activeTrashSender.value = null
                _snackbarEvents.emit(
                    if (count > 0) "$count پیامک برای همیشه حذف و سطل زباله تخلیه شد."
                    else "سطل زباله خالی است."
                )
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    // Favorites (Free: capped at MAX_FREE_FAVORITES = 3; VIP: unlimited)
    fun toggleFavoriteSender(normalizedSender: String, senderAddress: String, displayTitle: String) {
        viewModelScope.launch {
            val maxLimit = if (isVipActiveNow()) null else SmsRepository.MAX_FREE_FAVORITES
            val result = repository.toggleFavoriteSenderWithLimit(
                normalizedSender = normalizedSender,
                senderAddress = senderAddress,
                displayTitle = displayTitle,
                maxLimit = maxLimit
            )
            when (result) {
                SmsRepository.FavoriteToggleResult.ADDED ->
                    _snackbarEvents.emit("شماره به علاقه‌مندی‌ها اضافه شد.")
                SmsRepository.FavoriteToggleResult.REMOVED ->
                    _snackbarEvents.emit("از علاقه‌مندی‌ها حذف شد.")
                SmsRepository.FavoriteToggleResult.LIMIT_REACHED ->
                    _snackbarEvents.emit("در نسخه رایگان حداکثر ۳ شماره می‌توانید به علاقه‌مندی‌ها اضافه کنید. برای نامحدود شدن، اشتراک VIP تهیه کنید.")
            }
        }
    }

    // Pinning (Free: max 1; VIP: max 10 per tab + max 10 per chat)
    fun togglePinThread(thread: SmsThreadSummary) {
        viewModelScope.launch {
            val isVip = isVipActiveNow()
            val maxCap = SmsRepository.maxPinnedPerTab(isVip)
            val res = repository.togglePinThreadWithLimit(
                normalizedSender = thread.normalizedSender,
                currentlyPinned = thread.isPinned,
                isVipActive = isVip
            )
            res.onSuccess { pinned ->
                val capText = if (maxCap == 1) "۱" else "۱۰"
                _snackbarEvents.emit(if (pinned) "گفتگو سنجاق شد (حداکثر $capText مورد در تب)." else "سنجاق گفتگو برداشته شد.")
            }.onFailure { err ->
                val msg = err.message ?: "حداکثر ${if (isVip) "۱۰" else "۱"} گفتگو قابل سنجاق است."
                if (!isVip) _vipSnackbarEvents.emit(msg) else _snackbarEvents.emit(msg)
            }
        }
    }

    fun togglePinActiveThread(normalizedSender: String, currentlyPinned: Boolean) {
        viewModelScope.launch {
            val isVip = isVipActiveNow()
            val res = repository.togglePinThreadWithLimit(
                normalizedSender = normalizedSender,
                currentlyPinned = currentlyPinned,
                isVipActive = isVip
            )
            res.onSuccess { pinned ->
                _snackbarEvents.emit(if (pinned) "گفتگو سنجاق شد." else "سنجاق گفتگو برداشته شد.")
            }.onFailure { err ->
                val msg = err.message ?: "حداکثر ${if (isVip) "۱۰" else "۱"} گفتگو قابل سنجاق است."
                if (!isVip) _vipSnackbarEvents.emit(msg) else _snackbarEvents.emit(msg)
            }
        }
    }

    fun togglePinCategoryMessage(sms: SmsEntity) {
        viewModelScope.launch {
            val isVip = isVipActiveNow()
            val res = repository.togglePinMessageWithLimit(
                smsId = sms.id,
                categoryName = sms.categoryName,
                currentlyPinned = sms.isPinned,
                isVipActive = isVip
            )
            res.onSuccess { pinned ->
                _snackbarEvents.emit(if (pinned) "پیامک در بالای تب سنجاق شد." else "سنجاق پیامک برداشته شد.")
            }.onFailure { err ->
                val msg = err.message ?: "حداکثر ${if (isVip) "۱۰" else "۱"} پیامک در این تب قابل سنجاق است."
                if (!isVip) _vipSnackbarEvents.emit(msg) else _snackbarEvents.emit(msg)
            }
        }
    }

    fun toggleChatPinMessage(sms: SmsEntity) {
        viewModelScope.launch {
            val isVip = isVipActiveNow()
            val maxCap = SmsRepository.maxPinnedPerChat(isVip)
            val res = repository.toggleChatPinMessageWithLimit(
                smsId = sms.id,
                normalizedSender = sms.normalizedSender,
                currentlyChatPinned = sms.isChatPinned,
                isVipActive = isVip
            )
            res.onSuccess { pinned ->
                if (_selectedDetailSms.value?.id == sms.id) {
                    _selectedDetailSms.value = sms.copy(isChatPinned = pinned)
                }
                val capText = if (maxCap == 1) "۱" else "۱۰"
                _snackbarEvents.emit(
                    if (pinned) "پیامک در بالای همین گفتگو سنجاق شد (سقف $capText پیام)."
                    else "سنجاق پیامک از گفتگو برداشته شد."
                )
            }.onFailure { err ->
                val msg = err.message ?: "حداکثر ${if (isVip) "۱۰" else "۱"} پیام در هر گفتگو قابل سنجاق است."
                if (!isVip) _vipSnackbarEvents.emit(msg) else _snackbarEvents.emit(msg)
            }
        }
    }

    fun saveMessageNote(sms: SmsEntity, noteText: String?, noteTagColor: NoteTagColor? = sms.noteTagEnum) {
        viewModelScope.launch {
            val saved = repository.saveMessageNote(sms.id, noteText, noteTagColor)
            val cleaned = noteText?.trim()?.take(400)?.takeIf { it.isNotEmpty() }
            if (_selectedDetailSms.value?.id == sms.id) {
                _selectedDetailSms.value = sms.copy(
                    noteText = cleaned,
                    noteTagColor = if (cleaned != null) noteTagColor?.key else null
                )
            }
            _snackbarEvents.emit(if (saved) "یادداشت شخصی برای پیامک ثبت شد." else "یادداشت پیامک حذف شد.")
        }
    }

    // Dual-SIM selection (Global + Per-sender)
    fun setPreferredSimSlot(slot: Int) {
        viewModelScope.launch {
            repository.setPreferredSimSlot(slot)
            val label = SimCardHelper.carrierOrSlotLabel(_availableSims.value, slot)
            _snackbarEvents.emit("سیم‌کارت پیش‌فرض ارسال روی «$label» تنظیم شد.")
        }
    }

    fun setSenderSimSlot(normalizedSender: String, slot: Int) {
        viewModelScope.launch {
            repository.setSenderSimSlot(normalizedSender, slot)
            val label = if (slot == SimCardHelper.SIM_SLOT_SYSTEM_DEFAULT) {
                "پیش‌فرض برنامه"
            } else {
                SimCardHelper.carrierOrSlotLabel(_availableSims.value, slot)
            }
            _snackbarEvents.emit("سیم‌کارت این مخاطب روی «$label» قرار گرفت.")
        }
    }

    // Backup & Restore (Managed Vault + SAF)
    fun refreshManagedBackups() {
        viewModelScope.launch {
            val list = repository.listManagedBackups(getApplication())
            _managedBackups.value = list
            val validPaths = list.map { it.filePath }.toSet()
            _selectedBackupPaths.value = _selectedBackupPaths.value.intersect(validPaths)
        }
    }

    fun toggleBackupSelection(filePath: String) {
        val current = _selectedBackupPaths.value.toMutableSet()
        if (!current.add(filePath)) current.remove(filePath)
        _selectedBackupPaths.value = current
    }

    fun selectAllBackups() {
        _selectedBackupPaths.value = _managedBackups.value.map { it.filePath }.toSet()
    }

    fun clearBackupSelection() {
        _selectedBackupPaths.value = emptySet()
    }

    fun updateBackupSelection(selection: BackupSelectionOptions) {
        _backupSelection.value = selection
    }

    fun createManagedBackup(password: String? = null) {
        createManagedBackupInternal(password = password, shareImmediately = false)
    }

    fun createManagedBackupAndShare(password: String? = null) {
        createManagedBackupInternal(password = password, shareImmediately = true)
    }

    private fun createManagedBackupInternal(password: String? = null, shareImmediately: Boolean) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        val selection = _backupSelection.value
        if (!selection.hasAnySelected) {
            notifyMessage("حداقل یک بخش را برای پشتیبان‌گیری انتخاب کنید.")
            return
        }
        viewModelScope.launch {
            pendingEncryptedRestore = null
            _backupRestoreState.value = BackupRestoreUiState.Running(
                isExport = true,
                progress = BackupProgress(0, 100, "آماده‌سازی فایل پشتیبان...")
            )
            val res = repository.createManagedBackup(getApplication(), password, selection) { prog ->
                _backupRestoreState.value = BackupRestoreUiState.Running(isExport = true, progress = prog)
            }
            refreshManagedBackups()
            res.onSuccess { (fileItem, summary) ->
                val extra = buildList {
                    if (summary.includesSettings) add("تنظیمات")
                    if (summary.quickRepliesCount > 0) add("${summary.quickRepliesCount} پاسخ سریع")
                    if (!password.isNullOrBlank()) add("رمزنگاری AES")
                }
                val suffix = if (extra.isEmpty()) "" else " (${extra.joinToString(" • ")})"
                _backupRestoreState.value = BackupRestoreUiState.Finished(
                    isExport = true,
                    isSuccess = true,
                    titleFa = "پشتیبان‌گیری با موفقیت انجام شد",
                    detailFa = "${summary.messagesCount} پیامک، ${summary.rulesCount} قانون شخصی و ${summary.favoritesCount} مخاطب علاقه‌مند ذخیره شدند$suffix.",
                    shareableBackupItem = fileItem
                )
                if (shareImmediately) {
                    _shareBackupEvents.emit(fileItem)
                }
            }.onFailure { err ->
                _backupRestoreState.value = BackupRestoreUiState.Finished(
                    isExport = true,
                    isSuccess = false,
                    titleFa = "خطا در پشتیبان‌گیری",
                    detailFa = err.message ?: "ذخیره فایل پشتیبان ناموفق بود."
                )
            }
        }
    }

    fun startBackupExport(uri: Uri, password: String? = null) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        val selection = _backupSelection.value
        if (!selection.hasAnySelected) {
            notifyMessage("حداقل یک بخش را برای خروجی پشتیبان انتخاب کنید.")
            return
        }
        viewModelScope.launch {
            pendingEncryptedRestore = null
            _backupRestoreState.value = BackupRestoreUiState.Running(
                isExport = true,
                progress = BackupProgress(0, 100, "آماده‌سازی فایل پشتیبان...")
            )
            val res = repository.exportBackupToUri(getApplication(), uri, password, selection) { prog ->
                _backupRestoreState.value = BackupRestoreUiState.Running(isExport = true, progress = prog)
            }
            refreshManagedBackups()
            _backupRestoreState.value = res.fold(
                onSuccess = { outcome ->
                    val summary = outcome.summary
                    val extra = buildList {
                        if (summary.includesSettings) add("تنظیمات")
                        if (summary.quickRepliesCount > 0) add("${summary.quickRepliesCount} پاسخ سریع")
                        if (!password.isNullOrBlank()) add("رمزنگاری AES")
                    }
                    val suffix = if (extra.isEmpty()) "" else " (${extra.joinToString(" • ")})"
                    BackupRestoreUiState.Finished(
                        isExport = true,
                        isSuccess = true,
                        titleFa = "پشتیبان‌گیری با موفقیت انجام شد",
                        detailFa = "${summary.messagesCount} پیامک، ${summary.rulesCount} قانون مسدودسازی و ${summary.favoritesCount} مخاطب علاقه‌مند ذخیره شدند$suffix.",
                        shareableBackupItem = outcome.managedFile
                    )
                },
                onFailure = { err ->
                    BackupRestoreUiState.Finished(
                        isExport = true,
                        isSuccess = false,
                        titleFa = "خطا در پشتیبان‌گیری",
                        detailFa = err.message ?: "ذخیره فایل پشتیبان ناموفق بود."
                    )
                }
            )
        }
    }

    fun copyBackupFileToUri(filePath: String, destUri: Uri) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        viewModelScope.launch {
            val res = repository.copyBackupFileToUri(getApplication(), filePath, destUri)
            res.onSuccess {
                _snackbarEvents.emit("نسخه پشتیبان در مسیر انتخابی ذخیره شد.")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "ذخیره کپی فایل ناموفق بود.")
            }
        }
    }

    fun getShareableBackupFile(filePath: String): java.io.File? {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return null
        }
        return repository.getShareableBackupFile(getApplication(), filePath)
    }

    fun restoreFromBackupFile(filePath: String, password: String? = null) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        viewModelScope.launch {
            pendingEncryptedRestore = PendingEncryptedRestore.FileRestore(filePath)
            _backupRestoreState.value = BackupRestoreUiState.Running(
                isExport = false,
                progress = BackupProgress(0, 100, "شروع خواندن فایل پشتیبان...")
            )
            val res = repository.restoreBackupFromFile(getApplication(), filePath, password) { prog ->
                _backupRestoreState.value = BackupRestoreUiState.Running(isExport = false, progress = prog)
            }
            _backupRestoreState.value = res.fold(
                onSuccess = { summary ->
                    pendingEncryptedRestore = null
                    SepareWidgetProvider.requestUpdate(getApplication())
                    val settingsNote = if (summary.includesSettings || summary.quickRepliesCount > 0) {
                        " + تنظیمات و ${summary.quickRepliesCount} پاسخ سریع"
                    } else ""
                    BackupRestoreUiState.Finished(
                        isExport = false,
                        isSuccess = true,
                        titleFa = "بازیابی اطلاعات با موفقیت کامل شد",
                        detailFa = "${summary.messagesCount} پیامک (همراه یادداشت‌ها و سنجاق‌ها)، ${summary.rulesCount} قانون جدید و ${summary.favoritesCount} علاقه‌مندی بازیابی شدند$settingsNote."
                    )
                },
                onFailure = { err ->
                    when (err) {
                        is SecurityLockHelper.BackupPasswordRequiredException ->
                            BackupRestoreUiState.NeedsPassword(isVaultFile = true, errorMessageFa = null)
                        is SecurityLockHelper.BackupWrongPasswordException ->
                            BackupRestoreUiState.NeedsPassword(isVaultFile = true, errorMessageFa = err.message)
                        else -> {
                            pendingEncryptedRestore = null
                            BackupRestoreUiState.Finished(
                                isExport = false,
                                isSuccess = false,
                                titleFa = "خطا در بازیابی پشتیبان",
                                detailFa = err.message ?: "خواندن فایل پشتیبان ناموفق بود."
                            )
                        }
                    }
                }
            )
        }
    }

    fun startBackupImport(uri: Uri, password: String? = null) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        viewModelScope.launch {
            pendingEncryptedRestore = PendingEncryptedRestore.UriImport(uri)
            _backupRestoreState.value = BackupRestoreUiState.Running(
                isExport = false,
                progress = BackupProgress(0, 100, "شروع خواندن فایل پشتیبان...")
            )
            val res = repository.importBackupFromUri(getApplication(), uri, password) { prog ->
                _backupRestoreState.value = BackupRestoreUiState.Running(isExport = false, progress = prog)
            }
            _backupRestoreState.value = res.fold(
                onSuccess = { summary ->
                    pendingEncryptedRestore = null
                    SepareWidgetProvider.requestUpdate(getApplication())
                    val settingsNote = if (summary.includesSettings || summary.quickRepliesCount > 0) {
                        " + تنظیمات و ${summary.quickRepliesCount} پاسخ سریع"
                    } else ""
                    BackupRestoreUiState.Finished(
                        isExport = false,
                        isSuccess = true,
                        titleFa = "بازیابی اطلاعات با موفقیت کامل شد",
                        detailFa = "${summary.messagesCount} پیامک (همراه یادداشت‌ها و سنجاق‌ها)، ${summary.rulesCount} قانون جدید و ${summary.favoritesCount} علاقه‌مندی بازیابی شدند$settingsNote."
                    )
                },
                onFailure = { err ->
                    when (err) {
                        is SecurityLockHelper.BackupPasswordRequiredException ->
                            BackupRestoreUiState.NeedsPassword(isVaultFile = false, errorMessageFa = null)
                        is SecurityLockHelper.BackupWrongPasswordException ->
                            BackupRestoreUiState.NeedsPassword(isVaultFile = false, errorMessageFa = err.message)
                        else -> {
                            pendingEncryptedRestore = null
                            BackupRestoreUiState.Finished(
                                isExport = false,
                                isSuccess = false,
                                titleFa = "خطا در بازیابی پشتیبان",
                                detailFa = err.message ?: "خواندن فایل پشتیبان ناموفق بود."
                            )
                        }
                    }
                }
            )
        }
    }

    fun submitBackupPassword(password: String) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        val pending = pendingEncryptedRestore ?: run {
            _backupRestoreState.value = BackupRestoreUiState.Idle
            return
        }
        if (password.isBlank()) {
            _backupRestoreState.value = BackupRestoreUiState.NeedsPassword(
                isVaultFile = pending is PendingEncryptedRestore.FileRestore,
                errorMessageFa = "لطفاً رمز عبور فایل پشتیبان را وارد کنید."
            )
            return
        }
        when (pending) {
            is PendingEncryptedRestore.FileRestore -> restoreFromBackupFile(pending.filePath, password)
            is PendingEncryptedRestore.UriImport -> startBackupImport(pending.uri, password)
        }
    }

    fun deleteBackupFile(filePath: String) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        viewModelScope.launch {
            val count = repository.deleteManagedBackups(getApplication(), listOf(filePath))
            _selectedBackupPaths.value = _selectedBackupPaths.value - filePath
            refreshManagedBackups()
            _snackbarEvents.emit(
                if (count > 0) "فایل پشتیبان حذف شد." else "حذف فایل انجام نشد."
            )
        }
    }

    fun deleteSelectedBackupFiles() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("پشتیبان‌گیری و بازیابی")
            return
        }
        val paths = _selectedBackupPaths.value.toList()
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val count = repository.deleteManagedBackups(getApplication(), paths)
            _selectedBackupPaths.value = emptySet()
            refreshManagedBackups()
            _snackbarEvents.emit("$count فایل پشتیبان حذف شد.")
        }
    }

    fun dismissBackupDialog() {
        pendingEncryptedRestore = null
        _backupRestoreState.value = BackupRestoreUiState.Idle
    }

    // Multi-select Inbox Threads
    fun toggleThreadSelection(normalizedSender: String) {
        val current = _selectedThreadKeys.value.toMutableSet()
        if (!current.add(normalizedSender)) current.remove(normalizedSender)
        _selectedThreadKeys.value = current
    }

    fun selectAllVisibleThreads() {
        viewModelScope.launch {
            val tab = _selectedInboxTab.value
            val query = _inboxSearchQuery.value
            val sort = _inboxSortOrder.value
            val dateFilter = _inboxDateFilter.value
            val onlyUnread = _inboxOnlyUnread.value
            val onlyWithNotes = _inboxOnlyWithNotes.value
            val allKeys = when (tab) {
                InboxFilterTab.ALL -> repository.getAllMatchingThreadSenders(
                    onlyContacts = -1,
                    onlyFavorites = false,
                    dateFilter = dateFilter,
                    onlyUnread = onlyUnread,
                    onlyWithNotes = onlyWithNotes,
                    query = query,
                    sortOrder = sort,
                    includeAds = !isVipActiveNow()
                )
                InboxFilterTab.FAVORITES -> repository.getAllMatchingThreadSenders(-1, true, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.CONTACTS -> repository.getAllMatchingThreadSenders(1, false, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.NON_CONTACTS -> repository.getAllMatchingThreadSenders(0, false, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.BANK_IMPORTANT -> repository.getAllMatchingCategoryThreadSenders(SmsCategory.BANK_IMPORTANT, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.OTP_SECURITY -> repository.getAllMatchingCategoryThreadSenders(SmsCategory.OTP_SECURITY, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.BILLS -> repository.getAllMatchingCategoryThreadSenders(SmsCategory.BILLS, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.SERVICE_BILL -> repository.getAllMatchingCategoryThreadSenders(SmsCategory.SERVICE_BILL, dateFilter, onlyUnread, onlyWithNotes, query, sort)
                InboxFilterTab.SUSPICIOUS -> repository.getAllMatchingSuspiciousThreadSenders(dateFilter, onlyUnread, onlyWithNotes, query, sort)
            }
            _selectedThreadKeys.value = allKeys.toSet()
        }
    }

    fun clearThreadSelection() {
        _selectedThreadKeys.value = emptySet()
    }

    private fun shouldIncludeAdsForCurrentInboxAction(): Boolean =
        _selectedInboxTab.value == InboxFilterTab.SUSPICIOUS ||
            (_selectedInboxTab.value == InboxFilterTab.ALL && !isVipActiveNow())

    fun deleteSingleThread(normalizedSender: String) {
        val includeAds = shouldIncludeAdsForCurrentInboxAction()
        viewModelScope.launch {
            val msgCount = repository.deleteThreadsBySenders(listOf(normalizedSender), includeAds = includeAds)
            _selectedThreadKeys.value = _selectedThreadKeys.value - normalizedSender
            if (_activeThreadSender.value == normalizedSender) {
                _activeThreadSender.value = null
            }
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit("گفتگو ($msgCount پیامک) به سطل زباله منتقل شد.")
        }
    }

    fun deleteSelectedThreads() {
        val selectedKeys = _selectedThreadKeys.value.toList()
        if (selectedKeys.isEmpty()) return
        val includeAds = shouldIncludeAdsForCurrentInboxAction()
        viewModelScope.launch {
            try {
                val msgCount = repository.deleteThreadsBySenders(selectedKeys, includeAds = includeAds) { processed, total ->
                    reportBulkProgress("در حال انتقال گفتگوها به سطل زباله...", processed, total)
                }
                _selectedThreadKeys.value = emptySet()
                SepareWidgetProvider.requestUpdate(getApplication())
                _snackbarEvents.emit("${selectedKeys.size} گفتگو ($msgCount پیامک) به سطل زباله منتقل شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun markSelectedThreadsAsRead() {
        val selectedKeys = _selectedThreadKeys.value.toList()
        if (selectedKeys.isEmpty()) return
        val includeAds = shouldIncludeAdsForCurrentInboxAction()
        viewModelScope.launch {
            try {
                repository.markThreadsAsRead(selectedKeys, includeAds = includeAds) { processed, total ->
                    reportBulkProgress("در حال علامت‌گذاری به عنوان خوانده‌شده...", processed, total)
                }
                _selectedThreadKeys.value = emptySet()
                _snackbarEvents.emit("گفتگوهای انتخاب‌شده خوانده شدند.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun moveSelectedThreadsToAds(reportToServerAndDb: Boolean = true) {
        val selectedKeys = _selectedThreadKeys.value.toList()
        if (selectedKeys.isEmpty()) return
        val includeAds = shouldIncludeAdsForCurrentInboxAction()
        viewModelScope.launch {
            try {
                if (reportToServerAndDb) {
                    val (movedCount, syncSummary) = repository.reportThreadsAndMoveToAds(
                        normalizedSenders = selectedKeys,
                        includeAds = includeAds,
                        addBlacklistRule = true
                    ) { processed, total ->
                        reportBulkProgress("در حال انتقال به تبلیغات و ثبت گزارش...", processed, total)
                    }
                    _selectedThreadKeys.value = emptySet()
                    val msg = when {
                        syncSummary.serverConfigured && syncSummary.failedCount == 0 ->
                            "$movedCount پیامک به تبلیغات منتقل و سرشماره‌ها در بانک ابری اسپم، تبلیغات و کلاهبرداری ذخیره شدند."
                        syncSummary.serverConfigured && syncSummary.syncedCount > 0 ->
                            "$movedCount پیامک به تبلیغات منتقل شد (${syncSummary.syncedCount} سرشماره در سرور ثبت شد و ${syncSummary.failedCount} مورد در صف ماند)."
                        syncSummary.serverConfigured ->
                            "$movedCount پیامک به تبلیغات منتقل شد و سرشماره‌ها در صف ارسال به سرور ذخیره شدند."
                        else ->
                            "$movedCount پیامک به تبلیغات منتقل شد و سرشماره‌ها در دیتابیس برنامه ثبت شدند."
                    }
                    _snackbarEvents.emit(msg)
                } else {
                    repository.moveThreadsToAds(selectedKeys, includeAds = includeAds) { processed, total ->
                        reportBulkProgress("در حال انتقال به قرنطینه تبلیغات...", processed, total)
                    }
                    _selectedThreadKeys.value = emptySet()
                    _snackbarEvents.emit("به قرنطینه تبلیغات منتقل شدند.")
                }
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun moveSenderThreadToTarget(
        thread: SmsThreadSummary,
        target: MoveThreadTarget,
        rememberRule: Boolean = true,
        reportAdToServer: Boolean = false
    ) {
        viewModelScope.launch {
            try {
                val (count, outcome) = repository.moveSenderThreadToTargetWithOutcome(
                    normalizedSender = thread.normalizedSender,
                    rawSender = thread.senderAddress,
                    target = target,
                    rememberRule = rememberRule,
                    reportAdToServer = reportAdToServer
                ) { processed, total ->
                    reportBulkProgress("در حال انتقال سرشماره به «${target.titleFa}»...", processed, total)
                }
                _selectedThreadKeys.value = _selectedThreadKeys.value - thread.normalizedSender
                if (target == MoveThreadTarget.AD_SPAM && _activeThreadSender.value == thread.normalizedSender) {
                    _activeThreadSender.value = null
                }
                val suffix = when {
                    target == MoveThreadTarget.SUSPICIOUS && reportAdToServer -> when {
                        outcome.alreadyRegisteredOnServer ->
                            " و به عنوان مشکوک ثبت شد (این سرشماره قبلاً در سرور ثبت شده بود)."
                        outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                            " و در بانک ابری پیامک‌های مشکوک و کلاهبرداری ذخیره شد."
                        outcome.serverConfigured && outcome.errorMessage != null ->
                            " و گزارش مشکوک در صف ارسال به سرور قرار گرفت (${outcome.errorMessage})."
                        else ->
                            " و گزارش این سرشماره همراه با متن پیامک در صف ارسال فوری به سرور قرار گرفت."
                    }
                    target == MoveThreadTarget.AD_SPAM && reportAdToServer -> when {
                        outcome.alreadyRegisteredOnServer ->
                            " و سرشماره مسدود شد (این سرشماره قبلاً در سرور ثبت شده بود)."
                        outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                            " و سرشماره مسدود و در بانک ابری اسپم، تبلیغات و کلاهبرداری ذخیره شد."
                        outcome.serverConfigured && outcome.errorMessage != null ->
                            " و سرشماره در صف ارسال به سرور قرار گرفت (${outcome.errorMessage})."
                        else ->
                            " و سرشماره مسدود شد؛ گزارش همراه متن پیامک در صف ارسال فوری به سرور ذخیره شد."
                    }
                    rememberRule ->
                        " و برای پیام‌های آینده این سرشماره نیز ثبت شد."
                    else -> "."
                }
                _snackbarEvents.emit("$count پیامک به بخش «${target.titleFa}» منتقل شد$suffix")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun blockActiveThreadFromConversation(sample: SmsEntity) {
        viewModelScope.launch {
            try {
                val (count, outcome) = repository.quickMarkThreadAsSpamAndReport(
                    normalizedSender = sample.normalizedSender,
                    rawSender = sample.sender,
                    fallbackBody = "",
                    fallbackCategoryName = sample.categoryName,
                    reportReasonFa = "مسدودسازی و گزارش سرشماره از صفحه گفتگو"
                ) { processed, total ->
                    reportBulkProgress("در حال مسدودسازی و ثبت سرشماره در سرور...", processed, total)
                }
                _selectedThreadKeys.value = _selectedThreadKeys.value - sample.normalizedSender
                if (_activeThreadSender.value == sample.normalizedSender) {
                    _activeThreadSender.value = null
                }
                val suffix = when {
                    outcome.alreadyRegisteredOnServer ->
                        " و سرشماره مسدود شد (این سرشماره قبلاً در سرور ثبت شده بود)."
                    outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                        " و سرشماره در بانک ابری اسپم، تبلیغات و کلاهبرداری ذخیره شد."
                    outcome.serverConfigured && outcome.errorMessage != null ->
                        " و سرشماره در صف ارسال به سرور قرار گرفت (${outcome.errorMessage})."
                    else ->
                        " و سرشماره مسدود شد؛ گزارش همراه متن پیامک در صف ارسال فوری به سرور ذخیره شد."
                }
                _snackbarEvents.emit("$count پیامک به تبلیغات منتقل شد$suffix")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    // Multi-select Category Messages
    fun toggleCategoryMsgSelection(id: String) {
        val current = _selectedCategoryMsgIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _selectedCategoryMsgIds.value = current
    }

    fun selectAllVisibleCategoryMsgs() {
        viewModelScope.launch {
            val tab = _selectedInboxTab.value
            val query = _inboxSearchQuery.value
            val sort = _inboxSortOrder.value
            val allIds = when (tab) {
                InboxFilterTab.OTP_SECURITY -> repository.getAllMatchingCategoryMsgIds(SmsCategory.OTP_SECURITY, query, sort)
                InboxFilterTab.BILLS -> repository.getAllMatchingCategoryMsgIds(SmsCategory.BILLS, query, sort)
                InboxFilterTab.SERVICE_BILL -> repository.getAllMatchingCategoryMsgIds(SmsCategory.SERVICE_BILL, query, sort)
                InboxFilterTab.SUSPICIOUS -> repository.getAllMatchingSuspiciousMsgIds(query, sort)
                else -> emptyList()
            }
            _selectedCategoryMsgIds.value = allIds.toSet()
        }
    }

    fun clearCategoryMsgSelection() {
        _selectedCategoryMsgIds.value = emptySet()
    }

    fun deleteSelectedCategoryMsgs() {
        val ids = _selectedCategoryMsgIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.deleteMessagesByIds(ids) { processed, total ->
                    reportBulkProgress("در حال انتقال پیامک‌ها به سطل زباله...", processed, total)
                }
                _selectedCategoryMsgIds.value = emptySet()
                _snackbarEvents.emit("${ids.size} پیامک به سطل زباله منتقل شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun markSelectedCategoryMsgsRead() {
        val ids = _selectedCategoryMsgIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.markMessagesAsRead(ids) { processed, total ->
                    reportBulkProgress("در حال علامت‌گذاری به عنوان خوانده‌شده...", processed, total)
                }
                _selectedCategoryMsgIds.value = emptySet()
                _snackbarEvents.emit("پیام‌های انتخاب‌شده خوانده شدند.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun moveSelectedCategoryMsgsToAds() {
        val ids = _selectedCategoryMsgIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val (movedCount, syncSummary) = repository.reportMessagesAndMoveToAds(ids) { processed, total ->
                    reportBulkProgress("در حال انتقال به قرنطینه تبلیغات...", processed, total)
                }
                _selectedCategoryMsgIds.value = emptySet()
                val msg = when {
                    syncSummary.serverConfigured && syncSummary.failedCount == 0 && syncSummary.attemptedCount > 0 ->
                        "$movedCount پیامک به قرنطینه تبلیغات منتقل و سرشماره‌ها به سرور گزارش شدند."
                    syncSummary.serverConfigured && syncSummary.failedCount > 0 ->
                        "$movedCount پیامک به قرنطینه تبلیغات منتقل شد و سرشماره‌ها در صف ارسال هاست ماندند."
                    else ->
                        "$movedCount پیامک به قرنطینه تبلیغات منتقل شدند."
                }
                _snackbarEvents.emit(msg)
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun clearAllCleanMessages() {
        viewModelScope.launch {
            try {
                val count = repository.clearAllCleanMessages { processed, total ->
                    reportBulkProgress("در حال انتقال تمام پیام‌های صندوق پاک به سطل زباله...", processed, total)
                }
                _selectedThreadKeys.value = emptySet()
                _selectedCategoryMsgIds.value = emptySet()
                _snackbarEvents.emit("$count پیامک به سطل زباله منتقل شدند.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun markAllCleanAsRead() {
        viewModelScope.launch {
            repository.markAllCleanAsRead()
            _snackbarEvents.emit("همه پیام‌ها به عنوان خوانده‌شده علامت خوردند.")
        }
    }

    // Grouped Blocked Ads navigation & selection
    fun openBlockedSender(normalizedSender: String) {
        _activeBlockedSender.value = normalizedSender
        _selectedBlockedIds.value = emptySet()
        _selectedBlockedThreadSenders.value = emptySet()
    }

    fun closeBlockedSender() {
        _activeBlockedSender.value = null
        _selectedBlockedIds.value = emptySet()
    }

    fun toggleBlockedSenderSelection(normalizedSender: String) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("انتخاب چندگزینه‌ای تبلیغات")
            return
        }
        val current = _selectedBlockedThreadSenders.value.toMutableSet()
        if (!current.add(normalizedSender)) current.remove(normalizedSender)
        _selectedBlockedThreadSenders.value = current
    }

    fun selectAllVisibleBlockedSenders() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("انتخاب چندگزینه‌ای تبلیغات")
            return
        }
        viewModelScope.launch {
            val senders = repository.getAllMatchingBlockedThreadSenders(_blockedSearchQuery.value)
            _selectedBlockedThreadSenders.value = senders.toSet()
        }
    }

    fun clearBlockedSenderSelection() {
        _selectedBlockedThreadSenders.value = emptySet()
    }

    fun deleteSelectedBlockedSenders() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف مستقیم تبلیغات انتخاب‌شده")
            return
        }
        val senders = _selectedBlockedThreadSenders.value.toList()
        if (senders.isEmpty()) return
        viewModelScope.launch {
            try {
                val count = repository.deleteBlockedThreadsBySenders(senders) { processed, total ->
                    reportBulkProgress("در حال حذف مستقیم تبلیغات انتخاب‌شده...", processed, total)
                }
                _selectedBlockedThreadSenders.value = emptySet()
                _snackbarEvents.emit("${senders.size} سرشماره ($count پیامک تبلیغاتی) به‌طور مستقیم حذف شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun deleteBlockedSenderThread(normalizedSender: String) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف مستقیم تبلیغات")
            return
        }
        viewModelScope.launch {
            try {
                val count = repository.deleteBlockedThreadsBySenders(listOf(normalizedSender)) { processed, total ->
                    reportBulkProgress("در حال حذف مستقیم تبلیغات این سرشماره...", processed, total)
                }
                if (_activeBlockedSender.value == normalizedSender) {
                    _activeBlockedSender.value = null
                }
                _selectedBlockedThreadSenders.value = _selectedBlockedThreadSenders.value - normalizedSender
                _snackbarEvents.emit("$count پیامک تبلیغاتی به‌طور مستقیم حذف شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun restoreBlockedSenderToCategory(
        normalizedSender: String,
        rawSender: String,
        targetCategory: SmsCategory,
        addWhitelistRule: Boolean
    ) {
        viewModelScope.launch {
            try {
                val count = repository.restoreBlockedSenderToCategory(
                    normalizedSender = normalizedSender,
                    rawSender = rawSender,
                    targetCategory = targetCategory,
                    addWhitelistRule = addWhitelistRule
                ) { processed, total ->
                    reportBulkProgress("در حال انتقال پیامک‌های این سرشماره...", processed, total)
                }
                if (_activeBlockedSender.value == normalizedSender) {
                    _activeBlockedSender.value = null
                }
                _selectedBlockedThreadSenders.value = _selectedBlockedThreadSenders.value - normalizedSender
                val ruleSuffix = if (addWhitelistRule) " و فرستنده در لیست سفید ثبت شد." else "."
                _snackbarEvents.emit("$count پیامک به دسته «${targetCategory.shortLabelFa}» منتقل شد$ruleSuffix")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    // Multi-select Blocked Ads (messages inside a sender or flat list)
    fun toggleBlockedSelection(id: String) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("انتخاب چندگزینه‌ای تبلیغات")
            return
        }
        val current = _selectedBlockedIds.value.toMutableSet()
        if (!current.add(id)) current.remove(id)
        _selectedBlockedIds.value = current
    }

    fun selectAllVisibleBlocked() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("انتخاب چندگزینه‌ای تبلیغات")
            return
        }
        val activeSender = _activeBlockedSender.value
        viewModelScope.launch {
            val allIds = if (activeSender != null) {
                repository.getAllBlockedAdIdsForSender(activeSender, _blockedSearchQuery.value)
            } else {
                repository.getAllMatchingBlockedAdIds(_blockedSearchQuery.value)
            }
            _selectedBlockedIds.value = allIds.toSet()
        }
    }

    fun clearBlockedSelection() {
        _selectedBlockedIds.value = emptySet()
    }

    fun deleteSelectedBlockedAds() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف مستقیم تبلیغات انتخاب‌شده")
            return
        }
        val ids = _selectedBlockedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.deleteMessagesByIds(ids) { processed, total ->
                    reportBulkProgress("در حال حذف مستقیم تبلیغات انتخاب‌شده...", processed, total)
                }
                _selectedBlockedIds.value = emptySet()
                _snackbarEvents.emit("${ids.size} پیامک تبلیغاتی به‌طور مستقیم حذف شد.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    fun clearAllBlockedAds() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف مستقیم همه تبلیغات")
            return
        }
        viewModelScope.launch {
            try {
                val count = repository.clearAllBlockedAds { processed, total ->
                    reportBulkProgress("در حال حذف مستقیم همه تبلیغات...", processed, total)
                }
                _selectedBlockedIds.value = emptySet()
                _selectedBlockedThreadSenders.value = emptySet()
                _activeBlockedSender.value = null
                _snackbarEvents.emit("$count پیامک تبلیغاتی به‌طور مستقیم حذف شدند.")
            } finally {
                _bulkOperationState.value = BulkOperationUiState.Idle
            }
        }
    }

    // Conversation Thread & Sending SMS
    fun handleExternalSmsCompose(
        recipient: String,
        body: String = "",
        onOpenNewCompose: (recipient: String, body: String) -> Unit,
        onOpenedExistingThread: (normalizedSender: String, rawAddress: String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val cleanRecipient = recipient.trim()
            if (cleanRecipient.isBlank()) {
                onOpenNewCompose("", body)
                return@launch
            }
            val existingNorm = repository.findExistingThreadSender(cleanRecipient)
            if (!existingNorm.isNullOrBlank()) {
                if (body.isNotBlank()) {
                    updateDraftReply(existingNorm, body)
                }
                openThread(existingNorm, cleanRecipient)
                onOpenedExistingThread(existingNorm, cleanRecipient)
            } else {
                onOpenNewCompose(cleanRecipient, body)
            }
        }
    }

    fun openThread(normalizedSender: String, rawAddress: String, targetMessageId: String? = null) {
        _activeThreadSender.value = normalizedSender
        _targetScrollMessageId.value = targetMessageId
        _unreadAnchorMessageId.value = null
        _unreadAnchorResolved.value = targetMessageId != null
        capturingUnreadAnchorForSender = normalizedSender
        viewModelScope.launch {
            try {
                if (targetMessageId == null) {
                    val anchorId = repository.getOldestUnreadMessageIdForThread(normalizedSender)
                    if (_activeThreadSender.value == normalizedSender) {
                        _unreadAnchorMessageId.value = anchorId
                        _unreadAnchorResolved.value = true
                    }
                }
                if (_activeThreadSender.value == normalizedSender) {
                    repository.markThreadAsRead(normalizedSender, rawAddress)
                    SepareWidgetProvider.requestUpdate(getApplication())
                }
            } finally {
                if (_activeThreadSender.value == normalizedSender) {
                    _unreadAnchorResolved.value = true
                }
                if (capturingUnreadAnchorForSender == normalizedSender) {
                    capturingUnreadAnchorForSender = null
                }
            }
        }
    }

    fun consumeTargetScrollMessage() {
        _targetScrollMessageId.value = null
    }

    fun markActiveThreadAsRead(normalizedSender: String, rawAddress: String) {
        if (capturingUnreadAnchorForSender == normalizedSender || !_unreadAnchorResolved.value) return
        viewModelScope.launch {
            repository.markThreadAsRead(normalizedSender, rawAddress)
            SepareWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun closeThread() {
        _activeThreadSender.value = null
        _targetScrollMessageId.value = null
        _unreadAnchorMessageId.value = null
        _unreadAnchorResolved.value = true
        capturingUnreadAnchorForSender = null
    }

    fun updateDraftReply(normalizedSender: String, text: String) {
        val map = _draftReplies.value.toMutableMap()
        if (text.isEmpty()) map.remove(normalizedSender) else map[normalizedSender] = text
        _draftReplies.value = map
    }

    fun sendSms(
        destination: String,
        body: String,
        simSlotOverride: Int? = null,
        showSentToast: Boolean = true,
        onSuccessThread: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSendingSms.value = true
            try {
                val res = repository.sendSmsMessage(destination, body, simSlotOverride = simSlotOverride)
                res.onSuccess { normSender ->
                    val map = _draftReplies.value.toMutableMap()
                    map.remove(normSender)
                    _draftReplies.value = map
                    SepareWidgetProvider.requestUpdate(getApplication())
                    if (showSentToast) {
                        _snackbarEvents.emit("پیامک ارسال شد.")
                    }
                    onSuccessThread(normSender)
                }.onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "خطا در ارسال پیامک.")
                }
            } finally {
                _isSendingSms.value = false
            }
        }
    }

    fun sendGroupSms(
        recipients: List<String>,
        groupName: String,
        body: String,
        simSlotOverride: Int? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSendingSms.value = true
            try {
                val res = repository.sendGroupSms(recipients, groupName, body, simSlotOverride = simSlotOverride)
                res.onSuccess { summary ->
                    val msg = if (summary.failedCount == 0) {
                        "پیامک گروهی «${summary.groupName}» برای ${summary.sentCount} نفر ارسال شد."
                    } else {
                        "برای ${summary.sentCount} نفر ارسال شد و ${summary.failedCount} مورد ناموفق بود."
                    }
                    _snackbarEvents.emit(msg)
                    onDone()
                }.onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "خطا در ارسال گروهی پیامک.")
                }
            } finally {
                _isSendingSms.value = false
            }
        }
    }

    fun scheduleSms(
        destination: String,
        body: String,
        scheduledAtMillis: Long,
        simSlotOverride: Int? = null,
        onScheduled: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.scheduleSms(
                context = getApplication(),
                recipients = listOf(destination),
                rawBody = body,
                scheduledAtMillis = scheduledAtMillis,
                simSlotOverride = simSlotOverride
            )
            res.onSuccess { entity ->
                val map = _draftReplies.value.toMutableMap()
                map.remove(entity.normalizedSender)
                _draftReplies.value = map
                val formatted = IranianEntityMetadata.formatJalaliDateTimeFa(entity.scheduledAt)
                _snackbarEvents.emit("پیامک برای $formatted زمان‌بندی شد.")
                onScheduled(entity.normalizedSender)
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "خطا در زمان‌بندی پیامک.")
            }
        }
    }

    fun scheduleGroupSms(
        recipients: List<String>,
        groupName: String,
        body: String,
        scheduledAtMillis: Long,
        simSlotOverride: Int? = null,
        onScheduled: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.scheduleSms(
                context = getApplication(),
                recipients = recipients,
                rawBody = body,
                scheduledAtMillis = scheduledAtMillis,
                simSlotOverride = simSlotOverride,
                groupNameInput = groupName
            )
            res.onSuccess { entity ->
                val formatted = IranianEntityMetadata.formatJalaliDateTimeFa(entity.scheduledAt)
                _snackbarEvents.emit("ارسال گروهی برای $formatted زمان‌بندی شد.")
                onScheduled()
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "خطا در زمان‌بندی ارسال گروهی.")
            }
        }
    }

    fun cancelScheduledSms(scheduledId: Long) {
        viewModelScope.launch {
            repository.cancelScheduledSms(getApplication(), scheduledId)
            _snackbarEvents.emit("ارسال زمان‌بندی‌شده لغو شد.")
        }
    }

    fun deleteScheduledSms(scheduledId: Long) {
        viewModelScope.launch {
            repository.deleteScheduledSms(getApplication(), scheduledId)
            _snackbarEvents.emit("مورد زمان‌بندی‌شده حذف شد.")
        }
    }

    fun sendScheduledSmsNow(scheduledId: Long) {
        viewModelScope.launch {
            _isSendingSms.value = true
            try {
                val res = repository.sendScheduledSmsNow(getApplication(), scheduledId)
                res.onSuccess { msg ->
                    _snackbarEvents.emit(msg)
                }.onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "خطا در ارسال پیامک.")
                }
            } finally {
                _isSendingSms.value = false
            }
        }
    }

    fun openDetail(sms: SmsEntity) {
        if (!sms.isRead && !sms.isOutgoing) {
            _selectedDetailSms.value = sms.copy(isRead = true)
            viewModelScope.launch {
                repository.markMessagesAsRead(listOf(sms.id))
            }
        } else {
            _selectedDetailSms.value = sms
        }
    }

    fun closeDetail() {
        _selectedDetailSms.value = null
    }

    fun reviewSelectedSmsWithAi() {
        val sms = _selectedDetailSms.value ?: return
        viewModelScope.launch {
            _isSingleAiLoading.value = true
            try {
                when (val res = repository.reviewSingleSmsWithAi(sms.id)) {
                    is GeminiResult.Success -> {
                        _selectedDetailSms.value = res.data
                        _snackbarEvents.emit("تحلیل عمیق با هوش مصنوعی Gemini انجام شد.")
                    }
                    is GeminiResult.Error -> {
                        _snackbarEvents.emit(res.messageFa)
                    }
                }
            } finally {
                _isSingleAiLoading.value = false
            }
        }
    }

    fun overrideClassification(
        sms: SmsEntity,
        markAsAd: Boolean,
        addSenderRule: Boolean,
        targetCategory: SmsCategory? = null,
        reportAsSpam: Boolean = false,
        reportReasonFa: String = "گزارش کاربر از دسته‌بندی اشتباه"
    ) {
        val resolvedCategory = if (markAsAd) {
            SmsCategory.AD_SPAM
        } else {
            targetCategory?.takeIf { it != SmsCategory.AD_SPAM }
                ?: if (sms.category == SmsCategory.AD_SPAM) SmsCategory.PERSONAL else sms.category
        }
        viewModelScope.launch {
            val effectiveReport = (reportAsSpam || resolvedCategory == SmsCategory.AD_SPAM)
            val outcome = repository.moveAndReportMessage(
                entity = sms,
                targetCategory = resolvedCategory,
                addSenderRule = addSenderRule,
                reportAsSpam = effectiveReport && resolvedCategory == SmsCategory.AD_SPAM,
                reportReasonFa = reportReasonFa
            )
            if (_selectedDetailSms.value?.id == sms.id) {
                _selectedDetailSms.value = null
            }
            val msg = when {
                resolvedCategory == SmsCategory.AD_SPAM && effectiveReport -> {
                    when {
                        outcome.alreadyRegisteredOnServer ->
                            "پیامک به تبلیغات منتقل شد (این سرشماره قبلاً در سرور ثبت شده بود)."
                        outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                            "پیامک به تبلیغات منتقل شد و سرشماره در دیتابیس برنامه و هاست ذخیره گردید."
                        outcome.serverConfigured && outcome.errorMessage != null ->
                            "پیامک به تبلیغات منتقل و در دیتابیس برنامه ذخیره شد (در انتظار اتصال به سرور: ${outcome.errorMessage})."
                        else ->
                            "پیامک به تبلیغات منتقل شد؛ گزارش سرشماره همراه متن پیامک در صف ارسال فوری به سرور ذخیره شد."
                    }
                }
                resolvedCategory == SmsCategory.AD_SPAM -> {
                    if (addSenderRule) "پیامک به تبلیغات منتقل و فرستنده در لیست سیاه ثبت شد."
                    else "پیامک به قرنطینه تبلیغات منتقل شد."
                }
                else -> {
                    if (addSenderRule) "پیامک به دسته «${resolvedCategory.shortLabelFa}» منتقل و فرستنده در لیست سفید ثبت شد."
                    else "پیامک به دسته «${resolvedCategory.shortLabelFa}» منتقل شد."
                }
            }
            _snackbarEvents.emit(msg)
        }
    }

    fun markMessageAsSuspiciousAndReport(
        sms: SmsEntity,
        addSenderRule: Boolean = true,
        reportToServer: Boolean = true
    ) {
        viewModelScope.launch {
            val outcome = repository.moveAndReportMessage(
                entity = sms,
                targetCategory = sms.category,
                addSenderRule = addSenderRule,
                reportAsSpam = reportToServer,
                reportReasonFa = "گزارش سرشماره مشکوک و هشدار توسط کاربر",
                markAsSuspicious = true
            )
            if (_selectedDetailSms.value?.id == sms.id) {
                _selectedDetailSms.value = null
            }
            val msg = if (reportToServer) {
                when {
                    outcome.alreadyRegisteredOnServer ->
                        "پیامک به بخش مشکوک و هشدار منتقل شد (این سرشماره قبلاً در سرور ثبت شده بود)."
                    outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                        "پیامک به بخش مشکوک و هشدار منتقل و سرشماره در سرور ثبت شد."
                    outcome.serverConfigured && outcome.errorMessage != null ->
                        "پیامک به بخش مشکوک منتقل شد (در صف ارسال به سرور: ${outcome.errorMessage})."
                    else ->
                        "پیامک به بخش مشکوک و هشدار منتقل شد؛ گزارش سرشماره همراه متن پیامک در صف ارسال فوری ذخیره شد."
                }
            } else {
                "پیامک به بخش «مشکوک و هشدار» منتقل شد."
            }
            _snackbarEvents.emit(msg)
        }
    }

    fun saveSpamReportServerUrl(url: String) {
        viewModelScope.launch {
            repository.setSpamReportServerUrl(url)
            _snackbarEvents.emit(
                if (url.isBlank()) "آدرس سرور گزارش تبلیغات پاک شد؛ گزارش‌ها در دیتابیس برنامه ذخیره می‌شوند."
                else "آدرس سرور گزارش تبلیغات ذخیره شد."
            )
        }
    }

    fun syncPendingSpamReportsNow() {
        if (_isSyncingSpamReports.value) return
        viewModelScope.launch {
            _isSyncingSpamReports.value = true
            try {
                val res = repository.syncPendingSpamReports()
                val msg = when {
                    !res.serverConfigured ->
                        "ابتدا آدرس سرور دریافت گزارش‌های تبلیغاتی را در کادر بالا وارد کنید."
                    res.attemptedCount == 0 ->
                        "همه گزارش‌های تبلیغاتی با سرور همگام هستند."
                    res.failedCount == 0 ->
                        if (res.alreadyRegisteredCount > 0) {
                            "${res.syncedCount} مورد با سرور همگام شد (${res.alreadyRegisteredCount} سرشماره قبلاً ثبت شده بود)."
                        } else {
                            "${res.syncedCount} سرشماره تبلیغاتی با موفقیت در سرور ذخیره شد."
                        }
                    else ->
                        "${res.syncedCount} مورد ارسال شد و ${res.failedCount} مورد در صف انتظار ماند (${res.lastError ?: "خطای شبکه"})."
                }
                _snackbarEvents.emit(msg)
            } finally {
                _isSyncingSpamReports.value = false
            }
        }
    }

    fun reportCustomSpamSender(sender: String, reason: String) {
        viewModelScope.launch {
            val outcome = repository.reportCustomSpamSender(sender, reason)
            val msg = when {
                !outcome.savedLocally ->
                    outcome.errorMessage ?: "ثبت سرشماره انجام نشد."
                outcome.alreadyRegisteredOnServer ->
                    "سرشماره در لیست مسدود برنامه ثبت شد (این سرشماره قبلاً در سرور ثبت شده بود)."
                outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                    "سرشماره مسدود و در دیتابیس داخلی و سرور ثبت شد."
                outcome.serverConfigured && outcome.errorMessage != null ->
                    "سرشماره مسدود و در دیتابیس داخلی ذخیره شد (ارسال به سرور در صف ماند)."
                else ->
                    "سرشماره مسدود شد؛ گزارش آن در صف ارسال فوری به سرور ذخیره شد."
            }
            _snackbarEvents.emit(msg)
        }
    }

    fun removeSpamReport(report: SpamReportEntity) {
        viewModelScope.launch {
            repository.removeSpamReport(report)
            _snackbarEvents.emit("سرشماره از بانک گزارش‌های اسپم حذف شد.")
        }
    }

    /** تایید گزارش در انتظار: گزارش همراه متن پیامک برای بررسی مدیر به سرور ارسال می‌شود. */
    fun confirmSpamReport(report: SpamReportEntity) {
        viewModelScope.launch {
            _isSyncingSpamReports.value = true
            try {
                val outcome = repository.confirmSpamReport(report)
                val msg = when {
                    !outcome.savedLocally ->
                        outcome.errorMessage ?: "ارسال گزارش انجام نشد."
                    !outcome.serverConfigured ->
                        "سرور گزارش‌ها تنظیم نشده است؛ ابتدا آدرس سرور را در تنظیمات وارد کنید."
                    outcome.syncStatus == SpamReportSyncStatus.SYNCED ->
                        if (outcome.alreadyRegisteredOnServer == true) {
                            "این سرشماره قبلاً در سرور ثبت شده بود."
                        } else {
                            "گزارش سرشماره ${report.sender} همراه متن پیامک برای بررسی مدیر ارسال شد."
                        }
                    else ->
                        "ارسال گزارش به سرور ناموفق بود (${outcome.errorMessage ?: "خطای شبکه"})؛ در صف تلاش مجدد قرار گرفت."
                }
                _snackbarEvents.emit(msg)
            } finally {
                _isSyncingSpamReports.value = false
            }
        }
    }

    fun deleteMessage(id: String) {
        viewModelScope.launch {
            val existing = _selectedDetailSms.value?.takeIf { it.id == id } ?: repository.getMessageById(id)
            if (existing?.isAd == true && !isVipActiveNow()) {
                emitVipLockedMessage("حذف مستقیم پیامک تبلیغاتی")
                return@launch
            }
            val deletedAd = repository.deleteMessage(id)
            if (_selectedDetailSms.value?.id == id) {
                _selectedDetailSms.value = null
            }
            _snackbarEvents.emit(
                if (deletedAd) "پیامک تبلیغاتی به‌طور مستقیم حذف شد." else "پیامک به سطل زباله منتقل شد."
            )
        }
    }

    fun deleteThreadMessages(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.deleteMessagesByIds(ids)
            _activeThreadSender.value = null
            _snackbarEvents.emit("گفتگو به سطل زباله منتقل شد.")
        }
    }

    fun testAndSaveGeminiKey(apiKey: String, model: String) {
        if (apiKey.isBlank()) {
            _aiKeyTestState.value = AiKeyTestState.Error("لطفاً کلید API را وارد کنید.")
            return
        }
        viewModelScope.launch {
            _aiKeyTestState.value = AiKeyTestState.Testing
            when (val res = repository.testAndSaveGeminiKey(apiKey, model)) {
                is GeminiResult.Success -> {
                    _aiKeyTestState.value = AiKeyTestState.Success(res.data)
                    _snackbarEvents.emit("کلید شخصی Gemini با موفقیت ذخیره و فعال شد.")
                }
                is GeminiResult.Error -> {
                    _aiKeyTestState.value = AiKeyTestState.Error(res.messageFa)
                }
            }
        }
    }

    fun clearGeminiKey() {
        viewModelScope.launch {
            repository.clearGeminiKey()
            _aiKeyTestState.value = AiKeyTestState.Idle
            _snackbarEvents.emit("کلید هوش مصنوعی حذف شد. فیلتر کاملاً آفلاین ادامه می‌یابد.")
        }
    }

    fun setAiAutoReview(enabled: Boolean) {
        viewModelScope.launch { repository.setAiAutoReview(enabled) }
    }

    fun setStrictness(strictness: FilterStrictness) {
        viewModelScope.launch {
            repository.setStrictness(strictness)
            _snackbarEvents.emit("حساسیت فیلتر روی «${strictness.titleFa}» تنظیم شد.")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _optimisticThemeMode.value = mode
        viewModelScope.launch {
            repository.setThemeMode(mode)
            _optimisticThemeMode.value = null
        }
    }

    fun toggleLightDarkQuick(currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        setThemeMode(next)
    }

    fun setSelectedFontKey(fontKey: String) {
        viewModelScope.launch {
            repository.setSelectedFontKey(fontKey)
            _snackbarEvents.emit("فونت برنامه بروزرسانی شد.")
        }
    }

    fun setThemeSkin(skin: AppThemeSkin) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("تغییر پوسته‌های رنگی")
            return
        }
        viewModelScope.launch {
            repository.setThemeSkin(skin)
        }
    }

    fun setFontScale(scale: AppFontScale) {
        viewModelScope.launch {
            repository.setFontScale(scale)
        }
    }

    fun setCornerStyle(style: AppCornerStyle) {
        viewModelScope.launch {
            repository.setCornerStyle(style)
        }
    }

    fun setUiDensity(density: UiDensityMode) {
        viewModelScope.launch {
            repository.setUiDensity(density)
        }
    }

    fun setCardVisualStyle(style: CardVisualStyle) {
        viewModelScope.launch {
            repository.setCardVisualStyle(style)
        }
    }

    fun setAmoledDarkEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAmoledDarkEnabled(enabled)
        }
    }

    fun setChatBubbleStyle(style: ChatBubbleStyle) {
        viewModelScope.launch {
            repository.setChatBubbleStyle(style)
        }
    }

    fun applyAppearancePreset(
        presetNameFa: String,
        skin: AppThemeSkin,
        themeMode: ThemeMode,
        amoledDarkEnabled: Boolean,
        cornerStyle: AppCornerStyle,
        cardVisualStyle: CardVisualStyle,
        chatBubbleStyle: ChatBubbleStyle,
        fontScale: AppFontScale,
        uiDensity: UiDensityMode
    ) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("بسته‌های ظاهری آماده")
            return
        }
        _optimisticThemeMode.value = themeMode
        viewModelScope.launch {
            repository.applyAppearancePreset(
                skin = skin,
                themeMode = themeMode,
                amoledDarkEnabled = amoledDarkEnabled,
                cornerStyle = cornerStyle,
                cardVisualStyle = cardVisualStyle,
                chatBubbleStyle = chatBubbleStyle,
                fontScale = fontScale,
                uiDensity = uiDensity
            )
            _optimisticThemeMode.value = null
            _snackbarEvents.emit("بسته ظاهری «$presetNameFa» اعمال شد.")
        }
    }

    fun resetAppearanceDefaults() {
        viewModelScope.launch {
            repository.resetAppearanceDefaults()
            _optimisticThemeMode.value = null
            _snackbarEvents.emit("پوسته و تنظیمات ظاهری به حالت استاندارد بازنشانی شد.")
        }
    }

    fun setNotifyImportantSms(enabled: Boolean) {
        viewModelScope.launch { repository.setNotifyImportantSms(enabled) }
    }

    fun setAutoMarkAdsRead(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoMarkAdsRead(enabled) }
    }

    fun setDeliveryReportEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setDeliveryReportEnabled(enabled) }
    }

    fun setSmsSignature(signature: String) {
        viewModelScope.launch {
            repository.setSmsSignature(signature)
            _snackbarEvents.emit("امضای پیامک ذخیره شد.")
        }
    }

    fun addQuickReply(text: String, category: QuickReplyCategory = QuickReplyCategory.GENERAL) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val current = settings.value.quickReplyItems
        if (current.any { it.text == clean }) {
            viewModelScope.launch { _snackbarEvents.emit("این جمله از قبل در لیست وجود دارد.") }
            return
        }
        val newItem = QuickReplyItem(
            id = "qr_${System.currentTimeMillis()}_${clean.hashCode()}",
            text = clean,
            category = category
        )
        viewModelScope.launch {
            repository.saveQuickReplyItems(current + newItem)
            _snackbarEvents.emit("پاسخ سریع جدید اضافه شد.")
        }
    }

    fun updateQuickReply(id: String, newText: String, category: QuickReplyCategory) {
        val clean = newText.trim()
        if (clean.isEmpty()) return
        val current = settings.value.quickReplyItems.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return
        if (current.withIndex().any { (i, item) -> i != index && item.text == clean }) {
            viewModelScope.launch { _snackbarEvents.emit("جمله تکراری در لیست وجود دارد.") }
            return
        }
        current[index] = current[index].copy(text = clean, category = category)
        viewModelScope.launch {
            repository.saveQuickReplyItems(current)
            _snackbarEvents.emit("پاسخ سریع ویرایش شد.")
        }
    }

    fun deleteQuickReply(id: String) {
        val current = settings.value.quickReplyItems.filterNot { it.id == id }
        viewModelScope.launch {
            repository.saveQuickReplyItems(current)
            _snackbarEvents.emit("پاسخ سریع حذف شد.")
        }
    }

    fun deleteQuickRepliesBatch(ids: List<String>) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val current = settings.value.quickReplyItems.filterNot { it.id in idSet }
        viewModelScope.launch {
            repository.saveQuickReplyItems(current)
            _snackbarEvents.emit("${idSet.size} پاسخ سریع حذف شد.")
        }
    }

    fun moveQuickReply(fromIndex: Int, toIndex: Int) {
        val current = settings.value.quickReplyItems.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        viewModelScope.launch {
            repository.saveQuickReplyItems(current)
        }
    }

    fun resetQuickRepliesToDefaults() {
        viewModelScope.launch {
            repository.resetQuickRepliesToDefaults()
            _snackbarEvents.emit("لیست پاسخ‌های سریع به حالت پیش‌فرض بازگردانی شد.")
        }
    }

    fun addCustomRule(value: String, type: SenderRuleType) {
        if (value.isBlank()) return
        viewModelScope.launch {
            val res = repository.addCustomRule(value, type)
            res.onSuccess {
                SepareWidgetProvider.requestUpdate(getApplication())
                if (type == SenderRuleType.BLACKLIST) {
                    scheduleBackgroundAdSenderSync()
                }
                _snackbarEvents.emit("قانون جدید اضافه و روی پیامک‌ها اعمال شد.")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "ثبت قانون انجام نشد.")
            }
        }
    }

    fun addSimultaneousRules(whitelistInput: String, blacklistInput: String, keywordInput: String) {
        viewModelScope.launch {
            val res = repository.addSimultaneousRules(whitelistInput, blacklistInput, keywordInput)
            res.onSuccess { count ->
                SepareWidgetProvider.requestUpdate(getApplication())
                if (blacklistInput.isNotBlank()) {
                    scheduleBackgroundAdSenderSync()
                }
                _snackbarEvents.emit("$count قانون به‌صورت همزمان ثبت و روی پیامک‌ها اعمال شد.")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "ثبت قوانین انجام نشد.")
            }
        }
    }

    fun updateCustomRule(ruleId: Long, value: String, type: SenderRuleType) {
        if (value.isBlank()) return
        viewModelScope.launch {
            val res = repository.updateCustomRule(ruleId, value, type)
            res.onSuccess {
                SepareWidgetProvider.requestUpdate(getApplication())
                _snackbarEvents.emit("قانون ویرایش و روی پیامک‌ها اعمال شد.")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "ویرایش قانون انجام نشد.")
            }
        }
    }

    fun deleteRule(ruleId: Long) {
        viewModelScope.launch {
            repository.deleteRule(ruleId)
            SepareWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun toggleRuleEnabled(ruleId: Long, isEnabled: Boolean) {
        viewModelScope.launch {
            repository.setRuleEnabled(ruleId, isEnabled)
            SepareWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun deleteRulesBatch(ruleIds: List<Long>) {
        if (ruleIds.isEmpty()) return
        viewModelScope.launch {
            repository.deleteRulesByIds(ruleIds)
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit("${ruleIds.size} قانون حذف و پیامک‌ها بازبینی شدند.")
        }
    }

    fun reapplyAllRulesNow() {
        viewModelScope.launch {
            repository.reapplyAllRulesNow()
            SepareWidgetProvider.requestUpdate(getApplication())
            scheduleBackgroundAdSenderSync()
            _snackbarEvents.emit("تمام پیامک‌ها بر اساس قوانین شخصی بازبینی شدند.")
        }
    }

    fun restoreDefaultAntiSpamRules() {
        viewModelScope.launch {
            val addedCount = repository.restoreDefaultAntiSpamRules()
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit(
                if (addedCount > 0) {
                    "$addedCount قانون پیش‌فرض ضدتبلیغ اضافه و پیامک‌ها بازبینی شدند."
                } else {
                    "تمام قوانین پیش‌فرض ضدتبلیغ از قبل فعال هستند."
                }
            )
        }
    }

    suspend fun unlockAppWithPin(enteredPin: String): Boolean = withContext(Dispatchers.Default) {
        val current = settings.value
        val s = if (current.pinHash.isNotBlank() && current.pinSalt.isNotBlank()) {
            current
        } else {
            repository.settings.first()
        }
        val cleanEntered = enteredPin.trim()
        val ok = SecurityLockHelper.verifyPin(cleanEntered, s.pinSalt, s.pinHash)
        if (ok) {
            if (s.pinLength == 0 && cleanEntered.length in 4..8) {
                runCatching { repository.saveResolvedPinLength(cleanEntered.length) }
            }
            _isUnlockedThisSession.value = true
        }
        ok
    }

    fun unlockAppWithBiometric() {
        _isUnlockedThisSession.value = true
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricLockEnabled(enabled)
            _snackbarEvents.emit(
                if (enabled) "ورود بیومتریک (اثر انگشت / چهره) فعال شد."
                else "ورود بیومتریک غیرفعال شد."
            )
        }
    }

    fun setDndEnabled(enabled: Boolean) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حالت مزاحم نشوید هوشمند")
            return
        }
        viewModelScope.launch {
            repository.setDndEnabled(enabled)
            _snackbarEvents.emit(
                if (enabled) "حالت مزاحم نشوید هوشمند فعال شد."
                else "حالت مزاحم نشوید هوشمند غیرفعال شد."
            )
        }
    }

    /** روشن/خاموش کردن سینک خودکار روزانه بانک اسپم، تبلیغات و کلاهبرداری از سرور */
    fun setSpamBankAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSpamBankAutoSyncEnabled(enabled)
            if (enabled) {
                runCatching { SpamBankSyncScheduler.rescheduleFromPrefs(getApplication()) }
                _snackbarEvents.emit("بروزرسانی خودکار بانک اسپم فعال شد (هر ۲۴ ساعت).")
            } else {
                runCatching { SpamBankSyncScheduler.cancelSync(getApplication()) }
                _snackbarEvents.emit("بروزرسانی خودکار بانک اسپم غیرفعال شد؛ دیتابیس شماره‌های مشکوک دیگر بروز نمی‌شود.")
            }
        }
    }

    private fun currentChatExportAppearance(): ChatExportAppearance {
        val current = settings.value
        return ChatExportAppearance.fromTheme(
            themeSkin = current.themeSkin,
            bubbleStyle = current.chatBubbleStyle,
            selectedFontKey = current.selectedFontKey
        )
    }

    /** خروجی گرفتن از کل گفتگوی جاری به صورت PDF شبیه‌سازی‌شده چت یا متن برای اشتراک‌گذاری */
    fun exportConversation(
        normalizedSender: String,
        displayTitle: String,
        rawAddress: String = displayTitle,
        format: ChatExportFormat,
        onResult: (java.io.File?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val messages = repository.observeThreadMessages(normalizedSender).first()
            if (messages.isEmpty()) {
                withContext(Dispatchers.Main) { onResult(null) }
                return@launch
            }
            val appearance = currentChatExportAppearance()
            val file = runCatching {
                ChatExportManager.exportThread(
                    context = getApplication(),
                    displayTitle = displayTitle,
                    messages = messages,
                    format = format,
                    rawAddress = rawAddress,
                    appearance = appearance
                )
            }.getOrNull()
            withContext(Dispatchers.Main) { onResult(file) }
        }
    }

    /** ذخیره مستقیم PDF شبیه‌سازی‌شده گفتگو در مسیر انتخابی کاربر (SAF) */
    fun exportConversationPdfToUri(
        normalizedSender: String,
        displayTitle: String,
        rawAddress: String,
        targetUri: Uri
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val messages = repository.observeThreadMessages(normalizedSender).first()
            if (messages.isEmpty()) {
                _snackbarEvents.emit("پیامی برای خروجی گرفتن در این گفتگو وجود ندارد.")
                return@launch
            }
            val app = getApplication<Application>()
            val appearance = currentChatExportAppearance()
            val ok = runCatching {
                app.contentResolver.openOutputStream(targetUri)?.use { out ->
                    ChatExportManager.writePdfToOutputStream(
                        context = app,
                        outputStream = out,
                        displayTitle = displayTitle,
                        rawAddress = rawAddress,
                        messages = messages,
                        appearance = appearance
                    )
                } ?: false
            }.getOrDefault(false)
            _snackbarEvents.emit(
                if (ok) "فایل PDF گفتگو با موفقیت ذخیره شد."
                else "ذخیره فایل PDF گفتگو ناموفق بود."
            )
        }
    }

    /** آماده‌سازی پیام‌ها و ظاهر گفتگو برای چاپ مستقیم با PrintManager */
    fun prepareConversationForPrint(
        normalizedSender: String,
        onLoaded: (messages: List<SmsEntity>, appearance: ChatExportAppearance) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val messages = repository.observeThreadMessages(normalizedSender).first()
            val appearance = currentChatExportAppearance()
            withContext(Dispatchers.Main) {
                onLoaded(messages, appearance)
            }
        }
    }

    fun setDndQuietHours(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حالت مزاحم نشوید هوشمند")
            return
        }
        viewModelScope.launch {
            repository.setDndQuietHours(startHour, startMinute, endHour, endMinute)
            _snackbarEvents.emit("بازه ساعات استراحت ذخیره شد.")
        }
    }

    fun markHomeShortcutPrompted() {
        viewModelScope.launch {
            repository.setHomeShortcutPrompted(true)
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _snackbarEvents.emit(message)
        }
    }

    fun enableAppLockWithPin(pin: String) {
        val clean = pin.trim().take(8)
        if (clean.length < 4) return
        viewModelScope.launch {
            repository.enableAppLockWithPin(clean)
            _isUnlockedThisSession.value = true
            _snackbarEvents.emit("قفل امنیتی رمز عبور با موفقیت فعال شد.")
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            repository.disableAppLock()
            _snackbarEvents.emit("قفل امنیتی غیرفعال شد.")
        }
    }

    fun setPrivacyScreenShield(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPrivacyScreenShield(enabled)
            _snackbarEvents.emit(
                if (enabled) "محافظت از صفحه (ضد اسکرین‌شات) فعال شد."
                else "محافظت ضد اسکرین‌شات غیرفعال شد."
            )
        }
    }

    fun setConfirmBeforeSend(enabled: Boolean) {
        viewModelScope.launch { repository.setConfirmBeforeSend(enabled) }
    }

    fun setBlockLinksFromUnknown(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBlockLinksFromUnknown(enabled)
            _snackbarEvents.emit(
                if (enabled) "مسدودسازی پیامک‌های لینک‌دار ناشناس فعال شد."
                else "فیلتر لینک‌های ناشناس خاموش شد."
            )
        }
    }

    fun setAlwaysTrustContacts(enabled: Boolean) {
        viewModelScope.launch { repository.setAlwaysTrustContacts(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            repository.setKeepScreenOn(enabled)
            _snackbarEvents.emit(
                if (enabled) "صفحه نمایش هنگام استفاده از برنامه روشن می‌ماند."
                else "تنظیم روشن ماندن صفحه نمایش خاموش شد."
            )
        }
    }

    fun setAdAutoDeleteDays(days: Int) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف خودکار تبلیغات")
            return
        }
        viewModelScope.launch {
            repository.setAdAutoDeleteDays(days)
            AdAutoDeleteManager.scheduleNextCleanup(getApplication())
            _snackbarEvents.emit(
                if (days == 0) "پاکسازی خودکار تبلیغات قدیمی خاموش شد."
                else "تبلیغات قدیمی‌تر از ${days} روز به‌صورت خودکار حذف می‌شوند."
            )
        }
    }

    fun setAdAutoDeleteConfig(enabled: Boolean, minutes: Int) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف خودکار تبلیغات")
            return
        }
        viewModelScope.launch {
            val deletedNow = repository.setAdAutoDeleteConfig(enabled, minutes)
            AdAutoDeleteManager.scheduleNextCleanup(getApplication())
            val label = UserPreferencesRepository.formatAdAutoDeleteDurationFa(minutes)
            _snackbarEvents.emit(
                when {
                    !enabled -> "حذف خودکار تبلیغات خاموش شد."
                    deletedNow > 0 -> "حذف خودکار روی $label تنظیم و $deletedNow تبلیغ قدیمی پاکسازی شد."
                    else -> "حذف خودکار تبلیغات روی بازه $label فعال شد."
                }
            )
        }
    }

    fun runManualAdCleanupNow() {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("حذف خودکار تبلیغات")
            return
        }
        viewModelScope.launch {
            val s = settings.value
            val minutes = when {
                s.adAutoDeleteEnabled && s.adAutoDeleteMinutes > 0 -> s.adAutoDeleteMinutes
                s.adAutoDeleteDays > 0 -> s.adAutoDeleteDays * 24 * 60
                else -> 7 * 24 * 60
            }
            val deleted = repository.cleanupOldBlockedAdsByMinutes(minutes)
            _snackbarEvents.emit("$deleted تبلیغ قدیمی پاکسازی شد.")
        }
    }

    fun markMessageAsRead(sms: SmsEntity) {
        viewModelScope.launch {
            repository.markMessagesAsRead(listOf(sms.id))
            if (isVipActiveNow()) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            } else {
                UnreadTickerService.stop(getApplication())
            }
            SepareWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun setDashboardUnreadTickerEnabled(enabled: Boolean) {
        if (enabled && !isVipActiveNow()) {
            emitVipLockedMessage("کادر گردشی پیام‌های خوانده‌نشده داشبورد")
            return
        }
        viewModelScope.launch {
            repository.setDashboardUnreadTickerEnabled(enabled)
        }
    }

    fun setUnreadTickerIntervalSeconds(seconds: Int) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("بازه تغییر پیام‌های خوانده‌نشده")
            return
        }
        viewModelScope.launch {
            repository.setUnreadTickerIntervalSeconds(seconds)
            if (settings.value.unreadNotifTickerEnabled && isVipActiveNow()) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            }
        }
    }

    fun setUnreadNotifTickerEnabled(enabled: Boolean) {
        if (enabled && !isVipActiveNow()) {
            emitVipLockedMessage("اعلان گردشی پیام‌های خوانده‌نشده")
            UnreadTickerService.stop(getApplication())
            return
        }
        viewModelScope.launch {
            repository.setUnreadNotifTickerEnabled(enabled)
            if (enabled && isVipActiveNow()) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            } else {
                UnreadTickerService.stop(getApplication())
            }
        }
    }

    fun setUnreadNotifShowContent(showContent: Boolean) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("اعلان گردشی پیام‌های خوانده‌نشده")
            return
        }
        viewModelScope.launch {
            repository.setUnreadNotifShowContent(showContent)
            if (settings.value.unreadNotifTickerEnabled) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            }
        }
    }

    fun setUnreadNotifOngoing(ongoing: Boolean) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("اعلان گردشی پیام‌های خوانده‌نشده")
            return
        }
        viewModelScope.launch {
            repository.setUnreadNotifOngoing(ongoing)
            if (settings.value.unreadNotifTickerEnabled) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            }
        }
    }

    fun setUnreadNotifPauseInDnd(pause: Boolean) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("اعلان گردشی پیام‌های خوانده‌نشده")
            return
        }
        viewModelScope.launch {
            repository.setUnreadNotifPauseInDnd(pause)
            if (settings.value.unreadNotifTickerEnabled) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            }
        }
    }

    fun setUnreadNotifFilterMode(mode: UnreadNotifFilterMode) {
        if (!isVipActiveNow()) {
            emitVipLockedMessage("اعلان گردشی پیام‌های خوانده‌نشده")
            return
        }
        viewModelScope.launch {
            repository.setUnreadNotifFilterMode(mode)
            if (settings.value.unreadNotifTickerEnabled) {
                UnreadTickerService.ensureRunningOrFallback(getApplication())
            }
        }
    }

    // #24 Archive Conversations
    fun updateArchiveSearch(query: String) {
        _archiveSearchQuery.value = query
        _archiveLimit.value = PAGE_SIZE
    }

    fun loadMoreArchived() {
        if (hasMoreArchived.value) {
            _archiveLimit.value += PAGE_SIZE
        }
    }

    fun archiveThread(normalizedSender: String) {
        viewModelScope.launch {
            repository.setThreadArchived(normalizedSender, true)
            _selectedThreadKeys.value = _selectedThreadKeys.value - normalizedSender
            if (_activeThreadSender.value == normalizedSender) {
                _activeThreadSender.value = null
            }
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit("گفتگو به بخش بایگانی منتقل شد.")
        }
    }

    fun unarchiveThread(normalizedSender: String) {
        viewModelScope.launch {
            repository.setThreadArchived(normalizedSender, false)
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit("گفتگو از بایگانی خارج و به صندوق اصلی بازگردانده شد.")
        }
    }

    // #1 Compound & Regex Rules
    fun addCompoundRule(spec: CompoundRuleSpec) {
        if (!spec.isMeaningful) {
            notifyMessage("حداقل یک شرط فرستنده یا متن برای قانون ترکیبی مشخص کنید.")
            return
        }
        if (spec.senderMode == CompoundSenderMode.REGEX && spec.senderPattern.isNotBlank()) {
            val check = AdvancedRuleEngine.validateRegexPattern(spec.senderPattern)
            if (check.isFailure) {
                notifyMessage(check.exceptionOrNull()?.message ?: "الگوی Regex فرستنده نامعتبر است.")
                return
            }
        }
        if (spec.bodyRegex.isNotBlank()) {
            val check = AdvancedRuleEngine.validateRegexPattern(spec.bodyRegex)
            if (check.isFailure) {
                notifyMessage(check.exceptionOrNull()?.message ?: "الگوی Regex متن نامعتبر است.")
                return
            }
        }
        val encoded = AdvancedRuleEngine.encodeCompoundRule(spec)
        addCustomRule(encoded, SenderRuleType.REGEX_COMPOUND)
    }

    fun updateCompoundRule(ruleId: Long, spec: CompoundRuleSpec) {
        if (!spec.isMeaningful) {
            notifyMessage("حداقل یک شرط فرستنده یا متن برای قانون ترکیبی مشخص کنید.")
            return
        }
        if (spec.senderMode == CompoundSenderMode.REGEX && spec.senderPattern.isNotBlank()) {
            val check = AdvancedRuleEngine.validateRegexPattern(spec.senderPattern)
            if (check.isFailure) {
                notifyMessage(check.exceptionOrNull()?.message ?: "الگوی Regex فرستنده نامعتبر است.")
                return
            }
        }
        if (spec.bodyRegex.isNotBlank()) {
            val check = AdvancedRuleEngine.validateRegexPattern(spec.bodyRegex)
            if (check.isFailure) {
                notifyMessage(check.exceptionOrNull()?.message ?: "الگوی Regex متن نامعتبر است.")
                return
            }
        }
        val encoded = AdvancedRuleEngine.encodeCompoundRule(spec)
        updateCustomRule(ruleId, encoded, SenderRuleType.REGEX_COMPOUND)
    }

    // #5 On-device learning reset
    fun resetOnDeviceLearning() {
        viewModelScope.launch {
            repository.resetOnDeviceLearning()
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit("حافظه یادگیری خودکار بازنشانی و پیامک‌ها بازبینی شدند.")
        }
    }

    // #6 Rule Pack Export / Import
    fun exportRulePackToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val json = repository.exportRulePackJson()
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("دسترسی به مسیر ذخیره‌سازی برقرار نشد.")
            }
            res.onSuccess {
                _snackbarEvents.emit("بسته قوانین شخصی با موفقیت ذخیره شد.")
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "ذخیره بسته قوانین ناموفق بود.")
            }
        }
    }

    fun importRulePackFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val raw = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                } ?: error("خواندن فایل بسته قوانین ممکن نشد.")
                repository.importRulePackJson(raw).getOrThrow()
            }
            res.onSuccess { inserted ->
                SepareWidgetProvider.requestUpdate(getApplication())
                _snackbarEvents.emit(
                    if (inserted > 0) "$inserted قانون جدید از بسته قوانین وارد و اعمال شد."
                    else "قوانین بسته از قبل وجود داشتند؛ نگاشت تب‌ها به‌روزرسانی شد."
                )
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "وارد کردن بسته قوانین ناموفق بود.")
            }
        }
    }

    // #7 Community Blocklist Sync
    fun setCommunityBlocklistUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty()) {
            val validRes = SecurityLockHelper.validateHttpsEndpointUrl(trimmed)
            if (validRes.isFailure) {
                notifyMessage(validRes.exceptionOrNull()?.message ?: "آدرس لیست عمومی باید با HTTPS معتبر و امن باشد.")
                return
            }
        }
        viewModelScope.launch {
            repository.setCommunityBlocklistUrl(trimmed)
            _snackbarEvents.emit(
                if (trimmed.isEmpty()) "آدرس لیست عمومی پاک شد."
                else "آدرس لیست عمومی ذخیره شد."
            )
        }
    }

    fun syncCommunityBlocklistNow() {
        if (_isSyncingCommunityBlocklist.value) return
        viewModelScope.launch {
            _isSyncingCommunityBlocklist.value = true
            try {
                val res = repository.syncCommunityBlocklist()
                res.onSuccess { added ->
                    SepareWidgetProvider.requestUpdate(getApplication())
                    _snackbarEvents.emit(
                        if (added > 0) "$added قانون جدید از لیست عمومی دریافت و اعمال شد."
                        else "لیست عمومی بررسی شد؛ قانون جدیدی وجود نداشت."
                    )
                }.onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "همگام‌سازی لیست عمومی ناموفق بود.")
                }
            } finally {
                _isSyncingCommunityBlocklist.value = false
            }
        }
    }

    // #2 White-Quarantine for Bulk Shortcodes
    fun setWhiteQuarantineBulkEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setWhiteQuarantineBulkEnabled(enabled)
            SepareWidgetProvider.requestUpdate(getApplication())
            _snackbarEvents.emit(
                if (enabled) "حالت قرنطینه سفید سرشماره‌های انبوه فعال شد."
                else "حالت قرنطینه سفید غیرفعال شد."
            )
        }
    }

    // #3 Expired OTP Cleanup
    fun setOtpAutoExpireConfig(hours: Int, action: OtpExpireAction) {
        viewModelScope.launch {
            repository.setOtpAutoExpireConfig(hours, action)
            _snackbarEvents.emit(
                if (hours == 0) "پاکسازی خودکار کدهای تایید خاموش شد."
                else "کدهای تایید منقضی پس از $hours ساعت (${action.titleFa}) پاکسازی می‌شوند."
            )
        }
    }

    fun runExpiredOtpCleanupNow() {
        viewModelScope.launch {
            val s = settings.value
            val hours = s.otpAutoExpireHours.takeIf { it > 0 } ?: 24
            val affected = repository.runExpiredOtpCleanup(hours, s.otpExpireAction)
            _snackbarEvents.emit(
                if (affected > 0) "$affected پیامک کد تایید منقضی پاکسازی شد."
                else "کد تایید منقضی‌شده‌ای برای پاکسازی یافت نشد."
            )
        }
    }

    // #4 OTP Auto-Copy & Floating Pill
    fun setAutoCopyOtpOnReceive(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoCopyOtpOnReceive(enabled)
            _snackbarEvents.emit(
                if (enabled) "کپی خودکار کد تایید هنگام دریافت فعال شد."
                else "کپی خودکار کد تایید غیرفعال شد."
            )
        }
    }

    fun setFloatingOtpOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFloatingOtpOverlayEnabled(enabled)
            _snackbarEvents.emit(
                if (enabled) "نمایش حباب شناور کد تایید فعال شد."
                else "نمایش حباب شناور کد تایید غیرفعال شد."
            )
        }
    }

    fun setAlwaysShowOtpNotifications(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlwaysShowOtpNotifications(enabled)
            _snackbarEvents.emit(
                if (enabled) "نمایش اعلان کد تایید (حتی در تبلیغات و DND) فعال شد."
                else "نمایش اجباری کد تایید برای پیام‌های تبلیغاتی غیرفعال شد."
            )
        }
    }

    fun dismissInAppOtpPill() {
        OtpFloatingPillManager.dismissInAppPill()
    }

    // #30 Smart Auto-Responder
    fun setAutoResponderConfig(enabled: Boolean, message: String) {
        viewModelScope.launch {
            repository.setAutoResponderConfig(enabled, message)
            _snackbarEvents.emit(
                if (enabled) "پاسخگوی خودکار (رانندگی/جلسه) ذخیره و فعال شد."
                else "تنظیمات پاسخگوی خودکار ذخیره شد (غیرفعال)."
            )
        }
    }

    // #36 Per-Sender Notification Privacy
    fun setSenderNotificationPrivacy(normalizedSender: String, mode: SenderPrivacyMode) {
        viewModelScope.launch {
            repository.setSenderNotificationPrivacy(normalizedSender, mode)
            _snackbarEvents.emit("سطح حریم خصوصی اعلان فرستنده روی «${mode.titleFa}» تنظیم شد.")
        }
    }

    // #45 Dashboard Customization
    fun saveDashboardCustomization(tileOrder: List<String>, hiddenTiles: Set<String>) {
        viewModelScope.launch {
            repository.saveDashboardCustomization(tileOrder, hiddenTiles)
            _snackbarEvents.emit("چیدمان کاشی‌های داشبورد ذخیره شد.")
        }
    }

    fun resetDashboardCustomization() {
        viewModelScope.launch {
            repository.resetDashboardCustomization()
            _snackbarEvents.emit("چیدمان داشبورد به حالت پیش‌فرض بازنشانی شد.")
        }
    }

    // #50 Interactive Onboarding Tour
    fun completeOnboardingTour() {
        repository.setOnboardingCompletedSync(true)
        viewModelScope.launch(Dispatchers.IO) {
            repository.setOnboardingCompleted(true)
            val snap = DefaultSmsHelper.getPermissionSnapshot(getApplication())
            _permissionSnapshot.value = snap
            val currentSettings = repository.settings.first()
            if (!currentSettings.isAccountLoggedIn && snap.hasSimReadPermissions) {
                runSetupPreStepSafely { accountCoordinator.registerGuestFromSimAfterPermissionsIfNeeded() }
            }
            fullSetupSyncMutex.withLock {
                runSetupPreStepSafely { repository.ensureQuickRepliesCatalogUpgraded() }
                runSetupPreStepSafely { repository.ensureDefaultAntiSpamRulesSeeded() }
                val latestSettings = repository.settings.first()
                if (latestSettings.lastPeriodicSpamSyncAt == 0L) {
                    runSetupPreStepSafely {
                        accountCoordinator.bootstrapAndSync(
                            force = true,
                            syncSpamBankIfNeeded = false
                        )
                    }
                    runSetupPreStepSafely {
                        accountCoordinator.syncCloudSpamBankSuspend(
                            showUiProgress = false,
                            emitNotificationToast = false,
                            reclassifyAfterSync = !snap.hasReadSms
                        )
                    }
                    if (snap.hasReadSms) {
                        syncDeviceInboxInternal(
                            silent = true,
                            markDefaultSyncDoneOnSuccess = snap.isDefaultSmsApp,
                            forceReclassifyExisting = true
                        )
                    }
                }
            }
        }
    }

    fun replayOnboardingTour() {
        repository.setOnboardingCompletedSync(false)
        viewModelScope.launch {
            repository.setOnboardingCompleted(false)
        }
    }

    // Account (Phone + Full Name Sign-In) & Cafe Bazaar Subscription (Independent) Actions
    fun refreshBackendBootstrap() = accountCoordinator.bootstrapAndSync(
        force = true,
        syncSpamBankIfNeeded = false
    )

    fun refreshSubscriptionScreenData() = accountCoordinator.refreshSubscriptionScreenData()
    fun signInWithPhone(
        phone: String,
        password: String,
        fullName: String = "",
        isRegisterMode: Boolean = false
    ) = accountCoordinator.signInWithPhone(
        phone = phone,
        password = password,
        fullName = fullName,
        isRegisterMode = isRegisterMode
    )

    fun saveAccountProfile(
        fullName: String,
        phone: String,
        currentPassword: String = "",
        newPassword: String = ""
    ) = accountCoordinator.saveAccountProfile(
        fullName = fullName,
        phone = phone,
        currentPassword = currentPassword,
        newPassword = newPassword
    )
    fun logoutAccount() = accountCoordinator.logout()
    fun subscribeWithBazaar(
        registry: ActivityResultRegistry,
        plan: SubscriptionPlanDto
    ) = accountCoordinator.subscribeWithBazaar(registry, plan)
    fun restoreBazaarPurchases() = accountCoordinator.restoreBazaarPurchases()
    fun clearPromoMessages() = accountCoordinator.clearPromoMessages()
    fun retryPendingBazaarVerification() = accountCoordinator.retryPendingBazaarVerification()
    fun redeemPromoCode(code: String) = accountCoordinator.redeemPromoCode(code)
    fun revokeConnectedDevice(deviceId: Long) = accountCoordinator.revokeDevice(deviceId)
    fun syncVipCloudBlocklistNow(onNeedVip: () -> Unit = {}) = accountCoordinator.syncVipCloudBlocklistNow(onNeedVip)
    fun syncDeviceAndCloudNow() {
        viewModelScope.launch(Dispatchers.IO) {
            fullSetupSyncMutex.withLock {
                runSetupPreStepSafely { repository.ensureDefaultAntiSpamRulesSeeded() }
                runSetupPreStepSafely {
                    accountCoordinator.syncCloudSpamBankSuspend(
                        showUiProgress = true,
                        emitNotificationToast = true,
                        reclassifyAfterSync = false
                    )
                }
                syncDeviceInboxInternal(
                    silent = false,
                    markDefaultSyncDoneOnSuccess = DefaultSmsHelper.isDefaultSmsApp(getApplication()),
                    forceReclassifyExisting = true
                )
            }
        }
    }
    fun dismissRemoteDialog(dialog: RemoteDialogDto) = accountCoordinator.dismissRemoteDialog(dialog)
    fun markServerNotificationsRead() = accountCoordinator.markServerNotificationsRead()
    fun markServerNotificationRead(notificationId: Long) = accountCoordinator.markServerNotificationRead(notificationId)
    fun dismissAccountBlockedMessage() = accountCoordinator.dismissAccountBlockedMessage()
    fun clearAccountFeedback() = accountCoordinator.clearAccountFeedback()
    fun clearSubscriptionFeedback() = accountCoordinator.clearSubscriptionFeedback()

    override fun onCleared() {
        accountCoordinator.clear()
        super.onCleared()
    }
}
