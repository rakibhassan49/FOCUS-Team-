package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.BookmarkedNewsDao
import com.example.data.local.BookmarkedNewsEntity
import com.example.data.local.CachedNewsDao
import com.example.data.local.CachedNewsEntity
import com.example.data.local.ClientOfflineEntity
import com.example.data.local.FollowUpTaskEntity
import com.example.data.local.OfflineCacheDao
import com.example.data.local.OfflineCacheEntity
import com.example.data.local.OfflineJsonCache
import com.example.data.local.SyncStatus
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.ChallengeConfig
import com.example.data.model.ChallengeStats
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.InventoryDistribution
import com.example.data.model.InventoryPayment
import com.example.data.model.InventoryStock
import com.example.data.model.NotificationItem
import com.example.data.model.PhoneRegistryEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.model.SchoolTipReadReceipt
import com.example.data.model.TargetConfig
import com.example.data.model.TeamMeeting
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.data.remote.FocusAiService
import com.example.data.remote.IdraPortalGateway
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.NewsArticle
import com.example.data.remote.RssNewsService
import com.example.data.repository.IdraPolicyRepository
import com.example.data.repository.InventoryAndSchoolRepository
import com.example.data.repository.LeaderCodeNotFoundException
import com.example.data.repository.OfflineClientSyncRepository
import com.example.data.repository.OpsAndChatRepository
import com.example.data.repository.ProspectRepository
import com.example.data.repository.UserAndTeamRepository
import com.example.domain.backup.BackupBundle
import com.example.domain.backup.BackupSummary
import com.example.domain.backup.FocusBackupManager
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.behavior.DailyBehaviorRecord
import com.example.domain.behavior.UserBehaviorCoach
import com.example.domain.behavior.YesterdayBriefReport
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.Designation
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.challenge.ChallengeIntelligenceReport
import com.example.domain.challenge.ChallengeLifecycleState
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.policy.IdraInsuranceCatalog
import com.example.domain.policy.IdraPortalParseOutcome
import com.example.domain.policy.LifeInsuranceCompany
import com.example.domain.policy.PolicySearchQuery
import com.example.domain.policy.PolicySearchResult
import com.example.domain.policy.PolicySearchUiState
import com.example.domain.time.BangladeshTime
import com.example.domain.update.ApkDownloadState
import com.example.domain.update.ApkUpdateManager
import com.example.domain.update.AppUpdateStateStore
import com.example.domain.update.MandatoryUpdateEvaluation
import com.example.domain.widget.FocusWidgetSnapshot
import com.example.widget.FocusStatusWidgetProvider
import com.example.widget.FocusWidgetStateStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data class SyncedUpToDate(val message: String) : UpdateCheckResult
    data class BinaryUpdateAvailable(
        val latestVersionName: String,
        val releaseNotes: String,
        val updateUrl: String
    ) : UpdateCheckResult
}

data class PendingHistoryChange(
    val originValue: String,
    val originLabel: String,
    var latestValue: String,
    var latestLabel: String,
    var latestEventEpochMs: Long = BangladeshTime.nowEpochMs(),
    var latestEventBdt: String = BangladeshTime.formatNowDateTimeBn(),
    var job: Job? = null
)

private data class BehaviorBaseState(
    val user: UserProfile,
    val prospects: List<Prospect>,
    val logs: List<ActivityLog>,
    val attHistory: List<AttendanceRecord>,
    val todayAtt: AttendanceRecord?
)

data class InspectedUserDashboardState(
    val user: UserProfile,
    val prospects: List<Prospect> = emptyList(),
    val activityLogs: List<ActivityLog> = emptyList(),
    val attendanceHistory: List<AttendanceRecord> = emptyList(),
    val isLoading: Boolean = false
)

class FocusViewModel(
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String?,
    private val currentUserPhotoUrl: String?,
    private val userRepo: UserAndTeamRepository,
    private val prospectRepo: ProspectRepository,
    private val opsRepo: OpsAndChatRepository,
    private val invRepo: InventoryAndSchoolRepository,
    private val offlineSyncRepo: OfflineClientSyncRepository,
    private val aiService: FocusAiService,
    private val newsService: RssNewsService,
    private val bookmarkDao: BookmarkedNewsDao,
    private val cachedNewsDao: CachedNewsDao,
    private val networkMonitor: NetworkMonitor,
    private val offlineCacheDao: OfflineCacheDao? = null,
    private val onUnreadNotificationsReceived: ((List<NotificationItem>) -> Unit)? = null,
    private val idraPortalGateway: IdraPortalGateway? = null,
    private val appContext: android.content.Context? = null
) : ViewModel() {

    private val idraPolicyRepo: IdraPolicyRepository? = idraPortalGateway?.let {
        IdraPolicyRepository(
            userId = currentUserId,
            gateway = it,
            offlineCacheDao = offlineCacheDao
        )
    }

    private val behaviorCoachStore: BehaviorCoachStore? = appContext?.let {
        BehaviorCoachStore(it)
    }

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val pendingSyncCount: StateFlow<Int> = offlineSyncRepo.observePendingSyncCount(currentUserId)
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _diaryFeedbackMessage = MutableStateFlow<String?>(null)
    val diaryFeedbackMessage: StateFlow<String?> = _diaryFeedbackMessage.asStateFlow()

    private val _liveNews = MutableStateFlow<UiState<List<NewsArticle>>>(UiState.Loading)
    val liveNews: StateFlow<UiState<List<NewsArticle>>> = _liveNews.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateCheckResult: StateFlow<UpdateCheckResult> = _updateCheckResult.asStateFlow()

    val apkDownloadState: StateFlow<ApkDownloadState> = ApkUpdateManager.downloadState

    private val _mandatoryUpdateEval = MutableStateFlow(
        ApkUpdateManager.evaluateMandatoryUpdate(AppSettings())
    )
    val mandatoryUpdateEval: StateFlow<MandatoryUpdateEvaluation> = _mandatoryUpdateEval.asStateFlow()

    private val _tipReadReceiptsByTipId = MutableStateFlow<Map<String, List<SchoolTipReadReceipt>>>(emptyMap())
    val tipReadReceiptsByTipId: StateFlow<Map<String, List<SchoolTipReadReceipt>>> = _tipReadReceiptsByTipId.asStateFlow()

    private val _isLoadingTipReceipts = MutableStateFlow(false)
    val isLoadingTipReceipts: StateFlow<Boolean> = _isLoadingTipReceipts.asStateFlow()

    private val _inspectedUserDashboard = MutableStateFlow<InspectedUserDashboardState?>(null)
    val inspectedUserDashboard: StateFlow<InspectedUserDashboardState?> = _inspectedUserDashboard.asStateFlow()

    val policySearchCompanies: StateFlow<List<LifeInsuranceCompany>> =
        idraPolicyRepo?.companies ?: MutableStateFlow(IdraInsuranceCatalog.DEFAULT_COMPANIES)

    val recentPolicySearches: StateFlow<List<PolicySearchResult>> =
        (idraPolicyRepo?.observeHistory() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _policySearchUiState = MutableStateFlow<PolicySearchUiState>(PolicySearchUiState.Idle)
    val policySearchUiState: StateFlow<PolicySearchUiState> = _policySearchUiState.asStateFlow()

    private val _selectedReceiptDetail = MutableStateFlow<com.example.domain.policy.PolicyReceiptDetail?>(null)
    val selectedReceiptDetail: StateFlow<com.example.domain.policy.PolicyReceiptDetail?> = _selectedReceiptDetail.asStateFlow()

    private val _isLoadingReceiptDetail = MutableStateFlow(false)
    val isLoadingReceiptDetail: StateFlow<Boolean> = _isLoadingReceiptDetail.asStateFlow()

    private var lastPolicySearchQuery: PolicySearchQuery? = null
    private var policySearchJob: Job? = null
    private var receiptDetailJob: Job? = null

    private val bottomNavPrefsKey = "bottom_nav_custom_$currentUserId"
    private val lastBackupPrefsKey = "last_backup_at_bdt_$currentUserId"
    private val uiPrefs by lazy {
        appContext?.applicationContext?.getSharedPreferences("focus_ui_prefs", android.content.Context.MODE_PRIVATE)
    }
    private val _lastBackupAtBdt = MutableStateFlow(uiPrefs?.getString(lastBackupPrefsKey, null).orEmpty())
    val lastBackupAtBdt: StateFlow<String> = _lastBackupAtBdt.asStateFlow()
    private val _customBottomNavRoutes = MutableStateFlow(
        BottomNavConfig.sanitizeCustomRoutes(
            rawCustomRoutes = BottomNavConfig.decodeRoutes(uiPrefs?.getString(bottomNavPrefsKey, null)),
            isAdmin = false
        )
    )
    val customBottomNavRoutes: StateFlow<List<String>> = _customBottomNavRoutes.asStateFlow()

    private val _currentDateIso = MutableStateFlow(BangladeshTime.todayIso())
    private var lastObservedSyncVersion: Long = -1L
    private var lastAutoFinalizedChallengeKey: String = ""
    private var checkInToggleInFlight = false
    private var creatingMeetingInFlight = false
    private val _isCreatingMeeting = MutableStateFlow(false)
    val isCreatingMeeting: StateFlow<Boolean> = _isCreatingMeeting.asStateFlow()
    private var autoActivateJob: Job? = null
    private val pendingHistoryMap = mutableMapOf<String, PendingHistoryChange>()
    private val schoolReadingAccumulator = SchoolReadingAccumulator()

    private fun <T> Flow<List<T>>.withOfflineJsonCache(
        cacheKey: String,
        encode: (List<T>) -> String,
        decode: (String) -> List<T>
    ): Flow<List<T>> {
        val dao = offlineCacheDao ?: return this.catch { emitError(it); emit(emptyList()) }
        val scopedKey = "${currentUserId}_$cacheKey"
        val remoteSafe = this.catch { emitError(it); emit(emptyList()) }
        return combine(remoteSafe, dao.observeByKey(scopedKey)) { remote, cached ->
            if (remote.isNotEmpty()) {
                remote
            } else if (!isOnline.value && cached != null) {
                decode(cached.jsonPayload)
            } else {
                remote
            }
        }
    }

    private suspend fun <T> mirrorListToJsonCache(
        cacheKey: String,
        items: List<T>,
        encode: (List<T>) -> String
    ) {
        val dao = offlineCacheDao ?: return
        runCatching {
            dao.upsert(
                OfflineCacheEntity(
                    cacheKey = "${currentUserId}_$cacheKey",
                    jsonPayload = encode(items),
                    updatedAtEpochMs = BangladeshTime.nowEpochMs()
                )
            )
        }
    }

    private val remoteUserProfile: Flow<UserProfile?> = userRepo.observeCurrentUser(currentUserId)
        .catch { emitError(it); emit(null) }

    private val localUserProfileEntity = offlineSyncRepo.observeLocalProfile(currentUserId)
        .catch { emit(null) }

    val userProfile: StateFlow<UserProfile?> = combine(remoteUserProfile, localUserProfileEntity) { remote, local ->
        when {
            local != null && local.pendingProfileSync -> local.toUserProfile()
            remote != null -> remote
            local != null -> local.toUserProfile()
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val downlines: StateFlow<List<UserProfile>> = userRepo.observeDownlines(currentUserId)
        .withOfflineJsonCache("downlines", OfflineJsonCache::encodeUsers, OfflineJsonCache::decodeUsers)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uplines: StateFlow<List<UserProfile>> = userProfile
        .flatMapLatest { user ->
            val uids = user?.ancestorUids.orEmpty().takeLast(3)
            if (uids.isEmpty()) flowOf(emptyList()) else userRepo.observeUsersByUids(uids)
        }
        .withOfflineJsonCache("uplines", OfflineJsonCache::encodeUsers, OfflineJsonCache::decodeUsers)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val remoteOwnProspects: Flow<List<Prospect>> = prospectRepo.observeOwnProspects(currentUserId)
        .catch { emitError(it); emit(emptyList()) }

    private val roomOfflineEntities: Flow<List<ClientOfflineEntity>> = offlineSyncRepo.observeOfflineClientEntities(currentUserId)
        .catch { emitError(it); emit(emptyList()) }

    private val pendingDeleteIds: Flow<Set<String>> = offlineSyncRepo.observePendingDeleteIds(currentUserId)
        .catch { emit(emptySet()) }

    val ownProspects: StateFlow<List<Prospect>> = combine(
        remoteOwnProspects,
        roomOfflineEntities,
        pendingDeleteIds
    ) { remote, localEntities, deletedIds ->
        val pendingById = localEntities
            .filter { it.syncStatus != SyncStatus.SYNCED }
            .associate { it.id to it.toProspect() }
        val filteredRemote = remote.filterNot { it.id in deletedIds }
        if (filteredRemote.isNotEmpty()) {
            val remoteMerged = filteredRemote.map { remoteItem ->
                pendingById[remoteItem.id] ?: remoteItem
            }
            val remoteIds = filteredRemote.mapTo(HashSet()) { it.id }
            val localOnly = localEntities
                .filter { it.id !in remoteIds }
                .map { it.toProspect() }
            remoteMerged + localOnly
        } else {
            localEntities.map { it.toProspect() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val offlineFollowUpTasks: StateFlow<List<FollowUpTaskEntity>> = offlineSyncRepo
        .observeOfflineFollowUpTasks(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamProspects: StateFlow<List<Prospect>> = prospectRepo.observeTeamProspects(currentUserId)
        .withOfflineJsonCache("team_prospects", OfflineJsonCache::encodeProspects, OfflineJsonCache::decodeProspects)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val todayAttendance: StateFlow<AttendanceRecord?> = _currentDateIso
        .flatMapLatest { opsRepo.observeTodayAttendance(currentUserId) }
        .catch { emitError(it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val ownAttendanceHistory: StateFlow<List<AttendanceRecord>> = opsRepo.observeMemberAttendance(currentUserId)
        .withOfflineJsonCache("own_attendance_history", OfflineJsonCache::encodeAttendanceList, OfflineJsonCache::decodeAttendanceList)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamAttendance: StateFlow<List<AttendanceRecord>> = opsRepo.observeTeamAttendance(currentUserId)
        .withOfflineJsonCache("team_attendance", OfflineJsonCache::encodeAttendanceList, OfflineJsonCache::decodeAttendanceList)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val remoteOwnActivityLogs: Flow<List<ActivityLog>> = opsRepo.observeOwnActivityLogs(currentUserId)
        .catch { emitError(it); emit(emptyList()) }

    private val localOwnActivityLogs: Flow<List<ActivityLog>> = offlineSyncRepo.observeLocalActivityLogs(currentUserId)
        .catch { emit(emptyList()) }

    val ownActivityLogs: StateFlow<List<ActivityLog>> = combine(remoteOwnActivityLogs, localOwnActivityLogs) { remote, local ->
        if (remote.isEmpty()) {
            local
        } else {
            val remoteIds = remote.mapTo(HashSet()) { it.id }
            val remoteInviteProspectIds = remote.filter { it.type == "INVITE" && it.prospectId.isNotBlank() }
                .mapTo(HashSet()) { it.prospectId }
            val localOnly = local.filter { l ->
                l.id !in remoteIds &&
                    !(l.type == "INVITE" && l.prospectId.isNotBlank() && l.prospectId in remoteInviteProspectIds)
            }
            remote + localOnly
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamActivityLogs: StateFlow<List<ActivityLog>> = opsRepo.observeTeamActivityLogs(currentUserId)
        .catch { emitError(it); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val remoteNotifications: Flow<List<NotificationItem>> = opsRepo.observeNotifications(currentUserId)
        .withOfflineJsonCache("notifications", OfflineJsonCache::encodeNotifications, OfflineJsonCache::decodeNotifications)

    val notifications: StateFlow<List<NotificationItem>> = combine(
        remoteNotifications,
        behaviorCoachStore?.coachNotifications ?: flowOf(emptyList())
    ) { remote, coach ->
        (coach + remote)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userDirectory: StateFlow<List<UserDirectoryEntry>> = userRepo.observeUserDirectory()
        .withOfflineJsonCache("user_directory", OfflineJsonCache::encodeUserDirectory, OfflineJsonCache::decodeUserDirectory)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val meetings: StateFlow<List<TeamMeeting>> = opsRepo.observeMeetings(currentUserId)
        .withOfflineJsonCache("meetings", OfflineJsonCache::encodeTeamMeetings, OfflineJsonCache::decodeTeamMeetings)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val chatThreads: StateFlow<List<ChatThread>> = opsRepo.observeThreads(currentUserId)
        .withOfflineJsonCache("chat_threads", OfflineJsonCache::encodeChatThreads, OfflineJsonCache::decodeChatThreads)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryStock: StateFlow<List<InventoryStock>> = invRepo.observeStock(currentUserId)
        .withOfflineJsonCache("inv_stock", OfflineJsonCache::encodeInventoryStocks, OfflineJsonCache::decodeInventoryStocks)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryDistributions: StateFlow<List<InventoryDistribution>> = invRepo.observeDistributions(currentUserId)
        .withOfflineJsonCache("inv_dist", OfflineJsonCache::encodeInventoryDistributions, OfflineJsonCache::decodeInventoryDistributions)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryPayments: StateFlow<List<InventoryPayment>> = invRepo.observePayments(currentUserId)
        .withOfflineJsonCache("inv_pay", OfflineJsonCache::encodeInventoryPayments, OfflineJsonCache::decodeInventoryPayments)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val schoolTips: StateFlow<List<SchoolTip>> = invRepo.observeTips()
        .withOfflineJsonCache("school_tips", OfflineJsonCache::encodeSchoolTips, OfflineJsonCache::decodeSchoolTips)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val visibleSchoolTips: StateFlow<List<SchoolTip>> = combine(schoolTips, _currentDateIso) { tips, todayIso ->
        tips.filter { it.isDeliveredToUser(currentUserId, todayIso) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val allUsersForAdmin: StateFlow<List<UserProfile>> = isAdmin
        .flatMapLatest { adminFlag ->
            if (adminFlag) {
                userRepo.observeAllUsersForAdmin().catch { emitError(it); emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val schoolBooks: StateFlow<List<SchoolBook>> = invRepo.observeBooks()
        .withOfflineJsonCache("school_books", OfflineJsonCache::encodeSchoolBooks, OfflineJsonCache::decodeSchoolBooks)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appSettings: StateFlow<AppSettings> = invRepo.observeAppSettings()
        .let { flow ->
            val dao = offlineCacheDao
            if (dao == null) flow
            else combine(flow, dao.observeByKey("${currentUserId}_app_settings")) { remote, cached ->
                if (!isOnline.value && cached != null) {
                    OfflineJsonCache.decodeAppSettings(cached.jsonPayload) ?: remote
                } else {
                    remote
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings(cycleEndDay = 15L))

    val bookmarkedNews: StateFlow<List<BookmarkedNewsEntity>> = bookmarkDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val currentMonthCommission: StateFlow<Double> = combine(ownProspects, appSettings) { prospects, settings ->
        prospects.filter { p ->
            p.convertedDateBdt.isNotBlank() && BangladeshTime.isDateInCurrentCycle(p.convertedDateBdt, settings)
        }.sumOf { it.commissionEarned }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0.0)

    init {
        viewModelScope.launch {
            val cachedProfile = offlineSyncRepo.getLocalProfileOnce(currentUserId)
            val isBootstrapAdmin = currentUserEmail.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
            if (cachedProfile?.isAdmin == true || isBootstrapAdmin) {
                _isAdmin.value = true
            }

            val ensured = runCatching {
                userRepo.ensureUserProfile(
                    uid = currentUserId,
                    email = currentUserEmail,
                    displayName = currentUserName,
                    photoUrl = currentUserPhotoUrl
                )
            }.getOrNull()

            val adminResolved = runCatching {
                userRepo.isUserAdmin(currentUserId, currentUserEmail)
            }.getOrDefault(_isAdmin.value)
            _isAdmin.value = adminResolved || (cachedProfile?.isAdmin == true) || isBootstrapAdmin

            if (ensured != null) {
                offlineSyncRepo.mirrorRemoteProfileToRoom(ensured, _isAdmin.value)
            } else if (cachedProfile == null) {
                // Cold offline fallback: never leave userProfile null and stuck on loading spinner
                val cleanName = currentUserName?.takeIf { it.isNotBlank() }
                    ?: currentUserEmail.substringBefore("@").ifBlank { "ব্যবহারকারী" }
                val fallbackProfile = UserProfile(
                    id = currentUserId,
                    uid = currentUserId,
                    name = cleanName,
                    designation = if (isBootstrapAdmin) "AM" else "FA",
                    email = currentUserEmail,
                    photoUrl = currentUserPhotoUrl.orEmpty(),
                    leaderCode = if (isBootstrapAdmin) {
                        UserAndTeamRepository.INITIAL_LEADER_CODE.toString()
                    } else {
                        UserAndTeamRepository.PENDING_LEADER_CODE
                    },
                    isActive = isBootstrapAdmin,
                    joiningDateBdt = BangladeshTime.todayIso(),
                    customTargets = TargetConfig().toMap()
                )
                offlineSyncRepo.saveLocalProfile(fallbackProfile, isAdmin = _isAdmin.value, pendingSync = false)
            }
        }

        // Mirror every remote user profile update into Room for instant offline cold starts
        viewModelScope.launch {
            remoteUserProfile.filterNotNull().collect { remoteUser ->
                offlineSyncRepo.mirrorRemoteProfileToRoom(remoteUser, _isAdmin.value)
            }
        }

        // Settle any open attendance from past BDT days at 9:00 PM BDT (never closes current day before midnight)
        // Also ensure any active user account receives an authentic sequential leader code (10000, 10001, ...)
        viewModelScope.launch {
            var settledForDay = ""
            var syncedSerialForCode = ""
            userProfile.filterNotNull().collect { user ->
                val todayIso = BangladeshTime.todayIso()
                if (todayIso != settledForDay) {
                    settledForDay = todayIso
                    opsRepo.settleUnclosedPastAttendance(user, appSettings.value.cycleEndDay.toInt())
                }
                if (user.isActive && isOnline.value && syncedSerialForCode != user.leaderCode) {
                    syncedSerialForCode = user.leaderCode
                    userRepo.syncActiveSerialLeaderCode(user)
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val currentDay = BangladeshTime.todayIso()
                if (currentDay != _currentDateIso.value) {
                    _currentDateIso.value = currentDay
                    userProfile.value?.let { user ->
                        opsRepo.settleUnclosedPastAttendance(user, appSettings.value.cycleEndDay.toInt())
                    }
                }
            }
        }

        // Mirror Firestore remote data into Room offline tables & JSON caches whenever online
        viewModelScope.launch {
            remoteOwnProspects.collect { list ->
                if (list.isNotEmpty()) {
                    runCatching { offlineSyncRepo.mirrorRemoteClientsToRoom(currentUserId, list) }
                }
            }
        }
        viewModelScope.launch {
            remoteOwnActivityLogs.collect { list ->
                if (list.isNotEmpty()) {
                    runCatching { offlineSyncRepo.mirrorRemoteActivityLogsToRoom(currentUserId, list) }
                }
            }
        }
        viewModelScope.launch {
            downlines.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("downlines", it, OfflineJsonCache::encodeUsers) }
        }
        viewModelScope.launch {
            teamProspects.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("team_prospects", it, OfflineJsonCache::encodeProspects) }
        }
        viewModelScope.launch {
            ownAttendanceHistory.collect {
                if (isOnline.value && it.isNotEmpty()) {
                    mirrorListToJsonCache("own_attendance_history", it, OfflineJsonCache::encodeAttendanceList)
                }
            }
        }
        viewModelScope.launch {
            teamAttendance.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("team_attendance", it, OfflineJsonCache::encodeAttendanceList) }
        }
        viewModelScope.launch {
            val baseFlow = combine(
                userProfile.filterNotNull(),
                ownProspects,
                ownActivityLogs,
                ownAttendanceHistory,
                todayAttendance
            ) { user, prospects, logs, attHistory, todayAtt ->
                BehaviorBaseState(user, prospects, logs, attHistory, todayAtt)
            }
            val teamFlow = combine(teamProspects, teamActivityLogs, downlines) { tPros, tLogs, dl ->
                Triple(tPros, tLogs, dl)
            }
            combine(baseFlow, teamFlow) { base, (tPros, tLogs, dl) ->
                val challengeCtx = computeChallengeContext(
                    user = base.user,
                    ownPros = base.prospects,
                    teamPros = tPros,
                    ownLogs = base.logs,
                    teamLogs = tLogs,
                    downlinesList = dl
                )
                maybeFinalizeCompletedChallenge(base.user, base.prospects, tPros, base.logs, tLogs, dl)
                behaviorCoachStore?.syncFromAppState(
                    uid = base.user.uid,
                    userName = base.user.name,
                    isActive = base.user.isActive,
                    prospects = base.prospects,
                    activityLogs = base.logs,
                    attendanceHistory = base.attHistory,
                    todayAttendance = base.todayAtt,
                    challengeActiveToday = challengeCtx.first,
                    challengeActiveYesterday = challengeCtx.second,
                    challengeIntelligence = challengeCtx.third
                )
                dispatchPendingLeaderAlerts(base.user)
                updateHomeWidgetSnapshot(
                    user = base.user,
                    ownPros = base.prospects,
                    teamPros = tPros,
                    ownLogs = base.logs,
                    teamLogs = tLogs,
                    downlinesList = dl,
                    todayAtt = base.todayAtt
                )
            }.collect { }
        }
        viewModelScope.launch {
            ownProspects.collect { list ->
                val ctx = appContext
                if (ctx != null && list.isNotEmpty() && PhoneContactsSyncManager.hasContactsPermission(ctx)) {
                    PhoneContactsSyncManager.syncAllProspects(ctx, list)
                }
            }
        }
        viewModelScope.launch {
            notifications.collect { list ->
                if (isOnline.value) {
                    mirrorListToJsonCache(
                        "notifications",
                        list.filterNot { it.id.startsWith("coach_") },
                        OfflineJsonCache::encodeNotifications
                    )
                }
                val unread = list.filter { !it.isRead }
                if (unread.isNotEmpty()) {
                    onUnreadNotificationsReceived?.invoke(unread)
                }
            }
        }
        viewModelScope.launch {
            userDirectory.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("user_directory", it, OfflineJsonCache::encodeUserDirectory) }
        }
        viewModelScope.launch {
            meetings.collect { if (isOnline.value) mirrorListToJsonCache("meetings", it, OfflineJsonCache::encodeTeamMeetings) }
        }
        viewModelScope.launch {
            chatThreads.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("chat_threads", it, OfflineJsonCache::encodeChatThreads) }
        }
        viewModelScope.launch {
            inventoryStock.collect { if (isOnline.value) mirrorListToJsonCache("inv_stock", it, OfflineJsonCache::encodeInventoryStocks) }
        }
        viewModelScope.launch {
            inventoryDistributions.collect { if (isOnline.value) mirrorListToJsonCache("inv_dist", it, OfflineJsonCache::encodeInventoryDistributions) }
        }
        viewModelScope.launch {
            inventoryPayments.collect { if (isOnline.value) mirrorListToJsonCache("inv_pay", it, OfflineJsonCache::encodeInventoryPayments) }
        }
        viewModelScope.launch {
            schoolTips.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("school_tips", it, OfflineJsonCache::encodeSchoolTips) }
        }
        viewModelScope.launch {
            schoolBooks.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("school_books", it, OfflineJsonCache::encodeSchoolBooks) }
        }

        // Auto-publish any scheduled Admin Tips whose publishDateBdt <= todayIso
        viewModelScope.launch {
            combine(isAdmin, schoolTips, _currentDateIso) { adminFlag, tips, _ ->
                adminFlag to tips
            }.collect { (adminFlag, tips) ->
                val adminUser = userProfile.value
                if (adminFlag && adminUser != null && isOnline.value) {
                    val recipients = resolveAllNotificationRecipientUids()
                    invRepo.publishDueTipsNow(adminUser, tips, recipients)
                }
            }
        }

        // Automatic live configuration & OTA sync monitor (instant updates without reinstall)
        viewModelScope.launch {
            appSettings.collect { settings ->
                if (isOnline.value) {
                    offlineCacheDao?.upsert(
                        OfflineCacheEntity(
                            cacheKey = "${currentUserId}_app_settings",
                            jsonPayload = OfflineJsonCache.encodeAppSettings(settings),
                            updatedAtEpochMs = BangladeshTime.nowEpochMs()
                        )
                    )
                }
                appContext?.let { ctx ->
                    AppUpdateStateStore.saveRemoteSettings(ctx, settings)
                    _mandatoryUpdateEval.value = ApkUpdateManager.evaluateMandatoryUpdate(
                        settings = settings,
                        currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                        completedReleaseNonce = AppUpdateStateStore.getCompletedNonce(ctx),
                        firstObservedPendingMs = AppUpdateStateStore.getFirstObservedPendingMs(ctx)
                    )
                    val dueUpdateNotifs = AppUpdateStateStore.consumeDueNotifications(ctx, settings)
                    if (dueUpdateNotifs.isNotEmpty() && userProfile.value?.isActive == true) {
                        behaviorCoachStore?.injectExternalNotifications(currentUserId, dueUpdateNotifs)
                        onUnreadNotificationsReceived?.invoke(dueUpdateNotifs)
                    }
                } ?: run {
                    _mandatoryUpdateEval.value = ApkUpdateManager.evaluateMandatoryUpdate(settings)
                }
                if (lastObservedSyncVersion == -1L) {
                    lastObservedSyncVersion = settings.configSyncVersion
                } else if (settings.configSyncVersion > lastObservedSyncVersion) {
                    lastObservedSyncVersion = settings.configSyncVersion
                    val bannerNote = settings.liveNoticeBanner.ifBlank {
                        "অ্যাপের তথ্য ও নিয়মাবলী স্বয়ংক্রিয়ভাবে আপডেট হয়েছে!"
                    }
                    _statusBanner.value = bannerNote
                }
            }
        }

        viewModelScope.launch {
            isOnline
                .drop(1)
                .collect { online ->
                    if (online) {
                        userProfile.value?.let { user ->
                            if (user.isActive) {
                                userRepo.syncActiveSerialLeaderCode(user)
                            }
                            dispatchPendingLeaderAlerts(user)
                        }
                        val synced = runCatching {
                            offlineSyncRepo.syncPendingToFirestore(
                                actor = userProfile.value,
                                cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                                isAdmin = _isAdmin.value
                            )
                        }.getOrDefault(0)
                        if (synced > 0) {
                            _statusBanner.value = "অফলাইনে যুক্ত ${BangladeshTime.toBengaliDigits(synced.toString())}টি তথ্য সিঙ্ক হয়েছে"
                        }
                        refreshLiveNews(silent = true)
                    }
                }
        }
        refreshLiveNews(silent = true)
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun dismissDiaryFeedbackDialog() {
        _diaryFeedbackMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    fun evaluateBehaviorCoachingNow() {
        val user = userProfile.value ?: return
        if (!user.isActive) return
        val ctx = computeChallengeContext(
            user = user,
            ownPros = ownProspects.value,
            teamPros = teamProspects.value,
            ownLogs = ownActivityLogs.value,
            teamLogs = teamActivityLogs.value,
            downlinesList = downlines.value
        )
        behaviorCoachStore?.syncFromAppState(
            uid = user.uid,
            userName = user.name,
            isActive = user.isActive,
            prospects = ownProspects.value,
            activityLogs = ownActivityLogs.value,
            attendanceHistory = ownAttendanceHistory.value,
            todayAttendance = todayAttendance.value,
            challengeActiveToday = ctx.first,
            challengeActiveYesterday = ctx.second,
            challengeIntelligence = ctx.third
        )
        viewModelScope.launch { dispatchPendingLeaderAlerts(user) }
    }

    private fun computeChallengeContext(
        user: UserProfile,
        ownPros: List<Prospect>,
        teamPros: List<Prospect>,
        ownLogs: List<ActivityLog>,
        teamLogs: List<ActivityLog>,
        downlinesList: List<UserProfile>
    ): Triple<Boolean, Boolean, ChallengeIntelligenceReport?> {
        val cfg = user.parsedChallengeConfig()
        if (!cfg.isActive) return Triple(false, false, null)
        val todayDate = BangladeshTime.todayDate()
        val combinedPros = (ownPros + teamPros).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownLogs + teamLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val snapshot = ChallengeEngine.evaluate(
            config = cfg,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlinesList,
            todayDate = todayDate
        ) ?: return Triple(false, false, null)

        val activeToday = snapshot.lifecycleState == ChallengeLifecycleState.RUNNING
        val startDate = BangladeshTime.parseIsoDate(snapshot.startDateBdt)
        val endDate = BangladeshTime.parseIsoDate(snapshot.endDateBdt)
        val yesterdayDate = todayDate.minusDays(1L)
        val activeYesterday = startDate != null && endDate != null &&
            !yesterdayDate.isBefore(startDate) && !yesterdayDate.isAfter(endDate)

        val pastDays = ChallengeEngine.buildPastDays(
            snapshot = snapshot,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlinesList,
            todayDate = todayDate
        )
        val intelligence = ChallengeEngine.analyzeBehavior(
            userName = user.name,
            snapshot = snapshot,
            pastDays = pastDays,
            stats = user.parsedChallengeStats(),
            todayDate = todayDate
        )
        return Triple(activeToday, activeYesterday, intelligence)
    }

    private suspend fun maybeFinalizeCompletedChallenge(
        user: UserProfile,
        ownPros: List<Prospect>,
        teamPros: List<Prospect>,
        ownLogs: List<ActivityLog>,
        teamLogs: List<ActivityLog>,
        downlinesList: List<UserProfile>
    ) {
        val cfg = user.parsedChallengeConfig()
        if (!cfg.isActive) return
        val todayDate = BangladeshTime.todayDate()
        val combinedPros = (ownPros + teamPros).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownLogs + teamLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val snapshot = ChallengeEngine.evaluate(
            config = cfg,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlinesList,
            todayDate = todayDate
        ) ?: return
        if (snapshot.lifecycleState != ChallengeLifecycleState.COMPLETED) return

        val key = "${user.uid}_${cfg.startDateBdt}_${cfg.durationDays}_${cfg.startedAtBdt}"
        if (lastAutoFinalizedChallengeKey == key) return
        lastAutoFinalizedChallengeKey = key

        val oldStats = user.parsedChallengeStats()
        val newStats = ChallengeEngine.recordChallengeEndedStats(
            existing = oldStats,
            config = cfg,
            snapshot = snapshot,
            wasStoppedEarly = false
        )
        val stoppedCfg = cfg.copy(isActive = false)
        val updatedLocal = user.copy(
            activeChallenge = stoppedCfg.toMap(),
            challengeStats = newStats.toMap()
        )
        offlineSyncRepo.saveLocalProfile(
            user = updatedLocal,
            isAdmin = _isAdmin.value,
            pendingSync = !isOnline.value
        )
        if (isOnline.value) {
            val res = userRepo.updateUserChallenge(user.uid, stoppedCfg, newStats)
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
            }
        }
        if (newStats.trophyEarned && !oldStats.trophyEarned) {
            _statusBanner.value = "অভিনন্দন! ৮৫%+ সাফল্যে চ্যালেঞ্জ সম্পন্ন করে গোল্ডেন ট্রফি অর্জন করেছেন!"
        }
    }

    private suspend fun dispatchPendingLeaderAlerts(user: UserProfile) {
        val store = behaviorCoachStore ?: return
        if (!user.isActive) return
        if (user.uplineUid.isBlank()) {
            store.consumePendingLeaderAlerts(user.uid)
            return
        }
        if (!isOnline.value) return
        val alerts = store.consumePendingLeaderAlerts(user.uid)
        alerts.forEach { alert ->
            runCatching {
                opsRepo.sendNotification(
                    recipientUid = user.uplineUid,
                    sender = user,
                    type = alert.leaderAlertType,
                    title = alert.notification.title.take(150),
                    body = alert.notification.body.take(500),
                    targetRoute = alert.notification.targetRoute,
                    targetId = alert.alertKey
                )
            }
        }
    }

    fun syncProspectsToContactsIfPermitted() {
        val ctx = appContext ?: return
        val list = ownProspects.value
        if (list.isEmpty() || !PhoneContactsSyncManager.hasContactsPermission(ctx)) return
        viewModelScope.launch {
            PhoneContactsSyncManager.syncAllProspects(ctx, list)
        }
    }

    suspend fun syncAllProspectsToContactsNow(): Int {
        val ctx = appContext ?: return 0
        val list = ownProspects.value
        if (list.isEmpty() || !PhoneContactsSyncManager.hasContactsPermission(ctx)) return 0
        return PhoneContactsSyncManager.syncAllProspects(ctx, list)
    }

    private fun updateHomeWidgetSnapshot(
        user: UserProfile,
        ownPros: List<Prospect>,
        teamPros: List<Prospect>,
        ownLogs: List<ActivityLog>,
        teamLogs: List<ActivityLog>,
        downlinesList: List<UserProfile>,
        todayAtt: AttendanceRecord?
    ) {
        val ctx = appContext ?: return
        val todayIso = BangladeshTime.todayIso()
        val todayDate = BangladeshTime.todayDate()
        val cfg = user.parsedChallengeConfig()

        val combinedPros = (ownPros + teamPros).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownLogs + teamLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val challengeSnapshot = if (cfg.isActive) {
            ChallengeEngine.evaluate(
                config = cfg,
                targetUid = user.uid,
                allProspects = combinedPros,
                allActivityLogs = combinedLogs,
                allDownlines = downlinesList,
                todayDate = todayDate
            )
        } else null
        val isRunningChallenge = challengeSnapshot?.lifecycleState == ChallengeLifecycleState.RUNNING
        val dailyChallenge = challengeSnapshot?.dailySnapshot

        val todayProspectsDone: Int
        val todayProspectsTarget: Int
        val todayPlanDone: Int
        val todayPlanTarget: Int
        val todayProposalDone: Int
        val todayProposalTarget: Int

        if (isRunningChallenge && dailyChallenge != null) {
            todayProspectsDone = dailyChallenge.achievedToday.prospects
            todayProspectsTarget = dailyChallenge.prospectsTarget.coerceAtLeast(1)
            todayPlanDone = dailyChallenge.achievedToday.planShows
            todayPlanTarget = dailyChallenge.planShowTarget.coerceAtLeast(0)
            todayProposalDone = dailyChallenge.achievedToday.proposals
            todayProposalTarget = dailyChallenge.proposalTarget.coerceAtLeast(0)
        } else {
            val todayPros = ownPros.count { it.createdDateBdt == todayIso }
            val todayManualInv = ownLogs.count {
                it.type == "INVITE" && it.prospectId.isBlank() && it.dateBdt == todayIso
            }
            todayProspectsDone = todayPros + todayManualInv
            todayPlanDone = ownLogs
                .filter { it.type == "PLAN_SHOWN" && it.dateBdt == todayIso }
                .distinctBy { it.prospectId.ifBlank { it.id } }
                .size
            todayProposalDone = ownLogs
                .filter { it.type == "PROPOSAL_COMPLETE" && it.dateBdt == todayIso }
                .distinctBy { it.prospectId.ifBlank { it.id } }
                .size

            val tc = user.parsedTargetConfig()
            val divisor = when (tc.period) {
                "WEEKLY" -> 7
                "MONTHLY" -> 30
                "YEARLY" -> 365
                else -> 1
            }
            fun scaled(raw: Int, minVal: Int): Int =
                if (raw <= 0) 0 else kotlin.math.ceil(raw.toDouble() / divisor.toDouble()).toInt().coerceAtLeast(minVal)

            todayProspectsTarget = scaled(tc.invite, 1)
            todayPlanTarget = scaled(tc.planShow, 0)
            todayProposalTarget = scaled(tc.proposalComplete, 0)
        }

        val effectiveAtt = todayAtt?.takeIf { it.dateBdt.isBlank() || it.dateBdt == todayIso }
        val checkedInNow = effectiveAtt?.isCheckedIn == true
        val checkedInToday = checkedInNow ||
            (effectiveAtt != null && (effectiveAtt.sessions.isNotEmpty() || effectiveAtt.firstCheckInTimeBdt.isNotBlank()))
        val normalCheckInMin = behaviorCoachStore?.getTypicalCheckInMinute(user.uid) ?: 540

        val snapshot = FocusWidgetSnapshot(
            uid = user.uid,
            userName = user.name,
            ancestorUids = user.ancestorUids,
            isActiveUser = user.isActive,
            cycleEndDay = appSettings.value.cycleEndDay.toInt(),
            snapshotDateIso = todayIso,
            hasRunningChallenge = isRunningChallenge,
            challengeDayNumber = challengeSnapshot?.currentDayNumber ?: 0,
            challengeDurationDays = challengeSnapshot?.config?.durationDays ?: cfg.durationDays,
            challengeOverallPct = challengeSnapshot?.overallProgressPct ?: 0.0,
            todayProspectsDone = todayProspectsDone,
            todayProspectsTarget = todayProspectsTarget,
            todayPlanShowsDone = todayPlanDone,
            todayPlanShowsTarget = todayPlanTarget,
            todayProposalsDone = todayProposalDone,
            todayProposalsTarget = todayProposalTarget,
            isCurrentlyCheckedIn = checkedInNow,
            hasCheckedInToday = checkedInToday,
            normalCheckInMinuteBdt = normalCheckInMin
        )
        val previous = FocusWidgetStateStore.load(ctx)
        FocusWidgetStateStore.save(ctx, snapshot)
        if (previous != snapshot) {
            FocusStatusWidgetProvider.refreshAllWidgets(ctx, snapshot)
        }
    }

    fun onUserSigningOut() {
        behaviorCoachStore?.clearActiveAccount()
        appContext?.let { ctx ->
            FocusWidgetStateStore.clear(ctx)
            FocusStatusWidgetProvider.refreshAllWidgets(ctx)
        }
    }

    fun dismissUpdateDialog() {
        _updateCheckResult.value = UpdateCheckResult.Idle
    }

    fun startApkUpdateDownload(context: android.content.Context) {
        val settings = appSettings.value
        val url = settings.resolvedUpdateUrl()
        val versionLabel = settings.latestVersionName.ifBlank {
            BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
        }
        viewModelScope.launch {
            ApkUpdateManager.downloadAndInstallApk(
                context = context,
                downloadUrl = url,
                versionLabel = versionLabel,
                releaseNonce = settings.updateReleaseNonce
            )
        }
    }

    fun resumeApkInstallIfPermitted(context: android.content.Context) {
        ApkUpdateManager.resumePendingInstallIfPermitted(context)
    }

    fun openInstallPermissionSettings(context: android.content.Context) {
        ApkUpdateManager.openInstallPermissionSettings(context)
    }

    fun dismissApkDownloadState() {
        ApkUpdateManager.resetState()
    }

    fun checkForLiveUpdates() {
        viewModelScope.launch {
            val settings = appSettings.value
            var syncedCount = 0
            if (isOnline.value) {
                syncedCount = runCatching {
                    offlineSyncRepo.syncPendingToFirestore(userProfile.value, settings.cycleEndDay.toInt())
                }.getOrDefault(0)
                refreshLiveNews(silent = true)
            }

            val completedNonce = appContext?.let { AppUpdateStateStore.getCompletedNonce(it) } ?: 0L
            val eval = ApkUpdateManager.evaluateMandatoryUpdate(
                settings = settings,
                currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                completedReleaseNonce = completedNonce,
                firstObservedPendingMs = appContext?.let { AppUpdateStateStore.getFirstObservedPendingMs(it) } ?: 0L
            )
            _mandatoryUpdateEval.value = eval

            val updateUrl = settings.resolvedUpdateUrl()
            if (eval.isUpdatePending && updateUrl.isNotBlank()) {
                _updateCheckResult.value = UpdateCheckResult.BinaryUpdateAvailable(
                    latestVersionName = settings.latestVersionName.ifBlank {
                        BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
                    },
                    releaseNotes = settings.releaseNotes.ifBlank {
                        "নতুন ভার্সনে উন্নত ফিচার ও পারফরম্যান্স যুক্ত করা হয়েছে।"
                    },
                    updateUrl = updateUrl
                )
            } else {
                val syncMsg = if (syncedCount > 0) {
                    " এবং ${BangladeshTime.toBengaliDigits(syncedCount.toString())}টি অফলাইন তথ্য সিঙ্ক সম্পন্ন হয়েছে"
                } else ""
                val liveMsg = if (isOnline.value) {
                    "সব সর্বশেষ তথ্য ও নিয়মাবলী স্বয়ংক্রিয়ভাবে আপডেট আছে (ভার্সন ${BuildConfig.VERSION_NAME})$syncMsg।"
                } else {
                    "আপনি অফলাইনে আছেন — সংরক্ষিত লোকাল তথ্য সক্রিয় রয়েছে। নেট পেলে স্বয়ংক্রিয়ভাবে আপডেট হবে।"
                }
                _updateCheckResult.value = UpdateCheckResult.SyncedUpToDate(liveMsg)
            }
        }
    }

    private fun bannerWithOfflineHint(onlineMsg: String): String {
        return if (isOnline.value) onlineMsg else "$onlineMsg (অফলাইন সংরক্ষণ — নেট পেলে সিঙ্ক হবে)"
    }

    private fun threeMonthsAgoEpochMs(): Long =
        ZonedDateTime.now(BangladeshTime.BD_ZONE)
            .minusMonths(3)
            .toInstant()
            .toEpochMilli()

    fun refreshLiveNews(silent: Boolean = false) {
        viewModelScope.launch {
            if (_liveNews.value !is UiState.Success) {
                _liveNews.value = UiState.Loading
            }
            val cutoffMs = threeMonthsAgoEpochMs()

            if (!isOnline.value) {
                val cached = loadRecentCachedNews(cutoffMs)
                if (cached.isNotEmpty()) {
                    _liveNews.value = UiState.Success(cached)
                    if (!silent) {
                        _statusBanner.value = "অফলাইন ক্যাশ থেকে সংবাদ দেখানো হচ্ছে"
                    }
                } else {
                    _liveNews.value = UiState.Error("আপনি এখন অফলাইনে আছেন এবং বিগত ৩ মাসের সংরক্ষিত কোনো বাংলা সংবাদ নেই।")
                }
                return@launch
            }

            val res = newsService.fetchLiveNews()
            val rawFetched = res.getOrNull().orEmpty()
            if (rawFetched.isNotEmpty()) {
                // Ensure 100% Bengali headlines and rich multi-sentence Bengali summaries via AI
                val enrichedRaw = aiService.translateAndEnrichNews(rawFetched).getOrElse { rawFetched }
                val enriched = RssNewsService.sortAndLimitMonthlyOrLatest20(enrichedRaw, cutoffMs)
                val nowMs = BangladeshTime.nowEpochMs()
                cachedNewsDao.replaceAll(
                    enriched.mapIndexed { index, article ->
                        CachedNewsEntity(
                            link = article.link,
                            title = article.title,
                            sourceName = article.sourceName,
                            publishedAt = article.publishedAt,
                            summary = article.summary,
                            isGuardianRelated = article.isGuardianRelated,
                            sortOrder = index,
                            cachedAtEpochMs = nowMs,
                            publishedEpochMs = article.publishedEpochMs,
                            categoryLabel = article.categoryLabel
                        )
                    }
                )
                _liveNews.value = UiState.Success(enriched)
            } else {
                val cached = loadRecentCachedNews(cutoffMs)
                if (cached.isNotEmpty()) {
                    _liveNews.value = UiState.Success(cached)
                    if (!silent) {
                        _statusBanner.value = "অফলাইন ক্যাশ থেকে সংবাদ দেখানো হচ্ছে"
                    }
                } else {
                    _liveNews.value = UiState.Error("বাংলা সংবাদ লোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করুন।")
                }
            }
        }
    }

    private suspend fun loadRecentCachedNews(cutoffMs: Long): List<NewsArticle> {
        val mapped = cachedNewsDao.getAllOnce()
            .map {
                val base = NewsArticle(
                    title = it.title,
                    link = it.link,
                    sourceName = it.sourceName,
                    publishedAt = it.publishedAt,
                    summary = it.summary,
                    isGuardianRelated = it.isGuardianRelated,
                    publishedEpochMs = it.publishedEpochMs,
                    categoryLabel = it.categoryLabel,
                    priorityRank = if (it.isGuardianRelated) 0 else 2
                )
                val cat = RssNewsService.classifyCategory(base)
                base.copy(
                    isGuardianRelated = (cat == com.example.data.remote.NewsTopicCategory.GUARDIAN),
                    priorityRank = cat.ordinal
                )
            }
            .filter { RssNewsService.isEligibleBangladeshBengaliNews(it) }
        return RssNewsService.sortAndLimitMonthlyOrLatest20(mapped, cutoffMs)
    }

    fun toggleBookmarkNews(article: NewsArticle, isCurrentlyBookmarked: Boolean) {
        viewModelScope.launch {
            if (isCurrentlyBookmarked) {
                bookmarkDao.deleteByLink(article.link)
                _statusBanner.value = "বুকমার্ক থেকে সরানো হয়েছে"
            } else {
                bookmarkDao.insert(
                    BookmarkedNewsEntity(
                        link = article.link,
                        title = article.title,
                        sourceName = article.sourceName,
                        publishedAt = article.publishedAt,
                        summary = article.summary,
                        isGuardianRelated = article.isGuardianRelated,
                        savedAtEpochMs = BangladeshTime.nowEpochMs(),
                        publishedEpochMs = article.publishedEpochMs,
                        categoryLabel = article.categoryLabel
                    )
                )
                _statusBanner.value = "অফলাইন পড়ার জন্য বুকমার্ক করা হয়েছে"
            }
        }
    }



    fun observeProspect(prospectId: String): Flow<Prospect?> {
        if (prospectId.isBlank()) return flowOf(null)
        if (prospectId.startsWith("offline_")) {
            return combine(ownProspects, teamProspects) { own, team ->
                own.firstOrNull { it.id == prospectId } ?: team.firstOrNull { it.id == prospectId }
            }
        }
        val remoteFlow = prospectRepo.observeProspectById(prospectId)
            .catch { emitError(it); emit(null) }
        return combine(remoteFlow, ownProspects, teamProspects) { remote, own, team ->
            val fromList = own.firstOrNull { it.id == prospectId } ?: team.firstOrNull { it.id == prospectId }
            fromList ?: remote
        }
    }

    fun observeProspectHistory(prospectId: String, ownerUid: String): Flow<List<ProspectHistoryEvent>> {
        if (prospectId.isBlank()) return flowOf(emptyList())
        val localFlow = offlineSyncRepo.observeLocalProspectHistory(prospectId)
            .catch { emit(emptyList()) }
        if (prospectId.startsWith("offline_")) {
            return localFlow
        }
        val remoteFlow = prospectRepo.observeProspectHistory(prospectId, ownerUid, currentUserId)
            .catch { emitError(it); emit(emptyList()) }
        return combine(remoteFlow, localFlow) { remote, local ->
            if (remote.isNotEmpty()) {
                offlineSyncRepo.mirrorRemoteHistoryToRoom(prospectId, remote)
                val remoteIds = remote.mapTo(HashSet()) { it.id }
                val pendingLocal = local.filter { it.id !in remoteIds }
                (pendingLocal + remote).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            } else {
                local.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }
        }
    }

    private suspend fun recordLocalHistory(
        prospect: Prospect,
        actor: UserProfile,
        eventType: String,
        description: String,
        pendingSync: Boolean,
        createdAtMsOverride: Long? = null,
        createdAtBdtOverride: String? = null
    ): String {
        val nowBdt = createdAtBdtOverride?.takeIf { it.isNotBlank() }
            ?: BangladeshTime.formatNowDateTimeBn()
        val nowMs = createdAtMsOverride?.takeIf { it > 0L }
            ?: BangladeshTime.nowEpochMs()
        val id = "hist_${UUID.randomUUID().toString().take(12)}"
        val actorTag = if (actor.uid != prospect.ownerUid) {
            "${actor.name} (${actor.designation})"
        } else {
            actor.name
        }
        offlineSyncRepo.saveLocalHistoryEvent(
            prospectId = prospect.id,
            event = ProspectHistoryEvent(
                id = id,
                ownerUid = prospect.ownerUid,
                ancestorUids = prospect.ancestorUids,
                actorUid = actor.uid,
                actorName = actorTag,
                actorRole = actor.designation,
                eventType = eventType,
                description = description,
                createdAtBdt = nowBdt,
                createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
            ),
            syncStatus = if (pendingSync) SyncStatus.PENDING_CREATE else SyncStatus.SYNCED
        )
        return id
    }

    private suspend fun logActivityOfflineAware(
        actor: UserProfile,
        type: String,
        prospectOwnerUid: String = actor.uid,
        prospectId: String = "",
        ancestorUids: List<String> = actor.ancestorUids,
        minutes: Long = 0L,
        note: String = ""
    ) {
        val nowMs = BangladeshTime.nowEpochMs()
        val logId = "act_${UUID.randomUUID().toString().take(12)}"
        val logObj = ActivityLog(
            id = logId,
            actorUid = actor.uid,
            prospectOwnerUid = prospectOwnerUid,
            prospectId = prospectId,
            ancestorUids = ancestorUids,
            type = type,
            dateBdt = BangladeshTime.todayIso(),
            minutes = minutes,
            note = note.take(300),
            createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
        )
        val shouldQueueLocally = !isOnline.value || prospectId.startsWith("offline_")
        offlineSyncRepo.saveLocalActivityLog(
            log = logObj,
            syncStatus = if (shouldQueueLocally) SyncStatus.PENDING_CREATE else SyncStatus.SYNCED
        )
        if (!shouldQueueLocally) {
            val res = opsRepo.logActivity(
                actor = actor,
                type = type,
                prospectOwnerUid = prospectOwnerUid,
                prospectId = prospectId,
                ancestorUids = ancestorUids,
                minutes = minutes,
                note = note
            )
            if (res.isFailure) {
                offlineSyncRepo.saveLocalActivityLog(logObj, SyncStatus.PENDING_CREATE)
            }
        }
    }

    fun observeMemberAttendance(memberUid: String): Flow<List<AttendanceRecord>> =
        opsRepo.observeMemberAttendance(memberUid)

    fun observeChatMessages(otherUid: String): Flow<List<ChatMessage>> {
        val threadId = opsRepo.threadIdFor(currentUserId, otherUid)
        return opsRepo.observeMessages(threadId, currentUserId)
    }

    fun chatThreadId(otherUid: String): String = opsRepo.threadIdFor(currentUserId, otherUid)

    suspend fun checkDuplicatePhone(normalizedPhone: String): PhoneRegistryEntry? {
        val fromRemoteOrCache = prospectRepo.findDuplicatePhone(normalizedPhone)
        if (fromRemoteOrCache != null) return fromRemoteOrCache
        val localMatch = (ownProspects.value + teamProspects.value).firstOrNull { p ->
            normalizedPhone in p.normalizedPhones
        }
        return localMatch?.let {
            PhoneRegistryEntry(
                normalizedPhone = normalizedPhone,
                ownerUid = it.ownerUid,
                ownerName = it.ownerName,
                prospectId = it.id,
                createdDateBdt = it.createdDateBdt,
                status = it.status
            )
        }
    }

    fun createProspect(
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String = "",
        status: String,
        age: Int,
        followUpDateBdt: String,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        comment: String,
        onSuccess: (String) -> Unit
    ) {
        val user = userProfile.value ?: return
        viewModelScope.launch {
            val cycleEnd = appSettings.value.cycleEndDay.toInt()
            if (!isOnline.value) {
                val localId = "offline_${UUID.randomUUID().toString().take(12)}"
                val todayIso = BangladeshTime.todayIso()
                val nowBdt = BangladeshTime.formatNowDateTimeBn()
                val nowMs = BangladeshTime.nowEpochMs()
                val initialPlanShown = if (status in listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
                val initialProposal = if (status in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
                val initialConvertedDate = if (status == "CUSTOMER" || status == "TEAM_MEMBER") todayIso else ""
                val localProspect = Prospect(
                    id = localId,
                    ownerUid = user.uid,
                    ownerName = user.name,
                    ancestorUids = user.ancestorUids,
                    namePrimary = namePrimary.trim(),
                    nameSecondary = nameSecondary.trim(),
                    phones = phones,
                    normalizedPhones = normalizedPhones,
                    occupation = occupation,
                    occupationDetail = occupationDetail.trim(),
                    status = status,
                    age = age.toLong(),
                    followUpDateBdt = followUpDateBdt,
                    reminderIntervalDays = 3L,
                    address = address.trim(),
                    visitType = visitType,
                    visitTypeOther = visitTypeOther.trim(),
                    visitArea = visitArea,
                    meetingPlace = meetingPlace.trim(),
                    lastComment = comment.trim(),
                    lastCommentDateBdt = if (comment.isNotBlank()) todayIso else "",
                    planShownCount = initialPlanShown,
                    proposalCompletedCount = initialProposal,
                    convertedDateBdt = initialConvertedDate,
                    createdDateBdt = todayIso,
                    createdMonthKey = BangladeshTime.currentMonthKey(cycleEnd),
                    lastUpdatedByUid = user.uid,
                    lastUpdatedByName = user.name
                )
                offlineSyncRepo.saveLocalMutation(localProspect, isNew = true)
                appContext?.let { ctx ->
                    PhoneContactsSyncManager.upsertProspectContact(ctx, localProspect)
                }
                offlineSyncRepo.saveLocalHistoryEvent(
                    prospectId = localId,
                    event = ProspectHistoryEvent(
                        id = "hist_${UUID.randomUUID().toString().take(12)}",
                        ownerUid = user.uid,
                        ancestorUids = user.ancestorUids,
                        actorUid = user.uid,
                        actorName = user.name,
                        actorRole = user.designation,
                        eventType = "CREATED",
                        description = "প্রস্পেক্ট যুক্ত করা হয়েছে ($nowBdt)",
                        createdAtBdt = nowBdt,
                        createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
                    ),
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                offlineSyncRepo.saveLocalActivityLog(
                    log = ActivityLog(
                        id = "act_${UUID.randomUUID().toString().take(12)}",
                        actorUid = user.uid,
                        prospectOwnerUid = user.uid,
                        prospectId = localId,
                        ancestorUids = user.ancestorUids,
                        type = "INVITE",
                        dateBdt = todayIso,
                        minutes = 0L,
                        note = "নতুন প্রস্পেক্ট যুক্ত: ${namePrimary.trim()}".take(300),
                        createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
                    ),
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                _statusBanner.value = "অফলাইন ডেটাবেজে সংরক্ষিত হয়েছে — নেট পেলে সিঙ্ক হবে"
                onSuccess(localId)
                return@launch
            }

            val res = prospectRepo.createProspect(
                owner = user,
                namePrimary = namePrimary,
                nameSecondary = nameSecondary,
                phones = phones,
                normalizedPhones = normalizedPhones,
                occupation = occupation,
                occupationDetail = occupationDetail,
                status = status,
                age = age,
                followUpDateBdt = followUpDateBdt,
                address = address,
                visitType = visitType,
                visitTypeOther = visitTypeOther,
                visitArea = visitArea,
                meetingPlace = meetingPlace,
                comment = comment,
                cycleEndDay = cycleEnd
            )
            res.onSuccess { id ->
                val createdProspect = Prospect(
                    id = id,
                    ownerUid = user.uid,
                    ownerName = user.name,
                    ancestorUids = user.ancestorUids,
                    namePrimary = namePrimary.trim(),
                    nameSecondary = nameSecondary.trim(),
                    phones = phones,
                    normalizedPhones = normalizedPhones,
                    occupation = occupation,
                    occupationDetail = occupationDetail.trim(),
                    status = status,
                    age = age.toLong()
                )
                appContext?.let { ctx ->
                    PhoneContactsSyncManager.upsertProspectContact(ctx, createdProspect)
                }
                _statusBanner.value = bannerWithOfflineHint("নতুন প্রস্পেক্ট সফলভাবে যুক্ত হয়েছে")
                onSuccess(id)
            }.onFailure {
                _statusBanner.value = "প্রস্পেক্ট যুক্ত করতে সমস্যা হয়েছে"
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun updateProspectDetailsFields(
        prospect: Prospect,
        updates: Map<String, Any>,
        directHistoryType: String? = null,
        directHistoryDesc: String? = null
    ) {
        val actor = userProfile.value ?: return
        viewModelScope.launch {
            val isOfflineTarget = !isOnline.value || prospect.id.startsWith("offline_")
            if (prospect.ownerUid == currentUserId) {
                val updated = prospect.copy(
                    namePrimary = (updates["namePrimary"] as? String) ?: prospect.namePrimary,
                    nameSecondary = (updates["nameSecondary"] as? String) ?: prospect.nameSecondary,
                    phones = (updates["phones"] as? List<String>) ?: prospect.phones,
                    normalizedPhones = (updates["normalizedPhones"] as? List<String>) ?: prospect.normalizedPhones,
                    occupation = (updates["occupation"] as? String) ?: prospect.occupation,
                    occupationDetail = (updates["occupationDetail"] as? String) ?: prospect.occupationDetail,
                    status = (updates["status"] as? String) ?: prospect.status,
                    age = (updates["age"] as? Number)?.toLong() ?: prospect.age,
                    followUpDateBdt = (updates["followUpDateBdt"] as? String) ?: prospect.followUpDateBdt,
                    reminderIntervalDays = (updates["reminderIntervalDays"] as? Number)?.toLong() ?: prospect.reminderIntervalDays,
                    address = (updates["address"] as? String) ?: prospect.address,
                    visitType = (updates["visitType"] as? String) ?: prospect.visitType,
                    visitTypeOther = (updates["visitTypeOther"] as? String) ?: prospect.visitTypeOther,
                    visitArea = (updates["visitArea"] as? String) ?: prospect.visitArea,
                    meetingPlace = (updates["meetingPlace"] as? String) ?: prospect.meetingPlace,
                    lastComment = (updates["lastComment"] as? String) ?: prospect.lastComment,
                    lastCommentDateBdt = (updates["lastCommentDateBdt"] as? String) ?: prospect.lastCommentDateBdt,
                    lastCallAtBdt = (updates["lastCallAtBdt"] as? String) ?: prospect.lastCallAtBdt,
                    lastCallDateBdt = (updates["lastCallDateBdt"] as? String) ?: prospect.lastCallDateBdt,
                    lastCallEpochMs = (updates["lastCallEpochMs"] as? Number)?.toLong() ?: prospect.lastCallEpochMs,
                    planShownCount = (updates["planShownCount"] as? Number)?.toLong() ?: prospect.planShownCount,
                    proposalCompletedCount = (updates["proposalCompletedCount"] as? Number)?.toLong() ?: prospect.proposalCompletedCount,
                    policyNumber = (updates["policyNumber"] as? String) ?: prospect.policyNumber,
                    policyHolderName = (updates["policyHolderName"] as? String) ?: prospect.policyHolderName,
                    policyName = (updates["policyName"] as? String) ?: prospect.policyName,
                    policyPremium = (updates["policyPremium"] as? Number)?.toDouble() ?: prospect.policyPremium,
                    premiumMode = (updates["premiumMode"] as? String) ?: prospect.premiumMode,
                    policyTermYears = (updates["policyTermYears"] as? Number)?.toLong() ?: prospect.policyTermYears,
                    policyHolderDobBdt = (updates["policyHolderDobBdt"] as? String) ?: prospect.policyHolderDobBdt,
                    nomineeName = (updates["nomineeName"] as? String) ?: prospect.nomineeName,
                    nomineeRelation = (updates["nomineeRelation"] as? String) ?: prospect.nomineeRelation,
                    nomineeDobBdt = (updates["nomineeDobBdt"] as? String) ?: prospect.nomineeDobBdt,
                    commissionEarned = (updates["commissionEarned"] as? Number)?.toDouble() ?: prospect.commissionEarned,
                    convertedDateBdt = (updates["convertedDateBdt"] as? String) ?: prospect.convertedDateBdt
                )
                offlineSyncRepo.saveLocalMutation(updated, isNew = prospect.id.startsWith("offline_"))
            }

            if (isOfflineTarget) {
                if (!directHistoryType.isNullOrBlank() && !directHistoryDesc.isNullOrBlank()) {
                    recordLocalHistory(
                        prospect = prospect,
                        actor = actor,
                        eventType = directHistoryType,
                        description = directHistoryDesc,
                        pendingSync = true
                    )
                }
                return@launch
            }

            val res = prospectRepo.updateProspectFields(
                prospect = prospect,
                actor = actor,
                updates = updates,
                historyEventType = directHistoryType,
                historyDescription = directHistoryDesc
            )
            if (res.isSuccess && prospect.ownerUid == currentUserId && !prospect.id.startsWith("offline_")) {
                offlineSyncRepo.markClientSynced(prospect.id)
            } else if (!res.isSuccess && !directHistoryType.isNullOrBlank() && !directHistoryDesc.isNullOrBlank()) {
                recordLocalHistory(
                    prospect = prospect,
                    actor = actor,
                    eventType = directHistoryType,
                    description = directHistoryDesc,
                    pendingSync = true
                )
            }
        }
    }

    private fun hasPlanShownRecorded(prospect: Prospect): Boolean =
        prospect.planShownCount >= 1L ||
            ownActivityLogs.value.any { it.type == "PLAN_SHOWN" && it.prospectId == prospect.id }

    private fun hasProposalRecorded(prospect: Prospect): Boolean =
        prospect.proposalCompletedCount >= 1L ||
            ownActivityLogs.value.any { it.type == "PROPOSAL_COMPLETE" && it.prospectId == prospect.id }

    fun saveFullProspectEdits(
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String,
        onDone: () -> Unit
    ) {
        val actor = userProfile.value ?: return
        val designation = Designation.fromCode(actor.designation)
        val todayIso = BangladeshTime.todayIso()
        val cleanComment = lastComment.trim()
        val alreadyPlanShown = hasPlanShownRecorded(prospect)
        val alreadyProposalDone = hasProposalRecorded(prospect)

        val updates = mutableMapOf<String, Any>(
            "namePrimary" to namePrimary.trim(),
            "nameSecondary" to nameSecondary.trim(),
            "phones" to phones,
            "normalizedPhones" to normalizedPhones,
            "occupation" to occupation.trim(),
            "occupationDetail" to occupationDetail.trim(),
            "status" to status,
            "age" to age,
            "followUpDateBdt" to followUpDateBdt,
            "reminderIntervalDays" to reminderIntervalDays,
            "address" to address.trim(),
            "visitType" to visitType.trim(),
            "visitTypeOther" to visitTypeOther.trim(),
            "visitArea" to visitArea.trim(),
            "meetingPlace" to meetingPlace.trim(),
            "lastComment" to cleanComment,
            "policyNumber" to policyNumber.trim(),
            "policyHolderName" to policyHolderName.trim(),
            "policyName" to policyName.trim(),
            "policyPremium" to policyPremium,
            "premiumMode" to premiumMode.trim(),
            "policyTermYears" to policyTermYears,
            "policyHolderDobBdt" to policyHolderDobBdt.trim(),
            "nomineeName" to nomineeName.trim(),
            "nomineeRelation" to nomineeRelation.trim(),
            "nomineeDobBdt" to nomineeDobBdt.trim()
        )

        if (cleanComment != prospect.lastComment.trim() && cleanComment.isNotEmpty()) {
            updates["lastCommentDateBdt"] = todayIso
        }

        // Strict 1-per-prospect cap for Plan Show and Proposal Complete
        val shouldRecordPlanShow = status == "PLAN_SHOWN" && !alreadyPlanShown
        val shouldRecordProposal = status == "PROPOSAL_COMPLETE" && !alreadyProposalDone
        if (shouldRecordPlanShow || prospect.planShownCount > 1L) {
            updates["planShownCount"] = if (alreadyPlanShown || shouldRecordPlanShow) 1L else 0L
        }
        if (shouldRecordProposal || prospect.proposalCompletedCount > 1L) {
            updates["proposalCompletedCount"] = if (alreadyProposalDone || shouldRecordProposal) 1L else 0L
        }

        if (status == "CUSTOMER" || status == "TEAM_MEMBER") {
            val commission = if (policyPremium > 0.0 && policyTermYears >= 3) {
                CbsCalculator.calculateProspectConversionCommission(
                    premium = policyPremium,
                    policyTermYears = policyTermYears,
                    designation = designation
                )
            } else 0.0
            updates["commissionEarned"] = commission
            if (prospect.convertedDateBdt.isBlank()) {
                updates["convertedDateBdt"] = todayIso
            }
        }

        val desc = if (status != prospect.status) {
            "প্রস্পেক্টের সকল তথ্য ও স্ট্যাটাস (${statusLabelBn(prospect.status)} → ${statusLabelBn(status)}) সম্পাদনা করা হয়েছে"
        } else {
            "প্রস্পেক্টের তথ্য সম্পাদনা করা হয়েছে"
        }

        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = updates,
                directHistoryType = "EDIT",
                directHistoryDesc = desc
            )
            appContext?.let { ctx ->
                val editedProspect = prospect.copy(
                    namePrimary = namePrimary.trim(),
                    nameSecondary = nameSecondary.trim(),
                    phones = phones,
                    normalizedPhones = normalizedPhones,
                    occupation = occupation.trim(),
                    occupationDetail = occupationDetail.trim(),
                    age = age.toLong()
                )
                PhoneContactsSyncManager.upsertProspectContact(ctx, editedProspect)
            }
            if (shouldRecordPlanShow) {
                logActivityOfflineAware(
                    actor = actor,
                    type = "PLAN_SHOWN",
                    prospectOwnerUid = prospect.ownerUid,
                    prospectId = prospect.id,
                    ancestorUids = prospect.ancestorUids,
                    note = "প্ল্যান শো: ${namePrimary.trim()}"
                )
            } else if (shouldRecordProposal) {
                logActivityOfflineAware(
                    actor = actor,
                    type = "PROPOSAL_COMPLETE",
                    prospectOwnerUid = prospect.ownerUid,
                    prospectId = prospect.id,
                    ancestorUids = prospect.ancestorUids,
                    note = "প্রপোজাল কমপ্লিট: ${namePrimary.trim()}"
                )
            }
            _statusBanner.value = bannerWithOfflineHint("প্রস্পেক্টের তথ্য সফলভাবে সংরক্ষণ করা হয়েছে")
            onDone()
        }
    }

    fun completeProposalWithDetails(
        prospect: Prospect,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String
    ) {
        val actor = userProfile.value ?: return
        val alreadyHadProposal = hasProposalRecorded(prospect)
        val updates = mapOf(
            "status" to "PROPOSAL_COMPLETE",
            "proposalCompletedCount" to 1L,
            "policyNumber" to policyNumber.trim(),
            "policyHolderName" to policyHolderName.trim(),
            "policyName" to policyName.trim(),
            "policyPremium" to policyPremium,
            "premiumMode" to premiumMode.trim(),
            "policyTermYears" to policyTermYears,
            "policyHolderDobBdt" to policyHolderDobBdt.trim(),
            "nomineeName" to nomineeName.trim(),
            "nomineeRelation" to nomineeRelation.trim(),
            "nomineeDobBdt" to nomineeDobBdt.trim()
        )
        val summaryDesc = buildString {
            append("স্ট্যাটাস: প্রপোজাল কমপ্লিট")
            if (policyName.isNotBlank()) append(" • পলিসি: ${policyName.trim()}")
            if (policyNumber.isNotBlank()) append(" (${policyNumber.trim()})")
            if (policyPremium > 0.0) append(" • প্রিমিয়াম: ${BangladeshTime.formatBdCurrency(policyPremium)}")
        }
        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = updates,
                directHistoryType = "PROPOSAL_COMPLETE",
                directHistoryDesc = summaryDesc
            )
            if (!alreadyHadProposal) {
                logActivityOfflineAware(
                    actor = actor,
                    type = "PROPOSAL_COMPLETE",
                    prospectOwnerUid = prospect.ownerUid,
                    prospectId = prospect.id,
                    ancestorUids = prospect.ancestorUids,
                    note = "প্রপোজাল কমপ্লিট: ${prospect.namePrimary}"
                )
            }
            _statusBanner.value = bannerWithOfflineHint("প্রপোজাল কমপ্লিট ও পলিসি তথ্য সংরক্ষিত হয়েছে")
        }
    }

    fun updateProspectStatusPipeline(prospect: Prospect, newStatus: String) {
        val actor = userProfile.value ?: return
        if (newStatus == prospect.status) return

        val alreadyPlanShown = hasPlanShownRecorded(prospect)
        val alreadyProposalDone = hasProposalRecorded(prospect)
        val extraUpdates = mutableMapOf<String, Any>("status" to newStatus)

        if (newStatus == "PLAN_SHOWN") {
            extraUpdates["planShownCount"] = 1L
            if (!alreadyPlanShown) {
                viewModelScope.launch {
                    logActivityOfflineAware(
                        actor = actor,
                        type = "PLAN_SHOWN",
                        prospectOwnerUid = prospect.ownerUid,
                        prospectId = prospect.id,
                        ancestorUids = prospect.ancestorUids,
                        note = "প্ল্যান শো: ${prospect.namePrimary}"
                    )
                }
            }
            _statusBanner.value = bannerWithOfflineHint("স্ট্যাটাস: প্ল্যান শো আপডেট ও টার্গেটে যুক্ত হয়েছে")
        } else if (newStatus == "PROPOSAL_COMPLETE") {
            extraUpdates["proposalCompletedCount"] = 1L
            if (!alreadyProposalDone) {
                viewModelScope.launch {
                    logActivityOfflineAware(
                        actor = actor,
                        type = "PROPOSAL_COMPLETE",
                        prospectOwnerUid = prospect.ownerUid,
                        prospectId = prospect.id,
                        ancestorUids = prospect.ancestorUids,
                        note = "প্রপোজাল কমপ্লিট: ${prospect.namePrimary}"
                    )
                }
            }
            _statusBanner.value = bannerWithOfflineHint("স্ট্যাটাস: প্রপোজাল কমপ্লিট আপডেট ও টার্গেটে যুক্ত হয়েছে")
        } else {
            if (newStatus == "CUSTOMER" || newStatus == "TEAM_MEMBER") {
                if (prospect.convertedDateBdt.isBlank()) {
                    extraUpdates["convertedDateBdt"] = BangladeshTime.todayIso()
                }
                if (prospect.policyPremium > 0.0 && prospect.policyTermYears >= 3 && prospect.commissionEarned <= 0.0) {
                    extraUpdates["commissionEarned"] = CbsCalculator.calculateProspectConversionCommission(
                        premium = prospect.policyPremium,
                        policyTermYears = prospect.policyTermYears.toInt(),
                        designation = Designation.fromCode(actor.designation)
                    )
                }
            }
            _statusBanner.value = bannerWithOfflineHint("স্ট্যাটাস ${statusLabelBn(newStatus)} হিসেবে আপডেট হয়েছে")
        }

        // Record status transition immediately so Prospect Detail history always stays in true chronological sequence
        updateProspectDetailsFields(
            prospect = prospect,
            updates = extraUpdates,
            directHistoryType = "STATUS",
            directHistoryDesc = "স্ট্যাটাস পরিবর্তন: ${statusLabelBn(prospect.status)} → ${statusLabelBn(newStatus)}"
        )
    }

    /**
     * 30-second history coalescing for Follow-Up Date and Reminder Interval while preserving true event time.
     */
    fun updateCoalescedField(
        prospect: Prospect,
        fieldType: String,
        fieldTitleBn: String,
        oldValue: String,
        oldLabel: String,
        newValue: String,
        newLabel: String,
        extraUpdates: Map<String, Any> = emptyMap()
    ) {
        val actor = userProfile.value ?: return
        val key = "${prospect.id}_$fieldType"
        val nowMs = BangladeshTime.nowEpochMs()
        val nowBdt = BangladeshTime.formatNowDateTimeBn()

        val pending = pendingHistoryMap.getOrPut(key) {
            PendingHistoryChange(
                originValue = oldValue,
                originLabel = oldLabel,
                latestValue = newValue,
                latestLabel = newLabel,
                latestEventEpochMs = nowMs,
                latestEventBdt = nowBdt
            )
        }
        pending.job?.cancel()
        pending.latestValue = newValue
        pending.latestLabel = newLabel
        pending.latestEventEpochMs = nowMs
        pending.latestEventBdt = nowBdt

        updateProspectDetailsFields(
            prospect = prospect,
            updates = extraUpdates,
            directHistoryType = null,
            directHistoryDesc = null
        )
        if (fieldType == "FOLLOWUP") {
            behaviorCoachStore?.recordFollowUpTouch(actor.uid, actor.name, actor.isActive)
        }

        pending.job = viewModelScope.launch {
            delay(30_000L)
            val finalized = pendingHistoryMap.remove(key) ?: return@launch
            if (finalized.latestValue != finalized.originValue) {
                val desc = "$fieldTitleBn পরিবর্তন: ${finalized.originLabel} → ${finalized.latestLabel}"
                val offlineTarget = !isOnline.value || prospect.id.startsWith("offline_")
                recordLocalHistory(
                    prospect = prospect,
                    actor = actor,
                    eventType = fieldType,
                    description = desc,
                    pendingSync = offlineTarget,
                    createdAtMsOverride = finalized.latestEventEpochMs,
                    createdAtBdtOverride = finalized.latestEventBdt
                )
                if (!offlineTarget) {
                    prospectRepo.addHistoryNote(
                        prospect = prospect,
                        actor = actor,
                        eventType = fieldType,
                        description = desc,
                        historyCreatedAtMs = finalized.latestEventEpochMs,
                        historyCreatedAtBdtOverride = finalized.latestEventBdt
                    )
                }
            }
        }
    }

    fun recordPlanShown(prospect: Prospect) {
        val actor = userProfile.value ?: return
        if (hasPlanShownRecorded(prospect)) {
            _statusBanner.value = "এই প্রস্পেক্ট থেকে ইতিমধ্যে ১টি প্ল্যান শো সম্পন্ন হয়েছে"
            return
        }
        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = mapOf("planShownCount" to 1L),
                directHistoryType = "PLAN_SHOWN",
                directHistoryDesc = "প্ল্যান শো সম্পন্ন করা হয়েছে"
            )
            logActivityOfflineAware(
                actor = actor,
                type = "PLAN_SHOWN",
                prospectOwnerUid = prospect.ownerUid,
                prospectId = prospect.id,
                ancestorUids = prospect.ancestorUids,
                note = "প্ল্যান শো: ${prospect.namePrimary}"
            )
            _statusBanner.value = bannerWithOfflineHint("প্ল্যান শো টার্গেটে যুক্ত হয়েছে")
        }
    }

    fun recordProposalComplete(prospect: Prospect) {
        val actor = userProfile.value ?: return
        if (hasProposalRecorded(prospect)) {
            _statusBanner.value = "এই প্রস্পেক্ট থেকে ইতিমধ্যে ১টি প্রপোজাল কমপ্লিট হয়েছে"
            return
        }
        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = mapOf("proposalCompletedCount" to 1L),
                directHistoryType = "PROPOSAL_COMPLETE",
                directHistoryDesc = "প্রপোজাল কমপ্লিট করা হয়েছে"
            )
            logActivityOfflineAware(
                actor = actor,
                type = "PROPOSAL_COMPLETE",
                prospectOwnerUid = prospect.ownerUid,
                prospectId = prospect.id,
                ancestorUids = prospect.ancestorUids,
                note = "প্রপোজাল কমপ্লিট: ${prospect.namePrimary}"
            )
            _statusBanner.value = bannerWithOfflineHint("প্রপোজাল কমপ্লিট টার্গেটে যুক্ত হয়েছে")
        }
    }

    fun addProspectComment(prospect: Prospect, comment: String) {
        val actor = userProfile.value ?: return
        val clean = comment.trim().take(500)
        if (clean.isEmpty()) return
        val todayIso = BangladeshTime.todayIso()
        val latest = ownProspects.value.firstOrNull { it.id == prospect.id } ?: prospect
        val offlineTarget = !isOnline.value || latest.id.startsWith("offline_")
        val histDesc = "মন্তব্য: $clean".take(600)

        viewModelScope.launch {
            behaviorCoachStore?.recordFollowUpTouch(actor.uid, actor.name, actor.isActive)
            if (latest.ownerUid == currentUserId) {
                offlineSyncRepo.saveLocalMutation(
                    latest.copy(
                        lastComment = clean,
                        lastCommentDateBdt = todayIso,
                        lastUpdatedByUid = actor.uid,
                        lastUpdatedByName = actor.name
                    ),
                    isNew = latest.id.startsWith("offline_")
                )
            }
            val localHistId = recordLocalHistory(
                prospect = latest,
                actor = actor,
                eventType = "COMMENT",
                description = histDesc,
                pendingSync = true
            )
            if (offlineTarget) {
                _statusBanner.value = bannerWithOfflineHint("নতুন মন্তব্য সংরক্ষণ করা হয়েছে")
                return@launch
            }
            val res = prospectRepo.addHistoryNote(
                prospect = latest,
                actor = actor,
                eventType = "COMMENT",
                description = histDesc,
                alsoUpdateLastComment = clean
            )
            if (res.isSuccess) {
                offlineSyncRepo.markHistorySynced(localHistId)
                if (latest.ownerUid == currentUserId) {
                    offlineSyncRepo.markClientSynced(latest.id)
                }
                _statusBanner.value = "নতুন মন্তব্য সংরক্ষণ করা হয়েছে"
            } else {
                _statusBanner.value = "অফলাইন ক্যাশে মন্তব্য সংরক্ষণ করা হয়েছে"
            }
        }
    }

    fun recordCallAndComment(
        prospect: Prospect,
        phoneUsed: String,
        callComment: String,
        callOutcome: String? = null
    ) {
        val actor = userProfile.value ?: return
        val nowBn = BangladeshTime.formatNowDateTimeBn()
        val todayIso = BangladeshTime.todayIso()
        val nowMs = BangladeshTime.nowEpochMs()
        val cleanOutcome = callOutcome?.trim().orEmpty()
        val cleanComment = callComment.trim()
        val finalComment = when {
            cleanOutcome.isNotEmpty() && cleanComment.isNotEmpty() -> "$cleanOutcome — $cleanComment"
            cleanComment.isNotEmpty() -> cleanComment
            cleanOutcome.isNotEmpty() -> cleanOutcome
            else -> ""
        }.take(500)

        val latest = ownProspects.value.firstOrNull { it.id == prospect.id } ?: prospect
        val offlineTarget = !isOnline.value || latest.id.startsWith("offline_")

        val updates = mutableMapOf<String, Any>(
            "lastCallAtBdt" to nowBn,
            "lastCallDateBdt" to todayIso,
            "lastCallEpochMs" to nowMs
        )
        if (finalComment.isNotEmpty()) {
            updates["lastComment"] = finalComment
            updates["lastCommentDateBdt"] = todayIso
        }

        val desc = if (finalComment.isNotEmpty()) {
            "কল করা হয়েছে ($phoneUsed) — $finalComment"
        } else {
            "কল করা হয়েছে ($phoneUsed)"
        }.take(600)

        viewModelScope.launch {
            if (latest.ownerUid == currentUserId) {
                val updatedLocal = latest.copy(
                    lastCallAtBdt = nowBn,
                    lastCallDateBdt = todayIso,
                    lastCallEpochMs = nowMs,
                    lastComment = if (finalComment.isNotEmpty()) finalComment else latest.lastComment,
                    lastCommentDateBdt = if (finalComment.isNotEmpty()) todayIso else latest.lastCommentDateBdt,
                    lastUpdatedByUid = actor.uid,
                    lastUpdatedByName = actor.name
                )
                offlineSyncRepo.saveLocalMutation(
                    prospect = updatedLocal,
                    isNew = latest.id.startsWith("offline_")
                )
            }
            recordLocalHistory(
                prospect = latest,
                actor = actor,
                eventType = "CALL",
                description = desc,
                pendingSync = offlineTarget
            )
            logActivityOfflineAware(
                actor = actor,
                type = "CALL",
                prospectOwnerUid = latest.ownerUid,
                prospectId = latest.id,
                ancestorUids = latest.ancestorUids,
                note = desc.take(300)
            )
            behaviorCoachStore?.recordFollowUpTouch(actor.uid, actor.name, actor.isActive)
            _statusBanner.value = bannerWithOfflineHint(
                if (finalComment.isNotEmpty()) "কলের মন্তব্য সংরক্ষণ করা হয়েছে" else "কলের তথ্য সংরক্ষণ করা হয়েছে"
            )

            if (offlineTarget) return@launch

            val res = prospectRepo.updateProspectFields(
                prospect = latest,
                actor = actor,
                updates = updates,
                historyEventType = "CALL",
                historyDescription = desc
            )
            if (res.isSuccess && latest.ownerUid == currentUserId) {
                offlineSyncRepo.markClientSynced(latest.id)
            }
        }
    }

    fun deleteProspect(
        prospect: Prospect,
        deleteFromContacts: Boolean = false,
        onDeleted: () -> Unit
    ) {
        val actor = userProfile.value ?: return
        viewModelScope.launch {
            val contactDeleted = if (deleteFromContacts && appContext != null) {
                PhoneContactsSyncManager.deleteProspectContact(appContext, prospect)
            } else false
            val baseSuccessMsg = if (contactDeleted) {
                "প্রস্পেক্ট ও কন্টাক্ট লিস্ট থেকে ডিলেট করা হয়েছে"
            } else {
                "প্রস্পেক্ট সফলভাবে ডিলেট করা হয়েছে"
            }
            if (!isOnline.value || prospect.id.startsWith("offline_")) {
                offlineSyncRepo.markClientDeletedOffline(prospect.id)
                _statusBanner.value = bannerWithOfflineHint(baseSuccessMsg)
                onDeleted()
                return@launch
            }
            offlineSyncRepo.deleteLocalClient(prospect.id)
            val res = prospectRepo.deleteProspect(
                prospect = prospect,
                actor = actor,
                isAdmin = _isAdmin.value
            )
            res.onSuccess {
                _statusBanner.value = baseSuccessMsg
                onDeleted()
            }.onFailure {
                // Queue deletion in Room so it never stays stuck on failure
                offlineSyncRepo.saveLocalMutation(prospect, isNew = false)
                offlineSyncRepo.markClientDeletedOffline(prospect.id)
                _statusBanner.value = if (contactDeleted) {
                    "কন্টাক্ট ডিলেট হয়েছে ও অফলাইনে প্রস্পেক্ট ডিলেট চিহ্নিত"
                } else {
                    "অফলাইনে ডিলেট চিহ্নিত — নেট পেলে সিঙ্ক হবে"
                }
                onDeleted()
            }
        }
    }

    fun logDailyActivity(type: String, minutes: Long = 0L, note: String = "") {
        val actor = userProfile.value ?: return
        viewModelScope.launch {
            logActivityOfflineAware(actor = actor, type = type, minutes = minutes, note = note)
            _statusBanner.value = bannerWithOfflineHint("দৈনিক টার্গেটে যুক্ত হয়েছে")
        }
    }

    fun toggleCheckInOut() {
        val user = userProfile.value ?: return
        if (checkInToggleInFlight) return
        checkInToggleInFlight = true
        val ctx = computeChallengeContext(
            user = user,
            ownPros = ownProspects.value,
            teamPros = teamProspects.value,
            ownLogs = ownActivityLogs.value,
            teamLogs = teamActivityLogs.value,
            downlinesList = downlines.value
        )
        viewModelScope.launch {
            try {
                val res = opsRepo.toggleCheckInOut(
                    user = user,
                    cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                    knownAttendance = todayAttendance.value
                )
                res.onSuccess { checkedIn ->
                    if (checkedIn) {
                        behaviorCoachStore?.recordCheckInEvent(
                            uid = user.uid,
                            userName = user.name,
                            isActive = user.isActive,
                            challengeActiveToday = ctx.first
                        )
                    } else {
                        behaviorCoachStore?.recordCheckOutEvent(
                            uid = user.uid,
                            userName = user.name,
                            isActive = user.isActive,
                            challengeActiveToday = ctx.first
                        )
                    }
                    dispatchPendingLeaderAlerts(user)
                    val optimisticAtt = (todayAttendance.value ?: AttendanceRecord(uid = user.uid, dateBdt = BangladeshTime.todayIso()))
                        .copy(
                            dateBdt = BangladeshTime.todayIso(),
                            isCheckedIn = checkedIn,
                            firstCheckInTimeBdt = todayAttendance.value?.firstCheckInTimeBdt?.takeIf { it.isNotBlank() }
                                ?: BangladeshTime.formatNowTimeBn()
                        )
                    updateHomeWidgetSnapshot(
                        user = user,
                        ownPros = ownProspects.value,
                        teamPros = teamProspects.value,
                        ownLogs = ownActivityLogs.value,
                        teamLogs = teamActivityLogs.value,
                        downlinesList = downlines.value,
                        todayAtt = optimisticAtt
                    )
                    _statusBanner.value = bannerWithOfflineHint(
                        if (checkedIn) {
                            "চেক ইন সফল হয়েছে — কর্মঘণ্টা শুরু হয়েছে"
                        } else {
                            "চেক আউট সফল হয়েছে — কর্মঘণ্টা হিসাব সংরক্ষিত"
                        }
                    )
                }
            } finally {
                checkInToggleInFlight = false
            }
        }
    }

    fun submitCheckOutWithDiaryResponse(diaryWritten: Boolean) {
        val user = userProfile.value ?: return
        if (checkInToggleInFlight) return
        checkInToggleInFlight = true
        val feedbackMsg = if (diaryWritten) {
            UserBehaviorCoach.MSG_DIARY_YES_FEEDBACK
        } else {
            UserBehaviorCoach.MSG_DIARY_NO_FEEDBACK
        }
        viewModelScope.launch {
            try {
                behaviorCoachStore?.recordDiaryWrittenStatus(user.uid, diaryWritten)
                val res = opsRepo.toggleCheckInOut(
                    user = user,
                    cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                    knownAttendance = todayAttendance.value
                )
                res.onSuccess { checkedIn ->
                    if (!checkedIn) {
                        behaviorCoachStore?.recordCheckOutEvent(
                            uid = user.uid,
                            userName = user.name,
                            isActive = user.isActive,
                            challengeActiveToday = true
                        )
                    }
                    dispatchPendingLeaderAlerts(user)
                    val optimisticAtt = (todayAttendance.value ?: AttendanceRecord(uid = user.uid, dateBdt = BangladeshTime.todayIso()))
                        .copy(
                            dateBdt = BangladeshTime.todayIso(),
                            isCheckedIn = checkedIn,
                            firstCheckInTimeBdt = todayAttendance.value?.firstCheckInTimeBdt?.takeIf { it.isNotBlank() }
                                ?: BangladeshTime.formatNowTimeBn()
                        )
                    updateHomeWidgetSnapshot(
                        user = user,
                        ownPros = ownProspects.value,
                        teamPros = teamProspects.value,
                        ownLogs = ownActivityLogs.value,
                        teamLogs = teamActivityLogs.value,
                        downlinesList = downlines.value,
                        todayAtt = optimisticAtt
                    )
                    _diaryFeedbackMessage.value = feedbackMsg
                    _statusBanner.value = feedbackMsg
                }.onFailure {
                    _statusBanner.value = "চেক আউট সম্পন্ন করা যায়নি"
                }
            } finally {
                checkInToggleInFlight = false
            }
        }
    }

    fun sendAttendanceNudge(member: UserProfile) {
        val sender = userProfile.value ?: return
        viewModelScope.launch {
            opsRepo.sendNotification(
                recipientUid = member.uid,
                sender = sender,
                type = "ATTENDANCE_NUDGE",
                title = "কাজ শুরু করার রিমাইন্ডার",
                body = "${sender.name} আপনাকে আজকের কাজ ও চেক-ইন শুরু করার অনুরোধ জানিয়েছেন।",
                targetRoute = "home",
                targetId = ""
            )
            _statusBanner.value = "${member.name}-কে নোটিফিকেশন পাঠানো হয়েছে"
        }
    }

    fun activateWithLeaderCode(code: String) {
        val user = userProfile.value ?: return
        autoActivateJob?.cancel()
        val clean = BangladeshTime.toEnglishDigits(code).trim().uppercase()
        viewModelScope.launch {
            if (!isOnline.value && clean == UserAndTeamRepository.MASTER_ACTIVATION_CODE) {
                val localCode = user.leaderCode.takeIf { it.isNotBlank() && it != UserAndTeamRepository.PENDING_LEADER_CODE }
                    ?: userRepo.generateFallbackNumericLeaderCode(user.uid)
                offlineSyncRepo.saveLocalProfile(
                    user = user.copy(
                        isActive = true,
                        leaderCode = localCode,
                        joinedLeaderCode = UserAndTeamRepository.MASTER_ACTIVATION_CODE
                    ),
                    isAdmin = _isAdmin.value,
                    pendingSync = true
                )
                _statusBanner.value = bannerWithOfflineHint("অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!")
                return@launch
            }
            val res = userRepo.activateWithLeaderCode(user, code)
            _statusBanner.value = res.fold(
                onSuccess = {
                    offlineSyncRepo.markLocalProfileSynced(user.uid)
                    "অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!"
                },
                onFailure = { it.message ?: "লিডার কোড সঠিক নয়" }
            )
        }
    }

    fun tryAutoActivateLeaderCode(code: String) {
        val user = userProfile.value ?: return
        if (user.isActive) return
        val clean = BangladeshTime.toEnglishDigits(code).trim()
        if (clean.length < 5) return
        autoActivateJob?.cancel()
        autoActivateJob = viewModelScope.launch {
            if (!isOnline.value && clean == UserAndTeamRepository.MASTER_ACTIVATION_CODE) {
                val localCode = user.leaderCode.takeIf { it.isNotBlank() && it != UserAndTeamRepository.PENDING_LEADER_CODE }
                    ?: userRepo.generateFallbackNumericLeaderCode(user.uid)
                offlineSyncRepo.saveLocalProfile(
                    user = user.copy(
                        isActive = true,
                        leaderCode = localCode,
                        joinedLeaderCode = UserAndTeamRepository.MASTER_ACTIVATION_CODE
                    ),
                    isAdmin = _isAdmin.value,
                    pendingSync = true
                )
                _statusBanner.value = bannerWithOfflineHint("অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!")
                return@launch
            }
            val res = userRepo.activateWithLeaderCode(user, clean)
            res.onSuccess {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!"
            }.onFailure { err ->
                if (err !is LeaderCodeNotFoundException) {
                    _statusBanner.value = err.message ?: "লিডার কোড সঠিক নয়"
                }
            }
        }
    }

    fun updateOwnProfile(
        name: String,
        designation: String,
        phone: String,
        branch: String,
        memberIdNumber: String,
        about: String,
        photoUrl: String
    ) {
        val user = userProfile.value ?: return
        val updatedLocal = user.copy(
            name = name.trim(),
            designation = designation,
            phone = phone.trim(),
            branch = branch.trim(),
            memberIdNumber = memberIdNumber.trim(),
            about = about.trim(),
            photoUrl = photoUrl
        )
        viewModelScope.launch {
            offlineSyncRepo.saveLocalProfile(
                user = updatedLocal,
                isAdmin = _isAdmin.value,
                pendingSync = true
            )
            if (!isOnline.value) {
                _statusBanner.value = bannerWithOfflineHint("প্রোফাইল আপডেট হয়েছে")
                return@launch
            }
            val res = userRepo.updateProfile(
                uid = user.uid,
                leaderCode = user.leaderCode,
                name = name,
                designation = designation,
                phone = phone,
                branch = branch,
                memberIdNumber = memberIdNumber,
                about = about,
                photoUrl = photoUrl,
                isActive = user.isActive
            )
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "প্রোফাইল আপডেট হয়েছে"
            } else {
                _statusBanner.value = "অফলাইন ক্যাশে প্রোফাইল আপডেট হয়েছে"
            }
        }
    }

    fun updateDownlineTargets(targetUid: String, config: TargetConfig) {
        val sender = userProfile.value ?: return
        viewModelScope.launch {
            val res = userRepo.updateDownlineTargets(targetUid, config)
            if (res.isSuccess) {
                opsRepo.sendNotification(
                    recipientUid = targetUid,
                    sender = sender,
                    type = "TARGET_UPDATE",
                    title = "টার্গেট আপডেট হয়েছে",
                    body = "${sender.name} আপনার ${periodLabelBn(config.period)} টার্গেট সেট করেছেন।",
                    targetRoute = "profile"
                )
                _statusBanner.value = "টিম মেম্বারের টার্গেট আপডেট হয়েছে"
            }
        }
    }

    fun startSelfChallenge(startDateBdt: String) {
        val user = userProfile.value ?: return
        val cleanStart = BangladeshTime.parseIsoDate(startDateBdt)?.let { BangladeshTime.formatDateIso(it) }
            ?: ChallengeEngine.defaultStartDateIso()
        val config = ChallengeEngine.createStandard90Config(
            startDateBdt = cleanStart,
            createdByUid = user.uid,
            createdByName = user.name,
            assignedByLeader = false,
            startedAtBdt = BangladeshTime.formatNowDateTimeBn()
        )
        val updatedStats = ChallengeEngine.recordChallengeStartedStats(
            existing = user.parsedChallengeStats(),
            startedByLeader = false
        )
        val updatedLocal = user.copy(
            activeChallenge = config.toMap(),
            challengeStats = updatedStats.toMap()
        )
        viewModelScope.launch {
            offlineSyncRepo.saveLocalProfile(
                user = updatedLocal,
                isAdmin = _isAdmin.value,
                pendingSync = true
            )
            if (!isOnline.value) {
                _statusBanner.value = bannerWithOfflineHint("৯০ দিনের চ্যালেঞ্জ চালু হয়েছে")
                return@launch
            }
            val res = userRepo.updateUserChallenge(user.uid, config, updatedStats)
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "৯০ দিনের চ্যালেঞ্জ চালু হয়েছে"
            } else {
                _statusBanner.value = "অফলাইনে চ্যালেঞ্জ সংরক্ষণ হয়েছে"
            }
        }
    }

    fun stopSelfChallenge() {
        val user = userProfile.value ?: return
        val existingConfig = user.parsedChallengeConfig()
        val stoppedConfig = existingConfig.copy(isActive = false)
        val combinedPros = (ownProspects.value + teamProspects.value).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownActivityLogs.value + teamActivityLogs.value).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val todayDate = BangladeshTime.todayDate()
        val snapshot = ChallengeEngine.evaluate(
            config = existingConfig,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlines.value,
            todayDate = todayDate
        )
        val updatedStats = if (snapshot != null) {
            ChallengeEngine.recordChallengeEndedStats(
                existing = user.parsedChallengeStats(),
                config = existingConfig,
                snapshot = snapshot,
                wasStoppedEarly = true
            )
        } else {
            user.parsedChallengeStats()
        }
        val updatedLocal = user.copy(
            activeChallenge = stoppedConfig.toMap(),
            challengeStats = updatedStats.toMap()
        )
        viewModelScope.launch {
            offlineSyncRepo.saveLocalProfile(
                user = updatedLocal,
                isAdmin = _isAdmin.value,
                pendingSync = true
            )
            if (snapshot != null && user.isActive && user.uplineUid.isNotBlank() && isOnline.value) {
                val pastDays = ChallengeEngine.buildPastDays(
                    snapshot = snapshot,
                    targetUid = user.uid,
                    allProspects = combinedPros,
                    allActivityLogs = combinedLogs,
                    allDownlines = downlines.value,
                    todayDate = todayDate
                )
                val report = ChallengeEngine.analyzeBehavior(
                    userName = user.name,
                    snapshot = snapshot,
                    pastDays = pastDays,
                    stats = updatedStats,
                    todayDate = todayDate
                )
                if (report.shouldReportToLeader) {
                    runCatching {
                        opsRepo.sendNotification(
                            recipientUid = user.uplineUid,
                            sender = user,
                            type = "CHALLENGE_BEHAVIOR_REPORT",
                            title = "চ্যালেঞ্জ অগ্রগতি রিপোর্ট",
                            body = report.leaderReportMessageBn.take(500),
                            targetRoute = "challenge",
                            targetId = "stop_${BangladeshTime.todayIso()}"
                        )
                    }
                }
            }
            if (!isOnline.value) {
                _statusBanner.value = bannerWithOfflineHint("চ্যালেঞ্জ বন্ধ করা হয়েছে")
                return@launch
            }
            val res = userRepo.updateUserChallenge(user.uid, stoppedConfig, updatedStats)
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "চ্যালেঞ্জ বন্ধ করা হয়েছে"
            }
        }
    }

    fun assignDownlineChallenge(targetUid: String, config: ChallengeConfig) {
        val sender = userProfile.value ?: return
        val targetMember = downlines.value.firstOrNull { it.uid == targetUid }
        val cleanStart = BangladeshTime.parseIsoDate(config.startDateBdt)?.let { BangladeshTime.formatDateIso(it) }
            ?: ChallengeEngine.defaultStartDateIso()
        val finalConfig = config.copy(
            isActive = true,
            startDateBdt = cleanStart,
            durationDays = config.durationDays.coerceIn(1, 365),
            createdByUid = sender.uid,
            createdByName = sender.name,
            assignedByLeader = true,
            startedAtBdt = config.startedAtBdt.ifBlank { BangladeshTime.formatNowDateTimeBn() }
        )
        val updatedStats = targetMember?.let {
            ChallengeEngine.recordChallengeStartedStats(
                existing = it.parsedChallengeStats(),
                startedByLeader = true
            )
        }
        viewModelScope.launch {
            val res = userRepo.updateUserChallenge(targetUid, finalConfig, updatedStats)
            if (res.isSuccess) {
                val daysBn = BangladeshTime.toBengaliDigits(finalConfig.durationDays.toString())
                val modeBn = if (finalConfig.mode == ChallengeEngine.MODE_CUSTOM) "কাস্টমাইজড" else "৯০ দিনের স্ট্যান্ডার্ড"
                if (isOnline.value) {
                    opsRepo.sendNotification(
                        recipientUid = targetUid,
                        sender = sender,
                        type = "CHALLENGE_UPDATE",
                        title = "নতুন চ্যালেঞ্জ চালু হয়েছে",
                        body = "${sender.name} আপনার জন্য $daysBn দিনের ($modeBn) চ্যালেঞ্জ চালু করেছেন।",
                        targetRoute = "challenge"
                    )
                }
                _statusBanner.value = if (isOnline.value) {
                    "টিম মেম্বারের চ্যালেঞ্জ চালু হয়েছে"
                } else {
                    bannerWithOfflineHint("টিম মেম্বারের চ্যালেঞ্জ সেভ হয়েছে")
                }
            } else {
                _statusBanner.value = "চ্যালেঞ্জ সংরক্ষণ করা যায়নি"
            }
        }
    }

    fun stopDownlineChallenge(targetUid: String) {
        val sender = userProfile.value ?: return
        val targetMember = downlines.value.firstOrNull { it.uid == targetUid }
        val existingConfig = targetMember?.parsedChallengeConfig() ?: ChallengeConfig()
        val stopped = existingConfig.copy(isActive = false)
        val combinedPros = (ownProspects.value + teamProspects.value).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownActivityLogs.value + teamActivityLogs.value).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val snapshot = if (targetMember != null) {
            ChallengeEngine.evaluate(
                config = existingConfig,
                targetUid = targetUid,
                allProspects = combinedPros,
                allActivityLogs = combinedLogs,
                allDownlines = downlines.value,
                todayDate = BangladeshTime.todayDate()
            )
        } else null
        val updatedStats = if (targetMember != null && snapshot != null) {
            ChallengeEngine.recordChallengeEndedStats(
                existing = targetMember.parsedChallengeStats(),
                config = existingConfig,
                snapshot = snapshot,
                wasStoppedEarly = true
            )
        } else null
        viewModelScope.launch {
            val res = userRepo.updateUserChallenge(targetUid, stopped, updatedStats)
            if (res.isSuccess) {
                if (isOnline.value) {
                    opsRepo.sendNotification(
                        recipientUid = targetUid,
                        sender = sender,
                        type = "CHALLENGE_UPDATE",
                        title = "চ্যালেঞ্জ বন্ধ হয়েছে",
                        body = "${sender.name} আপনার চলমান চ্যালেঞ্জ বন্ধ করেছেন।",
                        targetRoute = "challenge"
                    )
                }
                _statusBanner.value = "টিম মেম্বারের চ্যালেঞ্জ বন্ধ করা হয়েছে"
            }
        }
    }

    fun markNotificationRead(id: String) {
        if (id.startsWith("coach_")) {
            behaviorCoachStore?.markRead(currentUserId, id)
            return
        }
        viewModelScope.launch { opsRepo.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        behaviorCoachStore?.markAllRead(currentUserId)
        val remoteOnly = notifications.value.filterNot { it.id.startsWith("coach_") }
        viewModelScope.launch { opsRepo.markAllNotificationsRead(remoteOnly) }
    }

    fun deleteNotification(id: String) {
        if (id.isBlank()) return
        if (id.startsWith("coach_")) {
            behaviorCoachStore?.deleteNotification(currentUserId, id)
            return
        }
        viewModelScope.launch { opsRepo.deleteNotification(id) }
    }

    fun deleteAllNotifications() {
        behaviorCoachStore?.deleteAll(currentUserId)
        val remoteOnly = notifications.value.filterNot { it.id.startsWith("coach_") }
        viewModelScope.launch { opsRepo.deleteAllNotifications(remoteOnly) }
    }

    fun buildYesterdayBriefReport(targetDateIso: String? = null): YesterdayBriefReport {
        val resolvedDateIso = targetDateIso?.takeIf { it.length == 10 }
            ?: BangladeshTime.todayDate().minusDays(1L).toString()
        val storedRecord = behaviorCoachStore?.getRecordForDate(currentUserId, resolvedDateIso)
        val existingMap = storedRecord?.let { mapOf(resolvedDateIso to it) }.orEmpty()
        val merged = UserBehaviorCoach.mergeHistoricalData(
            existing = existingMap,
            prospects = ownProspects.value,
            activityLogs = ownActivityLogs.value,
            attendanceRecords = ownAttendanceHistory.value,
            todayAttendance = todayAttendance.value
        )
        val record = merged[resolvedDateIso] ?: DailyBehaviorRecord(dateIso = resolvedDateIso)
        return UserBehaviorCoach.buildYesterdayBriefReport(record)
    }

    fun createMeeting(
        title: String,
        meetingType: String,
        description: String,
        dateBdt: String,
        timeBdt: String,
        startTime24: String,
        placeOrLink: String,
        audienceType: String,
        selectedRecipientUids: List<String>,
        onSuccess: () -> Unit = {}
    ) {
        if (creatingMeetingInFlight) return
        val organizer = userProfile.value ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _statusBanner.value = "মিটিং বা ট্রেনিংয়ের শিরোনাম লিখুন"
            return
        }
        val downlineRecipientUids = downlines.value
            .filter { currentUserId in it.ancestorUids }
            .map { it.uid }
        val leaderRecipientUids = buildList {
            addAll(organizer.ancestorUids)
            if (organizer.uplineUid.isNotBlank()) add(organizer.uplineUid)
            organizer.parsedDirectLeaders().forEach { leader ->
                if (leader.uid.isNotBlank()) add(leader.uid)
            }
            userDirectory.value
                .filter { it.uid in organizer.ancestorUids || it.uid == organizer.uplineUid }
                .forEach { add(it.uid) }
        }
        val recipients = when (audienceType) {
            "MY_TEAM" -> downlineRecipientUids
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            "TEAM_AND_LEADERS" -> (downlineRecipientUids + leaderRecipientUids)
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            "ALL_USERS" -> (userDirectory.value.map { it.uid } + downlines.value.map { it.uid })
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            "SELECTED" -> selectedRecipientUids
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            else -> emptyList()
        }
        if (audienceType == "SELECTED" && recipients.isEmpty()) {
            _statusBanner.value = "অন্তত একজন সদস্য নির্বাচন করুন"
            return
        }
        creatingMeetingInFlight = true
        _isCreatingMeeting.value = true
        viewModelScope.launch {
            try {
                val res = opsRepo.createMeeting(
                    organizer = organizer,
                    title = cleanTitle,
                    meetingType = meetingType,
                    description = description,
                    dateBdt = dateBdt,
                    timeBdt = timeBdt,
                    startTime24 = startTime24,
                    placeOrLink = placeOrLink,
                    audienceType = audienceType,
                    recipientUids = recipients
                )
                res.onSuccess {
                    val countBn = BangladeshTime.toBengaliDigits(recipients.size.toString())
                    _statusBanner.value = bannerWithOfflineHint(
                        if (recipients.isNotEmpty()) {
                            "মিটিং তৈরি হয়েছে এবং $countBn জনকে নোটিফিকেশন পাঠানো হয়েছে"
                        } else {
                            "মিটিং সফলভাবে তৈরি হয়েছে"
                        }
                    )
                    onSuccess()
                }.onFailure { err ->
                    _statusBanner.value = err.message ?: "মিটিং তৈরি করা যায়নি"
                }
            } finally {
                creatingMeetingInFlight = false
                _isCreatingMeeting.value = false
            }
        }
    }

    fun deleteMeeting(meeting: TeamMeeting) {
        val canDelete = meeting.organizerUid == currentUserId || _isAdmin.value
        if (!canDelete) {
            _statusBanner.value = "শুধুমাত্র আয়োজক বা এডমিন মিটিং মুছে ফেলতে পারবেন"
            return
        }
        viewModelScope.launch {
            val res = opsRepo.deleteMeeting(meeting.id)
            res.onSuccess {
                _statusBanner.value = bannerWithOfflineHint("মিটিং / ট্রেনিং মুছে ফেলা হয়েছে")
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "মিটিং মুছে ফেলা যায়নি"
            }
        }
    }

    fun joinMeeting(meetingId: String) {
        val user = userProfile.value ?: return
        if (meetingId.isBlank()) return
        val known = meetings.value.firstOrNull { it.id == meetingId }
        if (known != null && currentUserId in known.joinedUids) {
            _statusBanner.value = "আপনি ইতিমধ্যে এই মিটিংয়ে জয়েন করেছেন"
            return
        }
        if (known != null) {
            val window = BangladeshTime.evaluateMeetingJoinWindow(
                dateBdt = known.dateBdt,
                startTime24 = known.startTime24,
                timeBdt = known.timeBdt
            )
            if (!window.canJoin) {
                _statusBanner.value = window.reasonBn
                return
            }
        }
        viewModelScope.launch {
            val res = opsRepo.joinMeeting(meetingId, user, known)
            res.onSuccess { newlyJoined ->
                notifications.value
                    .filter { !it.isRead && it.targetRoute == "meeting" && it.targetId == meetingId }
                    .forEach { opsRepo.markNotificationRead(it.id) }
                if (newlyJoined) {
                    val alreadyLogged = ownActivityLogs.value.any {
                        it.type == "TRAINING" && it.prospectId == meetingId
                    }
                    if (!alreadyLogged) {
                        val titlePart = known?.title?.takeIf { it.isNotBlank() } ?: "টিম মিটিং/ট্রেনিং"
                        logActivityOfflineAware(
                            actor = user,
                            type = "TRAINING",
                            prospectId = meetingId,
                            note = "মিটিংয়ে জয়েন: $titlePart"
                        )
                    }
                    _statusBanner.value = bannerWithOfflineHint("মিটিংয়ে জয়েন সম্পন্ন ও টার্গেটে (+১) যুক্ত হয়েছে")
                } else {
                    _statusBanner.value = "আপনি ইতিমধ্যে এই মিটিংয়ে জয়েন করেছেন"
                }
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "মিটিংয়ে জয়েন করা যায়নি"
            }
        }
    }

    fun recordSchoolReadingSeconds(secondsDelta: Long) {
        val actor = userProfile.value ?: return
        val completedMinutes = schoolReadingAccumulator.addSeconds(secondsDelta)
        if (completedMinutes > 0L) {
            viewModelScope.launch {
                logActivityOfflineAware(
                    actor = actor,
                    type = "BOOK_READING",
                    minutes = completedMinutes,
                    note = "স্কুল ও বই অধ্যয়ন"
                )
            }
        }
    }

    fun sendChatMessage(recipientUid: String, text: String) {
        val sender = userProfile.value ?: return
        viewModelScope.launch { opsRepo.sendMessage(sender, recipientUid, text) }
    }

    fun markChatMessagesRead(otherUid: String, messages: List<ChatMessage>) {
        val threadId = opsRepo.threadIdFor(currentUserId, otherUid)
        viewModelScope.launch { opsRepo.markIncomingMessagesAsRead(threadId, currentUserId, messages) }
    }

    fun markChatMessagesDelivered(otherUid: String, messages: List<ChatMessage>) {
        val threadId = opsRepo.threadIdFor(currentUserId, otherUid)
        viewModelScope.launch { opsRepo.markIncomingMessagesAsDelivered(threadId, currentUserId, messages) }
    }

    fun addStock(
        name: String,
        serials: List<String>,
        qty: Int,
        price: Double,
        extraFields: List<com.example.data.model.InventoryExtraField>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.addStock(currentUserId, name, serials, qty, price, extraFields)
            res.onSuccess {
                _statusBanner.value = bannerWithOfflineHint("নতুন স্টক যুক্ত হয়েছে")
                onDone()
            }.onFailure {
                _statusBanner.value = it.message ?: "স্টক যুক্ত করা যায়নি"
            }
        }
    }

    fun distributeStock(
        stock: InventoryStock,
        recipientUid: String,
        recipientName: String,
        serials: List<String>,
        manualQty: Int,
        extraFields: List<com.example.data.model.InventoryExtraField>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.distributeStock(
                ownerUid = currentUserId,
                stock = stock,
                recipientUid = recipientUid,
                recipientName = recipientName,
                distributedSerials = serials,
                manualQuantity = manualQty,
                extraFields = extraFields
            )
            res.onSuccess {
                _statusBanner.value = bannerWithOfflineHint(
                    if (stock.unitPrice > 0.0) {
                        "বিতরণ সম্পন্ন — পেমেন্ট সেকশনে যুক্ত হয়েছে"
                    } else {
                        "বিতরণ সম্পন্ন — রিপোর্ট সেকশনে যুক্ত হয়েছে"
                    }
                )
                onDone()
            }.onFailure {
                _statusBanner.value = it.message ?: "বিতরণ ব্যর্থ হয়েছে"
            }
        }
    }

    fun recordInventoryPayment(
        recipientUid: String,
        recipientName: String,
        unpaid: List<InventoryDistribution>,
        amount: Double
    ) {
        val hasAnyDist = inventoryDistributions.value.any { it.recipientUid == recipientUid }
        viewModelScope.launch {
            val res = invRepo.recordRecipientPayment(
                ownerUid = currentUserId,
                recipientUid = recipientUid,
                recipientName = recipientName,
                unpaidDistributions = unpaid,
                paymentAmount = amount,
                hasAnyDistributions = hasAnyDist
            )
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("পেমেন্ট সমন্বয় সম্পন্ন হয়েছে") },
                onFailure = { it.message ?: "পেমেন্ট ব্যর্থ হয়েছে" }
            )
        }
    }

    fun deleteInventoryStock(stock: InventoryStock) {
        viewModelScope.launch {
            val res = invRepo.deleteStock(stock.id)
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("অবশিষ্ট স্টক মুছে ফেলা হয়েছে (পূর্বের বিতরণ অপরিবর্তিত রয়েছে)") },
                onFailure = { it.message ?: "স্টক মুছে ফেলা যায়নি" }
            )
        }
    }

    fun deleteInventoryDistribution(distribution: InventoryDistribution) {
        viewModelScope.launch {
            val res = invRepo.deleteDistribution(
                distribution = distribution,
                allPayments = inventoryPayments.value,
                allDistributions = inventoryDistributions.value
            )
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("বিতরণ এবং সংশ্লিষ্ট পেমেন্ট হিসাব মুছে ফেলা হয়েছে") },
                onFailure = { it.message ?: "বিতরণ মুছে ফেলা যায়নি" }
            )
        }
    }

    fun deleteInventoryPayment(payment: InventoryPayment) {
        viewModelScope.launch {
            val res = invRepo.deletePayment(
                payment = payment,
                distributions = inventoryDistributions.value
            )
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("পেমেন্ট তথ্য মুছে ফেলা হয়েছে এবং হিসাব সমন্বয় হয়েছে") },
                onFailure = { it.message ?: "পেমেন্ট মুছে ফেলা যায়নি" }
            )
        }
    }

    private fun resolveAllNotificationRecipientUids(): List<String> =
        (allUsersForAdmin.value.map { it.uid } +
            userDirectory.value.map { it.uid } +
            downlines.value.map { it.uid })
            .filter { it.isNotBlank() }
            .distinct()

    fun addAdminTip(
        title: String,
        details: String,
        publishDateBdt: String = BangladeshTime.todayIso(),
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val todayIso = BangladeshTime.todayIso()
            val targetDate = publishDateBdt.takeIf { it.length == 10 } ?: todayIso
            val res = invRepo.addTip(
                admin = userProfile.value,
                adminUid = currentUserId,
                title = title,
                details = details,
                publishDateBdt = targetDate,
                recipientUids = resolveAllNotificationRecipientUids()
            )
            if (res.isSuccess) {
                _statusBanner.value = if (targetDate > todayIso) {
                    "টিপস ${BangladeshTime.formatDisplayDate(targetDate)} থেকে পর্যায়ক্রমে ব্যবহারকারীদের কাছে পৌঁছাবে"
                } else {
                    "টিপস যুক্ত হয়েছে — ব্যবহারকারীদের কাছে পর্যায়ক্রমে ভিন্ন ভিন্ন দিনে পৌঁছাবে"
                }
                onDone()
            } else {
                _statusBanner.value = "টিপস সংরক্ষণ করা যায়নি"
            }
        }
    }

    fun updateAdminTip(
        tip: SchoolTip,
        title: String,
        details: String,
        publishDateBdt: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.updateTip(
                tip = tip,
                title = title,
                details = details,
                publishDateBdt = publishDateBdt,
                recipientUids = resolveAllNotificationRecipientUids(),
                admin = userProfile.value,
                adminUid = currentUserId
            )
            if (res.isSuccess) {
                _statusBanner.value = "টিপস আপডেট হয়েছে"
                onDone()
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "টিপস আপডেট করা যায়নি"
            }
        }
    }

    fun deleteAdminTip(tip: SchoolTip) {
        viewModelScope.launch {
            val res = invRepo.deleteTip(tip.id)
            _statusBanner.value = res.fold(
                onSuccess = { "টিপস স্থায়ীভাবে মুছে ফেলা হয়েছে" },
                onFailure = { it.message ?: "টিপস মুছে ফেলা যায়নি" }
            )
        }
    }

    fun loadTipReadReceipts() {
        viewModelScope.launch {
            _isLoadingTipReceipts.value = true
            val tipIds = schoolTips.value.mapNotNull { it.id.takeIf(String::isNotBlank) }
            val result = runCatching { invRepo.fetchAllTipReadReceiptsOnce(tipIds) }
                .getOrDefault(emptyMap())
            _tipReadReceiptsByTipId.value = result
            _isLoadingTipReceipts.value = false
        }
    }

    fun recordTipReadFromNotification(tipId: String) {
        val viewer = userProfile.value ?: return
        if (tipId.isBlank()) return
        viewModelScope.launch {
            invRepo.recordTipViewedFromNotification(tipId, viewer)
        }
    }

    fun saveAdminBook(
        existing: SchoolBook?,
        title: String,
        author: String,
        coverUrl: String,
        description: String,
        chapters: List<Map<String, Any>>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.addOrUpdateBook(currentUserId, existing, title, author, coverUrl, description, chapters)
            if (res.isSuccess) {
                _statusBanner.value = "বই সংরক্ষিত হয়েছে"
                onDone()
            }
        }
    }

    fun updateCycleEndDay(endDay: Int) {
        viewModelScope.launch {
            val res = invRepo.updateCycleEndDay(currentUserId, endDay)
            if (res.isSuccess) {
                _statusBanner.value = "মাসের শেষ তারিখ আপডেট হয়েছে"
            }
        }
    }

    fun updateBusinessCycleEndDate(newEndDate: LocalDate) {
        viewModelScope.launch {
            val res = invRepo.updateBusinessCycleEndDate(
                adminUid = currentUserId,
                currentSettings = appSettings.value,
                newEndDate = newEndDate
            )
            _statusBanner.value = res.fold(
                onSuccess = {
                    "ব্যবসায়িক মাসের শেষ তারিখ ${BangladeshTime.formatDisplayDate(newEndDate.toString())} নির্ধারিত হয়েছে"
                },
                onFailure = { it.message ?: "তারিখ আপডেট করা যায়নি" }
            )
        }
    }

    fun publishAppUpdateConfig(
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        releaseNotes: String,
        liveNoticeBanner: String,
        mandatoryUpdate: Boolean = false
    ) {
        viewModelScope.launch {
            val recipients = resolveAllNotificationRecipientUids()
            val res = invRepo.updateAppUpdateConfig(
                admin = userProfile.value,
                adminUid = currentUserId,
                currentSettings = appSettings.value,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                updateUrl = updateUrl,
                releaseNotes = releaseNotes,
                liveNoticeBanner = liveNoticeBanner,
                mandatoryUpdate = mandatoryUpdate,
                recipientUids = recipients
            )
            if (res.isSuccess) {
                _statusBanner.value = if (mandatoryUpdate) {
                    "বাধ্যতামূলক আপডেট প্রকাশ ও সকল ব্যবহারকারীকে নোটিফিকেশন পাঠানো হয়েছে"
                } else {
                    "আপডেট লিংক প্রকাশ ও সকল ব্যবহারকারীকে নোটিফিকেশন পাঠানো হয়েছে"
                }
            } else {
                _statusBanner.value = "আপডেট প্রকাশ ব্যর্থ হয়েছে"
            }
        }
    }

    fun inspectUserDashboard(targetUser: UserProfile) {
        _inspectedUserDashboard.value = InspectedUserDashboardState(user = targetUser, isLoading = true)
        viewModelScope.launch {
            val res = userRepo.fetchInspectDataForAdmin(targetUser.uid)
            res.onSuccess { (prospects, logs, att) ->
                _inspectedUserDashboard.value = InspectedUserDashboardState(
                    user = targetUser,
                    prospects = prospects,
                    activityLogs = logs,
                    attendanceHistory = att,
                    isLoading = false
                )
            }.onFailure {
                _inspectedUserDashboard.value = InspectedUserDashboardState(
                    user = targetUser,
                    isLoading = false
                )
                _statusBanner.value = "ব্যবহারকারীর ড্যাশবোর্ড ডেটা লোড করা যায়নি"
            }
        }
    }

    fun clearInspectedUserDashboard() {
        _inspectedUserDashboard.value = null
    }

    fun deleteUserByAdmin(targetUser: UserProfile) {
        viewModelScope.launch {
            val res = userRepo.deleteUserPermanently(targetUser)
            _statusBanner.value = res.fold(
                onSuccess = {
                    if (_inspectedUserDashboard.value?.user?.uid == targetUser.uid) {
                        _inspectedUserDashboard.value = null
                    }
                    "\"${targetUser.name}\" একাউন্ট স্থায়ীভাবে ডিলিট হয়েছে"
                },
                onFailure = { it.message ?: "ব্যবহারকারী ডিলিট করা যায়নি" }
            )
        }
    }

    fun bindPolicyPortalHostContext(context: android.content.Context) {
        idraPolicyRepo?.bindHostContext(context)
    }

    fun attachPolicyPortalWebView(container: android.view.ViewGroup) {
        idraPolicyRepo?.attachWebView(container)
    }

    fun detachPolicyPortalWebView() {
        idraPolicyRepo?.detachWebView()
    }

    fun searchIdraPolicy(
        company: LifeInsuranceCompany,
        policyNumber: String,
        dobIso: String
    ) {
        val cleanPolicyNo = IdraInsuranceCatalog.normalizePolicyNumber(policyNumber)
        if (cleanPolicyNo.isBlank()) {
            _policySearchUiState.value = PolicySearchUiState.Error("অনুগ্রহ করে পলিসি নাম্বার লিখুন।")
            return
        }
        if (!IdraInsuranceCatalog.isValidNonFutureDob(dobIso)) {
            _policySearchUiState.value = PolicySearchUiState.Error("সঠিক জন্ম তারিখ নির্বাচন করুন।")
            return
        }
        if (!isOnline.value) {
            _policySearchUiState.value = PolicySearchUiState.Error(
                "ইন্টারনেট সংযোগ নেই। আইডিআরএ পোর্টালে অনুসন্ধানের জন্য ইন্টারনেট চালু করুন।"
            )
            return
        }
        val repo = idraPolicyRepo
        if (repo == null) {
            _policySearchUiState.value = PolicySearchUiState.Error("পোর্টাল সার্ভিস চালু করা যায়নি।")
            return
        }

        val query = PolicySearchQuery(
            company = company,
            policyNumber = cleanPolicyNo,
            dobIso = dobIso
        )
        lastPolicySearchQuery = query
        policySearchJob?.cancel()
        policySearchJob = viewModelScope.launch {
            _policySearchUiState.value = PolicySearchUiState.Loading("আইডিআরএ পোর্টালে সংযুক্ত হচ্ছে...")
            val outcome = repo.searchPolicy(query) { stepMsg ->
                _policySearchUiState.value = PolicySearchUiState.Loading(stepMsg)
            }
            _policySearchUiState.value = mapOutcomeToUiState(outcome, query)
        }
    }

    fun collectPolicyVerificationResult() {
        val repo = idraPolicyRepo ?: return
        val query = lastPolicySearchQuery ?: return
        policySearchJob?.cancel()
        policySearchJob = viewModelScope.launch {
            _policySearchUiState.value = PolicySearchUiState.Loading("যাচাইকৃত তথ্য সংগ্রহ করা হচ্ছে...")
            val outcome = repo.collectAfterVerification(query)
            _policySearchUiState.value = mapOutcomeToUiState(outcome, query)
        }
    }

    fun dismissPolicyVerification() {
        policySearchJob?.cancel()
        _policySearchUiState.value = PolicySearchUiState.Idle
    }

    fun showCachedPolicyResult(result: PolicySearchResult) {
        _policySearchUiState.value = PolicySearchUiState.Success(result)
    }

    fun clearPolicySearchHistory() {
        viewModelScope.launch {
            idraPolicyRepo?.clearHistory()
            _statusBanner.value = "সাম্প্রতিক অনুসন্ধানের ইতিহাস মুছে ফেলা হয়েছে"
        }
    }

    fun resetPolicySearchState() {
        policySearchJob?.cancel()
        receiptDetailJob?.cancel()
        _isLoadingReceiptDetail.value = false
        _selectedReceiptDetail.value = null
        _policySearchUiState.value = PolicySearchUiState.Idle
    }

    fun viewPaymentReceiptDetail(tableIndex: Int, rowIndex: Int) {
        val currentResult = (_policySearchUiState.value as? PolicySearchUiState.Success)?.result ?: return
        val table = currentResult.paymentTables.getOrNull(tableIndex) ?: return
        val cachedDetail = table.receiptDetails.firstOrNull { it.rowIndex == rowIndex }
        if (cachedDetail != null && cachedDetail.hasDetails && cachedDetail.fields.size > 2) {
            _selectedReceiptDetail.value = cachedDetail
            _isLoadingReceiptDetail.value = false
            return
        }
        val repo = idraPolicyRepo
        if (repo == null) {
            if (cachedDetail != null) {
                _selectedReceiptDetail.value = cachedDetail
            } else {
                _statusBanner.value = "রিসিপ্ট তথ্য সার্ভিস চালু করা যায়নি"
            }
            return
        }
        if (!isOnline.value) {
            if (cachedDetail != null && cachedDetail.hasDetails) {
                _selectedReceiptDetail.value = cachedDetail
            } else {
                _statusBanner.value = "অফলাইন অবস্থায় রিসিপ্ট বিস্তারিত পাওয়া যায়নি; অনলাইনে আবার চেষ্টা করুন"
            }
            return
        }

        receiptDetailJob?.cancel()
        receiptDetailJob = viewModelScope.launch {
            _isLoadingReceiptDetail.value = true
            _selectedReceiptDetail.value = cachedDetail
            val outcome = repo.fetchReceiptDetail(currentResult, tableIndex, rowIndex)
            _isLoadingReceiptDetail.value = false
            outcome.onSuccess { fetched ->
                _selectedReceiptDetail.value = fetched
                val latestSuccess = (_policySearchUiState.value as? PolicySearchUiState.Success)?.result
                if (latestSuccess != null &&
                    latestSuccess.policyNumber.equals(currentResult.policyNumber, ignoreCase = true)
                ) {
                    val updatedTables = latestSuccess.paymentTables.mapIndexed { tIdx, tbl ->
                        if (tIdx != tableIndex) tbl
                        else {
                            val filtered = tbl.receiptDetails.filterNot { it.rowIndex == rowIndex }
                            tbl.copy(receiptDetails = (filtered + fetched).sortedBy { it.rowIndex })
                        }
                    }
                    val updatedResult = latestSuccess.copy(paymentTables = updatedTables)
                    _policySearchUiState.value = PolicySearchUiState.Success(updatedResult)
                    repo.persistUpdatedResult(updatedResult)
                }
            }.onFailure { err ->
                if (cachedDetail != null && cachedDetail.hasDetails) {
                    _selectedReceiptDetail.value = cachedDetail
                    _statusBanner.value = err.message ?: "পোর্টাল থেকে অতিরিক্ত তথ্য পাওয়া যায়নি, সংরক্ষিত তথ্য দেখানো হচ্ছে"
                } else {
                    _selectedReceiptDetail.value = null
                    _statusBanner.value = err.message ?: "রিসিপ্টের বিস্তারিত তথ্য পাওয়া যায়নি"
                }
            }
        }
    }

    fun dismissPaymentReceiptDetail() {
        receiptDetailJob?.cancel()
        _isLoadingReceiptDetail.value = false
        _selectedReceiptDetail.value = null
    }

    suspend fun preparePaymentResultForDownload(result: PolicySearchResult): PolicySearchResult {
        val repo = idraPolicyRepo ?: return result
        if (!isOnline.value || result.paymentTables.isEmpty()) return result
        var changed = false
        var remainingFetchBudget = 5
        val updatedTables = result.paymentTables.mapIndexed { tableIdx, table ->
            val updatedDetails = table.receiptDetails.toMutableList()
            table.rows.forEachIndexed { rowIdx, _ ->
                val existing = updatedDetails.firstOrNull { it.rowIndex == rowIdx }
                val needsFetch = existing == null || existing.fields.size <= 2
                if (needsFetch && remainingFetchBudget > 0) {
                    remainingFetchBudget--
                    val fetched = repo.fetchReceiptDetail(result, tableIdx, rowIdx).getOrNull()
                    if (fetched != null && fetched.hasDetails) {
                        updatedDetails.removeAll { it.rowIndex == rowIdx }
                        updatedDetails.add(fetched)
                        changed = true
                    }
                }
            }
            if (changed) table.copy(receiptDetails = updatedDetails.sortedBy { it.rowIndex }) else table
        }
        return if (changed) {
            val updated = result.copy(paymentTables = updatedTables)
            val active = (_policySearchUiState.value as? PolicySearchUiState.Success)?.result
            if (active != null && active.policyNumber.equals(updated.policyNumber, ignoreCase = true)) {
                _policySearchUiState.value = PolicySearchUiState.Success(updated)
            }
            repo.persistUpdatedResult(updated)
            updated
        } else {
            result
        }
    }

    fun updateCustomBottomNavRoutes(routes: List<String>) {
        val sanitized = BottomNavConfig.sanitizeCustomRoutes(routes, _isAdmin.value)
        _customBottomNavRoutes.value = sanitized
        val encoded = BottomNavConfig.encodeRoutes(sanitized)
        runCatching { uiPrefs?.edit()?.putString(bottomNavPrefsKey, encoded)?.apply() }
        viewModelScope.launch {
            runCatching {
                offlineCacheDao?.upsert(
                    OfflineCacheEntity(
                        cacheKey = bottomNavPrefsKey,
                        jsonPayload = encoded,
                        updatedAtEpochMs = BangladeshTime.nowEpochMs()
                    )
                )
            }
        }
        _statusBanner.value = "বটম নেভিগেশন বাটন আপডেট হয়েছে"
    }

    fun resetBottomNavRoutes() {
        updateCustomBottomNavRoutes(BottomNavConfig.DEFAULT_CUSTOM_ROUTES)
    }

    suspend fun buildCompleteBackupJson(): String {
        val nowMs = BangladeshTime.nowEpochMs()
        val nowBdt = BangladeshTime.formatEpochDateTimeBn(nowMs)

        val profile = userProfile.value ?: offlineSyncRepo.getLocalProfileOnce(currentUserId)?.toUserProfile()

        val localClients = runCatching { offlineSyncRepo.getAllOwnClientsOnce(currentUserId) }.getOrDefault(emptyList())
        val prospectMap = linkedMapOf<String, Prospect>()
        ownProspects.value.forEach { if (it.id.isNotBlank()) prospectMap[it.id] = it }
        localClients.forEach { local ->
            if (local.id.isNotBlank() && !prospectMap.containsKey(local.id)) {
                prospectMap[local.id] = local
            }
        }
        val allProspects = prospectMap.values.toList()

        val localHistoryByProspect = runCatching {
            offlineSyncRepo.getAllHistoryOnce(currentUserId)
                .groupBy { it.prospectId }
                .mapValues { (_, entities) -> entities.map { it.toProspectHistoryEvent() } }
        }.getOrDefault(emptyMap())

        val historiesMap = linkedMapOf<String, List<ProspectHistoryEvent>>()
        localHistoryByProspect.forEach { (pid, list) ->
            if (pid.isNotBlank()) historiesMap[pid] = list
        }
        allProspects.forEach { p ->
            val remoteHist = if (isOnline.value && !p.id.startsWith("offline_")) {
                runCatching { prospectRepo.fetchHistoryOnce(p.id, p.ownerUid, currentUserId) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val merged = (historiesMap[p.id].orEmpty() + remoteHist)
                .distinctBy { ev ->
                    ev.id.ifBlank { "${ev.eventType}_${ev.createdAtBdt}_${ev.description}" }
                }
                .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            if (merged.isNotEmpty()) {
                historiesMap[p.id] = merged
            }
        }

        val localLogs = runCatching { offlineSyncRepo.getAllActivityLogsOnce(currentUserId) }.getOrDefault(emptyList())
        val allLogs = (ownActivityLogs.value + localLogs)
            .distinctBy { log ->
                log.id.ifBlank { "${log.type}_${log.dateBdt}_${log.prospectId}_${log.minutes}_${log.note}" }
            }

        val attHistory = ownAttendanceHistory.value.ifEmpty {
            offlineCacheDao?.getByKeyOnce("${currentUserId}_own_attendance_history")
                ?.let { OfflineJsonCache.decodeAttendanceList(it.jsonPayload) }
                .orEmpty()
        }
        val attByDate = linkedMapOf<String, AttendanceRecord>()
        attHistory.forEach { rec ->
            if (rec.dateBdt.isNotBlank()) attByDate[rec.dateBdt] = rec
        }
        todayAttendance.value?.let { today ->
            if (today.dateBdt.isNotBlank()) {
                val prev = attByDate[today.dateBdt]
                if (prev == null || today.sessions.size >= prev.sessions.size || today.totalMinutes > prev.totalMinutes) {
                    attByDate[today.dateBdt] = today
                }
            }
        }
        val allAttendance = attByDate.values.sortedBy { it.dateBdt }

        val coachJson = behaviorCoachStore?.exportForBackup(currentUserId)
        val policyHistory = idraPolicyRepo?.getHistoryOnce().orEmpty()
        val bookmarks = runCatching { bookmarkDao.getAllOnce() }.getOrDefault(emptyList())

        val bundle = BackupBundle(
            exportedAtEpochMs = nowMs,
            exportedAtBdt = nowBdt,
            ownerUid = currentUserId,
            userProfile = profile,
            customBottomNavRoutes = _customBottomNavRoutes.value,
            prospects = allProspects,
            prospectHistories = historiesMap,
            activityLogs = allLogs,
            attendanceRecords = allAttendance,
            behaviorCoachJson = coachJson,
            policySearchHistory = policyHistory,
            bookmarkedNews = bookmarks
        )
        val encoded = FocusBackupManager.encodeBackupJson(bundle)
        _lastBackupAtBdt.value = nowBdt
        runCatching { uiPrefs?.edit()?.putString(lastBackupPrefsKey, nowBdt)?.apply() }
        return encoded
    }

    fun inspectBackupJson(rawJson: String): Result<BackupSummary> {
        return FocusBackupManager.decodeBackupJson(rawJson).map { it.toSummary() }
    }

    private fun sha256Prefix12(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    suspend fun restoreFromBackupJson(rawJson: String): Result<BackupSummary> {
        val decoded = FocusBackupManager.decodeBackupJson(rawJson)
        if (decoded.isFailure) {
            return Result.failure(decoded.exceptionOrNull() ?: IllegalArgumentException("ব্যাকআপ ফাইল পড়া যায়নি"))
        }
        val bundle = decoded.getOrThrow()

        return try {
            if (bundle.customBottomNavRoutes.isNotEmpty()) {
                updateCustomBottomNavRoutes(bundle.customBottomNavRoutes)
            }

            val existingProfile = userProfile.value
                ?: offlineSyncRepo.getLocalProfileOnce(currentUserId)?.toUserProfile()

            val isCrossAccountRestore = (bundle.ownerUid.isNotBlank() && bundle.ownerUid != currentUserId) ||
                (bundle.userProfile != null && bundle.userProfile.uid.isNotBlank() && bundle.userProfile.uid != currentUserId) ||
                bundle.prospects.any { it.ownerUid.isNotBlank() && it.ownerUid != currentUserId }

            val restoredUser = bundle.userProfile?.let { backupUser ->
                if (existingProfile != null) {
                    val keepLeaderCode = if (UserAndTeamRepository.isPermanentSerialLeaderCode(existingProfile.leaderCode)) {
                        existingProfile.leaderCode
                    } else {
                        backupUser.leaderCode.takeIf { UserAndTeamRepository.isPermanentSerialLeaderCode(it) }
                            ?: existingProfile.leaderCode
                    }
                    existingProfile.copy(
                        name = backupUser.name.ifBlank { existingProfile.name },
                        designation = backupUser.designation.ifBlank { existingProfile.designation },
                        branch = backupUser.branch.ifBlank { existingProfile.branch },
                        phone = backupUser.phone.ifBlank { existingProfile.phone },
                        memberIdNumber = backupUser.memberIdNumber.ifBlank { existingProfile.memberIdNumber },
                        about = backupUser.about.ifBlank { existingProfile.about },
                        photoUrl = backupUser.photoUrl.ifBlank { existingProfile.photoUrl },
                        leaderCode = keepLeaderCode,
                        customTargets = backupUser.customTargets.ifEmpty { existingProfile.customTargets },
                        activeChallenge = backupUser.activeChallenge.ifEmpty { existingProfile.activeChallenge },
                        challengeStats = backupUser.challengeStats.ifEmpty { existingProfile.challengeStats }
                    )
                } else {
                    backupUser.copy(
                        id = currentUserId,
                        uid = currentUserId,
                        email = currentUserEmail.ifBlank { backupUser.email },
                        leaderCode = if (isCrossAccountRestore) {
                            UserAndTeamRepository.PENDING_LEADER_CODE
                        } else {
                            backupUser.leaderCode
                        },
                        isActive = if (isCrossAccountRestore) false else backupUser.isActive,
                        uplineUid = if (isCrossAccountRestore) "" else backupUser.uplineUid,
                        ancestorUids = if (isCrossAccountRestore) emptyList() else backupUser.ancestorUids,
                        directLeaders = if (isCrossAccountRestore) emptyList() else backupUser.directLeaders
                    )
                }
            } ?: existingProfile ?: UserProfile(
                id = currentUserId,
                uid = currentUserId,
                name = currentUserName?.takeIf { it.isNotBlank() } ?: "ব্যবহারকারী",
                email = currentUserEmail,
                joiningDateBdt = BangladeshTime.todayIso(),
                customTargets = TargetConfig().toMap()
            )

            if (bundle.userProfile != null) {
                offlineSyncRepo.saveLocalProfile(
                    user = restoredUser,
                    isAdmin = _isAdmin.value,
                    pendingSync = !isOnline.value
                )
                if (isOnline.value) {
                    val profRes = userRepo.updateProfile(
                        uid = restoredUser.uid,
                        leaderCode = restoredUser.leaderCode,
                        name = restoredUser.name,
                        designation = restoredUser.designation,
                        phone = restoredUser.phone,
                        branch = restoredUser.branch,
                        memberIdNumber = restoredUser.memberIdNumber,
                        about = restoredUser.about,
                        photoUrl = restoredUser.photoUrl,
                        isActive = restoredUser.isActive,
                        email = restoredUser.email
                    )
                    val targetRes = if (restoredUser.customTargets.isNotEmpty()) {
                        userRepo.updateDownlineTargets(
                            targetUid = restoredUser.uid,
                            config = restoredUser.parsedTargetConfig()
                        )
                    } else {
                        Result.success(Unit)
                    }
                    val challengeRes = if (restoredUser.activeChallenge.isNotEmpty() || restoredUser.challengeStats.isNotEmpty()) {
                        userRepo.updateUserChallenge(
                            targetUid = restoredUser.uid,
                            config = restoredUser.parsedChallengeConfig(),
                            challengeStats = restoredUser.parsedChallengeStats()
                        )
                    } else {
                        Result.success(Unit)
                    }
                    if (profRes.isSuccess && targetRes.isSuccess && challengeRes.isSuccess) {
                        offlineSyncRepo.markLocalProfileSynced(restoredUser.uid)
                    }
                }
            }

            val cycleEndDay = appSettings.value.cycleEndDay.toInt()
            val idMap = mutableMapOf<String, String>()
            val restoredProspectsMap = linkedMapOf<String, Prospect>()

            for ((idx, rawProspect) in bundle.prospects.withIndex()) {
                val origId = rawProspect.id
                val isCleanFirestoreId = origId.isNotBlank() &&
                    !origId.startsWith("offline_") &&
                    Regex("^[a-zA-Z0-9_\\-]+$").matches(origId)
                val targetId = if (!isCrossAccountRestore && isCleanFirestoreId) {
                    origId
                } else {
                    val seed = "${origId.ifBlank { idx.toString() }}_${rawProspect.namePrimary}_${rawProspect.createdDateBdt}_${rawProspect.normalizedPhones.joinToString(",")}"
                    "r_${currentUserId.take(10)}_${sha256Prefix12(seed)}"
                }
                if (origId.isNotBlank()) {
                    idMap[origId] = targetId
                }

                val normalizedProspect = rawProspect.copy(
                    id = targetId,
                    ownerUid = currentUserId,
                    ownerName = restoredUser.name.ifBlank { rawProspect.ownerName },
                    ancestorUids = restoredUser.ancestorUids,
                    planShownCount = rawProspect.planShownCount.coerceIn(0L, 1L),
                    proposalCompletedCount = rawProspect.proposalCompletedCount.coerceIn(0L, 1L)
                )
                restoredProspectsMap[targetId] = normalizedProspect

                offlineSyncRepo.saveLocalMutation(normalizedProspect, isNew = isCrossAccountRestore || !isCleanFirestoreId)
                if (isOnline.value) {
                    val upsertRes = prospectRepo.upsertRestoredProspect(
                        owner = restoredUser,
                        prospect = normalizedProspect,
                        cycleEndDay = cycleEndDay
                    )
                    if (upsertRes.isSuccess) {
                        offlineSyncRepo.markClientSynced(targetId)
                    }
                }
            }

            for ((origPid, events) in bundle.prospectHistories) {
                val targetPid = idMap[origPid] ?: if (isCrossAccountRestore) {
                    "r_${currentUserId.take(10)}_${sha256Prefix12(origPid)}"
                } else {
                    origPid
                }
                val targetProspect = restoredProspectsMap[targetPid] ?: Prospect(
                    id = targetPid,
                    ownerUid = currentUserId,
                    ownerName = restoredUser.name,
                    ancestorUids = restoredUser.ancestorUids
                )
                for ((evIdx, rawEv) in events.withIndex()) {
                    val origEvId = rawEv.id.ifBlank { "ev_$evIdx" }
                    val evId = if (isCrossAccountRestore || origEvId.startsWith("offline_")) {
                        "rh_${currentUserId.take(8)}_${sha256Prefix12("${targetPid}_${origEvId}_${rawEv.eventType}_${rawEv.createdAtBdt}")}"
                    } else {
                        origEvId
                    }
                    val eventMs = rawEv.createdAt?.toDate()?.time ?: BangladeshTime.nowEpochMs()
                    val eventBdt = rawEv.createdAtBdt.ifBlank { BangladeshTime.formatEpochDateTimeBn(eventMs) }
                    val normalizedEv = rawEv.copy(
                        id = evId,
                        ownerUid = currentUserId,
                        ancestorUids = restoredUser.ancestorUids,
                        createdAtBdt = eventBdt
                    )
                    offlineSyncRepo.saveLocalHistoryEvent(
                        prospectId = targetPid,
                        event = normalizedEv,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                    if (isOnline.value && !targetPid.startsWith("offline_")) {
                        val hRes = prospectRepo.addHistoryNote(
                            prospect = targetProspect,
                            actor = restoredUser,
                            eventType = normalizedEv.eventType,
                            description = normalizedEv.description,
                            alsoUpdateLastComment = null,
                            historyCreatedAtMs = eventMs,
                            historyCreatedAtBdtOverride = eventBdt,
                            historyDocId = evId
                        )
                        if (hRes.isSuccess) {
                            offlineSyncRepo.markHistorySynced(evId)
                        }
                    }
                }
            }

            for ((logIdx, rawLog) in bundle.activityLogs.withIndex()) {
                val origLogId = rawLog.id.ifBlank { "log_$logIdx" }
                val targetPid = if (rawLog.prospectId.isNotBlank()) {
                    idMap[rawLog.prospectId] ?: if (isCrossAccountRestore) {
                        "r_${currentUserId.take(10)}_${sha256Prefix12(rawLog.prospectId)}"
                    } else {
                        rawLog.prospectId
                    }
                } else ""
                val logId = if (isCrossAccountRestore || origLogId.startsWith("offline_")) {
                    "ra_${currentUserId.take(8)}_${sha256Prefix12("${origLogId}_${rawLog.type}_${rawLog.dateBdt}_${targetPid}")}"
                } else {
                    origLogId
                }
                val normalizedLog = rawLog.copy(
                    id = logId,
                    actorUid = currentUserId,
                    prospectOwnerUid = currentUserId,
                    prospectId = targetPid,
                    ancestorUids = restoredUser.ancestorUids
                )
                offlineSyncRepo.saveLocalActivityLog(
                    log = normalizedLog,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                if (isOnline.value && !targetPid.startsWith("offline_")) {
                    val actRes = opsRepo.logActivity(
                        actor = restoredUser,
                        type = normalizedLog.type,
                        prospectOwnerUid = normalizedLog.prospectOwnerUid,
                        prospectId = normalizedLog.prospectId,
                        ancestorUids = normalizedLog.ancestorUids,
                        minutes = normalizedLog.minutes,
                        note = normalizedLog.note,
                        dateBdt = normalizedLog.dateBdt,
                        docId = logId,
                        createdAtMsOverride = normalizedLog.createdAt?.toDate()?.time
                    )
                    if (actRes.isSuccess) {
                        offlineSyncRepo.markActivityLogSynced(logId)
                    }
                }
            }

            if (bundle.attendanceRecords.isNotEmpty()) {
                for (att in bundle.attendanceRecords) {
                    opsRepo.restoreAttendanceRecord(restoredUser, att, cycleEndDay)
                }
                val mergedAtt = (ownAttendanceHistory.value + bundle.attendanceRecords)
                    .filter { it.dateBdt.isNotBlank() }
                    .associateBy { it.dateBdt }
                    .values
                    .sortedBy { it.dateBdt }
                mirrorListToJsonCache("own_attendance_history", mergedAtt, OfflineJsonCache::encodeAttendanceList)
            }

            bundle.behaviorCoachJson?.let {
                behaviorCoachStore?.restoreFromBackup(currentUserId, it)
            }

            if (bundle.policySearchHistory.isNotEmpty()) {
                idraPolicyRepo?.restoreHistory(bundle.policySearchHistory)
            }

            for (bm in bundle.bookmarkedNews) {
                runCatching { bookmarkDao.insert(bm) }
            }

            _statusBanner.value = "ব্যাকআপ থেকে সকল তথ্য সফলভাবে রিস্টোর হয়েছে"
            Result.success(bundle.toSummary())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapOutcomeToUiState(
        outcome: IdraPortalParseOutcome,
        query: PolicySearchQuery
    ): PolicySearchUiState = when (outcome) {
        is IdraPortalParseOutcome.Found -> PolicySearchUiState.Success(outcome.result)
        is IdraPortalParseOutcome.NotFound -> PolicySearchUiState.EmptyOrNotFound(outcome.messageBn, query)
        is IdraPortalParseOutcome.NeedsVerification -> PolicySearchUiState.NeedsVerification(outcome.reasonBn)
        is IdraPortalParseOutcome.Error -> PolicySearchUiState.Error(outcome.messageBn)
    }

    private fun emitError(error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val root = firestoreError ?: error
        Log.w("FocusVM", "Stream error", root)
    }

    override fun onCleared() {
        policySearchJob?.cancel()
        idraPolicyRepo?.release()
        networkMonitor.unregister()
        super.onCleared()
    }

    companion object {
        fun statusLabelBn(status: String): String = when (status) {
            "PLAN_SHOWN" -> "প্ল্যান শো"
            "PROPOSAL_COMPLETE" -> "প্রপোজাল কমপ্লিট"
            "CUSTOMER" -> "কাস্টমার"
            "TEAM_MEMBER" -> "টিম মেম্বার"
            else -> "লিড"
        }

        fun periodLabelBn(period: String): String = when (period) {
            "WEEKLY" -> "সাপ্তাহিক"
            "MONTHLY" -> "মাসিক"
            "YEARLY" -> "বাৎসরিক"
            else -> "দৈনিক"
        }
    }
}

class SchoolReadingAccumulator {
    var bufferedSeconds: Long = 0L
        private set

    fun addSeconds(deltaSeconds: Long): Long {
        val clamped = deltaSeconds.coerceIn(0L, 3600L)
        bufferedSeconds += clamped
        val completedMinutes = bufferedSeconds / 60L
        bufferedSeconds %= 60L
        return completedMinutes
    }
}
